package io.github.leonardroepcke.fallow.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val NAMES_SHOWN = 3
private val longDate = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)

fun minutesText(minutes: Int): String = if (minutes == 0) "0 min" else formatDuration(minutes * MINUTE_MILLIS)

fun hoursText(hours: Int): String = when {
    hours == 1 -> "1 hour"
    hours == 24 -> "1 day"
    hours > 0 && hours % 24 == 0 -> "${hours / 24} days"
    else -> "$hours hours"
}

fun dayName(day: Weekday): String = day.name.lowercase(Locale.ENGLISH).replaceFirstChar(Char::uppercaseChar)

fun joinNames(names: List<String>, conjunction: String = "and"): String = when (names.size) {
    0 -> ""
    1 -> names.single()
    else -> "${names.dropLast(1).joinToString(", ")} $conjunction ${names.last()}"
}

fun shortNames(names: List<String>): String =
    if (names.size <= NAMES_SHOWN) joinNames(names) else joinNames(names.take(NAMES_SHOWN - 1) + moreText(names.size))

private fun moreText(count: Int): String = "${count - NAMES_SHOWN + 1} more"

fun describeDays(days: Set<Weekday>): String {
    val weekend = setOf(Weekday.SATURDAY, Weekday.SUNDAY)
    return when (days) {
        emptySet<Weekday>() -> "on no day"
        everyDay -> "every day"
        everyDay - weekend -> "on weekdays"
        weekend -> "on weekends"
        else -> "on ${joinNames(days.sorted().map(::dayName))}"
    }
}

fun describeWindow(window: TimeWindow): String {
    val hours = if (window.startMinute == window.endMinute) {
        "all day"
    } else {
        "from ${formatClock(window.startMinute)} to ${formatClock(window.endMinute)}"
    }
    return "$hours ${describeDays(window.days)}"
}

private fun zoned(epochMillis: Long, now: Moment): ZonedDateTime =
    Instant.ofEpochMilli(epochMillis).atZone(now.zone)

private fun describeDate(date: LocalDate, today: LocalDate): String {
    val distance = ChronoUnit.DAYS.between(today, date)
    return when (distance) {
        0L -> ""
        1L -> "tomorrow "
        in 2L..6L -> "on ${dayName(Weekday.entries[date.dayOfWeek.value - 1])} "
        else -> "on ${date.format(longDate)} "
    }
}

fun describeInstant(epochMillis: Long, now: Moment): String {
    val target = zoned(epochMillis, now)
    val clock = formatClock(target.hour * 60 + target.minute)
    return "${describeDate(target.toLocalDate(), zoned(now.epochMillis, now).toLocalDate())}at $clock"
}

fun describeRecordDay(day: String, today: String): String = when (day) {
    today -> "Today"
    daysBefore(today, 1) -> "Yesterday"
    else -> LocalDate.parse(day).format(longDate)
}

fun countdownText(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0) + 999) / 1000
    val tail = "%02d:%02d".format(Locale.ENGLISH, seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$tail" else tail
}

fun describeResult(result: ChangeResult, appliedMessage: String?, now: Moment): String? = when (result) {
    ChangeResult.Applied -> appliedMessage
    is ChangeResult.Delayed -> {
        val start = describeInstant(result.appliesAt, now)
        "This makes a block weaker, so it applies $start. Nothing changes until then."
    }
    is ChangeResult.Refused -> "Not changed. ${result.reason.trimEnd('.')}."
}

private fun subjectOf(rule: Rule, config: Config, apps: List<AppInfo>): String {
    val names = shortNames(rule.targets.filter { it != Target.EveryApp }.map { describeTarget(it, config, apps) })
    if (Target.EveryApp !in rule.targets) return names
    val excluded = rule.excludedPackages.map { describeTarget(Target.App(it), config, apps) }
    return if (excluded.isEmpty()) "every app" else "every app except ${shortNames(excluded)}"
}

private fun isShared(rule: Rule): Boolean =
    rule.targets.size > 1 || rule.targets.any { it is Target.Group || it == Target.EveryApp }

private fun describeDailyLimit(limit: DailyLimitText): String {
    val total = if (limit.shared) " in total" else ""
    val values = everyDay.intersect(limit.days).map { limit.condition.minutesByDay[it] ?: limit.condition.minutes }
    val low = values.minOrNull() ?: limit.condition.minutes
    val high = values.maxOrNull() ?: limit.condition.minutes
    if (low == high) return "Limits ${limit.subject} to ${minutesText(low)} a day$total"
    return "Limits ${limit.subject} to between ${minutesText(low)} and ${minutesText(high)}$total, set per weekday"
}

private data class DailyLimitText(
    val condition: Condition.DailyLimit,
    val subject: String,
    val shared: Boolean,
    val days: Set<Weekday>,
)

private fun describeEffect(rule: Rule, subject: String): String {
    val total = if (isShared(rule)) " in total" else ""
    return when (val condition = rule.condition) {
        Condition.Always -> "Blocks $subject all day"
        is Condition.DailyLimit -> describeDailyLimit(DailyLimitText(condition, subject, isShared(rule), rule.days))
        is Condition.HourlyLimit -> "Limits $subject to ${minutesText(condition.minutes)} per hour$total"
        is Condition.OpenLimit -> "Lets you open $subject ${timesText(condition.opens)} a day$total"
        is Condition.SessionLimit ->
            "Stops $subject after ${minutesText(condition.minutes)} without a break, " +
                "then blocks for ${minutesText(condition.breakMinutes)}"
        is Condition.Schedule -> "Blocks $subject ${joinNames(condition.windows.map(::describeWindow))}"
        is Condition.OpenDelay -> "Shows a ${condition.seconds} second pause each time you open $subject"
    }
}

fun timesText(count: Int): String = if (count == 1) "once" else "$count times"

fun describeBypass(strictness: Strictness, extraMinutesPerDay: Int, waitSeconds: Int): String = when (strictness) {
    Strictness.SOFT -> "To get past it you wait $waitSeconds seconds and choose how many minutes you want."
    Strictness.FIRM -> "To get past it you type a sentence, for at most ${minutesText(extraMinutesPerDay)} a day."
    Strictness.STRICT -> "There is no way past it."
}

fun ruleSummary(rule: Rule, config: Config, apps: List<AppInfo>): String {
    val hasOwnDays = rule.condition is Condition.Schedule && rule.days == everyDay
    val days = if (hasOwnDays) "" else ", ${describeDays(rule.days)}"
    val bypass = describeBypass(rule.strictness, rule.extraMinutesPerDay, config.preferences.softWaitSeconds)
    val sentences = listOfNotNull(
        "${describeEffect(rule, subjectOf(rule, config, apps))}$days.",
        bypass.takeIf { rule.condition !is Condition.OpenDelay },
        "Earned focus time can extend it.".takeIf { rule.acceptsEarnedTime },
        "Notifications are hidden while it blocks.".takeIf { rule.mutesNotifications },
    )
    return sentences.joinToString(" ")
}

fun profileSummary(profile: FocusProfile): String {
    val rounds = if (profile.rounds == 1) {
        minutesText(profile.focusMinutes)
    } else {
        "${profile.rounds} rounds of ${minutesText(profile.focusMinutes)}, " +
            "${minutesText(profile.breakMinutes)} break"
    }
    val mode = when (profile.mode) {
        FocusMode.ALLOW_SELECTED -> "only chosen apps stay open"
        FocusMode.BLOCK_SELECTED -> "chosen apps are blocked"
    }
    return "$rounds, $mode"
}

private fun ruleChanges(before: List<Rule>, after: List<Rule>): List<String> {
    val removed = before.filter { rule -> after.none { it.id == rule.id } }.map { "${it.name} is deleted" }
    val changed = after.mapNotNull { rule ->
        val old = before.firstOrNull { it.id == rule.id }
        when {
            old == null -> "${rule.name} is added"
            old == rule -> null
            old.enabled && !rule.enabled -> "${rule.name} is turned off"
            else -> "${rule.name} changes"
        }
    }
    return removed + changed
}

private fun strictModeChange(before: StrictMode, after: StrictMode): String? = when {
    before == after -> null
    before.enabled && !after.enabled -> "Strict mode is turned off"
    else -> "Strict mode settings change"
}

fun describeChanges(before: Config, after: Config): List<String> = listOfNotNull(
    strictModeChange(before.strictMode, after.strictMode),
    "Bedtime changes".takeIf { before.bedtime != after.bedtime },
    "Groups change".takeIf { before.groups != after.groups },
    "Focus profiles change".takeIf { before.focusProfiles != after.focusProfiles },
    "Goals change".takeIf { before.goals != after.goals },
    "General settings change".takeIf { before.preferences != after.preferences },
) + ruleChanges(before.rules, after.rules)
