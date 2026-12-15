package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.MergeItem
import uz.bellissimo.pdfcraft.domain.MergeList
import uz.bellissimo.pdfcraft.domain.OutputNames
import uz.bellissimo.pdfcraft.domain.PageArrangement
import uz.bellissimo.pdfcraft.domain.SplitPlan

class PageToolsTest {
    private fun PageArrangement.sources() = slots.map { it.source }

    @Test
    fun `a fresh arrangement is unchanged and unselected`() {
        val pages = PageArrangement.of(3)
        assertEquals(listOf(0, 1, 2), pages.sources())
        assertFalse(pages.changed)
        assertTrue(pages.selected.isEmpty())
    }

    @Test
    fun `tapping toggles one page and All and None set the whole selection`() {
        val pages = PageArrangement.of(3).toggled(1)
        assertEquals(setOf(1), pages.selected)
        assertTrue(pages.toggled(1).selected.isEmpty())
        assertEquals(3, pages.allSelected().selected.size)
        assertTrue(pages.allSelected().noneSelected().selected.isEmpty())
        assertSame(pages, pages.toggled(99))
        assertFalse(pages.changed)
    }

    @Test
    fun `later and earlier move the selected pages one place and stop at the ends`() {
        val first = PageArrangement.of(3).toggled(0)
        val once = first.later()
        assertEquals(listOf(1, 0, 2), once.sources())
        assertEquals(setOf(0), once.selected)
        val end = once.later()
        assertEquals(listOf(1, 2, 0), end.sources())
        assertSame(end, end.later())
        assertEquals(listOf(0, 1, 2), end.earlier().earlier().sources())
        assertFalse(end.earlier().earlier().changed)
    }

    @Test
    fun `a block of selected pages moves together`() {
        val pages = PageArrangement.of(4).toggled(1).toggled(2)
        assertEquals(listOf(1, 2, 0, 3), pages.earlier().sources())
        assertEquals(listOf(0, 3, 1, 2), pages.later().sources())
    }

    @Test
    fun `turning adds quarter turns and four make a full circle`() {
        val pages = PageArrangement.of(2).toggled(1)
        assertEquals(90, pages.turned(true).slots[1].turn)
        assertEquals(270, pages.turned(false).slots[1].turn)
        val full = pages.turned(true).turned(true).turned(true).turned(true)
        assertEquals(0, full.slots[1].turn)
        assertFalse(full.changed)
        assertTrue(pages.turned(true).changed)
        val nothing = PageArrangement.of(2)
        assertSame(nothing, nothing.turned(true))
        assertSame(nothing, nothing.duplicated())
        assertSame(nothing, nothing.earlier())
    }

    @Test
    fun `duplicate puts copies after the last selected page and keeps the selection`() {
        val pages = PageArrangement.of(3).toggled(0).toggled(1).turned(true).duplicated()
        assertEquals(listOf(0, 1, 0, 1, 2), pages.sources())
        assertEquals(setOf(0, 1), pages.selected)
        assertEquals(5, pages.slots.map { it.id }.toSet().size)
        assertEquals(90, pages.slots[2].turn)
    }

    @Test
    fun `delete removes the selection but never the last page`() {
        val pages = PageArrangement.of(3)
        assertEquals(listOf(0, 2), pages.toggled(1).deleted()!!.sources())
        assertTrue(pages.toggled(1).deleted()!!.selected.isEmpty())
        assertNull(pages.allSelected().deleted())
        assertSame(pages, pages.deleted())
    }

    @Test
    fun `dragging moves one page and ignores positions that do not exist`() {
        val pages = PageArrangement.of(4)
        assertEquals(listOf(1, 2, 0, 3), pages.moved(0, 2).sources())
        assertEquals(listOf(3, 0, 1, 2), pages.moved(3, 0).sources())
        assertSame(pages, pages.moved(0, 9))
        assertSame(pages, pages.moved(1, 1))
    }

    @Test
    fun `selection lists the chosen pages in document order`() {
        val pages = PageArrangement.of(4).toggled(3).toggled(1)
        assertEquals(listOf(1, 3), pages.selection().map { it.source })
    }

    @Test
    fun `every N pages cuts as the published app describes`() {
        assertEquals("1–3, 4–6, 7–8", SplitPlan.describe(SplitPlan.everyN(8, 3)))
        assertEquals("1, 2", SplitPlan.describe(SplitPlan.everyN(2, 1)))
        assertTrue(SplitPlan.everyN(8, 8).isEmpty())
        assertTrue(SplitPlan.everyN(8, 0).isEmpty())
        assertTrue(SplitPlan.everyN(8, null).isEmpty())
        assertTrue(SplitPlan.everyN(8, -2).isEmpty())
    }

    @Test
    fun `chosen pages start new parts and nonsense is ignored`() {
        assertEquals("1–2, 3–4, 5–8", SplitPlan.describe(SplitPlan.atPages(8, "3,5,9")))
        assertEquals("1–2, 3–4, 5–8", SplitPlan.describe(SplitPlan.atPages(8, " 5 ; 3, x, 3, -1, 1")))
        assertTrue(SplitPlan.atPages(8, "").isEmpty())
        assertTrue(SplitPlan.atPages(8, "1").isEmpty())
        assertTrue(SplitPlan.atPages(8, "99999999999999").isEmpty())
    }

    @Test
    fun `long part lists are cut short`() {
        assertEquals("1, 2, 3, …", SplitPlan.describe(SplitPlan.everyN(10, 1), limit = 3))
    }

    @Test
    fun `output names are derived from the file name and made safe`() {
        assertEquals("merged-pages.pdf", OutputNames.extracted("merged.pdf"))
        assertEquals("report-2.pdf", OutputNames.part("report.pdf", 2))
        assertEquals("notes.pdf", OutputNames.asPdf("notes.docx"))
        assertEquals("a_b-pages.pdf", OutputNames.extracted("a/b.pdf"))
        assertEquals("document-1.pdf", OutputNames.part("", 1))
    }

    @Test
    fun `the merge list adds moves and removes files`() {
        val a = MergeItem("u:a", "a.pdf")
        val b = MergeItem("u:b", "b.png")
        val list = MergeList().added(listOf(a, b))
        assertEquals(listOf(b, a), list.moved(0, 1).items)
        assertSame(list, list.moved(0, 5))
        assertEquals(listOf(b), list.removed(0).items)
        assertSame(list, list.removed(7))
        assertEquals(MergeList.MAX_ITEMS, MergeList().added(List(500) { a }).items.size)
    }
}
