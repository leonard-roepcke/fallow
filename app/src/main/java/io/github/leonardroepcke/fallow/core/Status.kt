package io.github.leonardroepcke.fallow.core

data class StatusText(val title: String, val text: String?, val countsDownTo: Long? = null)

private fun screenTime(config: Config, usedMillis: Long): String {
    val goal = config.goals.dailyScreenMinutes?.let { " of ${formatDuration(it * 60_000L)}" }.orEmpty()
    return "${formatDuration(usedMillis)}$goal today"
}

private const val SHOWN_AHEAD_MILLIS = 3 * HOUR_MILLIS

private fun wholeMinutes(millis: Long): Long = (millis + MINUTE_MILLIS - 1) / MINUTE_MILLIS

fun minutesLeft(remainingMillis: Long): String {
    val minutes = wholeMinutes(remainingMillis)
    return if (minutes == 1L) "1 minute left" else "$minutes minutes left"
}

fun statusOf(
    config: Config,
    focus: ActiveFocus?,
    progress: FocusProgress?,
    usedMillis: Long,
    remainingMillis: Long?,
    appLabel: String?,
): StatusText {
    val used = screenTime(config, usedMillis)
    if (focus == null || progress == null || progress.phase == FocusPhase.DONE) {
        val limit = remainingMillis
            ?.takeIf { appLabel != null && it <= SHOWN_AHEAD_MILLIS }
            ?.let { "$appLabel: ${formatDuration(wholeMinutes(it) * MINUTE_MILLIS)} left" }
        return StatusText(used, limit)
    }
    val phase = if (progress.phase == FocusPhase.BREAK) "Break" else focus.profile.name
    val rounds = if (focus.profile.rounds > 1) ", round ${progress.round} of ${focus.profile.rounds}" else ""
    return StatusText("$phase$rounds", used, progress.phaseEndsAt)
}

fun reportText(report: WeeklyReport): String {
    val average = "${formatDuration(report.dailyAverageMillis)} a day"
    if (report.trend.previous <= 0) return "$average on average."
    val change = report.trend.current * 100 / report.trend.previous - 100
    val comparison = when {
        change == 0L -> "same as the week before"
        change < 0 -> "${-change}% less than the week before"
        else -> "$change% more than the week before"
    }
    return "$average, $comparison."
}

private fun probeOf(rule: Rule, config: Config, now: Moment): Foreground? {
    val target = rule.targets.firstOrNull() ?: return null
    val packageName = when (target) {
        is Target.App -> target.packageName
        is Target.Group -> config.groups.firstOrNull { it.id == target.groupId }?.packages?.firstOrNull()
        else -> "probe"
    }
    return packageName?.let {
        Foreground(
            packageName = it,
            site = (target as? Target.Site)?.domain,
            section = (target as? Target.InApp)?.section,
            sessionStartedAt = now.epochMillis,
        )
    }
}

private fun isRuleBlocking(rule: Rule, config: Config, decide: (Config, Foreground) -> Decision, now: Moment): Boolean {
    val probe = probeOf(rule, config, now) ?: return false
    return decide(config.copy(rules = listOf(rule)), probe) is Decision.Block
}

fun isStrictBlockRunning(
    config: Config,
    focus: ActiveFocus?,
    focusPhase: FocusPhase?,
    bedtimeNow: Boolean,
    now: Moment,
    decide: (Config, Foreground) -> Decision,
): Boolean {
    val strictFocus = focus?.profile?.strictness == Strictness.STRICT && focusPhase != FocusPhase.DONE
    val strictBedtime = bedtimeNow && config.bedtime.blocksApps && config.bedtime.strictness == Strictness.STRICT
    if (strictFocus || strictBedtime) return true
    val quiet = config.copy(bedtime = config.bedtime.copy(enabled = false))
    return quiet.rules
        .filter { it.enabled && it.strictness == Strictness.STRICT && it.condition !is Condition.OpenDelay }
        .any { isRuleBlocking(it, quiet, decide, now) }
}
