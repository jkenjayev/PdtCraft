package uz.bellissimo.pdfcraft.data.notion

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uz.bellissimo.pdfcraft.data.ReadingLogStore
import uz.bellissimo.pdfcraft.domain.Notion
import uz.bellissimo.pdfcraft.domain.NotionRow
import uz.bellissimo.pdfcraft.data.SettingsStore
import uz.bellissimo.pdfcraft.domain.NotionPage
import uz.bellissimo.pdfcraft.domain.NotionSchedule
import uz.bellissimo.pdfcraft.domain.SettingsMove
import uz.bellissimo.pdfcraft.domain.SharedSettings
import uz.bellissimo.pdfcraft.domain.ReadingLog
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps the Notion key; [SecretStore] encrypts it with a key that never leaves the phone. */
interface NotionKeyStore {
    fun read(): String?
    fun write(key: String?)
}

/**
 * The integration key, encrypted with an AES key held in the Android Keystore (hardware-backed
 * where the phone has it). Only the encrypted text is in app storage, which is excluded from backup.
 */
class SecretStore(private val prefs: SharedPreferences) : NotionKeyStore {
    override fun read(): String? {
        val stored = prefs.getString(KEY, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
        } catch (_: Exception) {
            null
        }
    }

    override fun write(key: String?) {
        if (key == null) {
            prefs.edit().remove(KEY).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val sealed = cipher.iv + cipher.doFinal(key.toByteArray())
        prefs.edit().putString(KEY, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEY = "notion_key"
        const val ALIAS = "pdfcraft_notion"
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/** What the Notion screen shows. */
data class NotionState(
    val connected: Boolean = false,
    /** The page the tables live in; null until one is chosen. */
    val page: NotionPage? = null,
    /** Rows of the goals table, shown as a table; null until read. */
    val rows: List<NotionRow>? = null,
    val busy: Boolean = false,
    val message: NotionMessage? = null,
    /** When the last sync finished, in milliseconds, or 0. */
    val lastSync: Long = 0,
    val syncAfterSession: Boolean = true,
    val schedule: NotionSchedule = NotionSchedule.HOURLY,
)

enum class NotionMessage { BAD_KEY, NO_ACCESS, BUSY, OFFLINE, FAILED, SYNCED, IMPORTED, NO_NUMBER, BAD_PAGE }

/** Starts or stops the background check; WorkManager in the app, a fake in tests. */
fun interface NotionScheduler {
    fun apply(schedule: NotionSchedule)
}

/**
 * Connects the app with one Notion page shared with the user's integration. Inside it the app
 * keeps three tables, made when missing: reading totals per day (written), goals (read; chosen
 * rows become goals) and shared settings (one row per profile: theme, mode, language). Only day
 * totals and those settings are sent; no file names or document text.
 */
class NotionSync(
    private val prefs: SharedPreferences,
    private val keys: NotionKeyStore,
    private val readingLog: ReadingLogStore,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    private val today: () -> Long,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { java.util.UUID.randomUUID().toString() },
    private val api: (String) -> NotionApi = { key -> NotionApi(UrlTransport(key)) },
    private val scheduler: NotionScheduler = NotionScheduler { },
) {
    private val state = MutableStateFlow(
        NotionState(
            connected = keys.read() != null,
            page = prefs.getString(PAGE_ID, null)?.let { NotionPage(it, prefs.getString(PAGE_TITLE, null).orEmpty(), prefs.getString(PAGE_URL, null).orEmpty()) },
            lastSync = prefs.getLong(LAST_SYNC, 0),
            syncAfterSession = prefs.getBoolean(AFTER_SESSION, true),
            schedule = NotionSchedule.of(prefs.getString(SCHEDULE, null)),
        ),
    )
    val notion: StateFlow<NotionState> = state.asStateFlow()
    private val lock = Mutex()

    /** Whether there is a key and a page, so a sync has somewhere to go. */
    val ready: Boolean get() = state.value.connected && state.value.page != null

    /**
     * Checks [key] (or the saved one when blank) against the page in [pageLink], makes the app's
     * tables inside the page when missing, keeps both and syncs.
     */
    fun connect(key: String, pageLink: String) = launch {
        val pageId = Notion.idFrom(pageLink)
        if (pageId == null) {
            state.update { it.copy(message = NotionMessage.BAD_PAGE) }
            return@launch
        }
        val clean = key.trim().ifEmpty { keys.read().orEmpty() }
        if (clean.isEmpty()) throw NotionException.BadKey()
        val notion = api(clean)
        val page = notion.page(pageId)
        val tables = ensureTables(notion, page.id)
        keys.write(clean)
        prefs.edit()
            .putString(PAGE_ID, page.id).putString(PAGE_TITLE, page.title).putString(PAGE_URL, page.url)
            .putString(READING_TABLE, tables.reading).putString(GOALS_TABLE, tables.goals).putString(SETTINGS_TABLE, tables.settings)
            .remove(SETTINGS_ROW)
            .apply()
        state.update { it.copy(connected = true, page = page) }
        scheduler.apply(state.value.schedule)
        syncWith(notion)
    }

    fun refreshGoals() = withKey { notion -> table(GOALS_TABLE)?.let { id -> state.update { it.copy(rows = notion.rows(id)) } } }

    /**
     * Makes the rows [rowIds] goals. A row already taken earlier updates its goal (target,
     * period, name) instead of adding a second one.
     */
    fun importGoals(rowIds: Set<String>) {
        val rows = state.value.rows.orEmpty().filter { it.id in rowIds }
        val drafts = rows.mapNotNull(Notion::goalFrom)
        readingLog.update { log -> merge(log, drafts) }
        state.update { it.copy(message = if (drafts.size < rows.size) NotionMessage.NO_NUMBER else NotionMessage.IMPORTED) }
    }

    /** Sync now, from the Notion card. */
    fun sync() = withKey { notion ->
        syncWith(notion)
        state.update { it.copy(message = NotionMessage.SYNCED) }
    }

    /**
     * For the background job: one quiet sync. Returns false when it should be tried again later
     * (offline or Notion busy); true when done or when there is nothing to do.
     */
    suspend fun syncInBackground(): Boolean {
        val key = keys.read() ?: return true
        if (state.value.page == null) return true
        return when (guarded(wait = true) { syncWith(api(key)) }) {
            NotionMessage.OFFLINE, NotionMessage.BUSY -> false
            else -> true
        }
    }

    /** Called when a file is closed: syncs when that is switched on. Quiet when it fails. */
    fun sessionEnded() {
        if (ready && state.value.syncAfterSession) withKey(::syncWith)
    }

    /** Syncs when the app comes back and the last sync is older than [AUTO_SYNC_MS]. */
    fun syncIfDue() {
        if (!ready || state.value.busy || now() - state.value.lastSync < AUTO_SYNC_MS) return
        withKey(::syncWith)
    }

    fun setSyncAfterSession(on: Boolean) {
        prefs.edit().putBoolean(AFTER_SESSION, on).apply()
        state.update { it.copy(syncAfterSession = on) }
    }

    fun setSchedule(schedule: NotionSchedule) {
        prefs.edit().putString(SCHEDULE, schedule.name).apply()
        state.update { it.copy(schedule = schedule) }
        if (ready) scheduler.apply(schedule)
    }

    /** Re-applies the background schedule at app start (keeps a job already planned). */
    fun restoreSchedule() {
        scheduler.apply(if (ready) state.value.schedule else NotionSchedule.OFF)
    }

    fun disconnect() {
        keys.write(null)
        prefs.edit().clear().apply()
        scheduler.apply(NotionSchedule.OFF)
        state.value = NotionState()
    }

    fun clearMessage() = state.update { it.copy(message = null) }

    private data class Tables(val reading: String, val goals: String, val settings: String)

    /** Finds the app's three tables in the page by title, making the missing ones and adding missing columns. */
    private fun ensureTables(notion: NotionApi, pageId: String): Tables {
        val present = notion.tablesIn(pageId)
        fun ensure(title: String, columns: Map<String, String>): String {
            val found = present.firstOrNull { it.title.trim().equals(title, ignoreCase = true) }
            return if (found != null) {
                notion.addColumns(found.id, columns - NotionApi.TITLE_COLUMN)
                found.id
            } else {
                notion.createTable(pageId, title, columns).id
            }
        }
        return Tables(
            ensure(Notion.TABLE_READING, NotionApi.READING_COLUMNS),
            ensure(Notion.TABLE_GOALS, NotionApi.GOALS_COLUMNS),
            ensure(Notion.TABLE_SETTINGS, NotionApi.SETTINGS_COLUMNS),
        )
    }

    /** One sync: days out, goals in, shared settings either way. */
    private fun syncWith(notion: NotionApi) {
        table(READING_TABLE)?.let { id ->
            val columns = notion.prepareTracking(id)
            for (day in Notion.trackingDays(readingLog.log.value, today())) notion.writeDay(id, columns, day)
        }
        table(GOALS_TABLE)?.let { id ->
            val rows = notion.rows(id)
            val linked = readingLog.log.value.goals.mapNotNull { it.notionId }.toSet()
            readingLog.update { log -> merge(log, rows.filter { it.id in linked }.mapNotNull(Notion::goalFrom)) }
            state.update { it.copy(rows = rows) }
        }
        table(SETTINGS_TABLE)?.let { id -> syncSettings(notion, id) }
        val at = now()
        prefs.edit().putLong(LAST_SYNC, at).apply()
        state.update { it.copy(lastSync = at) }
    }

    /** The profile's row: newer settings win, in either direction. The row is named after the profile. */
    private fun syncSettings(notion: NotionApi, tableId: String) {
        val current = settings.settings.value
        val title = Notion.profileRow(current.profileName)
        val rows = notion.rows(tableId)
        val savedId = prefs.getString(SETTINGS_ROW, null)
        val row = rows.firstOrNull { it.id == savedId } ?: rows.firstOrNull { it.title.trim().equals(title, ignoreCase = true) }
        val local = SharedSettings(current.appTheme, current.appMode, current.language, current.sharedChangedAt)
        val remote = row?.let(Notion::settingsFrom)
        when (Notion.settingsMove(local, remote)) {
            SettingsMove.PULL -> remote?.let { r ->
                settings.update { it.copy(appTheme = r.theme, appMode = r.mode, language = r.language, sharedChangedAt = r.changedAt) }
            }
            SettingsMove.PUSH -> {
                val at = current.sharedChangedAt.takeIf { it > 0 } ?: now()
                val id = notion.writeSettingsRow(tableId, row?.id, title, Notion.settingsCells(local), at)
                prefs.edit().putString(SETTINGS_ROW, id).apply()
                return
            }
            SettingsMove.NONE -> Unit
        }
        // Keeps the row's name in step with the profile name.
        if (row != null && row.title.trim() != title) {
            notion.writeSettingsRow(tableId, row.id, title, Notion.settingsCells(remote ?: local), (remote ?: local).changedAt.takeIf { it > 0 } ?: now())
        }
        row?.id?.let { prefs.edit().putString(SETTINGS_ROW, it).apply() }
    }

    private fun merge(log: ReadingLog, drafts: List<uz.bellissimo.pdfcraft.domain.GoalDraft>): ReadingLog =
        drafts.fold(log) { current, draft ->
            val existing = current.goals.firstOrNull { it.notionId != null && it.notionId == draft.notionId }
            if (existing != null) {
                val updated = draft.toGoal(existing.id) ?: return@fold current
                current.copy(goals = current.goals.map { if (it.id == existing.id) updated else it })
            } else {
                draft.toGoal(newId())?.let(current::withGoal) ?: current
            }
        }

    private fun withKey(block: (NotionApi) -> Unit) {
        val key = keys.read()
        if (key == null) {
            state.update { it.copy(connected = false) }
            return
        }
        launch { block(api(key)) }
    }

    /** Runs [block] on [scope] (a background dispatcher), one call at a time, and reports failures. */
    private fun launch(block: () -> Unit) {
        if (lock.isLocked) return
        scope.launch { guarded(wait = false, block) }
    }

    private suspend fun guarded(wait: Boolean, block: () -> Unit): NotionMessage? {
        if (!wait && !lock.tryLock()) return null
        if (wait) lock.lock()
        try {
            state.update { it.copy(busy = true, message = null) }
            val message = try {
                block()
                null
            } catch (e: NotionException) {
                when (e) {
                    is NotionException.BadKey -> NotionMessage.BAD_KEY
                    is NotionException.NoAccess -> NotionMessage.NO_ACCESS
                    is NotionException.Busy -> NotionMessage.BUSY
                    is NotionException.Offline -> NotionMessage.OFFLINE
                    is NotionException.Failed -> NotionMessage.FAILED
                }
            }
            state.update { it.copy(busy = false, message = message ?: it.message) }
            return message
        } finally {
            lock.unlock()
        }
    }

    private fun table(key: String): String? = prefs.getString(key, null)

    companion object {
        const val AUTO_SYNC_MS = 30 * 60 * 1000L
        private const val PAGE_ID = "page"
        private const val PAGE_TITLE = "page_title"
        private const val PAGE_URL = "page_url"
        private const val READING_TABLE = "reading_table"
        private const val GOALS_TABLE = "goals_table"
        private const val SETTINGS_TABLE = "settings_table"
        private const val SETTINGS_ROW = "settings_row"
        private const val LAST_SYNC = "last_sync"
        private const val AFTER_SESSION = "after_session"
        private const val SCHEDULE = "schedule"
    }
}
