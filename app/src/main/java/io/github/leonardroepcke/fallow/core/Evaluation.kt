package io.github.leonardroepcke.fallow.core

private const val HORIZON_MILLIS = 24 * HOUR_MILLIS
private const val MAX_STEPS = 80

data class Scene(
    val config: Config,
    val runtime: RuntimeState,
    val today: DayUsage,
    val foreground: Foreground?,
    val now: Moment,
)

data class RuleState(val rule: Rule, val usage: RuleUsage, val scene: Scene)

fun ruleState(rule: Rule, scene: Scene): RuleState = RuleState(rule, usageOf(rule, scene.config, scene.today), scene)

fun ruleSubject(rule: Rule): String = "rule:${rule.id}"

fun appliesAt(rule: Rule, config: Config, at: Moment): Boolean =
    rule.enabled && !hasExpired(rule, at) && weekdayOf(dayAt(config, at)) in rule.days

fun hasExpired(rule: Rule, at: Moment): Boolean = rule.expiresAt != null && rule.expiresAt <= at.epochMillis

fun blocksAt(state: RuleState, at: Moment): Boolean =
    appliesAt(state.rule, state.scene.config, at) && suspendedUntil(state, at) == null && isExhausted(state, at)

fun isBlockingUnsuspended(state: RuleState, at: Moment): Boolean =
    appliesAt(state.rule, state.scene.config, at) && isExhausted(state, at)

fun suspendedUntil(state: RuleState, at: Moment): Long? {
    val untilGrant = activeGrantEnd(state.scene.runtime, ruleSubject(state.rule), at)
        .takeIf { state.rule.condition !is Condition.OpenDelay }
    return listOfNotNull(untilGrant, pauseEnd(state, at)).maxOrNull()
}

fun activeGrantEnd(runtime: RuntimeState, subject: String, at: Moment): Long? = runtime.grants
    .filter { it.subject == subject && it.grantedAt <= at.epochMillis && at.epochMillis < it.until }
    .maxOfOrNull { it.until }

fun pauseEnd(state: RuleState, at: Moment): Long? {
    val canPause = state.rule.strictness != Strictness.STRICT && !state.scene.config.strictMode.enabled
    return state.scene.runtime.rulesPausedUntil?.takeIf { canPause && at.epochMillis < it }
}

private fun isExhausted(state: RuleState, at: Moment): Boolean = when (val condition = state.rule.condition) {
    Condition.Always -> true
    is Condition.DailyLimit -> usedToday(state, at) >= dailyLimitMillis(state, condition, at)
    is Condition.HourlyLimit -> usedThisHour(state, at) >= condition.minutes * MINUTE_MILLIS
    is Condition.OpenLimit -> hasNoOpensLeft(state, condition, at)
    is Condition.SessionLimit -> breakEnd(state, at) != null || isSessionOver(state, condition, at)
    is Condition.Schedule -> isInWindows(condition.windows, at)
    is Condition.OpenDelay -> isWaitingToOpen(state)
}

fun usedToday(state: RuleState, at: Moment): Long {
    if (isUsageDay(state, at)) return state.usage.millis + elapsedInUse(state, at)
    val dayStart = dayBounds(dayAt(state.scene.config, at), at, state.scene.config.preferences.dayStartHour).first
    return minOf(elapsedInUse(state, at), at.epochMillis - dayStart)
}

fun usedThisHour(state: RuleState, at: Moment): Long {
    val local = localTime(at)
    val recorded = if (isUsageDay(state, at)) state.usage.hourly[local.hour] else 0L
    return recorded + minOf(elapsedInUse(state, at), at.epochMillis - hourStart(at))
}

fun dailyLimitMillis(state: RuleState, limit: Condition.DailyLimit, at: Moment): Long =
    minutesOn(limit, weekdayOf(dayAt(state.scene.config, at))) * MINUTE_MILLIS

fun minutesOn(limit: Condition.DailyLimit, day: Weekday): Int = limit.minutesByDay[day] ?: limit.minutes

fun breakEnd(state: RuleState, at: Moment): Long? =
    state.scene.runtime.breaks[state.rule.id]?.takeIf { it > at.epochMillis }

fun sessionEnd(state: RuleState, limit: Condition.SessionLimit): Long? {
    val opened = state.scene.foreground?.sessionStartedAt ?: return null
    val lastBreak = state.scene.runtime.breaks[state.rule.id] ?: opened
    return maxOf(opened, lastBreak) + limit.minutes * MINUTE_MILLIS
}

fun isUsageDay(state: RuleState, at: Moment): Boolean = dayAt(state.scene.config, at) == state.scene.today.day

fun dayAt(config: Config, at: Moment): String = logicalDay(at, config.preferences.dayStartHour)

fun dayEnd(config: Config, at: Moment): Long =
    dayBounds(dayAt(config, at), at, config.preferences.dayStartHour).last + 1

fun blockEnd(state: RuleState, at: Moment): Long? {
    val config = state.scene.config
    val conditionEnd = when (val condition = state.rule.condition) {
        Condition.Always, is Condition.OpenDelay -> null
        is Condition.DailyLimit, is Condition.OpenLimit -> dayEnd(config, at)
        is Condition.HourlyLimit -> minOf(hourEnd(at), dayEnd(config, at))
        is Condition.SessionLimit -> breakEnd(state, at) ?: (at.epochMillis + condition.breakMinutes * MINUTE_MILLIS)
        is Condition.Schedule -> windowsEnd(condition.windows, at)
    }
    return listOfNotNull(conditionEnd, ruleDaysEnd(state.rule, config, at), state.rule.expiresAt).minOrNull()
}

fun nextRuleBlock(state: RuleState): Long? =
    firstBlock(state.scene.now, { blocksAt(state, it) }, { nextRuleChange(state, it) })

fun firstBlock(now: Moment, blocks: (Moment) -> Boolean, changes: (Moment) -> List<Long?>): Long? {
    var at = now
    repeat(MAX_STEPS) {
        if (blocks(at)) return at.epochMillis
        val next = changes(at).filterNotNull().filter { it > at.epochMillis }.minOrNull() ?: return null
        if (next - now.epochMillis > HORIZON_MILLIS) return null
        at = at.copy(epochMillis = next)
    }
    return null
}

private fun nextRuleChange(state: RuleState, at: Moment): List<Long?> {
    val nextDay = dayEnd(state.scene.config, at)
    if (!appliesAt(state.rule, state.scene.config, at)) return listOf(nextDay)
    return conditionChanges(state, at) + listOf(nextDay, suspendedUntil(state, at), state.rule.expiresAt)
}

private fun conditionChanges(state: RuleState, at: Moment): List<Long?> =
    when (val condition = state.rule.condition) {
        Condition.Always, is Condition.OpenLimit, is Condition.OpenDelay -> emptyList()
        is Condition.DailyLimit ->
            listOf(at.epochMillis + dailyLimitMillis(state, condition, at) - usedToday(state, at))
        is Condition.HourlyLimit ->
            listOf(at.epochMillis + condition.minutes * MINUTE_MILLIS - usedThisHour(state, at), hourEnd(at))
        is Condition.SessionLimit -> listOf(sessionEnd(state, condition), breakEnd(state, at))
        is Condition.Schedule -> listOf(nextWindowStart(condition.windows, at))
    }

private fun hasNoOpensLeft(state: RuleState, limit: Condition.OpenLimit, at: Moment): Boolean {
    val opens = if (isUsageDay(state, at)) state.usage.opens else 0
    val isOpen = state.scene.foreground != null
    return if (isOpen) opens > limit.opens else opens >= limit.opens
}

private fun isSessionOver(state: RuleState, limit: Condition.SessionLimit, at: Moment): Boolean =
    sessionEnd(state, limit)?.let { it <= at.epochMillis } ?: false

private fun isWaitingToOpen(state: RuleState): Boolean {
    val opened = state.scene.foreground?.sessionStartedAt ?: return false
    return state.scene.runtime.grants.none { it.subject == ruleSubject(state.rule) && it.grantedAt >= opened }
}

private fun elapsedInUse(state: RuleState, at: Moment): Long =
    if (state.scene.foreground == null) 0L else at.epochMillis - state.scene.now.epochMillis

private fun hourStart(at: Moment): Long {
    val local = localTime(at)
    return at.epochMillis - local.minute * MINUTE_MILLIS - local.second * 1_000L - local.nano / 1_000_000
}

private fun ruleDaysEnd(rule: Rule, config: Config, at: Moment): Long? {
    if (rule.days.size == Weekday.entries.size) return null
    val ends = generateSequence(at) { at.copy(epochMillis = dayEnd(config, it)) }.take(Weekday.entries.size + 1)
    return ends.firstOrNull { weekdayOf(dayAt(config, it)) !in rule.days }?.epochMillis
}
