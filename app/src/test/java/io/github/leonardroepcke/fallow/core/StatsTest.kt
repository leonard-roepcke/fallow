package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val minute = 60_000L
private const val monday = "2026-12-21"

private fun app(name: String, minutes: Long, opens: Int = 1, hour: Int = 12, notifications: Int = 0) = AppUsage(
    packageName = name,
    millis = minutes * minute,
    opens = opens,
    notifications = notifications,
    hourlyMillis = List(24) { if (it == hour) minutes * minute else 0L },
    longestSessionMillis = minutes * minute,
)

private fun day(day: String, vararg apps: AppUsage, unlocks: Int = 0) =
    DayUsage(day, apps.associateBy { it.packageName }, unlocks = unlocks)

private fun past(count: Int, vararg apps: AppUsage) = (1..count).map { day(daysBefore(monday, it), *apps) }.reversed()

private val infos = listOf(
    AppInfo("video", "Video", AppCategory.VIDEO, isLauncher = false),
    AppInfo("chat", "Chat, \"fast\"", AppCategory.SOCIAL, isLauncher = false),
    AppInfo("home", "Home", AppCategory.OTHER, isLauncher = true),
)

private val goals = Goals(dailyScreenMinutes = 60)

class StatsTest {
    @Test
    fun totals() {
        val usage = day(monday, app("video", 10, opens = 2, hour = 9), app("chat", 5, opens = 3, hour = 9), unlocks = 7)
        assertEquals(15 * minute, totalMillis(usage))
        assertEquals(7, totalPickups(usage))
        assertEquals(5, totalOpens(usage))
        assertEquals(15 * minute, hourlyTotals(usage)[9])
        assertEquals(24, hourlyTotals(usage).size)
    }

    @Test
    fun mergeAddsUpAndKeepsTheLongestSession() {
        val first = day("2026-12-19", app("video", 10), unlocks = 1).copy(sites = mapOf("a.de" to 3L), firstUseAt = 5)
        val second = day("2026-12-20", app("video", 20), unlocks = 2).copy(sites = mapOf("a.de" to 4L), firstUseAt = 9)
        val merged = mergeDays(listOf(second, first))
        val video = merged.apps.getValue("video")
        assertEquals("2026-12-20", merged.day)
        assertEquals(30 * minute, video.millis)
        assertEquals(20 * minute, video.longestSessionMillis)
        assertEquals(2, video.opens)
        assertEquals(3, merged.unlocks)
        assertEquals(mapOf("a.de" to 7L), merged.sites)
        assertEquals(5L, merged.firstUseAt)
        assertNull(merged.lastUseAt)
        assertEquals(DayUsage(""), mergeDays(emptyList()))
    }

    @Test
    fun categoriesAreSortedAndUnknownAppsAreOther() {
        val totals = categoryTotals(day(monday, app("chat", 5), app("video", 10), app("gone", 7)), infos)
        val expected =
            listOf(AppCategory.VIDEO to 10 * minute, AppCategory.OTHER to 7 * minute, AppCategory.SOCIAL to 5 * minute)
        assertEquals(expected, totals.toList())
    }

    @Test
    fun streakCountsFinishedDays() {
        val history = past(3, app("video", 60))
        assertEquals(3, goalStreak(history, goals, monday))
        assertEquals(3, goalStreak(history + day(monday, app("video", 30)), goals, monday))
        assertEquals(0, goalStreak(history + day(monday, app("video", 61)), goals, monday))
        assertEquals(0, goalStreak(history, Goals(dailyScreenMinutes = null), monday))
        assertEquals(0, goalStreak(emptyList(), goals, monday))
    }

    @Test
    fun streakEndsAtAMissingOrFailedDay() {
        val history = past(5, app("video", 10))
        assertEquals(2, goalStreak(history.filter { it.day != daysBefore(monday, 3) }, goals, monday))
        val failed = history.map { if (it.day == daysBefore(monday, 2)) day(it.day, app("video", 99)) else it }
        assertEquals(1, goalStreak(failed, goals, monday))
        assertEquals(3, bestStreak(failed, goals))
    }

    @Test
    fun unlockGoalCountsToo() {
        val history = listOf(day(daysBefore(monday, 1), app("video", 5), unlocks = 30))
        assertEquals(0, goalStreak(history, goals.copy(dailyUnlocks = 20), monday))
        assertEquals(1, goalStreak(history, Goals(dailyScreenMinutes = null, dailyUnlocks = 30), monday))
    }

    @Test
    fun bestStreakOfNothingIsZero() = assertEquals(0, bestStreak(emptyList(), goals))

    @Test
    fun reportComparesTheLastTwoWeeks() {
        val earlier = (8..14).map { day(daysBefore(monday, it), app("video", 80), app("chat", 10), unlocks = 9) }
        val recent = (1..7).map { day(daysBefore(monday, it), app("video", 20), app("chat", 30), unlocks = 10) }
        val log = listOf(
            FocusRecord(daysBefore(monday, 1), "Focus", 25 * minute, completed = true),
            FocusRecord(daysBefore(monday, 9), "Focus", 25 * minute, completed = true),
        )
        val report = weeklyReport(earlier + recent + day(monday, app("video", 500)), log, goals, monday)
        assertEquals(Trend(50 * minute, 90 * minute), report.trend)
        assertEquals("video", report.mostImproved)
        assertEquals("chat", report.biggestIncrease)
        assertEquals(listOf("chat", "video"), report.topApps.map { it.packageName })
        assertEquals(7, report.goalDaysMet)
        assertEquals(7, report.daysCounted)
        assertEquals(25 * minute, report.focusedMillis)
        assertEquals(10, report.unlocksPerDay)
    }

    @Test
    fun reportWithoutHistoryIsEmpty() {
        val report = weeklyReport(emptyList(), emptyList(), goals, monday)
        assertEquals(WeeklyReport(0, Trend(0, 0), emptyList(), null, null, 0, 0, 0, 0), report)
    }

    @Test
    fun reportWithoutAPreviousWeekNamesNoChanges() {
        val report = weeklyReport(past(3, app("video", 90)), emptyList(), goals, monday)
        assertEquals(3, report.daysCounted)
        assertNull(report.biggestIncrease)
        assertNull(report.mostImproved)
    }

    @Test
    fun insightsNeedData() {
        assertEquals(emptyList<String>(), insights(emptyList(), DayUsage(monday), infos))
        assertEquals(emptyList<String>(), insights(past(2, app("video", 30)), day(monday, app("video", 30)), infos))
    }

    @Test
    fun insightsAreConcrete() {
        val history = past(14, app("video", 60, opens = 10, hour = 23), app("home", 1, opens = 90))
        val today = day(monday, app("video", 90, opens = 12), app("home", 1, opens = 99))
        val expected = listOf(
            "${formatDuration(91 * minute)} so far, ${formatDuration(30 * minute)} more than your average Monday.",
            "You opened Video 12 times today. Your daily average is 10.",
            "Your busiest hour is ${formatClock(
                23 * 60
            )} to ${formatClock(0)}, with ${formatDuration(60 * minute)} a day.",
            "You use your phone ${formatDuration(60 * minute)} a day between 23:00 and 04:00.",
        )
        assertEquals(expected, insights(history + today, today, infos))
    }

    @Test
    fun partialDayIsNotSoldAsImprovement() {
        val sentence = insights(past(14, app("video", 60)), day(monday, app("video", 5)), infos).first()
        assertTrue(sentence, sentence.endsWith("Your average Monday ends at ${formatDuration(60 * minute)}."))
    }

    @Test
    fun csvIsQuoted() {
        val history = listOf(
            day(monday, app("chat", 2, opens = 3, notifications = 4), app("video", 5)),
            day("2026-12-20", app("gone", 1)),
        )
        val expected = listOf(
            "day,package,label,minutes,opens,notifications",
            "2026-12-20,gone,gone,1.0,1,0",
            "2026-12-21,video,Video,5.0,1,0",
            "2026-12-21,chat,\"Chat, \"\"fast\"\"\",2.0,3,4",
            "",
        ).joinToString("\n")
        assertEquals(expected, toCsv(history, infos))
    }
}
