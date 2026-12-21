package io.github.leonardroepcke.fallow.core

data class Trend(val current: Long, val previous: Long)

data class WeeklyReport(
    val dailyAverageMillis: Long,
    val trend: Trend,
    val topApps: List<AppUsage>,
    val mostImproved: String?,
    val biggestIncrease: String?,
    val goalDaysMet: Int,
    val daysCounted: Int,
    val focusedMillis: Long,
    val unlocksPerDay: Int,
)

fun totalMillis(usage: DayUsage): Long = TODO()

fun totalPickups(usage: DayUsage): Int = TODO()

fun hourlyTotals(usage: DayUsage): List<Long> = TODO()

fun mergeDays(days: List<DayUsage>): DayUsage = TODO()

fun categoryTotals(usage: DayUsage, apps: List<AppInfo>): Map<AppCategory, Long> = TODO()

fun goalStreak(history: List<DayUsage>, goals: Goals, today: String): Int = TODO()

fun bestStreak(history: List<DayUsage>, goals: Goals): Int = TODO()

fun weeklyReport(history: List<DayUsage>, focusLog: List<FocusRecord>, goals: Goals, today: String): WeeklyReport = TODO()

fun insights(history: List<DayUsage>, today: DayUsage, apps: List<AppInfo>): List<String> = TODO()

fun toCsv(history: List<DayUsage>, apps: List<AppInfo>): String = TODO()
