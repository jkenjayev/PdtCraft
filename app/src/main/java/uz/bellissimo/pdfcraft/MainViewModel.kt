package uz.bellissimo.pdfcraft

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.bellissimo.pdfcraft.data.BookmarksStore
import uz.bellissimo.pdfcraft.data.DocumentContent
import uz.bellissimo.pdfcraft.data.DocumentLoader
import uz.bellissimo.pdfcraft.data.DocumentSource
import uz.bellissimo.pdfcraft.data.LibraryStore
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.OpenFiles
import uz.bellissimo.pdfcraft.domain.OpenTab
import uz.bellissimo.pdfcraft.data.LoadResult
import uz.bellissimo.pdfcraft.data.LoadedDocument
import uz.bellissimo.pdfcraft.data.OpenFailure
import uz.bellissimo.pdfcraft.data.RecentFilesStore
import uz.bellissimo.pdfcraft.data.SettingsStore
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.RecentFiles
import uz.bellissimo.pdfcraft.domain.Settings

/** What the reader area shows. */
sealed interface ReaderState {
    data object Closed : ReaderState
    data class Opening(val uri: String) : ReaderState
    /** [tabs] lists every open file, the one being viewed first. */
    class Open(val document: LoadedDocument, val startPosition: Int, val tabs: List<OpenTab>) : ReaderState
}

data class MainUiState(
    val reader: ReaderState = ReaderState.Closed,
    /** A failure to tell the user about. Password failures ask for a password instead. */
    val failure: OpenFailure? = null,
    /** The file waiting for a password, and whether the last attempt was wrong. */
    val passwordFor: String? = null,
    val starredOnly: Boolean = false,
    /** The tag the home list is narrowed to, if any. */
    val tagFilter: String? = null,
    /** Files another app shared that are waiting for the Create PDF screen. */
    val incoming: List<uz.bellissimo.pdfcraft.domain.MergeItem>? = null,
    /** After several files were picked: how many opened, and what was left out or failed. */
    val openNotice: OpenNotice? = null,
)

/** [picked] files were chosen, [opened] opened; at most [limit] can be open; [failed] could not be read. */
data class OpenNotice(val opened: Int, val picked: Int, val limit: Int, val failed: Int) {
    val skipped: Int get() = (picked - limit).coerceAtLeast(0)
}

/** What the home screen can ask for about folders, tags and the list itself. */
interface LibraryActions {
    fun setStarredOnly(value: Boolean)
    fun setTagFilter(tagId: String?)
    fun setStar(uri: String, starred: Boolean)
    fun removeRecent(uri: String)

    /** Makes a folder and puts the files of [moveUris] (files of the list only) into it. */
    fun createFolder(name: String, color: Int, moveUris: List<String> = emptyList())
    fun editFolder(id: String, name: String, color: Int)
    fun deleteFolder(id: String)
    fun moveToFolder(uri: String, folderId: String?)

    /** Makes a tag and, when [forUri] is given, puts it on that file. */
    fun createTag(name: String, color: Int, forUri: String? = null)
    fun editTag(id: String, name: String, color: Int)
    fun deleteTag(id: String)
    fun toggleTag(uri: String, tagId: String)
}

/** Coordinates the library and the open document. Parsing and file access run on [io]. */
class MainViewModel(
    private val loader: DocumentLoader,
    private val source: DocumentSource,
    private val recentsStore: RecentFilesStore,
    private val settingsStore: SettingsStore,
    private val bookmarksStore: BookmarksStore,
    private val libraryStore: LibraryStore,
    private val readingLogStore: uz.bellissimo.pdfcraft.data.ReadingLogStore,
    private val usage: uz.bellissimo.pdfcraft.domain.UsageTracker,
    /** Looks at a shared file: its name and whether Create PDF can take it. May do file access. */
    private val describeShared: (String) -> uz.bellissimo.pdfcraft.domain.SharedFile,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { java.util.UUID.randomUUID().toString() },
    /** Called when the file being read is closed: a reading session has ended (Notion sync). */
    private val onSessionEnded: () -> Unit = {},
    /** First-page pictures of the files in the list. */
    private val thumbnails: uz.bellissimo.pdfcraft.data.Thumbnails = uz.bellissimo.pdfcraft.data.Thumbnails.None,
) : ViewModel(), LibraryActions {

    private val state = MutableStateFlow(MainUiState())

    /** Every open document. Only touched on the main thread. */
    private val opened = OpenFiles<LoadedDocument> { it.uri }
    val uiState: StateFlow<MainUiState> = state.asStateFlow()
    val recents: StateFlow<List<RecentFile>> get() = recentsStore.files
    val settings: StateFlow<Settings> get() = settingsStore.settings
    val bookmarks: StateFlow<Map<String, Set<Int>>> get() = bookmarksStore.bookmarks
    val library: StateFlow<Library> get() = libraryStore.library
    val readingLog: StateFlow<uz.bellissimo.pdfcraft.domain.ReadingLog> get() = readingLogStore.log
    val thumbnailVersions: StateFlow<Map<String, Long>> get() = thumbnails.pictures

    /** Where the picture of [uri] is kept, while [thumbnailVersions] has it. */
    fun thumbnailFile(uri: String): java.io.File? = thumbnails.fileOf(uri)

    /** Files whose picture was already attempted this session, so a file that cannot be drawn is not read again. */
    private val thumbnailTried = mutableSetOf<String>()
    private var thumbnailFill: kotlinx.coroutines.Job? = null

    /**
     * Draws the pictures missing from the list (files opened before pictures existed), one file at
     * a time in the background. Files over [THUMBNAIL_FILL_MAX_BYTES] or of unknown size are left
     * for their next opening, which draws them anyway.
     */
    fun fillMissingThumbnails() {
        if (thumbnailFill?.isActive == true) return
        thumbnailFill = viewModelScope.launch {
            while (true) {
                // Waits while a file is being read, so the reader gets the memory and storage first.
                state.first { it.reader == ReaderState.Closed }
                val have = thumbnails.pictures.value
                val next = recentsStore.files.value.firstOrNull { it.uri !in have && it.uri !in thumbnailTried } ?: break
                thumbnailTried += next.uri
                withContext(io) {
                    try {
                        val size = source.describe(next.uri).size ?: return@withContext
                        if (size > THUMBNAIL_FILL_MAX_BYTES) return@withContext
                        val document = (loader.load(next.uri) as? LoadResult.Opened)?.document ?: return@withContext
                        try {
                            thumbnails.make(document)
                        } finally {
                            document.close()
                        }
                    } catch (_: Exception) {
                        // A provider or parser failure leaves the type badge in place.
                    }
                }
            }
        }
    }

    /** Brings the diary up to this moment, for a screen that is about to show it. */
    fun refreshUsage() = usage.flush()

    fun addGoal(draft: uz.bellissimo.pdfcraft.domain.GoalDraft) {
        val goal = draft.toGoal(newId()) ?: return
        readingLogStore.update { it.withGoal(goal) }
    }

    fun deleteGoal(id: String) = readingLogStore.update { it.withoutGoal(id) }

    /** Files another app shared start Create PDF, as in the original app. */
    fun receiveShared(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val files = withContext(io) {
                uris.take(uz.bellissimo.pdfcraft.domain.MergeList.MAX_ITEMS).mapNotNull { uri ->
                    try {
                        describeShared(uri)
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            when (val route = uz.bellissimo.pdfcraft.domain.SharedFiles.route(files)) {
                is uz.bellissimo.pdfcraft.domain.SharedRoute.Create -> state.update { it.copy(incoming = route.items) }
                // A single file nothing can use is opened anyway, so the user is told why it failed.
                uz.bellissimo.pdfcraft.domain.SharedRoute.Unusable -> if (uris.size == 1) open(uris.single())
            }
        }
    }

    /** The screen has taken the shared files over. */
    fun takeIncoming() = state.update { it.copy(incoming = null) }

    fun toggleBookmark(uri: String, page: Int) = bookmarksStore.toggle(uri, page)

    /**
     * Opens [uri] next to the files that are already open, or goes back to it when it is one of
     * them. Nothing is closed: the original app keeps several files open at once.
     */
    fun open(uri: String, password: String? = null) {
        if (opened.find(uri) != null) {
            state.update { it.copy(failure = null, passwordFor = null) }
            switchTo(uri)
            return
        }
        if (state.value.reader is ReaderState.Open) usage.readerClosed()
        state.update { it.copy(reader = ReaderState.Opening(uri), failure = null, passwordFor = null) }
        viewModelScope.launch {
            val result = withContext(io) { loader.load(uri, password) }
            // A newer request replaced this one while it was loading.
            if ((state.value.reader as? ReaderState.Opening)?.uri != uri) {
                (result as? LoadResult.Opened)?.document?.close()
                return@launch
            }
            when (result) {
                is LoadResult.Opened -> onOpened(result.document, password)
                is LoadResult.Failed -> onFailed(uri, result.failure)
            }
        }
    }

    /**
     * Draws the first-page picture of a file that just opened. A file opened with a password gets
     * none (its page would be readable on the home screen without the password). A PDF is drawn
     * before the reader takes it, so its engine session cannot close underneath the drawing; the
     * other kinds hold only parsed data and are drawn in the background, after the reader shows.
     */
    private suspend fun drawThumbnail(document: LoadedDocument, password: String?) {
        when {
            password != null -> withContext(io) { thumbnails.forget(document.uri) }
            document.content is DocumentContent.Pdf -> withContext(io) { thumbnails.make(document) }
            else -> viewModelScope.launch(io) { thumbnails.make(document) }
        }
    }

    /**
     * Redraws a file's picture after changes were saved into it. The file is read again from
     * storage, so the picture shows the saved page in its own colours, not the reading colours.
     * A password-protected file does not open without its password and keeps no picture.
     */
    fun refreshThumbnail(uri: String) {
        if (recentsStore.files.value.none { it.uri == uri }) return
        viewModelScope.launch(io) {
            try {
                val document = (loader.load(uri) as? LoadResult.Opened)?.document ?: return@launch
                try {
                    thumbnails.make(document)
                } finally {
                    document.close()
                }
            } catch (_: Exception) {
                // The old picture stays until the next opening.
            }
        }
    }

    /**
     * Opens several picked files at once, each as a tab. The first file that opens is shown at
     * once; the others are read one after another behind it and join the tabs as they open, so
     * memory holds one file being parsed at a time. At most [OpenFiles.MAX] are taken. The batch
     * stops when the reader is closed or another file is asked for. What was left out or failed
     * is reported in [MainUiState.openNotice]; when nothing opens, the first failure is reported
     * as for a single file.
     */
    fun openAll(uris: List<String>) {
        val distinct = uris.distinct()
        val wanted = distinct.take(OpenFiles.MAX)
        if (distinct.size <= 1) {
            wanted.firstOrNull()?.let { open(it) }
            return
        }
        val batch = wanted.first()
        if (state.value.reader is ReaderState.Open) usage.readerClosed()
        state.update { it.copy(reader = ReaderState.Opening(batch), failure = null, passwordFor = null, openNotice = null) }
        viewModelScope.launch {
            val loaded = ArrayList<LoadedDocument>()
            val failures = ArrayList<Pair<String, OpenFailure>>()
            for (uri in wanted) {
                val first = loaded.isEmpty()
                val already = opened.find(uri)
                val document = if (already != null) {
                    already
                } else {
                    val result = withContext(io) { loader.load(uri) }
                    // Back was pressed, or another file was asked for: stop and drop what was read.
                    val stillWanted = if (first) (state.value.reader as? ReaderState.Opening)?.uri == batch else isShowingOneOf(loaded)
                    if (!stillWanted) {
                        (result as? LoadResult.Opened)?.document?.close()
                        if (first) return@launch else break
                    }
                    when (result) {
                        is LoadResult.Opened -> result.document.also {
                            withContext(io) { source.keepAccess(uri) }
                            adoptDuplicate(it)
                            drawThumbnail(it, password = null)
                        }
                        is LoadResult.Failed -> {
                            failures += uri to result.failure
                            null
                        }
                    }
                } ?: continue
                loaded += document
                addToRecents(document)
                if (first) {
                    opened.show(document, keep = { it.hasUnsavedChanges }).forEach { it.close() }
                    show(document)
                } else {
                    // Joins the tabs behind the file on screen without taking its place.
                    opened.addBehind(document, keep = { it.hasUnsavedChanges }).forEach { it.close() }
                    val reader = state.value.reader as? ReaderState.Open
                    if (reader != null) state.update { it.copy(reader = ReaderState.Open(reader.document, reader.startPosition, tabs())) }
                }
            }
            if (loaded.isEmpty()) {
                val (uri, failure) = failures.firstOrNull() ?: return@launch showCurrentOrHome()
                onFailed(uri, failure)
                return@launch
            }
            // Put back in the order picked: the first picked file on top of the list.
            loaded.asReversed().forEach { addToRecents(it) }
            val skipped = distinct.size - wanted.size
            if (skipped > 0 || failures.isNotEmpty()) {
                state.update { it.copy(openNotice = OpenNotice(opened = loaded.size, picked = distinct.size, limit = OpenFiles.MAX, failed = failures.size)) }
            }
            // The first failure is explained as for a single file; a password failure asks for it.
            failures.firstOrNull()?.let { (uri, failure) ->
                state.update {
                    if (failure is OpenFailure.NeedsPassword || failure is OpenFailure.WrongPassword) it.copy(passwordFor = uri, failure = failure) else it.copy(failure = failure)
                }
            }
        }
    }

    /**
     * When [document] is a file already in the list under another uri (see [FileIdentity]), with
     * the same size, its entry, star, reading position, folder, tags and bookmarks move to the new
     * uri, so it is not listed twice. An entry open as a tab is left alone.
     */
    private suspend fun adoptDuplicate(document: LoadedDocument) {
        val candidates = uz.bellissimo.pdfcraft.domain.FileIdentity.candidates(recentsStore.files.value, document.uri, document.name, document.kind)
            .filter { opened.find(it.uri) == null }
        if (candidates.isEmpty()) return
        val same = withContext(io) {
            candidates.firstOrNull { entry ->
                val size = try {
                    source.describe(entry.uri).size
                } catch (_: Exception) {
                    null
                }
                size != null && size == document.sizeBytes
            }
        } ?: return
        recentsStore.update { RecentFiles.movedTo(it, same.uri, document.uri) }
        libraryStore.update { it.movedTo(same.uri, document.uri) }
        bookmarksStore.moved(same.uri, document.uri)
        withContext(io) { thumbnails.forget(same.uri) }
    }

    /** Whether the reader still shows one of [documents], so a batch that opened them may go on. */
    private fun isShowingOneOf(documents: List<LoadedDocument>): Boolean {
        val reader = state.value.reader as? ReaderState.Open ?: return false
        return documents.any { it === reader.document }
    }

    /** Puts [document] at the top of the recent list. */
    private fun addToRecents(document: LoadedDocument) {
        val entry = RecentFile(document.uri, document.name, document.kind, length = document.content.length, openedAt = clock())
        recentsStore.update { RecentFiles.opened(it, entry) }
    }

    /** The batch notice was shown. */
    fun dismissOpenNotice() = state.update { it.copy(openNotice = null) }

    private suspend fun onOpened(document: LoadedDocument, password: String? = null) {
        withContext(io) { source.keepAccess(document.uri) }
        adoptDuplicate(document)
        drawThumbnail(document, password)
        val entry = RecentFile(document.uri, document.name, document.kind, length = document.content.length, openedAt = clock())
        recentsStore.update { RecentFiles.opened(it, entry) }
        show(document)
    }

    /** Brings [document] to the front and starts counting its reading time. */
    private fun show(document: LoadedDocument) {
        opened.show(document, keep = { it.hasUnsavedChanges }).forEach { it.close() }
        val start = recentsStore.files.value.firstOrNull { it.uri == document.uri }?.position ?: 0
        state.update { it.copy(reader = ReaderState.Open(document, start, tabs())) }
        usage.readerOpened(document.uri)
        countPage(document, start)
    }

    private fun tabs(): List<OpenTab> = opened.all.map { OpenTab(it.uri, it.name) }

    /** The file that was being viewed, or the home screen when nothing is open. */
    private fun showCurrentOrHome() {
        val current = opened.current
        if (current != null) show(current) else state.update { it.copy(reader = ReaderState.Closed) }
    }

    private fun onFailed(uri: String, failure: OpenFailure) {
        showCurrentOrHome()
        state.update {
            when (failure) {
                is OpenFailure.NeedsPassword -> it.copy(passwordFor = uri, failure = failure)
                is OpenFailure.WrongPassword -> it.copy(passwordFor = uri, failure = failure)
                else -> it.copy(failure = failure)
            }
        }
    }

    /** Shows another of the open files. */
    fun switchTo(uri: String) {
        val document = opened.find(uri) ?: return
        val reader = state.value.reader
        if (reader is ReaderState.Open) {
            if (reader.document === document) return
            usage.readerClosed()
        }
        show(document)
    }

    /** Back and "Close": closes the file being viewed and shows the one viewed before it, if any. */
    fun closeReader() {
        when (val reader = state.value.reader) {
            is ReaderState.Open -> closeFile(reader.document.uri)
            // The load still running is dropped when it finds the reader has moved on.
            is ReaderState.Opening -> showCurrentOrHome()
            ReaderState.Closed -> Unit
        }
    }

    /**
     * Closes one open file. A file in the background that has unsaved changes is shown instead,
     * so that its own "unsaved changes" question is asked before anything is lost.
     */
    fun closeFile(uri: String) {
        val document = opened.find(uri) ?: return
        val reader = state.value.reader as? ReaderState.Open ?: return
        val viewing = reader.document === document
        if (!viewing && document.hasUnsavedChanges) {
            switchTo(uri)
            return
        }
        opened.remove(uri)
        document.close()
        if (viewing) {
            usage.readerClosed()
            onSessionEnded()
            showCurrentOrHome()
        } else {
            state.update { it.copy(reader = ReaderState.Open(reader.document, reader.startPosition, tabs())) }
        }
    }

    fun dismissFailure() = state.update { it.copy(failure = null, passwordFor = null) }

    fun onPosition(position: Int) {
        val open = state.value.reader as? ReaderState.Open ?: return
        recentsStore.update { RecentFiles.withPosition(it, open.document.uri, position, open.document.content.length) }
        countPage(open.document, position)
    }

    /** Only PDFs have pages to count; other kinds count reading time alone. */
    private fun countPage(document: LoadedDocument, position: Int) {
        if (document.content is DocumentContent.Pdf && position in 0 until document.content.length) usage.pageShown(document.uri, position)
    }

    override fun setStarredOnly(value: Boolean) = state.update { it.copy(starredOnly = value) }

    override fun setTagFilter(tagId: String?) = state.update { it.copy(tagFilter = tagId) }

    override fun setStar(uri: String, starred: Boolean) = recentsStore.update { RecentFiles.withStar(it, uri, starred) }

    override fun removeRecent(uri: String) {
        recentsStore.update { RecentFiles.removed(it, uri) }
        bookmarksStore.forget(uri)
        libraryStore.update { it.forgot(uri) }
        thumbnails.forget(uri)
    }

    override fun createFolder(name: String, color: Int, moveUris: List<String>) {
        val id = newId()
        val listed = recentsStore.files.value.map { it.uri }.toSet()
        libraryStore.update { before ->
            val made = before.withFolder(id, name, color)
            if (made === before) made else moveUris.filter { it in listed }.fold(made) { library, uri -> library.moved(uri, id) }
        }
    }

    override fun editFolder(id: String, name: String, color: Int) = libraryStore.update { it.folderEdited(id, name, color) }

    override fun deleteFolder(id: String) = libraryStore.update { it.folderDeleted(id) }

    override fun moveToFolder(uri: String, folderId: String?) {
        // Only files of the list can be arranged.
        if (recentsStore.files.value.none { it.uri == uri }) return
        libraryStore.update { it.moved(uri, folderId) }
    }

    override fun createTag(name: String, color: Int, forUri: String?) {
        val id = newId()
        libraryStore.update { before ->
            val made = before.withTag(id, name, color)
            if (forUri != null && made !== before) made.tagToggled(forUri, id) else made
        }
    }

    override fun editTag(id: String, name: String, color: Int) = libraryStore.update { it.tagEdited(id, name, color) }

    override fun deleteTag(id: String) {
        libraryStore.update { it.tagDeleted(id) }
        state.update { if (it.tagFilter == id) it.copy(tagFilter = null) else it }
    }

    override fun toggleTag(uri: String, tagId: String) {
        if (recentsStore.files.value.none { it.uri == uri }) return
        libraryStore.update { it.tagToggled(uri, tagId) }
    }

    fun updateSettings(transform: (Settings) -> Settings) = settingsStore.update(transform)

    override fun onCleared() {
        if (state.value.reader is ReaderState.Open) usage.readerClosed()
        opened.clear().forEach { it.close() }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(container.loader, container.source, container.recents, container.settings, container.bookmarks, container.library, container.readingLog, container.usage,
                describeShared = { uri -> container.creator.candidate(uri).let { uz.bellissimo.pdfcraft.domain.SharedFile(it.item, it.accepted, it.picture) } },
                thumbnails = container.thumbnails,
                onSessionEnded = container.notion::sessionEnded,
            ) as T
    }
}

/** Larger files get their picture when they are next opened, not in the background. */
const val THUMBNAIL_FILL_MAX_BYTES = 25L * 1024 * 1024

/** Releases what the document holds (the engine session of a PDF). */
fun LoadedDocument.close() {
    (content as? DocumentContent.Pdf)?.session?.close()
}

/** A PDF with marks, form entries or page changes that were not saved yet. */
val LoadedDocument.hasUnsavedChanges: Boolean
    get() = (content as? DocumentContent.Pdf)?.session?.hasUnsavedChanges == true
