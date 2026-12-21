package io.github.leonardroepcke.fallow.core

import java.util.Locale
import kotlin.math.roundToInt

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

private const val notableChangeMillis = 5 * MINUTE_MILLIS
private val lateHours = listOf(23, 0, 1, 2, 3)

fun totalMillis(usage: DayUsage): Long = usage.apps.values.sumOf { it.millis }

fun totalPickups(usage: DayUsage): Int = usage.unlocks

fun totalOpens(usage: DayUsage): Int = usage.apps.values.sumOf { it.opens }

fun hourlyTotals(usage: DayUsage): List<Long> =
    List(24) { hour -> usage.apps.values.sumOf { it.hourlyMillis.getOrElse(hour) { 0L } } }

fun mergeDays(days: List<DayUsage>): DayUsage = DayUsage(
    day = days.maxOfOrNull { it.day }.orEmpty(),
    apps = days.flatMap { it.apps.values }.groupBy { it.packageName }.mapValues { (name, usages) ->
        AppUsage(
            packageName = name,
            millis = usages.sumOf { it.millis },
            opens = usages.sumOf { it.opens },
            notifications = usages.sumOf { it.notifications },
            hourlyMillis = List(24) { hour -> usages.sumOf { it.hourlyMillis.getOrElse(hour) { 0L } } },
            longestSessionMillis = usages.maxOf { it.longestSessionMillis },
        )
    },
    sites = sumByKey(days.map { it.sites }),
    sections = sumByKey(days.map { it.sections }),
    unlocks = days.sumOf { it.unlocks },
    firstUseAt = days.mapNotNull { it.firstUseAt }.minOrNull(),
    lastUseAt = days.mapNotNull { it.lastUseAt }.maxOrNull(),
)

private fun <Key> sumByKey(maps: List<Map<Key, Long>>): Map<Key, Long> =
    maps.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, values) -> values.sum() }

fun categoryTotals(usage: DayUsage, apps: List<AppInfo>): Map<AppCategory, Long> {
    val categories = apps.associate { it.packageName to it.category }
    return usage.apps.values
        .groupBy { categories[it.packageName] ?: AppCategory.OTHER }
        .mapValues { (_, usages) -> usages.sumOf { it.millis } }
        .filterValues { it > 0 }
        .entries.sortedByDescending { it.value }
        .associate { it.key to it.value }
}

private fun hasUsageGoal(goals: Goals): Boolean = goals.dailyScreenMinutes != null || goals.dailyUnlocks != null

fun meetsGoals(usage: DayUsage, goals: Goals): Boolean {
    val screenOk = goals.dailyScreenMinutes?.let { totalMillis(usage) <= it * MINUTE_MILLIS } ?: true
    val unlocksOk = goals.dailyUnlocks?.let { usage.unlocks <= it } ?: true
    return hasUsageGoal(goals) && screenOk && unlocksOk
}

fun goalStreak(history: List<DayUsage>, goals: Goals, today: String): Int {
    val byDay = history.associateBy { it.day }
    if (byDay[today]?.let { !meetsGoals(it, goals) } == true) return 0
    return generateSequence(daysBefore(today, 1)) { daysBefore(it, 1) }
        .takeWhile { day -> byDay[day]?.let { meetsGoals(it, goals) } == true }
        .count()
}

fun bestStreak(history: List<DayUsage>, goals: Goals): Int {
    val metDays = history.filter { meetsGoals(it, goals) }.map { it.day }.distinct().sorted()
    val lengths = metDays.runningFold("" to 0) { (previous, length), day ->
        day to if (previous.isNotEmpty() && daysBefore(day, 1) == previous) length + 1 else 1
    }
    return lengths.maxOf { it.second }
}

fun weeklyReport(history: List<DayUsage>, focusLog: List<FocusRecord>, goals: Goals, today: String): WeeklyReport {
    val byDay = history.associateBy { it.day }
    val weekDays = (1..7).map { daysBefore(today, it) }
    val week = weekDays.mapNotNull { byDay[it] }
    val previousWeek = (8..14).mapNotNull { byDay[daysBefore(today, it)] }
    val current = dailyAverages(week)
    val changes = if (week.isEmpty() || previousWeek.isEmpty()) emptyMap() else changesBetween(current, previousWeek)
    val average = averageMillis(week)
    return WeeklyReport(
        dailyAverageMillis = average,
        trend = Trend(average, averageMillis(previousWeek)),
        topApps = mergeDays(week).apps.values.filter { it.millis > 0 }.sortedByDescending { it.millis }.take(5),
        mostImproved = changes.minByOrNull { it.value }?.takeIf { it.value <= -notableChangeMillis }?.key,
        biggestIncrease = changes.maxByOrNull { it.value }?.takeIf { it.value >= notableChangeMillis }?.key,
        goalDaysMet = week.count { meetsGoals(it, goals) },
        daysCounted = week.size,
        focusedMillis = focusLog.filter { it.day in weekDays }.sumOf { it.focusedMillis },
        unlocksPerDay = if (week.isEmpty()) 0 else week.map { it.unlocks }.average().roundToInt(),
    )
}

private fun averageMillis(days: List<DayUsage>): Long =
    if (days.isEmpty()) 0L else days.sumOf(::totalMillis) / days.size

private fun dailyAverages(days: List<DayUsage>): Map<String, Long> =
    mergeDays(days).apps.mapValues { (_, usage) -> usage.millis / days.size }

private fun changesBetween(current: Map<String, Long>, previousWeek: List<DayUsage>): Map<String, Long> {
    val previous = dailyAverages(previousWeek)
    return (current.keys + previous.keys).associateWith { (current[it] ?: 0L) - (previous[it] ?: 0L) }
}

fun insights(history: List<DayUsage>, today: DayUsage, apps: List<AppInfo>): List<String> {
    val finished = history.filter { it.day < today.day }.sortedBy { it.day }
    val recent = finished.takeLast(7)
    return listOfNotNull(
        weekdayInsight(finished, today),
        openedInsight(recent, today, apps),
        peakHourInsight(recent),
        lateInsight(recent),
    )
}

private fun weekdayInsight(finished: List<DayUsage>, today: DayUsage): String? {
    val weekday = weekdayOf(today.day)
    val sameWeekday = finished.filter { weekdayOf(it.day) == weekday }.takeLast(4)
    val usual = averageMillis(sameWeekday)
    val current = totalMillis(today)
    if (sameWeekday.size < 2 || usual < MINUTE_MILLIS || current < MINUTE_MILLIS) return null
    val name = weekday.name.lowercase().replaceFirstChar { it.uppercase() }
    val difference = current - usual
    if (difference < MINUTE_MILLIS) {
        return "${formatDuration(current)} so far. Your average $name ends at ${formatDuration(usual)}."
    }
    return "${formatDuration(current)} so far, ${formatDuration(difference)} more than your average $name."
}

private fun openedInsight(recent: List<DayUsage>, today: DayUsage, apps: List<AppInfo>): String? {
    val launchers = apps.filter { it.isLauncher }.map { it.packageName }.toSet()
    val top = today.apps.values.filter { it.packageName !in launchers }.maxByOrNull { it.opens } ?: return null
    if (top.opens < 5) return null
    val label = labelOf(top.packageName, apps)
    val sentence = "You opened $label ${top.opens} times today"
    if (recent.size < 3) return "$sentence, more than any other app."
    val usual = recent.map { it.apps[top.packageName]?.opens ?: 0 }.average().roundToInt()
    return "$sentence. Your daily average is $usual."
}

private fun peakHourInsight(recent: List<DayUsage>): String? {
    if (recent.size < 3) return null
    val hours = hourlyTotals(mergeDays(recent)).map { it / recent.size }
    val peak = hours.indices.maxBy { hours[it] }
    if (hours[peak] < notableChangeMillis) return null
    val from = formatClock(peak * 60)
    val to = formatClock((peak + 1) % 24 * 60)
    return "Your busiest hour is $from to $to, with ${formatDuration(hours[peak])} a day."
}

private fun lateInsight(recent: List<DayUsage>): String? {
    if (recent.size < 3) return null
    val hours = hourlyTotals(mergeDays(recent))
    val late = lateHours.sumOf { hours[it] } / recent.size
    if (late < 2 * notableChangeMillis) return null
    return "You use your phone ${formatDuration(
        late
    )} a day between ${formatClock(23 * 60)} and ${formatClock(4 * 60)}."
}

fun labelOf(packageName: String, apps: List<AppInfo>): String =
    apps.firstOrNull { it.packageName == packageName }?.label ?: packageName

fun toCsv(history: List<DayUsage>, apps: List<AppInfo>): String {
    val labels = apps.associate { it.packageName to it.label }
    val rows = history.sortedBy { it.day }.flatMap { usage ->
        usage.apps.values.sortedWith(compareByDescending<AppUsage> { it.millis }.thenBy { it.packageName }).map { app ->
            listOf(
                usage.day,
                app.packageName,
                labels[app.packageName] ?: app.packageName,
                String.format(Locale.ROOT, "%.1f", app.millis.toDouble() / MINUTE_MILLIS),
                app.opens.toString(),
                app.notifications.toString(),
            )
        }
    }
    val header = listOf("day", "package", "label", "minutes", "opens", "notifications")
    return (listOf(header) + rows).joinToString(
        ""
    ) { row -> row.joinToString(",", postfix = "\n", transform = ::csvField) }
}

private fun csvField(text: String): String {
    val needsQuotes = text.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || text != text.trim()
    return if (needsQuotes) "\"${text.replace("\"", "\"\"")}\"" else text
}
