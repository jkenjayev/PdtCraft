package uz.bellissimo.pdfcraft

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uz.bellissimo.pdfcraft.data.DocumentSource
import uz.bellissimo.pdfcraft.data.FileDescription
import uz.bellissimo.pdfcraft.data.RecentFilesStore
import uz.bellissimo.pdfcraft.data.SettingsStore
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.Settings
import uz.bellissimo.pdfcraft.engine.PageRaster
import uz.bellissimo.pdfcraft.engine.PageSize
import uz.bellissimo.pdfcraft.engine.PdfEngine
import uz.bellissimo.pdfcraft.engine.PdfException
import uz.bellissimo.pdfcraft.engine.PdfSession
import uz.bellissimo.pdfcraft.formats.TooLargeException
import java.io.IOException

class FakeFile(val name: String, val mime: String?, val bytes: ByteArray?, val reportedSize: Long? = bytes?.size?.toLong(), val reachable: Boolean = true)

class FakeSource(private val files: Map<String, FakeFile>) : DocumentSource {
    val kept = ArrayList<String>()

    override fun describe(uri: String): FileDescription = files.getValue(uri).let { FileDescription(it.name, it.mime, it.reportedSize, reachable = it.reachable) }

    override fun read(uri: String, maxBytes: Long): ByteArray {
        val bytes = files.getValue(uri).bytes ?: throw IOException("gone")
        if (bytes.size > maxBytes) throw TooLargeException("too large")
        return bytes
    }

    override fun keepAccess(uri: String) {
        kept += uri
    }
}

class FakeSession(pages: Int) : PdfSession {
    override var pageCount: Int = pages
    val extracted = mutableListOf<List<uz.bellissimo.pdfcraft.engine.PagePlan>>()
    override fun organize(plan: List<uz.bellissimo.pdfcraft.engine.PagePlan>) { pageCount = plan.size; added += "ORGANIZE" }
    override fun extract(plan: List<uz.bellissimo.pdfcraft.engine.PagePlan>): ByteArray { extracted += plan; return ByteArray(plan.size) }
    var closed = false
    override val title: String? = null
    override fun pageSize(page: Int) = PageSize(100f, 200f)
    override fun render(page: Int, widthPx: Int) = PageRaster(1, 1, ByteArray(4))
    override fun text(page: Int) = "page $page"
    override val outline: List<uz.bellissimo.pdfcraft.engine.OutlineEntry> = emptyList()
    var appliedColors: uz.bellissimo.pdfcraft.domain.PageColors? = null
    override fun setColors(colors: uz.bellissimo.pdfcraft.domain.PageColors) {
        appliedColors = colors
    }
    override fun find(page: Int, needle: String, caseSensitive: Boolean): List<uz.bellissimo.pdfcraft.engine.PageMatch> = emptyList()

    val added = mutableListOf<String>()
    override fun select(page: Int, from: uz.bellissimo.pdfcraft.engine.PagePoint, to: uz.bellissimo.pdfcraft.engine.PagePoint, unit: uz.bellissimo.pdfcraft.engine.SelectUnit): uz.bellissimo.pdfcraft.engine.TextSelection? = null
    override fun addMarkup(selection: uz.bellissimo.pdfcraft.engine.TextSelection, kind: uz.bellissimo.pdfcraft.engine.MarkupKind, color: Int) { added += kind.name }
    override fun addNote(page: Int, at: uz.bellissimo.pdfcraft.engine.PagePoint, text: String, color: Int) { added += "NOTE" }
    override fun addInk(page: Int, strokes: List<List<uz.bellissimo.pdfcraft.engine.PagePoint>>, color: Int, width: Float) { added += "INK" }
    override fun addText(page: Int, at: uz.bellissimo.pdfcraft.engine.PagePoint, text: String, color: Int) { added += "TEXT" }
    override fun addTick(page: Int, at: uz.bellissimo.pdfcraft.engine.PagePoint, color: Int) { added += "TICK" }
    override fun addSignature(page: Int, strokes: List<List<uz.bellissimo.pdfcraft.engine.PagePoint>>, color: Int) { added += "SIGN" }
    override fun comments(): List<uz.bellissimo.pdfcraft.engine.Comment> = emptyList()
    override fun formFields(): List<uz.bellissimo.pdfcraft.engine.FormField> = emptyList()
    override fun fillText(name: String, text: String) { added += "FILL" }
    override fun fillCheck(name: String, checked: Boolean) { added += "FILL" }
    override fun fillRadio(name: String, state: String) { added += "FILL" }
    override fun fillChoice(name: String, value: String) { added += "FILL" }
    override fun deleteComment(comment: uz.bellissimo.pdfcraft.engine.Comment) = Unit
    override fun setCommentText(comment: uz.bellissimo.pdfcraft.engine.Comment, text: String) = Unit
    override val canUndo: Boolean get() = added.isNotEmpty()
    override val canRedo: Boolean get() = false
    override fun undo(): Boolean = added.removeLastOrNull() != null
    override fun redo(): Boolean = false
    override val hasUnsavedChanges: Boolean get() = added.isNotEmpty()
    override fun toBytes(): ByteArray = ByteArray(0)
    override fun markSaved() = Unit
    override fun close() {
        closed = true
    }
}

/** Opens anything; the first bytes choose the behaviour: `P` needs the password "secret", `X` is damaged. */
class FakeEngine : PdfEngine {
    val sessions = ArrayList<FakeSession>()

    override fun open(bytes: ByteArray, password: String?): PdfSession {
        when (bytes.firstOrNull()?.toInt()?.toChar()) {
            'X' -> throw PdfException.Damaged("broken")
            'P' -> when (password) {
                null -> throw PdfException.NeedsPassword()
                "secret" -> Unit
                else -> throw PdfException.WrongPassword()
            }
        }
        return FakeSession(pages = 12).also(sessions::add)
    }

    /** What every merger was given, by file name, in order. */
    val merged = ArrayList<String>()

    override fun merger(): uz.bellissimo.pdfcraft.engine.PdfMerger = object : uz.bellissimo.pdfcraft.engine.PdfMerger {
        private var size = 0
        override fun add(name: String, pdf: ByteArray) {
            if (pdf.firstOrNull()?.toInt()?.toChar() == 'X') throw PdfException.Damaged("broken")
            merged += name
            size += pdf.size
        }
        override fun finish(): ByteArray = ByteArray(size)
    }
}

class MemoryRecents(initial: List<RecentFile> = emptyList()) : RecentFilesStore {
    private val state = MutableStateFlow(initial)
    override val files: StateFlow<List<RecentFile>> = state
    override fun update(transform: (List<RecentFile>) -> List<RecentFile>) {
        state.value = transform(state.value)
    }
}

class MemorySettings : SettingsStore {
    private val state = MutableStateFlow(Settings())
    override val settings: StateFlow<Settings> = state
    override fun update(transform: (Settings) -> Settings) {
        state.value = transform(state.value)
    }
}

class FakeBookmarksStore : uz.bellissimo.pdfcraft.data.BookmarksStore {
    private val state = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Set<Int>>>(emptyMap())
    override val bookmarks: kotlinx.coroutines.flow.StateFlow<Map<String, Set<Int>>> = state
    override fun toggle(uri: String, page: Int) {
        state.value = uz.bellissimo.pdfcraft.data.Bookmarks.toggled(state.value, uri, page)
    }
    override fun forget(uri: String) {
        state.value = state.value - uri
    }
    override fun moved(from: String, to: String) {
        state.value = uz.bellissimo.pdfcraft.data.Bookmarks.moved(state.value, from, to)
    }
}

class FakeLibraryStore(start: uz.bellissimo.pdfcraft.domain.Library = uz.bellissimo.pdfcraft.domain.Library()) : uz.bellissimo.pdfcraft.data.LibraryStore {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(start)
    override val library: kotlinx.coroutines.flow.StateFlow<uz.bellissimo.pdfcraft.domain.Library> = state
    override fun update(transform: (uz.bellissimo.pdfcraft.domain.Library) -> uz.bellissimo.pdfcraft.domain.Library) {
        state.value = transform(state.value)
    }
}

class FakeReadingLogStore : uz.bellissimo.pdfcraft.data.ReadingLogStore {
    private val state = MutableStateFlow(uz.bellissimo.pdfcraft.domain.ReadingLog())
    override val log: StateFlow<uz.bellissimo.pdfcraft.domain.ReadingLog> = state
    override fun update(transform: (uz.bellissimo.pdfcraft.domain.ReadingLog) -> uz.bellissimo.pdfcraft.domain.ReadingLog) {
        state.value = transform(state.value)
    }
}

/** SharedPreferences in memory, for stores tested on the JVM. */
class MemoryPrefs : android.content.SharedPreferences {
    private val values = HashMap<String, Any?>()
    override fun getAll(): Map<String, *> = values.toMap()
    override fun getString(key: String, defValue: String?) = values[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: Set<String>?) = @Suppress("UNCHECKED_CAST") (values[key] as? Set<String> ?: defValues)
    override fun getInt(key: String, defValue: Int) = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = values[key] as? Boolean ?: defValue
    override fun contains(key: String) = key in values
    override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
        private val pending = HashMap<String, Any?>()
        private var clear = false
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, values: Set<String>?) = apply { pending[key] = values }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { pending[key] = null }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean {
            if (clear) values.clear()
            for ((k, v) in pending) if (v == null) values.remove(k) else values[k] = v
            return true
        }
        override fun apply() { commit() }
    }
}
