package uz.bellissimo.pdfcraft

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.bellissimo.pdfcraft.data.BookmarksStore
import uz.bellissimo.pdfcraft.data.DocumentContent
import uz.bellissimo.pdfcraft.data.DocumentLoader
import uz.bellissimo.pdfcraft.data.DocumentSource
import uz.bellissimo.pdfcraft.data.LibraryStore
import uz.bellissimo.pdfcraft.domain.Library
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
    class Open(val document: LoadedDocument, val startPosition: Int) : ReaderState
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
)

/** What the home screen can ask for about folders, tags and the list itself. */
interface LibraryActions {
    fun setStarredOnly(value: Boolean)
    fun setTagFilter(tagId: String?)
    fun setStar(uri: String, starred: Boolean)
    fun removeRecent(uri: String)

    /** Makes a folder and, when [moveUri] is given, puts that file into it. */
    fun createFolder(name: String, color: Int, moveUri: String? = null)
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
) : ViewModel(), LibraryActions {

    private val state = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = state.asStateFlow()
    val recents: StateFlow<List<RecentFile>> get() = recentsStore.files
    val settings: StateFlow<Settings> get() = settingsStore.settings
    val bookmarks: StateFlow<Map<String, Set<Int>>> get() = bookmarksStore.bookmarks
    val library: StateFlow<Library> get() = libraryStore.library
    val readingLog: StateFlow<uz.bellissimo.pdfcraft.domain.ReadingLog> get() = readingLogStore.log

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

    fun open(uri: String, password: String? = null) {
        closeDocument()
        state.update { it.copy(reader = ReaderState.Opening(uri), failure = null, passwordFor = null) }
        viewModelScope.launch {
            val result = withContext(io) { loader.load(uri, password) }
            // A newer request replaced this one while it was loading.
            if ((state.value.reader as? ReaderState.Opening)?.uri != uri) {
                (result as? LoadResult.Opened)?.document?.close()
                return@launch
            }
            when (result) {
                is LoadResult.Opened -> onOpened(result.document)
                is LoadResult.Failed -> onFailed(uri, result.failure)
            }
        }
    }

    private suspend fun onOpened(document: LoadedDocument) {
        withContext(io) { source.keepAccess(document.uri) }
        val entry = RecentFile(document.uri, document.name, document.kind, length = document.content.length, openedAt = clock())
        recentsStore.update { RecentFiles.opened(it, entry) }
        val start = recentsStore.files.value.firstOrNull { it.uri == document.uri }?.position ?: 0
        state.update { it.copy(reader = ReaderState.Open(document, start)) }
        usage.readerOpened(document.uri)
        countPage(document, start)
    }

    private fun onFailed(uri: String, failure: OpenFailure) {
        state.update {
            when (failure) {
                is OpenFailure.NeedsPassword -> it.copy(reader = ReaderState.Closed, passwordFor = uri, failure = failure)
                is OpenFailure.WrongPassword -> it.copy(reader = ReaderState.Closed, passwordFor = uri, failure = failure)
                else -> it.copy(reader = ReaderState.Closed, failure = failure)
            }
        }
    }

    fun closeReader() {
        closeDocument()
        state.update { it.copy(reader = ReaderState.Closed) }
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
    }

    override fun createFolder(name: String, color: Int, moveUri: String?) {
        val id = newId()
        libraryStore.update { before ->
            val made = before.withFolder(id, name, color)
            if (moveUri != null && made !== before) made.moved(moveUri, id) else made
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

    private fun closeDocument() {
        if (state.value.reader is ReaderState.Open) usage.readerClosed()
        (state.value.reader as? ReaderState.Open)?.document?.close()
    }

    override fun onCleared() = closeDocument()

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(container.loader, container.source, container.recents, container.settings, container.bookmarks, container.library, container.readingLog, container.usage,
                describeShared = { uri -> container.creator.candidate(uri).let { uz.bellissimo.pdfcraft.domain.SharedFile(it.item, it.accepted, it.picture) } },
            ) as T
    }
}

/** Releases what the document holds (the engine session of a PDF). */
fun LoadedDocument.close() {
    (content as? DocumentContent.Pdf)?.session?.close()
}
