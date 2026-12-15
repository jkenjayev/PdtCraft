package uz.bellissimo.pdfcraft.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import uz.bellissimo.pdfcraft.domain.PrintRun
import uz.bellissimo.pdfcraft.domain.PrintStyle
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

/** Puts documents and pictures on PDF pages. */
interface PdfPrinter {
    /** A PDF of [runs] on A4 pages. @throws IOException when it cannot be written. */
    @Throws(IOException::class)
    fun print(runs: List<PrintRun>): ByteArray

    /** A one-page PDF showing the picture. @throws IOException when the picture cannot be read. */
    @Throws(IOException::class)
    fun picture(bytes: ByteArray): ByteArray
}

/** [PdfPrinter] on Android's own PDF writer, so the app carries no extra library for it. */
class AndroidPdfPrinter : PdfPrinter {

    override fun print(runs: List<PrintRun>): ByteArray = writing { pdf ->
        val pages = Pages(pdf)
        for (run in runs) {
            when (run) {
                is PrintRun.Text -> pages.text(run)
                is PrintRun.Picture -> decode(run.bytes)?.let { pages.picture(it); it.recycle() }
                PrintRun.Rule -> pages.rule()
            }
            if (pages.count > MAX_PAGES) break
        }
        pages.finish()
    }

    override fun picture(bytes: ByteArray): ByteArray {
        val bitmap = decode(bytes) ?: throw IOException("not a picture this device can read")
        return try {
            writing { pdf ->
                // The page takes the picture's shape, its long side an A4 long side.
                val scale = PAGE_HEIGHT.toFloat() / max(bitmap.width, bitmap.height)
                val width = max(1, (bitmap.width * scale).toInt())
                val height = max(1, (bitmap.height * scale).toInt())
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, 1).create())
                page.canvas.drawBitmap(bitmap, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun writing(draw: (PdfDocument) -> Unit): ByteArray {
        val pdf = PdfDocument()
        try {
            draw(pdf)
            return ByteArrayOutputStream().also { pdf.writeTo(it) }.toByteArray()
        } catch (e: RuntimeException) {
            throw IOException(e)
        } finally {
            pdf.close()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_PICTURE_SIDE) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: OutOfMemoryError) {
        null
    }

    /** The pages being filled, top to bottom, opening a new one when the current is full. */
    private class Pages(private val pdf: PdfDocument) {
        var count = 0
            private set
        private var page: PdfDocument.Page? = null
        private var y = 0f
        private val width = (PAGE_WIDTH - 2 * MARGIN).toFloat()
        private val bottom = (PAGE_HEIGHT - MARGIN).toFloat()

        private fun canvas(): Canvas {
            val open = page ?: pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++count).create()).also {
                page = it
                y = MARGIN.toFloat()
            }
            return open.canvas
        }

        private fun newPage() {
            page?.let(pdf::finishPage)
            page = null
        }

        fun finish() {
            // A document with nothing to print is still one (blank) page.
            if (count == 0) canvas()
            newPage()
        }

        fun text(run: PrintRun.Text) {
            val look = look(run.style)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = look.size
                typeface = look.typeface
                color = INK
            }
            // As the published app prints: one plain style per paragraph, no bold or italic inside it.
            val text = run.spans.joinToString("") { it.text }.replace("\u0000", "")
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (width - look.indent).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f).setIncludePad(false).build()
            canvas()
            y += look.above
            var line = 0
            while (line < layout.lineCount) {
                var c = canvas()
                // As many whole lines as still fit on this page; at least one on a fresh page.
                var last = line
                val top = layout.getLineTop(line)
                while (last + 1 < layout.lineCount && y + (layout.getLineBottom(last + 1) - top) <= bottom) last++
                if (y + (layout.getLineBottom(last) - top) > bottom && y > MARGIN) {
                    newPage()
                    c = canvas()
                    continue
                }
                c.save()
                c.translate(MARGIN + look.indent, y - top)
                c.clipRect(0f, top.toFloat(), width, layout.getLineBottom(last).toFloat())
                layout.draw(c)
                c.restore()
                y += layout.getLineBottom(last) - top
                line = last + 1
                if (line < layout.lineCount) newPage()
            }
            y += look.below
        }

        fun picture(bitmap: Bitmap) {
            // Pictures span the text width, as in the published app, unless that makes them taller than a page.
            val scale = min(width / bitmap.width, (bottom - MARGIN) / bitmap.height)
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            canvas()
            if (y + h > bottom && y > MARGIN) newPage()
            val c = canvas()
            c.drawBitmap(bitmap, null, RectF(MARGIN.toFloat(), y, MARGIN + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            y += h + GAP
        }

        fun rule() {
            val c = canvas()
            if (y + GAP > bottom) return
            c.drawLine(MARGIN.toFloat(), y + GAP / 2, MARGIN + width, y + GAP / 2, Paint().apply { color = RULE; strokeWidth = 0.75f })
            y += GAP
        }
    }

    private class Look(val size: Float, val typeface: Typeface, val indent: Float = 0f, val above: Float = 0f, val below: Float = 6f)

    private companion object {
        /** A4 in points. */
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        const val MARGIN = 48
        const val GAP = 10f
        const val INK = 0xFF111111.toInt()
        const val RULE = 0xFF999999.toInt()
        const val MAX_PAGES = 2_000
        const val MAX_PICTURE_SIDE = 2_400

        fun look(style: PrintStyle): Look = when (style) {
            PrintStyle.TITLE -> Look(20f, Typeface.DEFAULT_BOLD, above = 4f, below = 8f)
            PrintStyle.HEADING -> Look(16f, Typeface.DEFAULT_BOLD, above = 4f)
            PrintStyle.SUBHEADING -> Look(13f, Typeface.DEFAULT_BOLD, above = 2f)
            PrintStyle.BODY -> Look(11f, Typeface.DEFAULT)
            PrintStyle.LIST -> Look(11f, Typeface.DEFAULT, indent = 8f, below = 3f)
            PrintStyle.QUOTE -> Look(11f, Typeface.DEFAULT, indent = 14f)
            PrintStyle.CODE -> Look(10f, Typeface.MONOSPACE, indent = 6f, below = 3f)
        }
    }
}
