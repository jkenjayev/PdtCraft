package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.PageJump
import uz.bellissimo.pdfcraft.domain.QuickKind
import uz.bellissimo.pdfcraft.engine.OutlineEntry

class PageJumpTest {
    private val outline = listOf(
        OutlineEntry("Chapter 1", 0, 0), OutlineEntry("1.1 Start", 2, 1),
        OutlineEntry("Chapter 2", 10, 0), OutlineEntry("2.1 Types", 10, 1), OutlineEntry("No page", null, 0),
    )

    @Test fun `a page belongs to the last entry starting on or before it, deeper first`() {
        assertEquals("Chapter 1", PageJump.chapterOf(outline, 1)?.title)
        assertEquals("1.1 Start", PageJump.chapterOf(outline, 9)?.title)
        assertEquals("2.1 Types", PageJump.chapterOf(outline, 10)?.title)
        assertNull(PageJump.chapterOf(emptyList(), 5))
    }

    @Test fun `quick pages are start, here, end, then bookmarks without repeats`() {
        val quick = PageJump.quickPages(490, 31, listOf(120, 0, 31, 600, 50, 50))
        assertEquals(listOf(0, 31, 489, 50, 120), quick.map { it.page })
        assertEquals(QuickKind.BOOKMARK, quick.last().kind)
        assertEquals(listOf(0, 4), PageJump.quickPages(5, 0, emptyList()).map { it.page })
        assertEquals(emptyList<Int>(), PageJump.quickPages(0, 0, listOf(1)).map { it.page })
    }
}
