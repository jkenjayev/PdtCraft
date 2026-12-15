package uz.bellissimo.pdfcraft

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.ReadingLogCodec
import uz.bellissimo.pdfcraft.data.notion.NotionApi
import uz.bellissimo.pdfcraft.data.notion.NotionException
import uz.bellissimo.pdfcraft.data.notion.NotionKeyStore
import uz.bellissimo.pdfcraft.data.notion.NotionMessage
import uz.bellissimo.pdfcraft.data.notion.NotionResponse
import uz.bellissimo.pdfcraft.data.notion.NotionSync
import uz.bellissimo.pdfcraft.data.notion.NotionTransport
import uz.bellissimo.pdfcraft.domain.Goal
import uz.bellissimo.pdfcraft.domain.GoalKind
import uz.bellissimo.pdfcraft.domain.GoalMeasure
import uz.bellissimo.pdfcraft.domain.GoalPeriod
import uz.bellissimo.pdfcraft.domain.Notion
import uz.bellissimo.pdfcraft.domain.NotionCell
import uz.bellissimo.pdfcraft.domain.NotionRow
import uz.bellissimo.pdfcraft.domain.AppLanguage
import uz.bellissimo.pdfcraft.domain.AppMode
import uz.bellissimo.pdfcraft.domain.AppTheme
import uz.bellissimo.pdfcraft.domain.NotionSchedule
import uz.bellissimo.pdfcraft.domain.SettingsMove
import uz.bellissimo.pdfcraft.domain.SharedSettings
import uz.bellissimo.pdfcraft.domain.ReadingLog
import java.io.IOException
import java.time.LocalDate

class NotionTest {

    private fun row(title: String, vararg cells: Pair<String, NotionCell>) = NotionRow("r-$title", title, linkedMapOf("Name" to NotionCell(title), *cells))

    @Test fun `a pages column makes a daily page goal named after the row`() {
        val draft = Notion.goalFrom(row("Read Dune", "Pages" to NotionCell("30", 30.0)))!!
        assertEquals(GoalKind.PAGES, draft.kind)
        assertEquals(30, draft.target)
        assertEquals(GoalPeriod.DAILY, draft.period)
        assertEquals("Read Dune", draft.title)
        assertEquals("r-Read Dune", draft.notionId)
    }

    @Test fun `minutes make a time goal and hours are turned into minutes`() {
        assertEquals(GoalMeasure.TIME, Notion.goalFrom(row("Study", "Minutes" to NotionCell("45", 45.0)))!!.measure)
        assertEquals(45, Notion.goalFrom(row("Study", "Minutes" to NotionCell("45", 45.0)))!!.target)
        assertEquals(90, Notion.goalFrom(row("Study", "Hours" to NotionCell("1.5", 1.5)))!!.target)
    }

    @Test fun `a target column wins over other numbers and week makes it weekly`() {
        val draft = Notion.goalFrom(row("Books", "Priority" to NotionCell("1", 1.0), "Target pages" to NotionCell("200", 200.0), "Period" to NotionCell("Weekly")))!!
        assertEquals(200, draft.target)
        assertEquals(GoalPeriod.WEEKLY, draft.period)
    }

    @Test fun `a row without a positive number is not a goal`() {
        assertNull(Notion.goalFrom(row("Someday", "Notes" to NotionCell("later"))))
        assertNull(Notion.goalFrom(row("Zero", "Pages" to NotionCell("0", 0.0))))
    }

    @Test fun `targets are kept inside the app's limits`() {
        assertEquals(5000, Notion.goalFrom(row("Huge", "Pages" to NotionCell("99999", 99999.0)))!!.target)
    }

    @Test fun `tracking days are the last seven, newest first, as whole minutes`() {
        val today = LocalDate.of(2026, 12, 15).toEpochDay()
        val log = ReadingLog().recorded(today, pages = 12, readingSec = 600, appSec = 1500).recorded(today - 2, pages = 3)
        val days = Notion.trackingDays(log, today)
        assertEquals(7, days.size)
        assertEquals(LocalDate.of(2026, 12, 15), days[0].date)
        assertEquals(12, days[0].pages)
        assertEquals(10, days[0].readingMinutes)
        assertEquals(25, days[0].appMinutes)
        assertEquals(3, days[2].pages)
        assertEquals(0, days[1].pages)
    }

    @Test fun `ids are read from links with or without dashes`() {
        assertEquals("1a2b3c4d5e6f708192a3b4c5d6e7f809", Notion.idFrom("https://www.notion.so/team/Goals-1a2b3c4d5e6f708192a3b4c5d6e7f809?v=0123456789abcdef0123456789abcdef"))
        assertEquals("1a2b3c4d5e6f708192a3b4c5d6e7f809", Notion.idFrom("1a2b3c4d-5e6f-7081-92a3-b4c5d6e7f809"))
        assertNull(Notion.idFrom("not a link"))
    }

    @Test fun `goal names and Notion links survive saving`() {
        val goal = Goal("g", GoalKind.PAGES, GoalMeasure.PAGES, 20, GoalPeriod.DAILY, title = "Read Dune", notionId = "r1")
        val back = ReadingLogCodec.decode(ReadingLogCodec.encode(ReadingLog(goals = listOf(goal)))).goals.single()
        assertEquals(goal, back)
    }
}

/** Answers Notion calls from a script and records what was sent. */
private class ScriptedTransport(private val answer: (String, String, String?) -> NotionResponse) : NotionTransport {
    val sent = ArrayList<Triple<String, String, String?>>()
    override fun send(method: String, path: String, body: String?): NotionResponse {
        sent += Triple(method, path, body)
        return answer(method, path, body)
    }
}

private val PAGE_JSON = """
{"object":"list","has_more":false,"results":[{"id":"row-1","properties":{
  "Name":{"type":"title","title":[{"plain_text":"Read "},{"plain_text":"Dune"}]},
  "Pages":{"type":"number","number":30},
  "Period":{"type":"select","select":{"name":"Weekly"}},
  "Owner":{"type":"people","people":[{"name":"Someone"}]},
  "Contact":{"type":"email","email":"someone@example.com"},
  "Phone":{"type":"phone_number","phone_number":"+998XXXXXXXXX"},
  "Done":{"type":"checkbox","checkbox":true}
}}]}
""".trimIndent()

class NotionApiTest {

    @Test fun `rows keep text, numbers and choices but never people, emails or phones`() {
        val api = NotionApi(ScriptedTransport { _, _, _ -> NotionResponse(200, PAGE_JSON) })
        val row = api.rows("table").single()
        assertEquals("Read Dune", row.title)
        assertEquals(30.0, row.cells["Pages"]!!.number!!, 0.0)
        assertEquals("Weekly", row.cells["Period"]!!.text)
        assertEquals("✓", row.cells["Done"]!!.text)
        assertFalse(row.cells.containsKey("Owner"))
        assertFalse(row.cells.containsKey("Contact"))
        assertFalse(row.cells.containsKey("Phone"))
        assertEquals("Name", row.cells.keys.first())
    }

    @Test fun `rows follow the next page cursor`() {
        val transport = ScriptedTransport { _, _, body ->
            val second = body!!.contains("start_cursor")
            NotionResponse(200, """{"has_more":${!second},"next_cursor":${if (second) "null" else "\"c2\""},"results":[{"id":"${if (second) "b" else "a"}","properties":{}}]}""")
        }
        assertEquals(listOf("a", "b"), NotionApi(transport).rows("t").map { it.id })
        assertEquals(2, transport.sent.size)
    }

    @Test fun `answers are turned into errors the user can act on`() {
        fun failing(code: Int) = NotionApi(ScriptedTransport { _, _, _ -> NotionResponse(code, "{}") })
        assertTrue(runCatching { failing(401).tables() }.exceptionOrNull() is NotionException.BadKey)
        assertTrue(runCatching { failing(404).tables() }.exceptionOrNull() is NotionException.NoAccess)
        assertTrue(runCatching { failing(429).tables() }.exceptionOrNull() is NotionException.Busy)
        assertTrue(runCatching { failing(500).tables() }.exceptionOrNull() is NotionException.Failed)
        val offline = NotionApi { _, _, _ -> throw IOException("down") }
        assertTrue(runCatching { offline.tables() }.exceptionOrNull() is NotionException.Offline)
    }

    @Test fun `preparing a tracking table adds only the missing columns`() {
        val transport = ScriptedTransport { method, _, _ ->
            if (method == "GET") NotionResponse(200, """{"properties":{"Day":{"type":"title"},"Pages":{"type":"number"}}}""") else NotionResponse(200, "{}")
        }
        val columns = NotionApi(transport).prepareTracking("t")
        assertEquals("Day", columns.title)
        val patch = JSONObject(transport.sent.single { it.first == "PATCH" }.third!!).getJSONObject("properties")
        assertEquals(setOf(Notion.COLUMN_DATE, Notion.COLUMN_READING, Notion.COLUMN_APP), patch.keys().asSequence().toSet())
    }

    @Test fun `a day updates its row when the date is there and adds one when not`() {
        var found = true
        val transport = ScriptedTransport { _, path, _ ->
            if (path.endsWith("/query")) NotionResponse(200, if (found) """{"results":[{"id":"p1"}]}""" else """{"results":[]}""") else NotionResponse(200, "{}")
        }
        val api = NotionApi(transport)
        val day = uz.bellissimo.pdfcraft.domain.TrackingDay(LocalDate.of(2026, 12, 15), 12, 10, 25)
        api.writeDay("t", uz.bellissimo.pdfcraft.data.notion.TrackingColumns("Name"), day)
        assertEquals("PATCH" to "pages/p1", transport.sent.last().let { it.first to it.second })
        found = false
        api.writeDay("t", uz.bellissimo.pdfcraft.data.notion.TrackingColumns("Name"), day)
        val created = transport.sent.last()
        assertEquals("POST" to "pages", created.first to created.second)
        val props = JSONObject(created.third!!).getJSONObject("properties")
        assertEquals(12, props.getJSONObject(Notion.COLUMN_PAGES).getInt("number"))
        assertEquals("2026-12-15", props.getJSONObject(Notion.COLUMN_DATE).getJSONObject("date").getString("start"))
    }
}

private class MemoryKeys(var key: String? = null) : NotionKeyStore {
    override fun read() = key
    override fun write(key: String?) { this.key = key }
}

/**
 * A small Notion stand-in: one page holding [tables]; tables made through the API are added to
 * it; each table answers queries with [rows] for its id.
 */
private class FakeNotion {
    val tables = LinkedHashMap<String, String>()
    val rows = HashMap<String, String>()
    var status = 200
    var offline = false
    val sent = ArrayList<Triple<String, String, String?>>()

    fun answer(method: String, path: String, body: String?): NotionResponse {
        sent += Triple(method, path, body)
        if (offline) throw IOException("offline")
        if (status != 200) return NotionResponse(status, "{}")
        return when {
            method == "GET" && path.startsWith("pages/") -> NotionResponse(200, """{"id":"$PAGE","url":"https://www.notion.so/Reading-$PAGE","properties":{"title":{"type":"title","title":[{"plain_text":"Reading"}]}}}""")
            method == "GET" && path.startsWith("blocks/") -> {
                val list = tables.entries.joinToString(",") { (id, title) -> """{"id":"$id","type":"child_database","child_database":{"title":"$title"}}""" }
                NotionResponse(200, """{"results":[$list],"has_more":false}""")
            }
            method == "POST" && path == "databases" -> {
                val title = JSONObject(body!!).getJSONArray("title").getJSONObject(0).getJSONObject("text").getString("content")
                val id = "db-${tables.size + 1}"
                tables[id] = title
                NotionResponse(200, """{"id":"$id"}""")
            }
            method == "GET" && path.startsWith("databases/") -> NotionResponse(200, """{"properties":{"Name":{"type":"title"}}}""")
            path.endsWith("/query") -> NotionResponse(200, rows[path.removePrefix("databases/").removeSuffix("/query")] ?: """{"results":[]}""")
            method == "POST" && path == "pages" -> NotionResponse(200, """{"id":"new-row"}""")
            else -> NotionResponse(200, "{}")
        }
    }

    fun idOf(title: String) = tables.entries.first { it.value == title }.key

    companion object {
        const val PAGE = "0123456789abcdef0123456789abcdef"
        const val LINK = "https://www.notion.so/Reading-$PAGE?pvs=4"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotionSyncTest {
    private val log = FakeReadingLogStore()
    private val keys = MemoryKeys()
    private val prefs = MemoryPrefs()
    private val settings = MemorySettings()
    private val notion = FakeNotion()
    private val schedules = ArrayList<NotionSchedule>()
    private var ids = 0

    private fun sync(now: Long = 0) = NotionSync(
        prefs, keys, log, settings, TestScope(UnconfinedTestDispatcher()), today = { 20000L }, now = { now }, newId = { "g${ids++}" },
        api = { NotionApi(notion::answer) }, scheduler = { schedules += it },
    )

    private fun connected(now: Long = 0): NotionSync {
        keys.key = "k"
        val sync = sync(now)
        sync.connect("", FakeNotion.LINK)
        notion.sent.clear()
        return sync
    }

    @Test fun `a key is kept only when Notion accepts it`() {
        notion.status = 401
        val bad = sync()
        bad.connect("  secret_bad  ", FakeNotion.LINK)
        assertNull(keys.key)
        assertEquals(NotionMessage.BAD_KEY, bad.notion.value.message)

        notion.status = 200
        val good = sync()
        good.connect("  secret_good  ", FakeNotion.LINK)
        assertEquals("secret_good", keys.key)
        assertEquals("Reading", good.notion.value.page?.title)
        assertTrue(good.ready)
    }

    @Test fun `a link without a page id is refused before anything is sent`() {
        val sync = sync()
        sync.connect("secret_key_long_enough", "https://example.com/nothing")
        assertEquals(NotionMessage.BAD_PAGE, sync.notion.value.message)
        assertTrue(notion.sent.isEmpty())
        assertNull(keys.key)
    }

    @Test fun `connecting makes the missing tables in the page and reuses the ones there`() {
        notion.tables["old-goals"] = Notion.TABLE_GOALS
        keys.key = "saved"
        sync().connect("", FakeNotion.LINK)
        assertEquals("saved", keys.key)
        val made = notion.sent.filter { it.first == "POST" && it.second == "databases" }.map { JSONObject(it.third!!).getJSONArray("title").getJSONObject(0).getJSONObject("text").getString("content") }
        assertEquals(listOf(Notion.TABLE_READING, Notion.TABLE_SETTINGS), made)
        assertTrue(made.none { it == Notion.TABLE_GOALS })
        assertEquals(FakeNotion.PAGE, JSONObject(notion.sent.first { it.second == "databases" }.third!!).getJSONObject("parent").getString("page_id"))
        assertEquals(listOf(NotionSchedule.HOURLY), schedules)
    }

    @Test fun `goals come from the goals table, once, and a second import updates them`() {
        notion.tables["goals"] = Notion.TABLE_GOALS
        notion.rows["goals"] = PAGE_JSON
        val sync = connected()
        sync.importGoals(setOf("row-1"))
        sync.importGoals(setOf("row-1"))
        val goal = log.log.value.goals.single()
        assertEquals("Read Dune", goal.title)
        assertEquals(30, goal.target)
        assertEquals(GoalPeriod.WEEKLY, goal.period)
        assertEquals("row-1", goal.notionId)
        assertEquals(NotionMessage.IMPORTED, sync.notion.value.message)
    }

    @Test fun `syncing writes seven days, no file names, and remembers when`() {
        log.update { it.recorded(20000L, pages = 4) }
        val sync = connected(now = 1_000)
        sync.sync()
        val reading = notion.idOf(Notion.TABLE_READING)
        assertEquals(7, notion.sent.count { it.first == "POST" && it.second == "pages" && it.third!!.contains(reading) })
        assertTrue(notion.sent.none { it.third?.contains("uri") == true })
        assertEquals(1_000L, sync.notion.value.lastSync)
        assertEquals(NotionMessage.SYNCED, sync.notion.value.message)
    }

    @Test fun `automatic sync waits half an hour between runs`() {
        connected(now = 0)
        sync(now = NotionSync.AUTO_SYNC_MS - 1).syncIfDue()
        assertTrue(notion.sent.isEmpty())
        sync(now = NotionSync.AUTO_SYNC_MS).syncIfDue()
        assertTrue(notion.sent.isNotEmpty())
    }

    @Test fun `closing a file syncs only when that is switched on`() {
        val sync = connected()
        sync.setSyncAfterSession(false)
        sync.sessionEnded()
        assertTrue(notion.sent.isEmpty())
        sync.setSyncAfterSession(true)
        sync.sessionEnded()
        assertTrue(notion.sent.isNotEmpty())
    }

    @Test fun `newer settings in Notion are taken, newer settings here are written`() {
        val sync = connected()
        val table = notion.idOf(Notion.TABLE_SETTINGS)
        notion.rows[table] = """{"results":[{"id":"s1","properties":{
            "Name":{"type":"title","title":[{"plain_text":"PdfCraft"}]},
            "Theme":{"type":"select","select":{"name":"Graphite"}},
            "Mode":{"type":"select","select":{"name":"Dark"}},
            "Language":{"type":"select","select":{"name":"ru"}},
            "Updated":{"type":"date","date":{"start":"2026-12-15T10:00:00.000+00:00"}}}}]}"""
        sync.sync()
        assertEquals(AppTheme.GRAPHITE, settings.settings.value.appTheme)
        assertEquals(AppMode.DARK, settings.settings.value.mode())
        assertEquals(AppLanguage.RUSSIAN, settings.settings.value.language)

        notion.sent.clear()
        settings.update { it.copy(appTheme = AppTheme.FOREST, profileName = "Reader", sharedChangedAt = it.sharedChangedAt + 60_000) }
        sync.sync()
        val write = notion.sent.single { it.first == "PATCH" && it.second == "pages/s1" }
        val props = JSONObject(write.third!!).getJSONObject("properties")
        assertEquals("Forest", props.getJSONObject("Theme").getJSONObject("select").getString("name"))
        assertEquals("Reader", props.getJSONObject("Name").getJSONArray("title").getJSONObject(0).getJSONObject("text").getString("content"))
    }

    @Test fun `background sync asks to retry when offline`() = kotlinx.coroutines.test.runTest {
        val sync = connected()
        notion.offline = true
        assertFalse(sync.syncInBackground())
        notion.offline = false
        assertTrue(sync.syncInBackground())
    }

    @Test fun `disconnecting forgets the key, the page and the schedule`() {
        val sync = connected()
        sync.disconnect()
        assertNull(keys.key)
        assertNull(prefs.getString("page", null))
        assertFalse(sync.notion.value.connected)
        assertEquals(NotionSchedule.OFF, schedules.last())
    }

    private fun uz.bellissimo.pdfcraft.domain.Settings.mode() = appMode
}

class SharedSettingsTest {
    private val local = SharedSettings(AppTheme.OCEAN, AppMode.LIGHT, AppLanguage.ENGLISH, 2_000)

    @Test fun `the newer side wins, equal values move nothing`() {
        assertEquals(SettingsMove.PUSH, Notion.settingsMove(local, null))
        assertEquals(SettingsMove.PULL, Notion.settingsMove(local, local.copy(theme = AppTheme.ROSE, changedAt = 3_000)))
        assertEquals(SettingsMove.PUSH, Notion.settingsMove(local, local.copy(theme = AppTheme.ROSE, changedAt = 1_000)))
        assertEquals(SettingsMove.NONE, Notion.settingsMove(local, local.copy(changedAt = 9_000)))
        assertEquals(SettingsMove.NONE, Notion.settingsMove(local, local.copy(theme = AppTheme.ROSE)))
    }

    @Test fun `rows are read leniently and written as labels`() {
        val row = NotionRow("r", "Me", mapOf(
            Notion.COLUMN_THEME to NotionCell("sunset"), Notion.COLUMN_MODE to NotionCell("Nonsense"),
            Notion.COLUMN_LANGUAGE to NotionCell("system"), Notion.COLUMN_UPDATED to NotionCell("2026-12-15"),
        ))
        val read = Notion.settingsFrom(row)
        assertEquals(AppTheme.SUNSET, read.theme)
        assertEquals(AppMode.LIGHT, read.mode)
        assertEquals(AppLanguage.SYSTEM, read.language)
        assertEquals(0L, read.changedAt)
        assertEquals(mapOf("Theme" to "Ocean", "Mode" to "Light", "Language" to "en"), Notion.settingsCells(local))
        assertEquals(1_765_792_800_000L, Notion.parseInstant("2025-12-15T10:00:00.000+00:00"))
        assertEquals("PdfCraft", Notion.profileRow("  "))
    }

    @Test fun `changing a shared setting records when, a value from Notion keeps its own time`() {
        var clock = 5_000L
        val store = uz.bellissimo.pdfcraft.data.PrefsSettingsStore(MemoryPrefs()) { clock }
        store.update { it.copy(appTheme = AppTheme.AURORA) }
        assertEquals(5_000L, store.settings.value.sharedChangedAt)
        clock = 6_000
        store.update { it.copy(keepScreenOn = true) }
        assertEquals(5_000L, store.settings.value.sharedChangedAt)
        store.update { it.copy(appMode = AppMode.DARK, sharedChangedAt = 4_000) }
        assertEquals(4_000L, store.settings.value.sharedChangedAt)
        store.update { it.copy(profileName = "  A\u0000name  ") }
        assertEquals("Aname", store.settings.value.profileName)
    }
}
