package io.github.leonardroepcke.fallow.core

fun ruleProgress(rule: Rule, config: Config, runtime: RuntimeState, today: DayUsage, now: Moment): RuleProgress {
    val state = ruleState(rule, Scene(config, runtime, today, null, now))
    val used = usedAmount(state)
    val limit = limitAmount(state)
    return RuleProgress(
        rule = rule,
        activeNow = blocksAt(state, now),
        used = used,
        limit = limit,
        fraction = limit?.let { if (it <= 0) 1f else (used.toFloat() / it).coerceIn(0f, 1f) },
        status = statusOf(state, used, limit),
    )
}

fun describeCondition(condition: Condition): String = when (condition) {
    Condition.Always -> "Always blocked"
    is Condition.DailyLimit -> {
        val varies = condition.minutesByDay.values.any { it != condition.minutes }
        "${minutesLabel(condition.minutes)} a day" + if (varies) ", varies by weekday" else ""
    }
    is Condition.HourlyLimit -> "${minutesLabel(condition.minutes)} an hour"
    is Condition.OpenLimit -> "${opensLabel(condition.opens.toLong())} a day"
    is Condition.SessionLimit ->
        "${minutesLabel(condition.minutes)} at a time, then ${minutesLabel(condition.breakMinutes)} break"
    is Condition.Schedule -> "Blocked " + condition.windows.joinToString(", ", transform = ::windowLabel)
    is Condition.OpenDelay -> "${condition.seconds} s wait before opening"
}

fun describeTarget(target: Target, config: Config, apps: List<AppInfo>): String = when (target) {
    is Target.App -> apps.firstOrNull { it.packageName == target.packageName }?.label ?: target.packageName
    is Target.Group -> config.groups.firstOrNull { it.id == target.groupId }?.name ?: "Deleted group"
    is Target.Site -> target.domain
    is Target.InApp -> when (target.section) {
        Section.YOUTUBE_SHORTS -> "YouTube Shorts"
        Section.INSTAGRAM_REELS -> "Instagram Reels"
        Section.FACEBOOK_REELS -> "Facebook Reels"
        Section.SNAPCHAT_SPOTLIGHT -> "Snapchat Spotlight"
    }
    Target.EveryApp -> "All apps"
}

fun minutesLabel(minutes: Int): String = formatDuration(minutes * MINUTE_MILLIS)

fun opensLabel(opens: Long): String = if (opens == 1L) "1 open" else "$opens opens"

private fun windowLabel(window: TimeWindow): String =
    if (window.startMinute == window.endMinute) {
        "all day"
    } else {
        "${formatClock(window.startMinute)} to ${formatClock(window.endMinute)}"
    }

private fun usedAmount(state: RuleState): Long {
    val now = state.scene.now
    return when (state.rule.condition) {
        is Condition.HourlyLimit -> usedThisHour(state, now)
        is Condition.OpenLimit, is Condition.OpenDelay -> if (isUsageDay(state, now)) state.usage.opens.toLong() else 0L
        else -> usedToday(state, now)
    }
}

private fun limitAmount(state: RuleState): Long? = when (val condition = state.rule.condition) {
    is Condition.DailyLimit -> dailyLimitMillis(state, condition, state.scene.now)
    is Condition.HourlyLimit -> condition.minutes * MINUTE_MILLIS
    is Condition.OpenLimit -> condition.opens.toLong()
    else -> null
}

private fun statusOf(state: RuleState, used: Long, limit: Long?): String {
    val now = state.scene.now
    val suspended = suspendedUntil(state, now)
    return when {
        !state.rule.enabled -> "Off"
        hasExpired(state.rule, now) -> "Ended"
        !appliesAt(state.rule, state.scene.config, now) -> "Not active today"
        suspended != null && pauseEnd(state, now) == suspended -> "Paused until ${describeTime(suspended, now)}"
        suspended != null -> "Extra time until ${describeTime(suspended, now)}"
        blocksAt(state, now) -> blockedStatus(state, now)
        else -> openStatus(state, limit?.minus(used), now)
    }
}

private fun blockedStatus(state: RuleState, now: Moment): String {
    val until = blockEnd(state, now)
    val end = until?.let { " until ${describeTime(it, now)}" }.orEmpty()
    return when (state.rule.condition) {
        is Condition.DailyLimit, is Condition.HourlyLimit, is Condition.OpenLimit -> "Limit reached$end"
        is Condition.SessionLimit -> "Break$end"
        else -> if (until == null) "Always blocked" else "Blocked$end"
    }
}

private fun openStatus(state: RuleState, left: Long?, now: Moment): String =
    when (val condition = state.rule.condition) {
        is Condition.DailyLimit -> "${formatDuration(left ?: 0)} left"
        is Condition.HourlyLimit -> "${formatDuration(left ?: 0)} left this hour"
        is Condition.OpenLimit -> "${opensLabel(left ?: 0)} left"
        is Condition.Schedule ->
            nextWindowStart(condition.windows, now)?.let { "Starts ${describeTime(it, now)}" } ?: "Not scheduled"
        else -> describeCondition(condition)
    }
