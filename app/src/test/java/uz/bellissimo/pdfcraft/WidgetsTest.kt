package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.Folder
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.Tag
import uz.bellissimo.pdfcraft.domain.WidgetContent
import uz.bellissimo.pdfcraft.domain.WidgetTarget

class WidgetsTest {
    private val a = RecentFile("a", "a.pdf", FileKind.PDF, length = 11, position = 5, openedAt = 10, starred = true)
    private val b = RecentFile("b", "b.docx", FileKind.DOCX, length = 2, position = 1, openedAt = 30)
    private val c = RecentFile("c", "c.txt", FileKind.TXT, openedAt = 20, starred = true)
    private val library = Library(
        folders = listOf(Folder("f1", "Work", 0x112233)),
        tags = listOf(Tag("t1", "Later", 0x445566)),
        folderOf = mapOf("a" to "f1", "b" to "f1"),
        tagsOf = mapOf("c" to setOf("t1")),
    )

    @Test fun `continue reading is the file opened last`() {
        val card = WidgetContent.continueReading(listOf(a, b, c))!!
        assertEquals("b", card.uri)
        assertEquals(100, card.percent)
        assertNull(WidgetContent.continueReading(emptyList()))
    }

    @Test fun `favourites are the starred files newest first and capped`() {
        assertEquals(listOf("c", "a"), WidgetContent.favourites(listOf(a, b, c)).map { it.uri })
        val many = (1..20).map { RecentFile("u$it", "n$it", FileKind.PDF, openedAt = it.toLong(), starred = true) }
        assertEquals(WidgetContent.MAX_ROWS, WidgetContent.favourites(many).size)
        assertEquals("u20", WidgetContent.favourites(many).first().uri)
    }

    @Test fun `a folder or tag widget lists its own files`() {
        val folder = WidgetContent.shelf(WidgetTarget.OfFolder("f1"), library, listOf(a, b, c))!!
        assertEquals("Work", folder.title)
        assertEquals(0x112233, folder.color)
        assertEquals(listOf("b", "a"), folder.rows.map { it.uri })
        assertEquals(listOf("c"), WidgetContent.shelf(WidgetTarget.OfTag("t1"), library, listOf(a, b, c))!!.rows.map { it.uri })
    }

    @Test fun `a deleted folder or tag leaves the widget unset`() {
        assertNull(WidgetContent.shelf(WidgetTarget.OfFolder("gone"), library, listOf(a)))
        assertNull(WidgetContent.shelf(WidgetTarget.OfTag("gone"), library, listOf(a)))
    }

    @Test fun `targets survive storing and bad text is refused`() {
        assertEquals(WidgetTarget.OfFolder("f1"), WidgetTarget.decode(WidgetTarget.OfFolder("f1").encode()))
        assertEquals(WidgetTarget.OfTag("t:1"), WidgetTarget.decode(WidgetTarget.OfTag("t:1").encode()))
        listOf(null, "", "f:", "x:1", "f", "t:" + "z".repeat(500)).forEach { assertNull(WidgetTarget.decode(it)) }
    }
}
