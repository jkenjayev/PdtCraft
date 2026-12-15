package uz.bellissimo.pdfcraft.domain

import java.time.LocalDate

/** One cell of a Notion table, as text to show and, when it holds one, a number. */
data class NotionCell(val text: String, val number: Double? = null)

/** A Notion table the integration can see. */
data class NotionTable(val id: String, val title: String)

/** One row of a Notion table: its page id, its title, and its cells by column name in table order. */
data class NotionRow(val id: String, val title: String, val cells: Map<String, NotionCell>)

/** One day of reading as written to the Notion tracking table. Totals only: no file names leave the phone. */
data class TrackingDay(val date: LocalDate, val pages: Int, val readingMinutes: Int, val appMinutes: Int)

/** The Notion page the app keeps its tables in: id, title and the link that opens it. */
data class NotionPage(val id: String, val title: String, val url: String)

/** The settings shared through Notion: one row per profile in the settings table. */
data class SharedSettings(
    val theme: AppTheme,
    val mode: AppMode,
    val language: AppLanguage,
    /** When they last changed, in milliseconds. */
    val changedAt: Long,
)

/** Which way shared settings move on a sync. */
enum class SettingsMove { NONE, PUSH, PULL }

/** How often the app checks Notion when it is closed. */
enum class NotionSchedule(val minutes: Long) {
    OFF(0), HOURLY(60), SIX_HOURS(6 * 60), DAILY(24 * 60);

    companion object {
        fun of(name: String?): NotionSchedule = entries.firstOrNull { it.name == name } ?: HOURLY
    }
}

/** Pure rules for the Notion goals table and the tracking table. */
object Notion {
    const val MAX_TEXT = 120
    const val MAX_ROWS = 500

    /** Columns the app writes into the tracking table; missing ones are added to the table. */
    const val COLUMN_DATE = "Date"
    const val COLUMN_PAGES = "Pages"
    const val COLUMN_READING = "Reading minutes"
    const val COLUMN_APP = "App minutes"
    val TRACKING_NUMBERS = listOf(COLUMN_PAGES, COLUMN_READING, COLUMN_APP)

    /** The tables the app keeps inside the chosen page, found again by these titles. */
    const val TABLE_READING = "PdfCraft reading"
    const val TABLE_GOALS = "PdfCraft goals"
    const val TABLE_SETTINGS = "PdfCraft settings"

    /** Goals table columns; [goalFrom] reads them (Target, Unit "Pages"/"Minutes", Period "Daily"/"Weekly"). */
    const val COLUMN_TARGET = "Target"
    const val COLUMN_UNIT = "Unit"
    const val COLUMN_PERIOD = "Period"

    /** Settings table columns. */
    const val COLUMN_THEME = "Theme"
    const val COLUMN_MODE = "Mode"
    const val COLUMN_LANGUAGE = "Language"
    const val COLUMN_UPDATED = "Updated"

    /** The settings row's name when the user has not given a profile name. */
    const val DEFAULT_PROFILE = "PdfCraft"

    /** Days sent on each sync: today and the days before it, so a missed sync catches up. */
    const val TRACKING_DAYS = 7

    /**
     * Reads a goal from a row. The goal's name is the row's title. Its target is the first number
     * in a column named like "target", "goal", "pages", "minutes" or "hours", else the first number
     * at all. Pages or time: from words such as "page" or "minute"/"hour"/"time" in the row's column
     * names or text ("hours" are turned into minutes). Weekly when "week" appears, else daily.
     * Null when the row has no usable number.
     */
    fun goalFrom(row: NotionRow): GoalDraft? {
        val numbered = row.cells.filterValues { it.number != null && it.number > 0 }
        if (numbered.isEmpty()) return null
        val (column, cell) = numbered.entries.firstOrNull { (name, _) -> TARGET_WORDS.any { name.contains(it, ignoreCase = true) } } ?: numbered.entries.first()
        val words = (row.cells.keys + row.cells.values.map { it.text } + row.title).joinToString(" ").lowercase()
        val hours = column.contains("hour", ignoreCase = true) || column.contains("soat", ignoreCase = true) || column.contains("час", ignoreCase = true)
        val time = hours || TIME_WORDS.any { words.contains(it) } && PAGE_WORDS.none { column.contains(it, ignoreCase = true) }
        val raw = cell.number ?: return null
        val period = if (WEEK_WORDS.any { words.contains(it) }) GoalPeriod.WEEKLY else GoalPeriod.DAILY
        val title = row.title.trim().take(MAX_TEXT).ifEmpty { null }
        return if (time) {
            val minutes = (if (hours) raw * 60 else raw).toInt()
            GoalDraft(kind = GoalKind.APP_TIME, period = period, title = title, notionId = row.id).withTarget(minutes)
        } else {
            GoalDraft(kind = GoalKind.PAGES, period = period, title = title, notionId = row.id).withTarget(raw.toInt())
        }
    }

    /** The days to write, newest first, from the diary; [today] is an epoch day. */
    fun trackingDays(log: ReadingLog, today: Long, days: Int = TRACKING_DAYS): List<TrackingDay> =
        (today downTo today - (days - 1)).map { day ->
            val use = log.day(day)
            TrackingDay(LocalDate.ofEpochDay(day), use.pages, use.readingSec / 60, use.appSec / 60)
        }

    /**
     * Notion ids appear in links with or without dashes ("…-1a2b3c…?v=…"); returns the 32 hex
     * digits, or null when [text] holds none.
     */
    fun idFrom(text: String): String? {
        val cleaned = text.substringBefore('?').replace("-", "")
        return Regex("[0-9a-fA-F]{32}").findAll(cleaned).lastOrNull()?.value?.lowercase()
    }

    /** The settings row's title for [profileName]. */
    fun profileRow(profileName: String): String = profileName.trim().ifEmpty { DEFAULT_PROFILE }.take(MAX_TEXT)

    /** Reads shared settings from a settings row; unknown values fall back to the defaults. */
    fun settingsFrom(row: NotionRow): SharedSettings {
        fun text(column: String) = row.cells[column]?.text.orEmpty().trim()
        val language = text(COLUMN_LANGUAGE).lowercase()
        return SharedSettings(
            theme = AppTheme.entries.firstOrNull { it.name.equals(text(COLUMN_THEME), ignoreCase = true) } ?: AppTheme.CLASSIC,
            mode = AppMode.entries.firstOrNull { it.name.equals(text(COLUMN_MODE), ignoreCase = true) } ?: AppMode.LIGHT,
            language = if (language == "system" || language.isEmpty()) AppLanguage.SYSTEM else AppLanguage.fromTag(language),
            changedAt = parseInstant(text(COLUMN_UPDATED)),
        )
    }

    /** The values written into a settings row's Theme, Mode and Language columns. */
    fun settingsCells(shared: SharedSettings): Map<String, String> = mapOf(
        COLUMN_THEME to shared.theme.label(),
        COLUMN_MODE to shared.mode.label(),
        COLUMN_LANGUAGE to (shared.language.tag ?: "system"),
    )

    /**
     * The newer side wins. A row with no time (new, or edited by hand without one) is older than
     * any local change; with no local change yet either, nothing moves.
     */
    fun settingsMove(local: SharedSettings, remote: SharedSettings?): SettingsMove = when {
        remote == null -> SettingsMove.PUSH
        remote.changedAt > local.changedAt -> if (remote.copy(changedAt = 0) == local.copy(changedAt = 0)) SettingsMove.NONE else SettingsMove.PULL
        local.changedAt > remote.changedAt -> if (remote.copy(changedAt = 0) == local.copy(changedAt = 0)) SettingsMove.NONE else SettingsMove.PUSH
        else -> SettingsMove.NONE
    }

    /** Milliseconds of an ISO date-time as Notion sends it ("2026-12-15T09:30:00.000+05:00"), or 0. */
    fun parseInstant(text: String): Long = try {
        if (text.length <= 10) 0 else java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli()
    } catch (_: java.time.format.DateTimeParseException) {
        0
    }

    private fun Enum<*>.label() = name.lowercase().replaceFirstChar { it.uppercase() }.replace('_', ' ')

    private val TARGET_WORDS = listOf("target", "goal", "page", "minute", "hour", "maqsad", "sahifa", "daqiqa", "soat", "цель", "страниц", "минут", "час")
    private val TIME_WORDS = listOf("minute", "hour", "time", "daqiqa", "soat", "vaqt", "минут", "час", "время")
    private val PAGE_WORDS = listOf("page", "sahifa", "страниц")
    private val WEEK_WORDS = listOf("week", "hafta", "недел")
}
