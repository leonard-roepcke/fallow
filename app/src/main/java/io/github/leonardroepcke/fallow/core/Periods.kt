package io.github.leonardroepcke.fallow.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Span { DAY, WEEK, MONTH }

data class Period(val span: Span, val first: String, val last: String) {
    val days: List<String>
        get() {
            val start = LocalDate.parse(first)
            return (0..ChronoUnit.DAYS.between(start, LocalDate.parse(last))).map { start.plusDays(it).toString() }
        }
}

private val shortDay = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val weekdayDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val monthAndYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

fun periodOf(span: Span, today: String, offset: Int): Period {
    val date = LocalDate.parse(today)
    val back = offset.toLong()
    val (first, last) = when (span) {
        Span.DAY -> date.minusDays(back) to date.minusDays(back)
        Span.WEEK -> {
            val monday = date.minusDays(date.dayOfWeek.value - 1L).minusWeeks(back)
            monday to monday.plusDays(6)
        }
        Span.MONTH -> {
            val start = date.withDayOfMonth(1).minusMonths(back)
            start to start.plusMonths(1).minusDays(1)
        }
    }
    return Period(span, first.toString(), last.toString())
}

fun shortDate(day: String): String = LocalDate.parse(day).format(weekdayDate)

fun periodTitle(period: Period, today: String): String = when (period.span) {
    Span.DAY -> when (period.first) {
        today -> "Today"
        daysBefore(today, 1) -> "Yesterday"
        else -> shortDate(period.first)
    }
    Span.WEEK -> "${LocalDate.parse(period.first).format(shortDay)} to ${LocalDate.parse(period.last).format(shortDay)}"
    Span.MONTH -> LocalDate.parse(period.first).format(monthAndYear)
}

fun recordedIn(period: Period, history: List<DayUsage>): List<DayUsage> =
    history.filter { it.day >= period.first && it.day <= period.last }

fun averageOf(total: Long, days: Int): Long = if (days <= 0) 0 else total / days

fun withToday(history: List<DayUsage>, today: DayUsage): List<DayUsage> =
    history.filter { it.day < today.day }.sortedBy { it.day } + today

fun compareDurations(current: Long, previous: Long, reference: String): String {
    val difference = current - previous
    val amount = formatDuration(kotlin.math.abs(difference))
    return when {
        kotlin.math.abs(difference) < MINUTE_MILLIS -> "About the same as $reference"
        difference < 0 -> "$amount less than $reference"
        else -> "$amount more than $reference"
    }
}

fun hoursFrom(dayStartHour: Int): List<Int> = List(24) { (it + dayStartHour) % 24 }

private fun packageOf(section: Section): String = when (section) {
    Section.YOUTUBE_SHORTS -> "com.google.android.youtube"
    Section.INSTAGRAM_REELS -> "com.instagram.android"
    Section.FACEBOOK_REELS -> "com.facebook.katana"
    Section.SNAPCHAT_SPOTLIGHT -> "com.snapchat.android"
}

fun rulesForPackage(packageName: String, config: Config): List<Rule> = config.rules.filter { rule ->
    packageName !in rule.excludedPackages && rule.targets.any { target ->
        when (target) {
            is Target.App -> target.packageName == packageName
            is Target.Group -> config.groups.any { it.id == target.groupId && packageName in it.packages }
            is Target.InApp -> packageOf(target.section) == packageName
            is Target.Site -> false
            Target.EveryApp -> packageName !in config.preferences.ignoredPackages
        }
    }
}
