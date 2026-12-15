package uz.bellissimo.pdfcraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.bellissimo.pdfcraft.data.ReadingLogCodec
import uz.bellissimo.pdfcraft.domain.DayUse
import uz.bellissimo.pdfcraft.domain.FileUse
import uz.bellissimo.pdfcraft.domain.Goal
import uz.bellissimo.pdfcraft.domain.GoalDraft
import uz.bellissimo.pdfcraft.domain.GoalKind
import uz.bellissimo.pdfcraft.domain.GoalMeasure
import uz.bellissimo.pdfcraft.domain.GoalPeriod
import uz.bellissimo.pdfcraft.domain.Minutes
import uz.bellissimo.pdfcraft.domain.ReadingLog
import uz.bellissimo.pdfcraft.domain.UsageTracker

class GoalsTest {
    private val today = 20_000L

    @Test fun `a day adds up and keeps the file it came from`() {
        val log = ReadingLog().recorded(today, "a", pages = 2, readingSec = 60).recorded(today, "b", pages = 1).recorded(today, appSec = 90)
        assertEquals(DayUse(3, 60, 90, mapOf("a" to FileUse(2, 60), "b" to FileUse(1, 0))), log.day(today))
        assertEquals(DayUse(), log.day(today - 1))
    }

    @Test fun `nothing to record changes nothing, and wild numbers are capped`() {
        val log = ReadingLog()
        assertTrue(log === log.recorded(today, "a", pages = 0, readingSec = -5))
        val capped = log.recorded(today, "a", pages = Int.MAX_VALUE, readingSec = Int.MAX_VALUE, appSec = Int.MAX_VALUE).recorded(today, "a", pages = Int.MAX_VALUE)
        assertEquals(ReadingLog.MAX_PER_DAY, capped.day(today).pages)
        assertEquals(ReadingLog.SECONDS_PER_DAY, capped.day(today).appSec)
    }

    @Test fun `totals, best day and the week`() {
        val log = ReadingLog().recorded(today - 8, "a", pages = 9, readingSec = 120).recorded(today - 1, "a", pages = 4).recorded(today, "a", pages = 3, appSec = 30)
        assertEquals(16, log.total.pages)
        assertEquals(120, log.total.readingSec)
        assertEquals(9, log.bestDay)
        assertEquals(listOf(0, 0, 0, 0, 0, 4, 3), log.week(today).map { it.second.pages })
        assertEquals(today - 6, log.week(today).first().first)
    }

    @Test fun `streak counts days in a row and forgives an empty today`() {
        val log = ReadingLog().recorded(today - 3, "a", pages = 1).recorded(today - 1, "a", pages = 1).recorded(today, "a", pages = 1)
        assertEquals(2, log.streak(today))
        assertEquals(2, log.streak(today + 1))
        assertEquals(0, log.streak(today + 2))
        assertEquals(0, ReadingLog().streak(today))
    }

    @Test fun `old days fold into the totals and old file detail is dropped`() {
        val log = ReadingLog().recorded(today - 500, "a", pages = 7, readingSec = 10).recorded(today - 10, "a", pages = 2).recorded(today, "a", pages = 1)
        assertFalse(log.days.containsKey(today - 500))
        assertEquals(7, log.older.pages)
        assertEquals(7, log.olderBest)
        assertEquals(10, log.total.pages)
        assertEquals(7, log.bestDay)
        assertTrue(log.day(today - 10).files.isEmpty())
        assertEquals(1, log.day(today).files.size)
    }

    @Test fun `goal progress by kind and period`() {
        val log = ReadingLog().recorded(today - 2, "a", pages = 5, readingSec = 600).recorded(today, "a", pages = 2, readingSec = 300).recorded(today, "b", pages = 4).recorded(today, appSec = 1900)
        fun goal(kind: GoalKind, measure: GoalMeasure, target: Int, period: GoalPeriod, uri: String? = null) = log.progress(Goal("g", kind, measure, target, period, uri), today)

        val app = goal(GoalKind.APP_TIME, GoalMeasure.TIME, 30, GoalPeriod.DAILY)
        assertEquals(1900, app.value)
        assertEquals(1800, app.target)
        assertTrue(app.met)
        assertEquals(1f, app.share)

        assertEquals(6, goal(GoalKind.PAGES, GoalMeasure.PAGES, 20, GoalPeriod.DAILY).value)
        val weekly = goal(GoalKind.PAGES, GoalMeasure.PAGES, 22, GoalPeriod.WEEKLY)
        assertEquals(11, weekly.value)
        assertEquals(0.5f, weekly.share)
        assertFalse(weekly.met)

        assertEquals(900, goal(GoalKind.FILE, GoalMeasure.TIME, 15, GoalPeriod.WEEKLY, "a").value)
        assertEquals(2, goal(GoalKind.FILE, GoalMeasure.PAGES, 10, GoalPeriod.DAILY, "a").value)
        assertEquals(0, goal(GoalKind.FILE, GoalMeasure.PAGES, 10, GoalPeriod.DAILY, "gone").value)
    }

    @Test fun `share of all goals`() {
        val log = ReadingLog().recorded(today, "a", pages = 5)
        assertNull(log.goalsShare(today))
        val two = log.withGoal(Goal("1", GoalKind.PAGES, GoalMeasure.PAGES, 5, GoalPeriod.DAILY)).withGoal(Goal("2", GoalKind.PAGES, GoalMeasure.PAGES, 10, GoalPeriod.DAILY))
        assertEquals(0.75f, two.goalsShare(today))
        assertEquals(listOf("2"), two.withoutGoal("1").goals.map { it.id })
    }

    @Test fun `goals are limited and need a target`() {
        var log = ReadingLog()
        repeat(ReadingLog.MAX_GOALS + 5) { log = log.withGoal(Goal("$it", GoalKind.PAGES, GoalMeasure.PAGES, 5, GoalPeriod.DAILY)) }
        assertEquals(ReadingLog.MAX_GOALS, log.goals.size)
        assertTrue(ReadingLog().withGoal(Goal("x", GoalKind.PAGES, GoalMeasure.PAGES, 0, GoalPeriod.DAILY)).goals.isEmpty())
    }

    @Test fun `the new goal form`() {
        val draft = GoalDraft()
        assertEquals(GoalMeasure.TIME, draft.measure)
        assertEquals(30, draft.target)
        assertEquals(listOf(15, 30, 60, 120), draft.presets)
        assertEquals(35, draft.stepped(up = true).target)
        assertEquals(5, draft.withTarget(5).stepped(up = false).target)
        assertEquals(GoalDraft.MAX_MINUTES, draft.withTarget(Int.MAX_VALUE).target)

        val pages = draft.copy(kind = GoalKind.PAGES)
        assertEquals(20, pages.target)
        assertEquals(listOf(10, 20, 50, 100), pages.presets)
        assertEquals(Goal("id", GoalKind.PAGES, GoalMeasure.PAGES, 50, GoalPeriod.WEEKLY), pages.withTarget(50).copy(period = GoalPeriod.WEEKLY, fileUri = "ignored").toGoal("id"))
        // The minutes chosen before are still there when the user switches back.
        assertEquals(30, pages.withTarget(50).copy(kind = GoalKind.APP_TIME).target)

        val file = draft.copy(kind = GoalKind.FILE)
        assertFalse(file.canSave)
        assertNull(file.toGoal("id"))
        val chosen = file.copy(fileUri = "u", fileName = "n.pdf", fileMeasure = GoalMeasure.PAGES)
        assertEquals(Goal("id", GoalKind.FILE, GoalMeasure.PAGES, 20, GoalPeriod.DAILY, "u", "n.pdf"), chosen.toGoal("id"))
    }

    @Test fun `time is shown in whole minutes`() {
        assertEquals(Minutes(0, 8), Minutes.ofSeconds(8 * 60 + 59))
        assertEquals(Minutes(1, 59), Minutes.ofSeconds(119 * 60))
        assertEquals(Minutes(2, 0), Minutes.ofMinutes(120))
        assertEquals(Minutes(0, 0), Minutes.ofSeconds(-5))
    }

    @Test fun `the diary survives saving and reading back`() {
        val log = ReadingLog().recorded(today - 500, "a", pages = 7).recorded(today, "a", pages = 2, readingSec = 61).recorded(today, appSec = 5)
            .withGoal(Goal("1", GoalKind.APP_TIME, GoalMeasure.TIME, 30, GoalPeriod.DAILY))
            .withGoal(Goal("2", GoalKind.FILE, GoalMeasure.PAGES, 10, GoalPeriod.WEEKLY, "a", "a.pdf"))
        assertEquals(log, ReadingLogCodec.decode(ReadingLogCodec.encode(log)))
    }

    @Test fun `a damaged diary is read as far as it makes sense`() {
        assertEquals(ReadingLog(), ReadingLogCodec.decode(null))
        assertEquals(ReadingLog(), ReadingLogCodec.decode("not json"))
        val text = """{"days":{"x":{"p":1},"5":{"p":-4,"r":999999999,"a":"?"},"6":7},"olderBest":-3,
            "goals":[{"id":"","kind":"PAGES"},{"id":"a","kind":"NOPE"},{"id":"b","kind":"FILE","measure":"TIME","period":"DAILY","target":5},
            {"id":"c","kind":"PAGES","measure":"PAGES","period":"DAILY","target":0},{"id":"d","kind":"PAGES","measure":"PAGES","period":"WEEKLY","target":3},7]}"""
        val log = ReadingLogCodec.decode(text)
        assertEquals(mapOf(5L to DayUse(0, ReadingLog.SECONDS_PER_DAY, 0)), log.days)
        assertEquals(0, log.olderBest)
        assertEquals(listOf("d"), log.goals.map { it.id })
    }

    private class Diary {
        var log = ReadingLog()
        var now = 0L
        val tracker = UsageTracker({ log = it(log) }, { now }, { it / 86_400_000L })
    }

    @Test fun `time counts only while the app is on screen`() {
        val d = Diary()
        d.tracker.readerOpened("a")
        d.now = 10_000
        d.tracker.flush()
        assertEquals(DayUse(), d.log.day(0))

        d.tracker.appShown()
        d.now = 70_500
        d.tracker.flush()
        assertEquals(DayUse(0, 60, 60, mapOf("a" to FileUse(0, 60))), d.log.day(0))
        // The half second left over is not lost.
        d.now = 71_000
        d.tracker.readerClosed()
        assertEquals(61, d.log.day(0).readingSec)

        d.now = 100_000
        d.tracker.appHidden()
        d.now = 500_000
        d.tracker.flush()
        assertEquals(DayUse(0, 61, 90, mapOf("a" to FileUse(0, 61))), d.log.day(0))
    }

    @Test fun `reading resumes when the app comes back`() {
        val d = Diary()
        d.tracker.appShown()
        d.tracker.readerOpened("a")
        d.now = 5_000
        d.tracker.appHidden()
        d.now = 60_000
        d.tracker.appShown()
        d.now = 62_000
        d.tracker.flush()
        assertEquals(7, d.log.day(0).readingSec)
        assertEquals(7, d.log.day(0).appSec)
    }

    @Test fun `a page counts once a day per file`() {
        val d = Diary()
        d.tracker.pageShown("a", 0)
        d.tracker.pageShown("a", 0)
        d.tracker.pageShown("a", 1)
        d.tracker.pageShown("b", 0)
        d.tracker.pageShown("a", -1)
        assertEquals(3, d.log.day(0).pages)
        assertEquals(FileUse(2, 0), d.log.day(0).files["a"])

        d.now = 86_400_000L
        d.tracker.pageShown("a", 0)
        assertEquals(1, d.log.day(1).pages)
    }

    @Test fun `time after midnight goes to the day it is written on`() {
        val d = Diary()
        d.tracker.appShown()
        d.now = 86_400_000L + 2_000
        d.tracker.flush()
        assertEquals(ReadingLog.SECONDS_PER_DAY, d.log.day(1).appSec)
    }
}
