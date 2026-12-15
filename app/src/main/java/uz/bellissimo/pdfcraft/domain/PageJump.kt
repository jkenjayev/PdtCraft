package uz.bellissimo.pdfcraft.domain

import uz.bellissimo.pdfcraft.engine.OutlineEntry

/** Rules for the "Go to page" sheet. Pages are 0-based. */
object PageJump {
    /**
     * The contents entry a page belongs to: the last entry, in document order, that starts on or
     * before [page]. Deeper entries win over their parents on the same page. Null without contents.
     */
    fun chapterOf(outline: List<OutlineEntry>, page: Int): OutlineEntry? =
        outline.filter { it.page != null && it.page <= page }.maxWithOrNull(compareBy<OutlineEntry> { it.page }.thenBy { it.depth })

    /** Quick jumps: start, where the reader was, end, then bookmarks; no page twice, in page order after the first three. */
    fun quickPages(count: Int, here: Int, bookmarks: Collection<Int>): List<QuickPage> {
        if (count <= 0) return emptyList()
        val fixed = listOf(QuickPage(0, QuickKind.START), QuickPage(here.coerceIn(0, count - 1), QuickKind.HERE), QuickPage(count - 1, QuickKind.END))
        val taken = fixed.map { it.page }.toSet()
        val marks = bookmarks.filter { it in 0 until count && it !in taken }.distinct().sorted().map { QuickPage(it, QuickKind.BOOKMARK) }
        return fixed.distinctBy { it.page } + marks
    }
}

enum class QuickKind { START, HERE, END, BOOKMARK }

data class QuickPage(val page: Int, val kind: QuickKind)
