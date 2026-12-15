package uz.bellissimo.pdfcraft.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import uz.bellissimo.pdfcraft.formats.Block
import uz.bellissimo.pdfcraft.formats.Span
import uz.bellissimo.pdfcraft.formats.Workbook
import uz.bellissimo.pdfcraft.formats.columnLabel
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * Draws a document's first page as a portrait picture the shape of a home tile: the real first
 * page of a PDF, the opening text and pictures of Word, PowerPoint, text and Markdown files, and
 * the top-left cells of the first sheet of a workbook.
 */
class AndroidThumbnailRenderer(private val width: Int = WIDTH) : ThumbnailRenderer {
    private val height = (width / TILE_ASPECT).toInt()

    override fun render(document: LoadedDocument): ByteArray? {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val drawn = when (val content = document.content) {
                is DocumentContent.Pdf -> drawPdf(canvas, content)
                is DocumentContent.Reflow -> drawBlocks(canvas, content.document.blocks)
                is DocumentContent.Sheets -> drawSheet(canvas, content.workbook)
            }
            if (!drawn) return null
            return ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawPdf(canvas: Canvas, content: DocumentContent.Pdf): Boolean {
        val session = content.session
        if (session.pageCount <= 0) return false
        val raster = session.render(0, width)
        if (raster.width <= 0 || raster.height <= 0) return false
        val page = Bitmap.createBitmap(raster.width, raster.height, Bitmap.Config.ARGB_8888)
        try {
            page.copyPixelsFromBuffer(ByteBuffer.wrap(raster.rgba))
            // A tall page shows its top; a wide page sits in the middle of the tile.
            val top = if (raster.height < height) (height - raster.height) / 2f else 0f
            canvas.drawBitmap(page, 0f, top, null)
        } finally {
            page.recycle()
        }
        return true
    }

    private val margin get() = width * 0.08f

    private fun paint(size: Float, bold: Boolean = false, color: Int = INK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun styled(spans: List<Span>): CharSequence {
        val out = SpannableStringBuilder()
        spans.forEach { span ->
            val start = out.length
            out.append(span.text)
            val style = when {
                span.bold && span.italic -> Typeface.BOLD_ITALIC
                span.bold -> Typeface.BOLD
                span.italic -> Typeface.ITALIC
                else -> null
            }
            if (style != null) out.setSpan(StyleSpan(style), start, out.length, 0)
            if (span.code) out.setSpan(TypefaceSpan("monospace"), start, out.length, 0)
        }
        return out
    }

    /** Lays [text] out within [w] and draws it at ([x], [y]); returns the height used. */
    private fun drawText(canvas: Canvas, text: CharSequence, textPaint: TextPaint, x: Float, y: Float, w: Int, maxLines: Int = 40): Float {
        val layout = layout(text, textPaint, w, maxLines) ?: return 0f
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun layout(text: CharSequence, textPaint: TextPaint, w: Int, maxLines: Int): StaticLayout? {
        if (text.isEmpty() || w <= 0) return null
        return StaticLayout.Builder.obtain(text, 0, text.length, textPaint, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
    }

    private fun drawBlocks(canvas: Canvas, blocks: List<Block>): Boolean {
        if (blocks.isEmpty()) return false
        val left = margin
        val inner = (width - 2 * margin).toInt()
        val body = paint(width * 0.036f)
        var y = margin
        for (block in blocks) {
            if (y >= height) break
            y += when (block) {
                is Block.Heading -> drawText(canvas, styled(block.spans), paint(width * (when (block.level) { 1 -> 0.07f; 2 -> 0.058f; else -> 0.048f }), bold = true), left, y, inner)
                is Block.Paragraph -> drawText(canvas, styled(block.spans), body, left, y, inner)
                is Block.ListItem -> {
                    drawText(canvas, block.marker, body, left, y, (width * 0.06f).toInt(), maxLines = 1)
                    drawText(canvas, styled(block.spans), body, left + width * 0.06f, y, inner - (width * 0.06f).toInt())
                }
                is Block.Quote -> {
                    val used = drawText(canvas, styled(block.spans), paint(width * 0.036f, color = MUTED), left + width * 0.04f, y, inner - (width * 0.04f).toInt())
                    canvas.drawRect(left, y, left + width * 0.01f, y + used, Paint().apply { color = RULE })
                    used
                }
                is Block.Code -> {
                    val codePaint = paint(width * 0.03f).apply { typeface = Typeface.MONOSPACE }
                    val pad = width * 0.02f
                    val layoutHeight = layout(block.text, codePaint, inner - (2 * pad).toInt(), maxLines = 12)?.height?.toFloat() ?: 0f
                    canvas.drawRect(left, y, left + inner, y + layoutHeight + 2 * pad, Paint().apply { color = CODE_BG })
                    drawText(canvas, block.text, codePaint, left + pad, y + pad, inner - (2 * pad).toInt(), maxLines = 12) + 2 * pad
                }
                is Block.Image -> drawPicture(canvas, block.bytes, left, y, inner)
                Block.MissingImage -> 0f
                is Block.Table -> drawTable(canvas, block.rows, left, y, inner)
                Block.Divider -> {
                    canvas.drawRect(left, y + 4f, left + inner, y + 5f, Paint().apply { color = RULE })
                    10f
                }
            }
            y += width * 0.025f
        }
        return true
    }

    /** An embedded picture, decoded only as large as the tile needs; returns the height used. */
    private fun drawPicture(canvas: Canvas, bytes: ByteArray, x: Float, y: Float, w: Int): Float {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return 0f
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w) sample *= 2
        val picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return 0f
        try {
            val scale = minOf(w.toFloat() / picture.width, (height - y).coerceAtLeast(0f) / picture.height)
            val drawW = picture.width * scale
            val drawH = picture.height * scale
            canvas.drawBitmap(picture, Rect(0, 0, picture.width, picture.height), RectF(x, y, x + drawW, y + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
            return drawH
        } finally {
            picture.recycle()
        }
    }

    private fun drawTable(canvas: Canvas, rows: List<List<String>>, x: Float, y: Float, w: Int): Float {
        val columns = rows.maxOfOrNull { it.size }?.coerceAtMost(MAX_COLUMNS) ?: return 0f
        if (columns == 0) return 0f
        val cell = paint(width * 0.03f)
        val rowHeight = width * 0.055f
        val columnWidth = w.toFloat() / columns
        val line = Paint().apply { color = RULE; strokeWidth = 1f }
        var top = y
        for (row in rows) {
            if (top >= height) break
            for (c in 0 until columns) {
                val text = row.getOrNull(c).orEmpty()
                val fitted = TextUtils.ellipsize(text, cell, columnWidth - 6f, TextUtils.TruncateAt.END)
                canvas.drawText(fitted, 0, fitted.length, x + c * columnWidth + 3f, top + rowHeight * 0.7f, cell)
            }
            canvas.drawLine(x, top + rowHeight, x + w, top + rowHeight, line)
            top += rowHeight
        }
        for (c in 0..columns) canvas.drawLine(x + c * columnWidth, y, x + c * columnWidth, top, line)
        canvas.drawLine(x, y, x + w, y, line)
        return top - y
    }

    /** The first sheet as a spreadsheet looks: column letters, row numbers, the first cells. */
    private fun drawSheet(canvas: Canvas, workbook: Workbook): Boolean {
        val sheet = workbook.sheets.firstOrNull() ?: return false
        if (sheet.rows.isEmpty()) return false
        val columns = sheet.columnCount.coerceIn(1, MAX_COLUMNS)
        val rowHeight = width * 0.065f
        val rowHeader = width * 0.09f
        val columnWidth = (width - rowHeader) / columns
        val head = paint(width * 0.03f, bold = true, color = MUTED)
        val cell = paint(width * 0.032f)
        val header = Paint().apply { color = HEADER_BG }
        val line = Paint().apply { color = RULE; strokeWidth = 1f }
        canvas.drawRect(0f, 0f, width.toFloat(), rowHeight, header)
        canvas.drawRect(0f, 0f, rowHeader, height.toFloat(), header)
        for (c in 0 until columns) {
            val label = columnLabel(c)
            canvas.drawText(label, rowHeader + c * columnWidth + (columnWidth - head.measureText(label)) / 2, rowHeight * 0.7f, head)
        }
        var top = rowHeight
        var r = 0
        while (top < height) {
            val number = (r + 1).toString()
            canvas.drawText(number, (rowHeader - head.measureText(number)) / 2, top + rowHeight * 0.7f, head)
            sheet.rows.getOrNull(r)?.let { row ->
                for (c in 0 until columns) {
                    val text = row.getOrNull(c).orEmpty()
                    if (text.isEmpty()) continue
                    val fitted = TextUtils.ellipsize(text, cell, columnWidth - 8f, TextUtils.TruncateAt.END)
                    canvas.drawText(fitted, 0, fitted.length, rowHeader + c * columnWidth + 4f, top + rowHeight * 0.7f, cell)
                }
            }
            top += rowHeight
            canvas.drawLine(0f, top, width.toFloat(), top, line)
            r++
        }
        for (c in 0..columns) canvas.drawLine(rowHeader + c * columnWidth, 0f, rowHeader + c * columnWidth, height.toFloat(), line)
        canvas.drawLine(0f, rowHeight, width.toFloat(), rowHeight, line)
        return true
    }

    companion object {
        const val WIDTH = 360

        /** Width over height of a home tile's page. */
        const val TILE_ASPECT = 0.78f
        private const val QUALITY = 80
        private const val MAX_COLUMNS = 4
        private const val INK = 0xFF202124.toInt()
        private const val MUTED = 0xFF5F6368.toInt()
        private const val RULE = 0xFFDADCE0.toInt()
        private const val CODE_BG = 0xFFF1F3F4.toInt()
        private const val HEADER_BG = 0xFFF1F3F4.toInt()
    }
}
