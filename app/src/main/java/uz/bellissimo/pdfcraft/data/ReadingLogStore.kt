package uz.bellissimo.pdfcraft.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import uz.bellissimo.pdfcraft.domain.DayUse
import uz.bellissimo.pdfcraft.domain.FileUse
import uz.bellissimo.pdfcraft.domain.Goal
import uz.bellissimo.pdfcraft.domain.GoalKind
import uz.bellissimo.pdfcraft.domain.GoalMeasure
import uz.bellissimo.pdfcraft.domain.GoalPeriod
import uz.bellissimo.pdfcraft.domain.Notion
import uz.bellissimo.pdfcraft.domain.ReadingLog

/** The reading diary and goals, kept on this device. */
interface ReadingLogStore {
    val log: StateFlow<ReadingLog>
    fun update(transform: (ReadingLog) -> ReadingLog)
}

class PrefsReadingLogStore(private val prefs: SharedPreferences) : ReadingLogStore {
    private val state = MutableStateFlow(ReadingLogCodec.decode(prefs.getString(KEY, null)))
    override val log: StateFlow<ReadingLog> = state.asStateFlow()

    @Synchronized
    override fun update(transform: (ReadingLog) -> ReadingLog) {
        val next = transform(state.value)
        if (next == state.value) return
        prefs.edit().putString(KEY, ReadingLogCodec.encode(next)).apply()
        state.value = next
    }

    private companion object {
        const val KEY = "reading_log"
    }
}

/** The diary as JSON text. Whatever it cannot read is dropped; numbers are forced into their valid range. */
object ReadingLogCodec {
    fun encode(log: ReadingLog): String {
        val days = JSONObject()
        for ((day, use) in log.days) days.put(day.toString(), use(use))
        val goals = JSONArray()
        for (goal in log.goals) {
            goals.put(
                JSONObject().put("id", goal.id).put("kind", goal.kind.name).put("measure", goal.measure.name)
                    .put("target", goal.target).put("period", goal.period.name).putOpt("uri", goal.fileUri).putOpt("name", goal.fileName)
                    .putOpt("title", goal.title).putOpt("notion", goal.notionId),
            )
        }
        return JSONObject().put("days", days).put("older", use(log.older)).put("olderBest", log.olderBest).put("goals", goals).toString()
    }

    fun decode(text: String?): ReadingLog {
        if (text.isNullOrBlank()) return ReadingLog()
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return ReadingLog()
        }
        val days = HashMap<Long, DayUse>()
        root.optJSONObject("days")?.let { map ->
            for (key in map.keys()) {
                val day = key.toLongOrNull() ?: continue
                days[day] = use(map.optJSONObject(key) ?: continue)
            }
        }
        val goals = ArrayList<Goal>()
        root.optJSONArray("goals")?.let { array ->
            for (i in 0 until minOf(array.length(), ReadingLog.MAX_GOALS)) goal(array.optJSONObject(i))?.let(goals::add)
        }
        val older = root.optJSONObject("older")?.let(::use)?.copy(files = emptyMap()) ?: DayUse()
        return ReadingLog(days, older, root.optInt("olderBest").coerceAtLeast(0), goals)
    }

    private fun use(use: DayUse): JSONObject {
        val json = JSONObject().put("p", use.pages).put("r", use.readingSec).put("a", use.appSec)
        if (use.files.isNotEmpty()) {
            val files = JSONObject()
            for ((uri, file) in use.files) files.put(uri, JSONObject().put("p", file.pages).put("r", file.readingSec))
            json.put("f", files)
        }
        return json
    }

    private fun use(json: JSONObject): DayUse {
        val files = HashMap<String, FileUse>()
        json.optJSONObject("f")?.let { map ->
            for (uri in map.keys()) {
                val file = map.optJSONObject(uri) ?: continue
                if (files.size < ReadingLog.MAX_FILES_PER_DAY) files[uri] = FileUse(count(file, "p", ReadingLog.MAX_PER_DAY), count(file, "r", ReadingLog.SECONDS_PER_DAY))
            }
        }
        return DayUse(count(json, "p", ReadingLog.MAX_PER_DAY), count(json, "r", ReadingLog.SECONDS_PER_DAY), count(json, "a", ReadingLog.SECONDS_PER_DAY), files)
    }

    private fun count(json: JSONObject, key: String, max: Int): Int = json.optInt(key).coerceIn(0, max)

    private fun goal(json: JSONObject?): Goal? {
        if (json == null) return null
        val id = json.optString("id").ifEmpty { return null }
        val kind = GoalKind.entries.firstOrNull { it.name == json.optString("kind") } ?: return null
        val measure = GoalMeasure.entries.firstOrNull { it.name == json.optString("measure") } ?: return null
        val period = GoalPeriod.entries.firstOrNull { it.name == json.optString("period") } ?: return null
        val target = json.optInt("target")
        val uri = json.optString("uri").ifEmpty { null }
        if (target <= 0 || (kind == GoalKind.FILE && uri == null)) return null
        return Goal(
            id, kind, measure, target, period, uri, json.optString("name").ifEmpty { null },
            json.optString("title").ifEmpty { null }?.take(Notion.MAX_TEXT), json.optString("notion").ifEmpty { null },
        )
    }
}
