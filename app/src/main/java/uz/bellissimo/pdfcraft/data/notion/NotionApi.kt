package uz.bellissimo.pdfcraft.data.notion

import org.json.JSONArray
import org.json.JSONObject
import uz.bellissimo.pdfcraft.domain.Notion
import uz.bellissimo.pdfcraft.domain.NotionCell
import uz.bellissimo.pdfcraft.domain.NotionPage
import uz.bellissimo.pdfcraft.domain.NotionRow
import uz.bellissimo.pdfcraft.domain.NotionTable
import uz.bellissimo.pdfcraft.domain.TrackingDay
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Why a Notion call failed, in terms the user can act on. The key never appears in one. */
sealed class NotionException(message: String) : Exception(message) {
    /** The key is wrong or was revoked. */
    class BadKey : NotionException("unauthorized")
    /** The table is not shared with the integration, or no longer exists. */
    class NoAccess : NotionException("no access")
    /** Notion asks to slow down. */
    class Busy : NotionException("rate limited")
    /** No connection, or Notion did not answer in time. */
    class Offline(cause: Throwable) : NotionException("offline") { init { initCause(cause) } }
    class Failed(code: Int) : NotionException("http $code")
}

/** One HTTP answer: status code and body text. */
data class NotionResponse(val code: Int, val body: String)

/** Sends one request to the Notion API; replaced by a fake in tests. */
fun interface NotionTransport {
    /** [path] starts after "/v1/"; [body] is JSON or null. Throws [IOException] when offline. */
    fun send(method: String, path: String, body: String?): NotionResponse
}

/** Talks to api.notion.com over HTTPS with the user's integration key. */
class UrlTransport(private val key: String) : NotionTransport {
    override fun send(method: String, path: String, body: String?): NotionResponse {
        val connection = URL("$BASE$path").openConnection() as HttpURLConnection
        try {
            // Android's HttpURLConnection (OkHttp inside) accepts PATCH, which Notion needs for updates.
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer $key")
            connection.setRequestProperty("Notion-Version", VERSION)
            connection.setRequestProperty("Content-Type", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input -> readLimited(input) }.orEmpty()
            return NotionResponse(code, text)
        } finally {
            connection.disconnect()
        }
    }

    /** Reads at most [MAX_BODY] bytes, so a huge answer cannot use up the phone's memory. */
    private fun readLimited(input: java.io.InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < MAX_BODY) {
            val n = input.read(buffer, 0, minOf(buffer.size, MAX_BODY - out.size()))
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private companion object {
        const val BASE = "https://api.notion.com/v1/"
        const val VERSION = "2022-06-28"
        const val TIMEOUT_MS = 20_000
        const val MAX_BODY = 8 * 1024 * 1024
    }
}

/** The column names of a tracking table once it is ready to be written. */
data class TrackingColumns(val title: String)

/**
 * The Notion calls the app makes: list the tables shared with the integration, read a goals table,
 * prepare a tracking table and write days into it. Blocking: call from a background thread.
 */
class NotionApi(private val transport: NotionTransport) {

    fun tables(): List<NotionTable> {
        val body = JSONObject().put("filter", JSONObject().put("property", "object").put("value", "database")).put("page_size", 100)
        val results = call("POST", "search", body).optJSONArray("results") ?: JSONArray()
        return (0 until results.length()).mapNotNull { i ->
            val table = results.optJSONObject(i) ?: return@mapNotNull null
            NotionTable(table.optString("id").ifEmpty { return@mapNotNull null }, plain(table.optJSONArray("title")).ifEmpty { UNTITLED })
        }
    }

    /** The page [pageId]: its title and link. Fails with [NotionException.NoAccess] when not shared with the integration. */
    fun page(pageId: String): NotionPage {
        val page = call("GET", "pages/$pageId", null)
        val properties = page.optJSONObject("properties") ?: JSONObject()
        val title = properties.keys().asSequence().mapNotNull { properties.optJSONObject(it) }.firstOrNull { it.optString("type") == "title" }
            ?.let { plain(it.optJSONArray("title")) }.orEmpty()
        return NotionPage(page.optString("id").ifEmpty { pageId }, title.ifEmpty { UNTITLED }.take(Notion.MAX_TEXT), page.optString("url"))
    }

    /** The tables placed directly inside [pageId], by title. */
    fun tablesIn(pageId: String): List<NotionTable> {
        val found = ArrayList<NotionTable>()
        var cursor: String? = null
        var pages = 0
        do {
            val query = "blocks/$pageId/children?page_size=100" + (cursor?.let { "&start_cursor=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
            val answer = call("GET", query, null)
            val results = answer.optJSONArray("results") ?: JSONArray()
            for (i in 0 until results.length()) {
                val block = results.optJSONObject(i) ?: continue
                if (block.optString("type") != "child_database" || block.optBoolean("archived")) continue
                found += NotionTable(block.optString("id"), block.optJSONObject("child_database")?.optString("title").orEmpty())
            }
            cursor = answer.optString("next_cursor").takeIf { answer.optBoolean("has_more") && it.isNotEmpty() && it != "null" }
        } while (cursor != null && ++pages < MAX_CHILD_PAGES)
        return found
    }

    /** Makes a table titled [title] inside [pageId] with [columns] (name to Notion type) and returns it. */
    fun createTable(pageId: String, title: String, columns: Map<String, String>): NotionTable {
        val properties = JSONObject()
        for ((name, type) in columns) properties.put(name, JSONObject().put(type, JSONObject()))
        val body = JSONObject()
            .put("parent", JSONObject().put("type", "page_id").put("page_id", pageId))
            .put("title", JSONArray().put(JSONObject().put("type", "text").put("text", JSONObject().put("content", title))))
            .put("properties", properties)
        val made = call("POST", "databases", body)
        return NotionTable(made.optString("id"), title)
    }

    /** Adds [columns] that [tableId] lacks (or has with another type under the same name it cannot use). */
    fun addColumns(tableId: String, columns: Map<String, String>) {
        val properties = call("GET", "databases/$tableId", null).optJSONObject("properties") ?: JSONObject()
        val missing = JSONObject()
        for ((name, type) in columns) if (properties.optJSONObject(name) == null) missing.put(name, JSONObject().put(type, JSONObject()))
        if (missing.length() > 0) call("PATCH", "databases/$tableId", JSONObject().put("properties", missing))
    }

    /**
     * Writes one settings row: [title] in the title column, [selects] as select values and [updatedAt]
     * as the Updated time. Updates [rowId] when given, else adds a row. Returns the row's id.
     */
    fun writeSettingsRow(tableId: String, rowId: String?, title: String, selects: Map<String, String>, updatedAt: Long): String {
        val properties = JSONObject()
            .put(TITLE_COLUMN, JSONObject().put("title", JSONArray().put(JSONObject().put("text", JSONObject().put("content", title)))))
            .put(Notion.COLUMN_UPDATED, JSONObject().put("date", JSONObject().put("start", java.time.Instant.ofEpochMilli(updatedAt).toString())))
        for ((name, value) in selects) properties.put(name, JSONObject().put("select", JSONObject().put("name", value.take(Notion.MAX_TEXT))))
        return if (rowId != null) {
            call("PATCH", "pages/$rowId", JSONObject().put("properties", properties)).optString("id").ifEmpty { rowId }
        } else {
            call("POST", "pages", JSONObject().put("parent", JSONObject().put("database_id", tableId)).put("properties", properties)).optString("id")
        }
    }

    /** Every row of [tableId], up to [Notion.MAX_ROWS], in the table's own order. */
    fun rows(tableId: String): List<NotionRow> {
        val rows = ArrayList<NotionRow>()
        var cursor: String? = null
        do {
            val body = JSONObject().put("page_size", 100)
            cursor?.let { body.put("start_cursor", it) }
            val answer = call("POST", "databases/$tableId/query", body)
            val results = answer.optJSONArray("results") ?: JSONArray()
            for (i in 0 until results.length()) NotionJson.row(results.optJSONObject(i) ?: continue)?.let(rows::add)
            cursor = answer.optString("next_cursor").takeIf { answer.optBoolean("has_more") && it.isNotEmpty() && it != "null" }
        } while (cursor != null && rows.size < Notion.MAX_ROWS)
        return rows.take(Notion.MAX_ROWS)
    }

    /** Adds the Date and number columns the app writes, when missing, and names the title column. */
    fun prepareTracking(tableId: String): TrackingColumns {
        val properties = call("GET", "databases/$tableId", null).optJSONObject("properties") ?: JSONObject()
        val title = properties.keys().asSequence().firstOrNull { properties.optJSONObject(it)?.optString("type") == "title" } ?: "Name"
        val missing = JSONObject()
        if (properties.optJSONObject(Notion.COLUMN_DATE)?.optString("type") != "date") missing.put(Notion.COLUMN_DATE, JSONObject().put("date", JSONObject()))
        for (name in Notion.TRACKING_NUMBERS) {
            if (properties.optJSONObject(name)?.optString("type") != "number") missing.put(name, JSONObject().put("number", JSONObject()))
        }
        if (missing.length() > 0) call("PATCH", "databases/$tableId", JSONObject().put("properties", missing))
        return TrackingColumns(title)
    }

    /** Writes [day] into its row (found by date), creating the row the first time. */
    fun writeDay(tableId: String, columns: TrackingColumns, day: TrackingDay) {
        val date = day.date.toString()
        val filter = JSONObject().put("filter", JSONObject().put("property", Notion.COLUMN_DATE).put("date", JSONObject().put("equals", date))).put("page_size", 1)
        val existing = call("POST", "databases/$tableId/query", filter).optJSONArray("results")?.optJSONObject(0)?.optString("id")?.ifEmpty { null }
        val properties = JSONObject()
            .put(columns.title, JSONObject().put("title", JSONArray().put(JSONObject().put("text", JSONObject().put("content", date)))))
            .put(Notion.COLUMN_DATE, JSONObject().put("date", JSONObject().put("start", date)))
            .put(Notion.COLUMN_PAGES, JSONObject().put("number", day.pages))
            .put(Notion.COLUMN_READING, JSONObject().put("number", day.readingMinutes))
            .put(Notion.COLUMN_APP, JSONObject().put("number", day.appMinutes))
        if (existing != null) call("PATCH", "pages/$existing", JSONObject().put("properties", properties))
        else call("POST", "pages", JSONObject().put("parent", JSONObject().put("database_id", tableId)).put("properties", properties))
    }

    private fun call(method: String, path: String, body: JSONObject?): JSONObject {
        val answer = try {
            transport.send(method, path, body?.toString())
        } catch (e: IOException) {
            throw NotionException.Offline(e)
        }
        when (answer.code) {
            in 200..299 -> Unit
            401 -> throw NotionException.BadKey()
            403, 404 -> throw NotionException.NoAccess()
            429 -> throw NotionException.Busy()
            else -> throw NotionException.Failed(answer.code)
        }
        return try {
            JSONObject(answer.body)
        } catch (_: Exception) {
            throw NotionException.Failed(answer.code)
        }
    }

    companion object {
        private const val UNTITLED = "Untitled"
        private const val MAX_CHILD_PAGES = 10

        /** The title column of the tables the app makes. */
        const val TITLE_COLUMN = "Name"

        val READING_COLUMNS = linkedMapOf(TITLE_COLUMN to "title", Notion.COLUMN_DATE to "date", Notion.COLUMN_PAGES to "number", Notion.COLUMN_READING to "number", Notion.COLUMN_APP to "number")
        val GOALS_COLUMNS = linkedMapOf(TITLE_COLUMN to "title", Notion.COLUMN_TARGET to "number", Notion.COLUMN_UNIT to "select", Notion.COLUMN_PERIOD to "select")
        val SETTINGS_COLUMNS = linkedMapOf(TITLE_COLUMN to "title", Notion.COLUMN_THEME to "select", Notion.COLUMN_MODE to "select", Notion.COLUMN_LANGUAGE to "select", Notion.COLUMN_UPDATED to "date")
    }
}

/** Turns Notion page JSON into rows the app can show. */
internal object NotionJson {
    /**
     * Columns holding people's names, emails or phone numbers are never read: the app has no use
     * for personal data and keeps none of it.
     */
    private val SKIPPED = setOf("people", "email", "phone_number", "created_by", "last_edited_by", "files", "relation", "button", "verification")

    fun row(page: JSONObject): NotionRow? {
        val id = page.optString("id").ifEmpty { return null }
        val properties = page.optJSONObject("properties") ?: return null
        var title = ""
        val cells = LinkedHashMap<String, NotionCell>()
        // Title column first, then the rest by name: Notion sends no column order.
        val names = properties.keys().asSequence().toList().sortedWith(compareBy({ properties.optJSONObject(it)?.optString("type") != "title" }, { it.lowercase() }))
        for (name in names) {
            val property = properties.optJSONObject(name) ?: continue
            val type = property.optString("type")
            if (type in SKIPPED) continue
            val cell = cell(type, property)
            if (type == "title") title = cell.text
            cells[name.take(Notion.MAX_TEXT)] = cell
        }
        return NotionRow(id, title, cells)
    }

    private fun cell(type: String, property: JSONObject): NotionCell = when (type) {
        "title", "rich_text" -> NotionCell(plain(property.optJSONArray(type)))
        "number" -> number(property, "number")
        "select", "status" -> NotionCell(property.optJSONObject(type)?.optString("name").orEmpty())
        "multi_select" -> NotionCell(property.optJSONArray(type)?.let { list -> (0 until list.length()).joinToString(", ") { list.optJSONObject(it)?.optString("name").orEmpty() } }.orEmpty())
        "date" -> NotionCell(property.optJSONObject("date")?.let { d -> listOfNotNull(d.optString("start").ifEmpty { null }, d.optString("end").ifEmpty { null }.takeIf { it != "null" }).joinToString(" → ") }.orEmpty())
        "checkbox" -> NotionCell(if (property.optBoolean("checkbox")) "✓" else "")
        "url" -> NotionCell(property.optString("url").takeIf { it != "null" }.orEmpty())
        "formula" -> property.optJSONObject("formula")?.let { f ->
            when (f.optString("type")) {
                "number" -> number(f, "number")
                "boolean" -> NotionCell(if (f.optBoolean("boolean")) "✓" else "")
                "date" -> NotionCell(f.optJSONObject("date")?.optString("start").orEmpty())
                else -> NotionCell(f.optString("string").takeIf { it != "null" }.orEmpty())
            }
        } ?: NotionCell("")
        "rollup" -> property.optJSONObject("rollup")?.takeIf { it.optString("type") == "number" }?.let { number(it, "number") } ?: NotionCell("")
        "unique_id" -> property.optJSONObject("unique_id")?.let { u -> listOfNotNull(u.optString("prefix").ifEmpty { null }?.takeIf { it != "null" }, u.optString("number")).joinToString("-") }.orEmpty().let(::NotionCell)
        "created_time", "last_edited_time" -> NotionCell(property.optString(type).take(10))
        else -> NotionCell("")
    }.let { it.copy(text = it.text.take(Notion.MAX_TEXT)) }

    private fun number(json: JSONObject, key: String): NotionCell {
        if (json.isNull(key)) return NotionCell("")
        val value = json.optDouble(key)
        if (value.isNaN()) return NotionCell("")
        val text = if (value == Math.floor(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()
        return NotionCell(text, value)
    }
}

private fun plain(parts: JSONArray?): String =
    if (parts == null) "" else (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("plain_text").orEmpty() }.trim()
