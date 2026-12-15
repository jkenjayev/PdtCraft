package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.TextPicking
import uz.bellissimo.pdfcraft.engine.PagePoint
import uz.bellissimo.pdfcraft.engine.SelectUnit

class TextPickingTest {
    private val at = PagePoint(100f, 200f)

    @Test fun `a word hold tries the point first, then points around it within 8 pt`() {
        val tries = TextPicking.near(at, at, SelectUnit.WORD)
        assertEquals(at to at, tries.first())
        assertEquals(9, tries.size)
        assertTrue(tries.all { (a, b) -> a == b && kotlin.math.abs(a.x - at.x) <= 8f && kotlin.math.abs(a.y - at.y) <= 8f })
        assertEquals(tries.size, tries.toSet().size)
    }

    @Test fun `a drag range is tried exactly as given`() {
        val to = PagePoint(300f, 260f)
        assertEquals(listOf(at to to), TextPicking.near(at, to, SelectUnit.EXACT))
        assertEquals(listOf(at to at), TextPicking.near(at, at, SelectUnit.LINE))
    }
}
