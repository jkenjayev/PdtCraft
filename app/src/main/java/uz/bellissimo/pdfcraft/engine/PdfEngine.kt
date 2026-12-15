package uz.bellissimo.pdfcraft.engine

import java.io.Closeable

/** Page size in PDF points, as displayed (after rotation). */
data class PageSize(val width: Float, val height: Float) {
    val aspect: Float get() = if (height > 0f && width > 0f) width / height else 1f
}

/** One line of the table of contents; [depth] 0 is the top level, [page] is 0-based. */
data class OutlineEntry(val title: String, val page: Int?, val depth: Int)

/** A rectangle on a page in points, origin top-left, y down. */
data class PageRect(val x0: Float, val y0: Float, val x1: Float, val y1: Float)

/** One search hit on a page: a rectangle per line it spans. */
data class PageMatch(val rects: List<PageRect>)

/** A point on a page in points, origin top-left, y down. */
data class PagePoint(val x: Float, val y: Float)

enum class SelectUnit { EXACT, WORD, LINE }

enum class MarkupKind { HIGHLIGHT, UNDERLINE, STRIKE }

/** Selected text on [page]; [start] and [end] are positions in the page's text. */
data class TextSelection(val page: Int, val start: Int, val end: Int, val text: String, val rects: List<PageRect>)

/** One entry of the Comments list. [index] is only valid until the next change. */
data class Comment(val page: Int, val index: Int, val kind: String, val text: String, val author: String = "", val rect: PageRect? = null)

/** The note on [page] whose marker is under [at], allowing [slop] points around it. */
fun List<Comment>.noteAt(page: Int, at: PagePoint, slop: Float = 6f): Comment? = firstOrNull { c ->
    val r = c.rect
    c.page == page && c.kind == "Text" && r != null && at.x >= r.x0 - slop && at.x <= r.x1 + slop && at.y >= r.y0 - slop && at.y <= r.y1 + slop
}

enum class FormKind { TEXT, CHECK, RADIO, CHOICE }

/** One choice of a drop-down: what is stored and what is shown. */
data class FormOption(val value: String, val label: String)

/**
 * One place on a page where a form field can be filled in. [value] is a text field's text or a
 * drop-down's chosen value; [checked] is for check boxes and radio buttons; [state] is what
 * choosing this radio button selects.
 */
data class FormField(
    val name: String,
    val kind: FormKind,
    val page: Int,
    val rect: PageRect,
    val value: String = "",
    val checked: Boolean = false,
    val state: String = "",
    val options: List<FormOption> = emptyList(),
    val multiline: Boolean = false,
)

/** The field on [page] under [at], allowing [slop] points around small fields; the smallest wins. */
fun List<FormField>.fieldAt(page: Int, at: PagePoint, slop: Float = 4f): FormField? =
    filter { it.page == page && at.x >= it.rect.x0 - slop && at.x <= it.rect.x1 + slop && at.y >= it.rect.y0 - slop && at.y <= it.rect.y1 + slop }
        .minByOrNull { (it.rect.x1 - it.rect.x0) * (it.rect.y1 - it.rect.y0) }

/**
 * Changing an open PDF: marks, notes, drawings, undo and redo. Changes live in memory until the
 * app writes [toBytes] to a file. Colours are 0xRRGGBB.
 */
interface PdfEditor {
    /** The text between the letters nearest to two points, widened to [unit]; null on a page without text. */
    fun select(page: Int, from: PagePoint, to: PagePoint, unit: SelectUnit): TextSelection?
    fun addMarkup(selection: TextSelection, kind: MarkupKind, color: Int)
    fun addNote(page: Int, at: PagePoint, text: String, color: Int)
    fun addInk(page: Int, strokes: List<List<PagePoint>>, color: Int, width: Float)
    fun addText(page: Int, at: PagePoint, text: String, color: Int)
    fun addTick(page: Int, at: PagePoint, color: Int)
    fun addSignature(page: Int, strokes: List<List<PagePoint>>, color: Int)
    fun comments(): List<Comment>

    /** The form fields a person can fill in; empty for a document without a form. */
    fun formFields(): List<FormField>
    fun fillText(name: String, text: String)
    fun fillCheck(name: String, checked: Boolean)
    fun fillRadio(name: String, state: String)
    fun fillChoice(name: String, value: String)
    fun deleteComment(comment: Comment)
    fun setCommentText(comment: Comment, text: String)
    val canUndo: Boolean
    val canRedo: Boolean
    fun undo(): Boolean
    fun redo(): Boolean
    val hasUnsavedChanges: Boolean

    /** Organize pages: the document becomes the pages of [plan], in that order. One undo step. */
    fun organize(plan: List<PagePlan>)

    /** A new PDF with the pages of [plan]; the open document is not changed. */
    fun extract(plan: List<PagePlan>): ByteArray
    fun toBytes(): ByteArray
    fun markSaved()
}

/** One page of a wanted result: a copy of page [source] (0-based), turned [turn] degrees clockwise. */
data class PagePlan(val source: Int, val turn: Int = 0)

/** Joins PDFs into one, in the order they are added. */
interface PdfMerger {
    /** @throws PdfException when [pdf] cannot be read. */
    fun add(name: String, pdf: ByteArray)

    /** The joined PDF; the merger cannot be used afterwards. */
    fun finish(): ByteArray
}

/** A rendered page: premultiplied RGBA8, row-major. */
class PageRaster(val width: Int, val height: Int, val rgba: ByteArray)

/** An opened PDF. Calls are safe from any thread; rendering one document is serialised. */
interface PdfSession : Closeable, PdfEditor {
    val pageCount: Int
    val title: String?
    fun pageSize(page: Int): PageSize
    fun render(page: Int, widthPx: Int): PageRaster
    val outline: List<OutlineEntry>
    fun text(page: Int): String
    fun setColors(colors: uz.bellissimo.pdfcraft.domain.PageColors)
    fun find(page: Int, needle: String, caseSensitive: Boolean): List<PageMatch>
}

/** Opens PDFs. The app depends on this, not on the engine that implements it. */
interface PdfEngine {
    /** @throws PdfException when the bytes cannot be opened. */
    fun open(bytes: ByteArray, password: String?): PdfSession

    fun merger(): PdfMerger
}

sealed class PdfException(message: String) : Exception(message) {
    class NeedsPassword : PdfException("password needed")
    class WrongPassword : PdfException("wrong password")
    class Damaged(reason: String) : PdfException(reason)
    class RenderFailed(reason: String) : PdfException(reason)
    class EditFailed(reason: String) : PdfException(reason)
}
