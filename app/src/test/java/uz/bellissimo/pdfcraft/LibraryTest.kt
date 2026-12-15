package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.LibraryCodec
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.HomeEntry
import uz.bellissimo.pdfcraft.domain.HomeList
import uz.bellissimo.pdfcraft.domain.LabelColors
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.RecentFile

class LibraryTest {
    private val a = RecentFile("a", "a.pdf", FileKind.PDF, starred = true)
    private val b = RecentFile("b", "b.docx", FileKind.DOCX)
    private val c = RecentFile("c", "c.txt", FileKind.TXT)
    private val recents = listOf(a, b, c)
    private val base = Library().withFolder("f1", "Work", 0xE53935).withTag("t1", "urgent", 0x43A047).withTag("t2", "later", 0x8E24AA)

    @Test fun `folders get a cleaned unique name and a palette colour`() {
        val library = base.withFolder("f2", "  Work  ", 123).withFolder("f3", "Work", LabelColors.DEFAULT)
        assertEquals(listOf("Work", "Work 2", "Work 3"), library.folders.map { it.name })
        assertEquals(LabelColors.DEFAULT, library.folders[1].color)
        assertEquals(Library.MAX_NAME, base.withFolder("f4", "x".repeat(500), 0).folders.last().name.length)
    }

    @Test fun `what makes no sense changes nothing`() {
        assertSame(base, base.withFolder("f2", "  \n ", 0))
        assertSame(base, base.withFolder("f1", "Again", 0))
        assertSame(base, base.withTag("", "x", 0))
        assertSame(base, base.moved("a", "nowhere"))
        assertSame(base, base.moved("", "f1"))
        assertSame(base, base.tagToggled("a", "nothing"))
        assertSame(base, base.folderEdited("nowhere", "x", 0))
        assertSame(base, base.tagEdited("t1", " ", 0))
    }

    @Test fun `the number of folders and tags is limited`() {
        var library = Library()
        repeat(Library.MAX_FOLDERS + 5) { library = library.withFolder("f$it", "F$it", 0) }
        repeat(Library.MAX_TAGS + 5) { library = library.withTag("t$it", "T$it", 0) }
        assertEquals(Library.MAX_FOLDERS, library.folders.size)
        assertEquals(Library.MAX_TAGS, library.tags.size)
    }

    @Test fun `a file is in one folder at a time and can leave it`() {
        val two = base.withFolder("f2", "Home", 0).moved("a", "f1").moved("a", "f2")
        assertEquals("Home", two.folder("a")?.name)
        assertNull(two.moved("a", null).folder("a"))
    }

    @Test fun `deleting a folder puts its files back in the main list`() {
        val library = base.moved("a", "f1").moved("b", "f1").folderDeleted("f1")
        assertTrue(library.folders.isEmpty() && library.folderOf.isEmpty())
        assertEquals(3, HomeList.entries(recents, library, false, null).size)
    }

    @Test fun `tags toggle, keep their order, and vanish from files when deleted`() {
        val library = base.tagToggled("a", "t2").tagToggled("a", "t1")
        assertEquals(listOf("urgent", "later"), library.tags("a").map { it.name })
        assertEquals(listOf("later"), library.tagToggled("a", "t1").tags("a").map { it.name })
        assertTrue(library.tagDeleted("t1").tagDeleted("t2").tagsOf.isEmpty())
    }

    @Test fun `editing keeps the id and avoids another's name`() {
        val library = base.tagEdited("t2", "urgent", 0xD81B60)
        assertEquals("urgent 2", library.tags[1].name)
        assertEquals(0xD81B60, library.tags[1].color)
        assertEquals("Work", base.folderEdited("f1", "Work", 0x00897B).folders.single().name)
    }

    @Test fun `home shows folders first, then loose files`() {
        val entries = HomeList.entries(recents, base.moved("b", "f1"), false, null)
        assertEquals(listOf("folder:f1", "file:a", "file:c"), entries.map { it.key })
        assertEquals(listOf(b), (entries.first() as HomeEntry.OfFolder).files)
    }

    @Test fun `filters look into folders and hide the folders themselves`() {
        val library = base.moved("a", "f1").tagToggled("a", "t1").tagToggled("b", "t1")
        assertEquals(listOf("file:a", "file:b"), HomeList.entries(recents, library, false, "t1").map { it.key })
        assertEquals(listOf("file:a"), HomeList.entries(recents, library, true, "t1").map { it.key })
        assertEquals(listOf("file:a"), HomeList.entries(recents, library, true, null).map { it.key })
        assertTrue(HomeList.entries(recents, library, false, "t2").isEmpty())
    }

    @Test fun `a tag that no longer exists does not filter`() {
        assertEquals(4, HomeList.entries(recents, base, false, "gone").size)
    }

    @Test fun `a file pointing at a folder that is gone shows in the main list`() {
        val broken = base.copy(folderOf = mapOf("a" to "ghost"))
        assertTrue(HomeList.entries(recents, broken, false, null).any { it.key == "file:a" })
    }

    @Test fun `the codec round trips`() {
        val library = base.moved("a", "f1").tagToggled("a", "t1").tagToggled("b", "t2")
        assertEquals(library, LibraryCodec.decode(LibraryCodec.encode(library)))
    }

    @Test fun `the codec survives rubbish and drops dangling references`() {
        assertEquals(Library(), LibraryCodec.decode(null))
        assertEquals(Library(), LibraryCodec.decode("{{"))
        assertEquals(Library(), LibraryCodec.decode("[]"))
        val text = """{"folders":[{"id":"f1","name":"Work","color":-5},{"name":"no id"},7],"tags":"oops",
            "folderOf":{"a":"f1","b":"ghost","c":""},"tagsOf":{"a":["ghost"],"b":5}}"""
        val library = LibraryCodec.decode(text)
        assertEquals(listOf("Work"), library.folders.map { it.name })
        assertEquals(LabelColors.DEFAULT, library.folders.single().color)
        assertEquals(mapOf("a" to "f1"), library.folderOf)
        assertTrue(library.tags.isEmpty() && library.tagsOf.isEmpty())
    }

    @Test fun `what was known under one uri moves to another`() {
        val lib = uz.bellissimo.pdfcraft.domain.Library()
            .withFolder("f", "Work", 0).withTag("t1", "a", 0).withTag("t2", "b", 0)
            .moved("old", "f").tagToggled("old", "t1").tagToggled("new", "t2")
        val after = lib.movedTo("old", "new")
        org.junit.Assert.assertEquals(mapOf("new" to "f"), after.folderOf)
        org.junit.Assert.assertEquals(mapOf("new" to setOf("t1", "t2")), after.tagsOf)
        org.junit.Assert.assertSame(lib, lib.movedTo("x", "x"))
    }

    @Test fun `recent entries and bookmarks follow a file to its new uri`() {
        val list = listOf(uz.bellissimo.pdfcraft.domain.RecentFile("old", "a.pdf", uz.bellissimo.pdfcraft.domain.FileKind.PDF, starred = true))
        org.junit.Assert.assertEquals(listOf("new"), uz.bellissimo.pdfcraft.domain.RecentFiles.movedTo(list, "old", "new").map { it.uri })
        org.junit.Assert.assertTrue(uz.bellissimo.pdfcraft.domain.RecentFiles.movedTo(list, "old", "new").single().starred)
        val both = list + list.single().copy(uri = "new", starred = false)
        org.junit.Assert.assertEquals(listOf("new"), uz.bellissimo.pdfcraft.domain.RecentFiles.movedTo(both, "old", "new").map { it.uri })
        org.junit.Assert.assertEquals(
            mapOf("new" to setOf(1, 2)),
            uz.bellissimo.pdfcraft.data.Bookmarks.moved(mapOf("old" to setOf(1), "new" to setOf(2)), "old", "new"),
        )
    }

    @Test fun `only entries from the same provider with the same name and type may be the same file`() {
        val id = uz.bellissimo.pdfcraft.domain.FileIdentity
        org.junit.Assert.assertEquals("com.android.providers.downloads.documents", id.authority("content://com.android.providers.downloads.documents/document/msf%3A78"))
        org.junit.Assert.assertNull(id.authority("file:///sdcard/a.pdf"))
        val list = listOf(
            uz.bellissimo.pdfcraft.domain.RecentFile("content://p/raw:a", "a.pdf", uz.bellissimo.pdfcraft.domain.FileKind.PDF),
            uz.bellissimo.pdfcraft.domain.RecentFile("content://q/a", "a.pdf", uz.bellissimo.pdfcraft.domain.FileKind.PDF),
            uz.bellissimo.pdfcraft.domain.RecentFile("content://p/raw:b", "b.pdf", uz.bellissimo.pdfcraft.domain.FileKind.PDF),
        )
        org.junit.Assert.assertEquals(listOf("content://p/raw:a"), id.candidates(list, "content://p/msf:1", "a.pdf", uz.bellissimo.pdfcraft.domain.FileKind.PDF).map { it.uri })
    }
}
