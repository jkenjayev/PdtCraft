package uz.bellissimo.pdfcraft.data

import uz.bellissimo.pdfcraft.domain.AppTheme
import uz.bellissimo.pdfcraft.domain.AppMode
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.DarkPages
import uz.bellissimo.pdfcraft.domain.FileKind
import uz.bellissimo.pdfcraft.domain.Folder
import uz.bellissimo.pdfcraft.domain.LabelColors
import uz.bellissimo.pdfcraft.domain.Library
import uz.bellissimo.pdfcraft.domain.Tag
import uz.bellissimo.pdfcraft.domain.LibraryView
import uz.bellissimo.pdfcraft.domain.ReadingColors
import uz.bellissimo.pdfcraft.domain.RecentFile
import uz.bellissimo.pdfcraft.domain.Signature
import uz.bellissimo.pdfcraft.domain.StrokePoint
import uz.bellissimo.pdfcraft.domain.Settings

/** The user's settings, kept on this device. */
interface SettingsStore {
    val settings: StateFlow<Settings>
    fun update(transform: (Settings) -> Settings)
}

/** The list of opened files, kept on this device. */
interface RecentFilesStore {
    val files: StateFlow<List<RecentFile>>
    fun update(transform: (List<RecentFile>) -> List<RecentFile>)
}

/** The user's own bookmarks: for each file, the 0-based pages they marked. */
interface BookmarksStore {
    val bookmarks: StateFlow<Map<String, Set<Int>>>
    fun toggle(uri: String, page: Int)
    fun forget(uri: String)

    /** The bookmarks of [from] join those of [to] (the same file reached another way). */
    fun moved(from: String, to: String)
}

class PrefsBookmarksStore(private val prefs: SharedPreferences) : BookmarksStore {
    private val state = MutableStateFlow(BookmarksCodec.decode(prefs.getString(KEY, null)))
    override val bookmarks: StateFlow<Map<String, Set<Int>>> = state.asStateFlow()

    @Synchronized
    override fun toggle(uri: String, page: Int) = save(Bookmarks.toggled(state.value, uri, page))

    @Synchronized
    override fun forget(uri: String) = save(state.value - uri)

    @Synchronized
    override fun moved(from: String, to: String) = save(Bookmarks.moved(state.value, from, to))

    private fun save(next: Map<String, Set<Int>>) {
        prefs.edit().putString(KEY, BookmarksCodec.encode(next)).apply()
        state.value = next
    }

    private companion object {
        const val KEY = "bookmarks"
    }
}

/** Pure bookmark rules. */
object Bookmarks {
    fun moved(all: Map<String, Set<Int>>, from: String, to: String): Map<String, Set<Int>> {
        if (from == to) return all
        val pages = all[from].orEmpty() + all[to].orEmpty()
        return (all - from).let { if (pages.isEmpty()) it - to else it + (to to pages) }
    }

    fun toggled(all: Map<String, Set<Int>>, uri: String, page: Int): Map<String, Set<Int>> {
        if (page < 0) return all
        val pages = all[uri].orEmpty()
        val next = if (page in pages) pages - page else pages + page
        return if (next.isEmpty()) all - uri else all + (uri to next)
    }
}

object BookmarksCodec {
    fun encode(all: Map<String, Set<Int>>): String {
        val root = JSONObject()
        for ((uri, pages) in all) root.put(uri, JSONArray(pages.sorted()))
        return root.toString()
    }

    fun decode(text: String?): Map<String, Set<Int>> {
        if (text.isNullOrBlank()) return emptyMap()
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return emptyMap()
        }
        val out = LinkedHashMap<String, Set<Int>>()
        for (uri in root.keys()) {
            val array = root.optJSONArray(uri) ?: continue
            val pages = (0 until array.length()).map { array.optInt(it, -1) }.filter { it >= 0 }.toSet()
            if (pages.isNotEmpty()) out[uri] = pages
        }
        return out
    }
}

/** The signature the user drew; it never leaves this device. */
interface SignatureStore {
    fun load(): Signature?
    fun save(signature: Signature)
}

class PrefsSignatureStore(private val prefs: SharedPreferences) : SignatureStore {
    override fun load(): Signature? = SignatureCodec.decode(prefs.getString(KEY, null))

    override fun save(signature: Signature) = prefs.edit().putString(KEY, SignatureCodec.encode(signature)).apply()

    private companion object {
        const val KEY = "signature"
    }
}

object SignatureCodec {
    fun encode(signature: Signature): String {
        val strokes = JSONArray()
        for (stroke in signature.strokes) {
            val points = JSONArray()
            for (point in stroke) points.put(point.x.toDouble()).put(point.y.toDouble())
            strokes.put(points)
        }
        return JSONObject().put("aspect", signature.aspect.toDouble()).put("strokes", strokes).toString()
    }

    fun decode(text: String?): Signature? {
        if (text.isNullOrBlank()) return null
        return try {
            val root = JSONObject(text)
            val array = root.getJSONArray("strokes")
            val strokes = (0 until array.length()).map { i ->
                val points = array.getJSONArray(i)
                (0 until points.length() / 2).map { j -> StrokePoint(unit(points.getDouble(2 * j)), unit(points.getDouble(2 * j + 1))) }
            }
            val aspect = root.getDouble("aspect").toFloat()
            Signature(strokes, if (aspect.isFinite()) aspect.coerceIn(Signature.MIN_ASPECT, Signature.MAX_ASPECT) else 1f).takeUnless { it.isEmpty }
        } catch (_: Exception) {
            null
        }
    }

    private fun unit(value: Double): Float = if (value.isFinite()) value.toFloat().coerceIn(0f, 1f) else 0f
}

class PrefsSettingsStore(private val prefs: SharedPreferences, private val now: () -> Long = System::currentTimeMillis) : SettingsStore {
    private val state = MutableStateFlow(read())
    override val settings: StateFlow<Settings> = state.asStateFlow()

    @Synchronized
    override fun update(transform: (Settings) -> Settings) {
        val next = transform(state.value).let {
            it.copy(
                textScale = Settings.clampTextScale(it.textScale),
                dimPercent = Settings.clampShade(it.dimPercent),
                warmPercent = Settings.clampShade(it.warmPercent),
                profileName = Settings.cleanName(it.profileName),
            )
        }.let { stampShared(state.value, it) }
        prefs.edit()
            .putString(KEY_LANGUAGE, next.language.tag)
            .putBoolean(KEY_KEEP_AWAKE, next.keepScreenOn)
            .putString(KEY_DARK, next.darkPages.name)
            .putFloat(KEY_TEXT_SCALE, next.textScale)
            .putString(KEY_READING, next.readingColors.name)
            .putInt(KEY_CUSTOM_TEXT, next.customText)
            .putInt(KEY_CUSTOM_PAGE, next.customPage)
            .putInt(KEY_DIM, next.dimPercent)
            .putInt(KEY_WARM, next.warmPercent)
            .putString(KEY_VIEW, next.libraryView.name)
            .putBoolean(KEY_SWIPE_HINT, next.swipeHintSeen)
            .putString(KEY_MODE, next.appMode.name)
            .putString(KEY_THEME, next.appTheme.name)
            .putString(KEY_NAME, next.profileName)
            .putLong(KEY_SHARED_AT, next.sharedChangedAt)
            .apply()
        state.value = next
    }

    /**
     * Mode, theme, language and profile name are shared through Notion; a change to one of them
     * records when, unless the change itself carries a time (a value taken from Notion).
     */
    private fun stampShared(before: Settings, after: Settings): Settings {
        val changed = before.appMode != after.appMode || before.appTheme != after.appTheme || before.language != after.language || before.profileName != after.profileName
        return if (changed && after.sharedChangedAt == before.sharedChangedAt) after.copy(sharedChangedAt = now()) else after
    }

    private fun read() = Settings(
        language = AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, null)),
        keepScreenOn = prefs.getBoolean(KEY_KEEP_AWAKE, false),
        // "Follow phone" is no longer offered: the app stays light whatever the phone's theme.
        darkPages = DarkPages.entries.firstOrNull { it.name == prefs.getString(KEY_DARK, null) }?.takeUnless { it == DarkPages.FOLLOW_PHONE } ?: DarkPages.NEVER,
        textScale = Settings.clampTextScale(prefs.getFloat(KEY_TEXT_SCALE, 1f)),
        readingColors = ReadingColors.entries.firstOrNull { it.name == prefs.getString(KEY_READING, null) } ?: ReadingColors.ORIGINAL,
        customText = prefs.getInt(KEY_CUSTOM_TEXT, Settings().customText),
        customPage = prefs.getInt(KEY_CUSTOM_PAGE, Settings().customPage),
        dimPercent = Settings.clampShade(prefs.getInt(KEY_DIM, 0)),
        warmPercent = Settings.clampShade(prefs.getInt(KEY_WARM, 0)),
        libraryView = LibraryView.entries.firstOrNull { it.name == prefs.getString(KEY_VIEW, null) } ?: LibraryView.LIST,
        swipeHintSeen = prefs.getBoolean(KEY_SWIPE_HINT, false),
        appMode = AppMode.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) } ?: AppMode.LIGHT,
        appTheme = AppTheme.of(prefs.getString(KEY_THEME, null)),
        profileName = Settings.cleanName(prefs.getString(KEY_NAME, null).orEmpty()),
        sharedChangedAt = prefs.getLong(KEY_SHARED_AT, 0),
    )

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_KEEP_AWAKE = "keep_awake"
        const val KEY_DARK = "dark_pages"
        const val KEY_TEXT_SCALE = "text_scale"
        const val KEY_READING = "reading_colors"
        const val KEY_CUSTOM_TEXT = "custom_text"
        const val KEY_CUSTOM_PAGE = "custom_page"
        const val KEY_DIM = "dim"
        const val KEY_WARM = "warm"
        const val KEY_VIEW = "library_view"
        const val KEY_SWIPE_HINT = "swipe_hint_seen"
        const val KEY_MODE = "app_mode"
        const val KEY_THEME = "app_theme"
        const val KEY_NAME = "profile_name"
        const val KEY_SHARED_AT = "shared_changed_at"
    }
}

class PrefsRecentFilesStore(private val prefs: SharedPreferences) : RecentFilesStore {
    private val state = MutableStateFlow(RecentFilesCodec.decode(prefs.getString(KEY, null)))
    override val files: StateFlow<List<RecentFile>> = state.asStateFlow()

    @Synchronized
    override fun update(transform: (List<RecentFile>) -> List<RecentFile>) {
        val next = transform(state.value)
        prefs.edit().putString(KEY, RecentFilesCodec.encode(next)).apply()
        state.value = next
    }

    private companion object {
        const val KEY = "recent_files"
    }
}

/** The recent list as JSON text. Entries it cannot read are skipped, never fatal. */
object RecentFilesCodec {
    fun encode(files: List<RecentFile>): String {
        val array = JSONArray()
        for (f in files) {
            array.put(
                JSONObject()
                    .put("uri", f.uri).put("name", f.name).put("kind", f.kind.name)
                    .put("length", f.length).put("position", f.position)
                    .put("openedAt", f.openedAt).put("starred", f.starred),
            )
        }
        return array.toString()
    }

    fun decode(text: String?): List<RecentFile> {
        if (text.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(text)
        } catch (_: Exception) {
            return emptyList()
        }
        val out = ArrayList<RecentFile>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val kind = FileKind.entries.firstOrNull { it.name == o.optString("kind") } ?: continue
            val uri = o.optString("uri")
            if (uri.isEmpty()) continue
            out += RecentFile(
                uri = uri,
                name = o.optString("name"),
                kind = kind,
                length = o.optInt("length", 0).coerceAtLeast(0),
                position = o.optInt("position", 0).coerceAtLeast(0),
                openedAt = o.optLong("openedAt", 0),
                starred = o.optBoolean("starred", false),
            )
        }
        return out
    }
}

/** The user's folders and tags, kept on this device. */
interface LibraryStore {
    val library: StateFlow<Library>
    fun update(transform: (Library) -> Library)
}

class PrefsLibraryStore(private val prefs: SharedPreferences) : LibraryStore {
    private val state = MutableStateFlow(LibraryCodec.decode(prefs.getString(KEY, null)))
    override val library: StateFlow<Library> = state.asStateFlow()

    @Synchronized
    override fun update(transform: (Library) -> Library) {
        val next = transform(state.value)
        if (next == state.value) return
        prefs.edit().putString(KEY, LibraryCodec.encode(next)).apply()
        state.value = next
    }

    private companion object {
        const val KEY = "folders_tags"
    }
}

/** Folders and tags as JSON text. Whatever it cannot read, or that points at nothing, is dropped. */
object LibraryCodec {
    fun encode(library: Library): String {
        fun labels(items: List<Triple<String, String, Int>>) = JSONArray().also { array ->
            items.forEach { (id, name, color) -> array.put(JSONObject().put("id", id).put("name", name).put("color", color)) }
        }
        val folderOf = JSONObject()
        library.folderOf.forEach { (uri, id) -> folderOf.put(uri, id) }
        val tagsOf = JSONObject()
        library.tagsOf.forEach { (uri, ids) -> tagsOf.put(uri, JSONArray(ids.sorted())) }
        return JSONObject()
            .put("folders", labels(library.folders.map { Triple(it.id, it.name, it.color) }))
            .put("tags", labels(library.tags.map { Triple(it.id, it.name, it.color) }))
            .put("folderOf", folderOf).put("tagsOf", tagsOf).toString()
    }

    fun decode(text: String?): Library {
        if (text.isNullOrBlank()) return Library()
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return Library()
        }
        var library = Library()
        labels(root.optJSONArray("folders")).forEach { (id, name, color) -> library = library.withFolder(id, name, color) }
        labels(root.optJSONArray("tags")).forEach { (id, name, color) -> library = library.withTag(id, name, color) }
        root.optJSONObject("folderOf")?.let { map ->
            for (uri in map.keys()) library = library.moved(uri, map.optString(uri).ifEmpty { null } ?: continue)
        }
        root.optJSONObject("tagsOf")?.let { map ->
            for (uri in map.keys()) {
                val ids = map.optJSONArray(uri) ?: continue
                for (i in 0 until ids.length()) {
                    val id = ids.optString(i)
                    if (id !in library.tagsOf[uri].orEmpty()) library = library.tagToggled(uri, id)
                }
            }
        }
        return library
    }

    private fun labels(array: JSONArray?): List<Triple<String, String, Int>> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            Triple(o.optString("id"), o.optString("name"), LabelColors.valid(o.optInt("color", LabelColors.DEFAULT)))
        }
    }
}
