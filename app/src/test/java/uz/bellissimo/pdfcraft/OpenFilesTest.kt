package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.OpenFiles
import uz.bellissimo.pdfcraft.formats.CellRef

class OpenFilesTest {
    private val files = OpenFiles<String> { it }

    @Test fun `the file shown last is first`() {
        files.show("a"); files.show("b"); files.show("a")
        assertEquals(listOf("a", "b"), files.all)
        assertEquals("a", files.current)
    }

    @Test fun `a file added behind joins the tabs without taking the front`() {
        files.addBehind("a")
        assertEquals("a", files.current)
        files.addBehind("b"); files.addBehind("c")
        assertEquals(listOf("a", "c", "b"), files.all)
        (1..10).forEach { files.addBehind("f$it") }
        assertEquals(OpenFiles.MAX, files.size)
        assertEquals("a", files.current)
        assertEquals("f10", files.all[1])
    }

    @Test fun `removing gives the file back, or nothing when it is not open`() {
        files.show("a"); files.show("b")
        assertEquals("a", files.remove("a"))
        assertNull(files.remove("a"))
        assertEquals("b", files.current)
        assertEquals(listOf("b"), files.clear())
        assertNull(files.current)
    }

    @Test fun `past the limit the file viewed longest ago is dropped`() {
        repeat(OpenFiles.MAX) { files.show("f$it") }
        assertEquals(listOf("f0"), files.show("new"))
        assertEquals(OpenFiles.MAX, files.size)
        assertNull(files.find("f0"))
    }

    @Test fun `a file that must be kept is passed over, even when that goes past the limit`() {
        repeat(OpenFiles.MAX) { files.show("f$it") }
        assertEquals(listOf("f1"), files.show("new", keep = { it == "f0" }))
        assertEquals(emptyList<String>(), files.show("more", keep = { true }))
        assertEquals(OpenFiles.MAX + 1, files.size)
    }

    @Test fun `cells are named like a spreadsheet and empty ones do not open`() {
        assertEquals(CellRef("A2", "Item 1"), CellRef.of(1, 0, "Item 1"))
        assertEquals("AB10", CellRef.of(9, 27, "x")?.label)
        assertNull(CellRef.of(0, 0, ""))
        assertNull(CellRef.of(0, 0, "  "))
        assertNull(CellRef.of(-1, 0, "x"))
    }
}
