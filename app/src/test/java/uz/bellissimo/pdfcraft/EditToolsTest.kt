package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.SignatureCodec
import uz.bellissimo.pdfcraft.domain.CommentKind
import uz.bellissimo.pdfcraft.domain.EditTool
import uz.bellissimo.pdfcraft.domain.Signature
import uz.bellissimo.pdfcraft.domain.StrokePoint
import uz.bellissimo.pdfcraft.domain.ToolPalette

class EditToolsTest {
    private val drawn = listOf(listOf(StrokePoint(100f, 50f), StrokePoint(300f, 150f)), listOf(StrokePoint(200f, 50f), StrokePoint(200f, 100f)))

    @Test
    fun `every tool starts with a colour from the palette`() {
        EditTool.entries.forEach { assertTrue(it.name, it.defaultColor in ToolPalette.all) }
        assertEquals(ToolPalette.YELLOW, EditTool.MARKUP.defaultColor)
        assertEquals(ToolPalette.BLACK, EditTool.SIGN.defaultColor)
    }

    @Test
    fun `comment kinds come from the pdf subtype`() {
        assertEquals(CommentKind.HIGHLIGHT, CommentKind.of("Highlight"))
        assertEquals(CommentKind.STRIKE, CommentKind.of("StrikeOut"))
        assertEquals(CommentKind.NOTE, CommentKind.of("Text"))
        assertEquals(CommentKind.DRAWING, CommentKind.of("Ink"))
        assertEquals(CommentKind.TEXT, CommentKind.of("FreeText"))
        assertEquals(CommentKind.STAMP, CommentKind.of("Stamp"))
        assertEquals(CommentKind.SHAPE, CommentKind.of("Something new"))
    }

    @Test
    fun `a signature is normalised to its own box`() {
        val signature = Signature.of(drawn)!!
        assertEquals(2f, signature.aspect, 0.001f)
        assertEquals(StrokePoint(0f, 0f), signature.strokes[0][0])
        assertEquals(StrokePoint(1f, 1f), signature.strokes[0][1])
        assertEquals(StrokePoint(0.5f, 0.5f), signature.strokes[1][1])
    }

    @Test
    fun `nothing drawn is no signature`() {
        assertNull(Signature.of(emptyList()))
        assertNull(Signature.of(listOf(listOf(StrokePoint(1f, 1f)))))
    }

    @Test
    fun `a placed signature is centred on the tap and keeps its shape`() {
        val placed = Signature.of(drawn)!!.placed(x = 300f, y = 400f, width = 100f, pageWidth = 600f, pageHeight = 800f)
        assertEquals(StrokePoint(250f, 375f), placed[0][0])
        assertEquals(StrokePoint(350f, 425f), placed[0][1])
    }

    @Test
    fun `a signature near the edge stays on the page`() {
        val placed = Signature.of(drawn)!!.placed(x = 590f, y = 795f, width = 100f, pageWidth = 600f, pageHeight = 800f).flatten()
        assertTrue(placed.all { it.x in 0f..600f && it.y in 0f..800f })
        val tiny = Signature.of(drawn)!!.placed(x = 5f, y = 5f, width = 500f, pageWidth = 50f, pageHeight = 10f).flatten()
        assertTrue(tiny.all { it.x in 0f..50f && it.y in 0f..10f })
    }

    @Test
    fun `the signature codec round trips and refuses rubbish`() {
        val signature = Signature.of(drawn)!!
        assertEquals(signature, SignatureCodec.decode(SignatureCodec.encode(signature)))
        assertNull(SignatureCodec.decode(null))
        assertNull(SignatureCodec.decode("{"))
        assertNull(SignatureCodec.decode("""{"aspect":2,"strokes":[]}"""))
        val clamped = SignatureCodec.decode("""{"aspect":9999,"strokes":[[5,-3,0.5,0.5]]}""")
        assertNotNull(clamped)
        assertEquals(Signature.MAX_ASPECT, clamped!!.aspect, 0f)
        assertEquals(StrokePoint(1f, 0f), clamped.strokes[0][0])
    }
}
