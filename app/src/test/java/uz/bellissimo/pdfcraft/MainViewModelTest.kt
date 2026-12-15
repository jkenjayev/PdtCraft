package uz.bellissimo.pdfcraft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import uz.bellissimo.pdfcraft.domain.MergeItem
import uz.bellissimo.pdfcraft.domain.SharedFile
import uz.bellissimo.pdfcraft.domain.DayUse
import uz.bellissimo.pdfcraft.domain.FileUse
import uz.bellissimo.pdfcraft.domain.GoalDraft
import uz.bellissimo.pdfcraft.domain.GoalKind
import uz.bellissimo.pdfcraft.domain.UsageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import uz.bellissimo.pdfcraft.data.DocumentLoader
import uz.bellissimo.pdfcraft.data.OpenFailure
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.formats.PlainTextParser

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val engine = FakeEngine()
    private val source = FakeSource(
        mapOf(
            "pdf" to FakeFile("a.pdf", "application/pdf", "ok".toByteArray()),
            "txt" to FakeFile("n.txt", "text/plain", "one\ntwo\nthree".toByteArray()),
            "locked" to FakeFile("locked.pdf", "application/pdf", "P".toByteArray()),
            "mp4" to FakeFile("clip.mp4", "video/mp4", ByteArray(1)),
        ),
    )
    private val recents = MemoryRecents(listOf(RecentFile("pdf", "a.pdf", FileKind.PDF, length = 12, position = 5, starred = true)))
    private lateinit var vm: MainViewModel

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        val loader = DocumentLoader(source, engine, mapOf(FileKind.TXT to PlainTextParser()), emptyMap())
        var ids = 0
        vm = MainViewModel(loader, source, recents, MemorySettings(), FakeBookmarksStore(), FakeLibraryStore(), readingLog, usage, describeShared = ::describe, io = dispatcher, clock = { 99L }, newId = { "id${++ids}" })
    }

    private val readingLog = FakeReadingLogStore()

    private fun describe(uri: String): SharedFile {
        if (uri == "gone") throw java.io.IOException("gone")
        return SharedFile(MergeItem(uri, "$uri-name"), accepted = uri !in setOf("zip", "mp4"), picture = uri.startsWith("img"))
    }
    private var now = 86_400_000L * 10
    private val usage = UsageTracker(readingLog::update, { now }, { it / 86_400_000L }).also { it.appShown() }

    @After fun tearDown() = Dispatchers.resetMain()

    private val open get() = vm.uiState.value.reader as ReaderState.Open

    @Test fun `opening resumes where the reader stopped and records the visit`() {
        vm.open("pdf")
        assertEquals(5, open.startPosition)
        assertEquals(listOf("pdf"), source.kept)
        val entry = recents.files.value.single()
        assertEquals(99L, entry.openedAt)
        assertTrue(entry.starred)
    }

    @Test fun `a new file goes to the top of the list`() {
        vm.open("txt")
        assertEquals(listOf("txt", "pdf"), recents.files.value.map { it.uri })
        assertEquals(3, recents.files.value.first().length)
        assertEquals(0, open.startPosition)
    }

    @Test fun `position changes are saved for the open file only`() {
        vm.onPosition(3)
        assertEquals(5, recents.files.value.single().position)
        vm.open("pdf")
        vm.onPosition(8)
        assertEquals(8, recents.files.value.single().position)
        assertEquals(75, recents.files.value.single().percentRead)
    }

    @Test fun `a second file opens next to the first and back closes one at a time`() {
        vm.open("pdf")
        vm.open("txt")
        assertEquals(listOf("txt", "pdf"), open.tabs.map { it.uri })
        assertEquals(false, engine.sessions[0].closed)
        vm.closeReader()
        assertEquals("pdf", open.document.uri)
        assertEquals(listOf("pdf"), open.tabs.map { it.uri })
        vm.closeReader()
        assertTrue(engine.sessions[0].closed)
        assertEquals(ReaderState.Closed, vm.uiState.value.reader)
    }

    @Test fun `switching shows a file again without loading it twice`() {
        vm.open("pdf")
        vm.open("txt")
        vm.switchTo("pdf")
        assertEquals(listOf("pdf", "txt"), open.tabs.map { it.uri })
        vm.open("txt")
        assertEquals(listOf("txt", "pdf"), open.tabs.map { it.uri })
        assertEquals(1, engine.sessions.size)
        vm.switchTo("nothing")
        assertEquals("txt", open.document.uri)
    }

    @Test fun `closing a background file keeps the one on screen`() {
        vm.open("pdf")
        vm.open("txt")
        vm.closeFile("pdf")
        assertTrue(engine.sessions[0].closed)
        assertEquals("txt", open.document.uri)
        assertEquals(listOf("txt"), open.tabs.map { it.uri })
        vm.closeFile("pdf")
        assertEquals(listOf("txt"), open.tabs.map { it.uri })
    }

    @Test fun `a background pdf with unsaved changes is shown instead of closed`() {
        vm.open("pdf")
        engine.sessions[0].added += "NOTE"
        vm.open("txt")
        vm.closeFile("pdf")
        assertEquals(false, engine.sessions[0].closed)
        assertEquals("pdf", open.document.uri)
    }

    @Test fun `a file that fails next to an open one leaves that one on screen`() {
        vm.open("txt")
        vm.open("mp4")
        assertEquals("txt", open.document.uri)
        assertEquals(OpenFailure.Unsupported("clip.mp4"), vm.uiState.value.failure)
        vm.open("locked")
        assertEquals("txt", open.document.uri)
        assertEquals("locked", vm.uiState.value.passwordFor)
    }

    @Test fun `a failure closes the reader and is shown until dismissed`() {
        vm.open("mp4")
        assertEquals(ReaderState.Closed, vm.uiState.value.reader)
        assertEquals(OpenFailure.Unsupported("clip.mp4"), vm.uiState.value.failure)
        assertEquals(1, recents.files.value.size)
        vm.dismissFailure()
        assertNull(vm.uiState.value.failure)
    }

    @Test fun `a protected pdf asks for its password until the right one is given`() {
        vm.open("locked")
        assertEquals("locked", vm.uiState.value.passwordFor)
        assertEquals(OpenFailure.NeedsPassword("locked.pdf"), vm.uiState.value.failure)
        vm.open("locked", "wrong")
        assertEquals("locked", vm.uiState.value.passwordFor)
        assertEquals(OpenFailure.WrongPassword("locked.pdf"), vm.uiState.value.failure)
        vm.open("locked", "secret")
        assertNull(vm.uiState.value.passwordFor)
        assertEquals("locked.pdf", open.document.name)
    }

    @Test fun `library actions`() {
        vm.setStar("pdf", false)
        assertEquals(false, recents.files.value.single().starred)
        vm.setStarredOnly(true)
        assertTrue(vm.uiState.value.starredOnly)
        vm.removeRecent("pdf")
        assertTrue(recents.files.value.isEmpty())
        vm.updateSettings { it.copy(keepScreenOn = true) }
        assertTrue(vm.settings.value.keepScreenOn)
    }

    @Test fun `folders and tags are made, used and cleaned up`() {
        vm.createFolder("Work", 0xE53935, moveUris = listOf("pdf"))
        val folder = vm.library.value.folders.single()
        assertEquals("Work", folder.name)
        assertEquals(folder.id, vm.library.value.folderOf["pdf"])

        vm.createTag("urgent", 0x43A047, forUri = "pdf")
        val tag = vm.library.value.tags.single()
        assertEquals(setOf(tag.id), vm.library.value.tagsOf["pdf"])
        vm.setTagFilter(tag.id)
        vm.deleteTag(tag.id)
        assertEquals(null, vm.uiState.value.tagFilter)
        assertTrue(vm.library.value.tagsOf.isEmpty())

        vm.moveToFolder("pdf", null)
        assertTrue(vm.library.value.folderOf.isEmpty())
    }

    @Test fun `files that are not in the list cannot be arranged, and a removed file is forgotten`() {
        vm.createFolder("Work", 0xE53935)
        vm.createTag("urgent", 0x43A047)
        val folder = vm.library.value.folders.single().id
        val tag = vm.library.value.tags.single().id
        vm.moveToFolder("stranger", folder)
        vm.toggleTag("stranger", tag)
        assertTrue(vm.library.value.folderOf.isEmpty() && vm.library.value.tagsOf.isEmpty())

        vm.moveToFolder("pdf", folder)
        vm.toggleTag("pdf", tag)
        vm.removeRecent("pdf")
        assertTrue(vm.library.value.folderOf.isEmpty() && vm.library.value.tagsOf.isEmpty())
    }

    @Test fun `an empty name makes nothing`() {
        vm.createFolder("   ", 0xE53935, moveUris = listOf("pdf"))
        vm.createTag("", 0x43A047, forUri = "pdf")
        assertEquals(uz.bellissimo.pdfcraft.domain.Library(), vm.library.value)
    }

    @Test fun `reading a pdf fills the diary and a goal follows it`() {
        vm.open("pdf")
        vm.onPosition(6)
        vm.onPosition(6)
        vm.onPosition(99)
        now += 61_000
        vm.closeReader()
        val day = readingLog.log.value.day(10)
        assertEquals(2, day.pages)
        assertEquals(61, day.readingSec)

        vm.addGoal(GoalDraft(kind = GoalKind.PAGES).withTarget(5))
        vm.addGoal(GoalDraft(kind = GoalKind.FILE))
        val goal = readingLog.log.value.goals.single()
        assertEquals(2, readingLog.log.value.progress(goal, 10).value)
        vm.deleteGoal(goal.id)
        assertTrue(readingLog.log.value.goals.isEmpty())
    }

    @Test fun `a text file counts reading time but no pages`() {
        vm.open("txt")
        vm.onPosition(0)
        now += 30_000
        vm.refreshUsage()
        assertEquals(DayUse(readingSec = 30, appSec = 30, files = mapOf("txt" to FileUse(readingSec = 30))), readingLog.log.value.day(10))
    }

    @Test fun `one shared document starts create pdf`() {
        vm.receiveShared(listOf("pdf"))
        assertEquals(listOf(MergeItem("pdf", "pdf-name")), vm.uiState.value.incoming)
        assertTrue(vm.uiState.value.reader is ReaderState.Closed)
        vm.takeIncoming()
    }

    @Test fun `a shared picture or several files start create pdf`() {
        vm.receiveShared(listOf("img1"))
        assertEquals(listOf(MergeItem("img1", "img1-name")), vm.uiState.value.incoming)
        vm.takeIncoming()
        assertNull(vm.uiState.value.incoming)

        vm.receiveShared(listOf("pdf", "gone", "zip", "txt", "pdf"))
        assertEquals(listOf("pdf", "txt"), vm.uiState.value.incoming?.map { it.uri })
        assertTrue(vm.uiState.value.reader is ReaderState.Closed)
    }

    @Test fun `shared files nothing can use are ignored`() {
        vm.receiveShared(emptyList())
        vm.receiveShared(listOf("zip", "gone"))
        assertNull(vm.uiState.value.incoming)
        assertTrue(vm.uiState.value.reader is ReaderState.Closed)
    }

    @Test fun `one shared file that cannot be used says why`() {
        vm.receiveShared(listOf("mp4"))
        assertTrue(vm.uiState.value.reader is ReaderState.Closed)
        assertTrue(vm.uiState.value.failure != null)
    }
}
