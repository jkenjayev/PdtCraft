package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.bellissimo.pdfcraft.engine.FormField
import uz.bellissimo.pdfcraft.engine.FormKind
import uz.bellissimo.pdfcraft.engine.PagePoint
import uz.bellissimo.pdfcraft.engine.PageRect
import uz.bellissimo.pdfcraft.domain.PenWidth
import uz.bellissimo.pdfcraft.engine.Comment
import uz.bellissimo.pdfcraft.engine.fieldAt
import uz.bellissimo.pdfcraft.engine.noteAt

class FormFieldsTest {
    private val name = FormField("name", FormKind.TEXT, 0, PageRect(150f, 118f, 400f, 142f))
    private val box = FormField("agree", FormKind.CHECK, 0, PageRect(150f, 176f, 166f, 192f))
    private val inner = FormField("inner", FormKind.CHECK, 0, PageRect(160f, 120f, 170f, 130f))
    private val other = FormField("later", FormKind.TEXT, 1, PageRect(150f, 118f, 400f, 142f))

    @Test fun `a tap inside a field finds it`() {
        assertEquals(name, listOf(name, box, other).fieldAt(0, PagePoint(200f, 130f)))
        assertEquals(other, listOf(name, box, other).fieldAt(1, PagePoint(200f, 130f)))
    }

    @Test fun `a tap just outside a small field still finds it`() {
        assertEquals(box, listOf(name, box).fieldAt(0, PagePoint(168f, 194f)))
    }

    @Test fun `overlapping fields give the smallest`() {
        assertEquals(inner, listOf(name, inner).fieldAt(0, PagePoint(165f, 125f)))
    }

    @Test fun `a tap away from every field finds nothing`() {
        assertNull(listOf(name, box).fieldAt(0, PagePoint(500f, 500f)))
        assertNull(listOf(name, box).fieldAt(3, PagePoint(200f, 130f)))
        assertNull(emptyList<FormField>().fieldAt(0, PagePoint(0f, 0f)))
    }

    private val note = Comment(0, 2, "Text", "hello", "PdfCraft", PageRect(290f, 490f, 310f, 510f))
    private val mark = Comment(0, 1, "Highlight", "", "", PageRect(0f, 0f, 595f, 842f))
    private val lost = Comment(0, 3, "Text", "nowhere", "", null)

    @Test fun `a tap on a note marker finds the note and not the mark under it`() {
        assertEquals(note, listOf(mark, lost, note).noteAt(0, PagePoint(300f, 500f)))
        assertEquals(note, listOf(mark, lost, note).noteAt(0, PagePoint(314f, 486f)))
    }

    @Test fun `a tap elsewhere or on another page finds no note`() {
        assertNull(listOf(mark, lost, note).noteAt(0, PagePoint(100f, 100f)))
        assertNull(listOf(mark, lost, note).noteAt(1, PagePoint(300f, 500f)))
    }

    @Test fun `the three pens are one two and four points and the middle one is the default`() {
        assertEquals(listOf(1f, 2f, 4f), PenWidth.entries.map { it.points })
        assertEquals(PenWidth.MEDIUM, PenWidth.DEFAULT)
    }
}
