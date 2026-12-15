package uz.bellissimo.pdfcraft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uz.bellissimo.pdfcraft.data.DocumentContent
import uz.bellissimo.pdfcraft.data.DocumentLoader
import uz.bellissimo.pdfcraft.data.FileThumbnails
import uz.bellissimo.pdfcraft.data.LoadedDocument
import uz.bellissimo.pdfcraft.data.Thumbnails
import uz.bellissimo.pdfcraft.domain.OpenFiles
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.UsageTracker
import uz.bellissimo.pdfcraft.formats.PlainTextParser
import uz.bellissimo.pdfcraft.formats.ReflowDocument
import java.io.File

class FileThumbnailsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun doc(uri: String) = LoadedDocument(uri, "n.txt", FileKind.TXT, 1, DocumentContent.Reflow(ReflowDocument(emptyList())))

    @Test fun `a drawn picture is kept under a hashed name and announced`() {
        val dir = folder.newFolder("thumbs")
        var now = 5L
        val store = FileThumbnails(dir, { byteArrayOf(1, 2, 3) }, knownUris = { emptyList() }, clock = { now })
        store.make(doc("content://docs/secret-name.pdf"))
        assertEquals(mapOf("content://docs/secret-name.pdf" to 5L), store.pictures.value)
        val file = store.fileOf("content://docs/secret-name.pdf")!!
        assertArrayEquals(byteArrayOf(1, 2, 3), file.readBytes())
        assertFalse(file.name.contains("secret"))
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".part") })

        now = 9L
        store.make(doc("content://docs/secret-name.pdf"))
        assertEquals(9L, store.pictures.value["content://docs/secret-name.pdf"])
    }

    @Test fun `a file that cannot be drawn keeps no picture, and forgetting deletes it`() {
        val dir = folder.newFolder("thumbs")
        var picture: ByteArray? = null
        val store = FileThumbnails(dir, { picture ?: throw IllegalStateException("broken") }, knownUris = { emptyList() })
        store.make(doc("a"))
        assertTrue(store.pictures.value.isEmpty())
        assertNull(store.fileOf("a"))

        picture = byteArrayOf(7)
        store.make(doc("a"))
        val file = store.fileOf("a")!!
        store.forget("a")
        assertFalse(file.exists())
        assertTrue(store.pictures.value.isEmpty())
    }

    @Test fun `at start only pictures of files still in the list are known`() {
        val dir = folder.newFolder("thumbs")
        File(dir, FileThumbnails.hash("kept") + ".jpg").writeBytes(byteArrayOf(1))
        File(dir, FileThumbnails.hash("gone") + ".jpg").writeBytes(byteArrayOf(1))
        val store = FileThumbnails(dir, { null }, knownUris = { listOf("kept", "never-drawn") })
        assertEquals(setOf("kept"), store.pictures.value.keys)
    }
}

/** Remembers what it was asked to draw and forget. */
class RecordingThumbnails : Thumbnails {
    private val state = MutableStateFlow(emptyMap<String, Long>())
    override val pictures: StateFlow<Map<String, Long>> = state.asStateFlow()
    val made = mutableListOf<String>()
    val forgotten = mutableListOf<String>()
    override fun fileOf(uri: String): File? = null
    override fun make(document: LoadedDocument) {
        made += document.uri
        state.update { it + (document.uri to 1L) }
    }
    override fun forget(uri: String) {
        forgotten += uri
        state.update { it - uri }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ThumbnailsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val source = FakeSource(
        mapOf(
            "small" to FakeFile("s.txt", "text/plain", "one".toByteArray()),
            "big" to FakeFile("b.txt", "text/plain", "x".toByteArray(), reportedSize = 26L * 1024 * 1024),
            "unsized" to FakeFile("u.txt", "text/plain", "x".toByteArray(), reportedSize = null),
            "other" to FakeFile("o.txt", "text/plain", "two".toByteArray()),
            "missing" to FakeFile("m.txt", "text/plain", null),
            "locked" to FakeFile("l.pdf", "application/pdf", "P".toByteArray()),
            "content://dl/raw:a.txt" to FakeFile("a.txt", "text/plain", "same".toByteArray()),
            "content://dl/msf:1" to FakeFile("a.txt", "text/plain", "same".toByteArray()),
            "content://dl/msf:2" to FakeFile("a.txt", "text/plain", "longer!".toByteArray()),
            "content://other/a.txt" to FakeFile("a.txt", "text/plain", "same".toByteArray()),
            "missing2" to FakeFile("m2.txt", "text/plain", null),
        ) + (1..10).associate { "many$it" to FakeFile("f$it.txt", "text/plain", "x$it".toByteArray()) },
    )
    private val recents = MemoryRecents(
        listOf("small", "big", "unsized", "other").map { RecentFile(it, "$it.txt", FileKind.TXT, length = 1) },
    )
    private val thumbnails = RecordingThumbnails()
    private lateinit var vm: MainViewModel

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        val loader = DocumentLoader(source, FakeEngine(), mapOf(FileKind.TXT to PlainTextParser()), emptyMap())
        val log = FakeReadingLogStore()
        var ids = 0
        vm = MainViewModel(
            loader, source, recents, MemorySettings(), FakeBookmarksStore(), FakeLibraryStore(), log,
            UsageTracker(log::update, { 0L }, { 0L }),
            describeShared = { error("unused") }, io = dispatcher, clock = { 1L }, newId = { "id${++ids}" }, thumbnails = thumbnails,
        )
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `opening a file draws its picture and removing it forgets the picture`() {
        vm.open("other")
        assertEquals(listOf("other"), thumbnails.made)
        vm.removeRecent("other")
        assertEquals(listOf("other"), thumbnails.forgotten)
    }

    @Test fun `missing pictures are filled for small files only, and each file is tried once`() {
        vm.fillMissingThumbnails()
        assertEquals(listOf("small", "other"), thumbnails.made)
        thumbnails.forget("small")
        vm.fillMissingThumbnails()
        assertEquals(listOf("small", "other"), thumbnails.made)
    }

    @Test fun `several picked files open as tabs, the first in front and on top of the list`() {
        vm.openAll(listOf("small", "other", "small"))
        val open = vm.uiState.value.reader as ReaderState.Open
        assertEquals("small", open.document.uri)
        assertEquals(listOf("small", "other"), open.tabs.map { it.uri })
        assertEquals(listOf("small", "other"), recents.files.value.take(2).map { it.uri })
        assertEquals(listOf("small", "other"), thumbnails.made)
        assertNull(vm.uiState.value.failure)
    }

    @Test fun `a picked file that fails is reported after the others open`() {
        vm.openAll(listOf("missing", "other"))
        val open = vm.uiState.value.reader as ReaderState.Open
        assertEquals(listOf("other"), open.tabs.map { it.uri })
        assertTrue(vm.uiState.value.failure != null)
    }

    @Test fun `when no picked file opens the first failure is shown on the home screen`() {
        vm.openAll(listOf("missing", "missing2"))
        assertEquals(ReaderState.Closed, vm.uiState.value.reader)
        assertTrue(vm.uiState.value.failure != null)
    }

    @Test fun `a file opened with a password gets no picture`() {
        vm.open("locked", password = "secret")
        assertTrue(vm.uiState.value.reader is ReaderState.Open)
        assertFalse("locked" in thumbnails.made)
        assertEquals(listOf("locked"), thumbnails.forgotten)
    }

    @Test fun `background pictures wait while a file is being read`() {
        vm.open("other")
        thumbnails.forget("other")
        val before = thumbnails.made.size
        vm.fillMissingThumbnails()
        assertEquals(before, thumbnails.made.size)
        vm.closeReader()
        assertEquals(setOf("small", "other"), thumbnails.made.drop(before).toSet())
    }

    @Test fun `saving into a file redraws its picture from storage`() {
        vm.open("other")
        vm.refreshThumbnail("other")
        assertEquals(listOf("other", "other"), thumbnails.made)
        vm.refreshThumbnail("stranger")
        assertEquals(2, thumbnails.made.size)
    }

    @Test fun `picking more files than can be open tells how many opened`() {
        vm.openAll((1..10).map { "many$it" })
        val open = vm.uiState.value.reader as ReaderState.Open
        assertEquals("many1", open.document.uri)
        assertEquals(OpenFiles.MAX, open.tabs.size)
        assertEquals(OpenNotice(opened = 8, picked = 10, limit = 8, failed = 0), vm.uiState.value.openNotice)
        assertEquals(2, vm.uiState.value.openNotice!!.skipped)
        vm.dismissOpenNotice()
        assertNull(vm.uiState.value.openNotice)
    }

    @Test fun `the same file reached through another uri keeps one entry with its star, folder and bookmarks`() {
        vm.open("content://dl/raw:a.txt")
        vm.setStar("content://dl/raw:a.txt", true)
        vm.createFolder("Docs", 0xE53935, moveUris = listOf("content://dl/raw:a.txt"))
        vm.toggleBookmark("content://dl/raw:a.txt", 0)
        vm.closeReader()

        vm.open("content://dl/msf:1")
        val entries = recents.files.value.filter { it.name == "a.txt" }
        assertEquals(listOf("content://dl/msf:1"), entries.map { it.uri })
        assertTrue(entries.single().starred)
        assertEquals(vm.library.value.folders.single().id, vm.library.value.folderOf["content://dl/msf:1"])
        assertEquals(setOf(0), vm.bookmarks.value["content://dl/msf:1"])
        assertTrue("content://dl/raw:a.txt" in thumbnails.forgotten)
    }

    @Test fun `files that only share a name stay apart`() {
        vm.open("content://dl/raw:a.txt")
        vm.closeReader()
        vm.open("content://dl/msf:2")
        vm.closeReader()
        vm.open("content://other/a.txt")
        assertEquals(3, recents.files.value.count { it.name == "a.txt" })
    }

    @Test fun `stacking two files makes one folder holding both`() {
        vm.createFolder("Pair", 0xE53935, moveUris = listOf("small", "other", "stranger"))
        val folder = vm.library.value.folders.single()
        assertEquals(mapOf("small" to folder.id, "other" to folder.id), vm.library.value.folderOf)
    }
}
