package uz.bellissimo.pdfcraft.domain

/** What one file added up to on one day. */
data class FileUse(val pages: Int = 0, val readingSec: Int = 0)

/** What one day of use added up to. Nothing here leaves the phone. */
data class DayUse(
    val pages: Int = 0,
    val readingSec: Int = 0,
    val appSec: Int = 0,
    /** Per file, by uri. Only kept for the days a goal can still look at. */
    val files: Map<String, FileUse> = emptyMap(),
) {
    operator fun plus(other: DayUse) = DayUse(pages + other.pages, readingSec + other.readingSec, appSec + other.appSec)
}

enum class GoalKind { APP_TIME, PAGES, FILE }

/** What a goal counts. App-time goals count time, page goals count pages, a file goal can count either. */
enum class GoalMeasure { TIME, PAGES }

enum class GoalPeriod { DAILY, WEEKLY }

data class Goal(
    val id: String,
    val kind: GoalKind,
    val measure: GoalMeasure,
    /** Minutes for [GoalMeasure.TIME], pages for [GoalMeasure.PAGES]. */
    val target: Int,
    val period: GoalPeriod,
    val fileUri: String? = null,
    val fileName: String? = null,
    /** A name for the goal; set for goals taken from a Notion table. */
    val title: String? = null,
    /** The Notion row (page id) the goal came from, so a later sync can update it. */
    val notionId: String? = null,
)

/** The choices of the "New goal" form and the rules that keep them valid. */
data class GoalDraft(
    val kind: GoalKind = GoalKind.APP_TIME,
    val fileMeasure: GoalMeasure = GoalMeasure.TIME,
    val minutes: Int = DEFAULT_MINUTES,
    val pages: Int = DEFAULT_PAGES,
    val period: GoalPeriod = GoalPeriod.DAILY,
    val fileUri: String? = null,
    val fileName: String? = null,
    val title: String? = null,
    val notionId: String? = null,
) {
    val measure: GoalMeasure
        get() = when (kind) {
            GoalKind.APP_TIME -> GoalMeasure.TIME
            GoalKind.PAGES -> GoalMeasure.PAGES
            GoalKind.FILE -> fileMeasure
        }

    val target: Int get() = if (measure == GoalMeasure.TIME) minutes else pages
    val presets: List<Int> get() = if (measure == GoalMeasure.TIME) MINUTE_PRESETS else PAGE_PRESETS

    /** A file goal needs its file; the others can always be saved. */
    val canSave: Boolean get() = kind != GoalKind.FILE || fileUri != null

    fun withTarget(value: Int): GoalDraft =
        if (measure == GoalMeasure.TIME) copy(minutes = value.coerceIn(STEP, MAX_MINUTES)) else copy(pages = value.coerceIn(STEP, MAX_PAGES))

    fun stepped(up: Boolean): GoalDraft = withTarget(target + if (up) STEP else -STEP)

    fun toGoal(id: String): Goal? =
        if (!canSave) null
        else Goal(id, kind, measure, target, period, fileUri.takeIf { kind == GoalKind.FILE }, fileName.takeIf { kind == GoalKind.FILE }, title, notionId)

    companion object {
        const val DEFAULT_MINUTES = 30
        const val DEFAULT_PAGES = 20
        const val STEP = 5
        const val MAX_MINUTES = 24 * 60
        const val MAX_PAGES = 5000
        val MINUTE_PRESETS = listOf(15, 30, 60, 120)
        val PAGE_PRESETS = listOf(10, 20, 50, 100)
    }
}

/** How far a goal is. [value] and [target] are in seconds for time goals and in pages otherwise. */
data class GoalProgress(val goal: Goal, val value: Int, val target: Int) {
    val met: Boolean get() = value >= target
    val share: Float get() = if (target <= 0) 1f else (value.toFloat() / target).coerceIn(0f, 1f)
}

/**
 * The reading diary: one [DayUse] per day (keyed by epoch day in the phone's time zone), the
 * totals of the days too old to keep one by one, and the user's goals.
 */
data class ReadingLog(
    val days: Map<Long, DayUse> = emptyMap(),
    val older: DayUse = DayUse(),
    val olderBest: Int = 0,
    val goals: List<Goal> = emptyList(),
) {
    fun day(day: Long): DayUse = days[day] ?: DayUse()

    val total: DayUse get() = days.values.fold(older) { sum, use -> sum + use }

    /** The most pages read in one day. */
    val bestDay: Int get() = maxOf(olderBest, days.values.maxOfOrNull { it.pages } ?: 0)

    /** The seven days ending at [today], oldest first. */
    fun week(today: Long): List<Pair<Long, DayUse>> = (today - 6..today).map { it to day(it) }

    /** Days in a row with a page read, ending today, or yesterday while today is still empty. */
    fun streak(today: Long): Int {
        var day = if (day(today).pages > 0) today else today - 1
        var count = 0
        while (day(day).pages > 0) {
            count++
            day--
        }
        return count
    }

    fun progress(goal: Goal, today: Long): GoalProgress {
        val span = if (goal.period == GoalPeriod.DAILY) listOf(today) else (today - 6..today).toList()
        val value = span.sumOf { day ->
            val use = day(day)
            when (goal.kind) {
                GoalKind.APP_TIME -> use.appSec
                GoalKind.PAGES -> use.pages
                GoalKind.FILE -> use.files[goal.fileUri].let { if (goal.measure == GoalMeasure.TIME) it?.readingSec ?: 0 else it?.pages ?: 0 }
            }
        }
        return GoalProgress(goal, value, if (goal.measure == GoalMeasure.TIME) goal.target * 60 else goal.target)
    }

    /** How much of all goals is done, 0–1; null when there are no goals. */
    fun goalsShare(today: Long): Float? =
        if (goals.isEmpty()) null else goals.map { progress(it, today).share }.average().toFloat()

    fun withGoal(goal: Goal): ReadingLog = if (goals.size >= MAX_GOALS || goal.target <= 0) this else copy(goals = goals + goal)

    fun withoutGoal(id: String): ReadingLog = copy(goals = goals.filterNot { it.id == id })

    /** Adds [pages] newly read pages and [readingSec] of reading in [uri], and [appSec] of app use, to [day]. */
    fun recorded(day: Long, uri: String? = null, pages: Int = 0, readingSec: Int = 0, appSec: Int = 0): ReadingLog {
        if (pages <= 0 && readingSec <= 0 && appSec <= 0) return this
        val p = pages.coerceIn(0, MAX_PER_DAY)
        val r = readingSec.coerceIn(0, SECONDS_PER_DAY)
        val a = appSec.coerceIn(0, SECONDS_PER_DAY)
        val before = day(day)
        val files = if (uri == null || (p == 0 && r == 0)) before.files else {
            val file = before.files[uri] ?: FileUse()
            (before.files + (uri to FileUse(file.pages + p, minOf(file.readingSec + r, SECONDS_PER_DAY)))).entries
                .toList().takeLast(MAX_FILES_PER_DAY).associate { it.key to it.value }
        }
        val next = DayUse(
            minOf(before.pages + p, MAX_PER_DAY),
            minOf(before.readingSec + r, SECONDS_PER_DAY),
            minOf(before.appSec + a, SECONDS_PER_DAY),
            files,
        )
        return copy(days = days + (day to next)).tidied(day)
    }

    /** Folds days older than [KEEP_DAYS] into the totals and forgets per-file detail no goal can use. */
    private fun tidied(today: Long): ReadingLog {
        val (old, kept) = days.entries.partition { it.key <= today - KEEP_DAYS }
        val slim = kept.associate { (day, use) -> day to if (day <= today - 7 && use.files.isNotEmpty()) use.copy(files = emptyMap()) else use }
        if (old.isEmpty() && slim == days) return this
        return copy(
            days = slim,
            older = old.fold(older) { sum, entry -> sum + entry.value },
            olderBest = maxOf(olderBest, old.maxOfOrNull { it.value.pages } ?: 0),
        )
    }

    companion object {
        const val KEEP_DAYS = 400
        const val MAX_GOALS = 20
        const val MAX_PER_DAY = 100_000
        const val MAX_FILES_PER_DAY = 50
        const val SECONDS_PER_DAY = 24 * 60 * 60
    }
}

/** A length of time as the goals screen shows it: whole minutes, with hours from one hour up. */
data class Minutes(val hours: Int, val minutes: Int) {
    companion object {
        fun ofSeconds(seconds: Int): Minutes = ofMinutes(seconds.coerceAtLeast(0) / 60)
        fun ofMinutes(total: Int): Minutes = Minutes(total.coerceAtLeast(0) / 60, total.coerceAtLeast(0) % 60)
    }
}

/**
 * Turns what happens in the app into diary entries. It only measures between its own calls, with
 * the clock it is given, so it has no timers and can be tested without Android.
 *
 * A page counts once per file while the app runs; time counts while the app is on screen.
 */
class UsageTracker(
    private val record: ((ReadingLog) -> ReadingLog) -> Unit,
    private val nowMs: () -> Long,
    private val dayOf: (Long) -> Long,
) {
    private var appSince: Long? = null
    private var readingSince: Long? = null
    private var readingUri: String? = null
    private var seenDay = Long.MIN_VALUE
    private val seen = HashSet<Pair<String, Int>>()

    @Synchronized
    fun appShown() {
        val now = nowMs()
        if (appSince == null) appSince = now
        if (readingUri != null && readingSince == null) readingSince = now
    }

    @Synchronized
    fun appHidden() {
        flush()
        appSince = null
        readingSince = null
    }

    @Synchronized
    fun readerOpened(uri: String) {
        flush()
        readingUri = uri
        readingSince = if (appSince != null) nowMs() else null
    }

    @Synchronized
    fun readerClosed() {
        flush()
        readingUri = null
        readingSince = null
    }

    /** The reader is showing 0-based [page] of [uri]. */
    @Synchronized
    fun pageShown(uri: String, page: Int) {
        if (page < 0) return
        val day = dayOf(nowMs())
        if (day != seenDay) {
            seen.clear()
            seenDay = day
        }
        if (seen.size >= MAX_SEEN || !seen.add(uri to page)) return
        record { it.recorded(day, uri, pages = 1) }
    }

    /** Writes the time passed since the last call into the diary. */
    @Synchronized
    fun flush() {
        val now = nowMs()
        val app = elapsed(appSince, now)
        val reading = elapsed(readingSince, now)
        // Whole seconds only; the rest stays on the clock for the next flush.
        if (app > 0) appSince = appSince?.plus(app * 1000L)
        if (reading > 0) readingSince = readingSince?.plus(reading * 1000L)
        if (app > 0 || reading > 0) record { it.recorded(dayOf(now), readingUri, readingSec = reading, appSec = app) }
    }

    private fun elapsed(since: Long?, now: Long): Int =
        if (since == null || now <= since) 0 else ((now - since) / 1000L).coerceAtMost(ReadingLog.SECONDS_PER_DAY.toLong()).toInt()

    private companion object {
        const val MAX_SEEN = 50_000
    }
}
