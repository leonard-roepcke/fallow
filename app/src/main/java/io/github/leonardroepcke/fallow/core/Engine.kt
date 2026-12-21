package io.github.leonardroepcke.fallow.core

data class RuleProgress(
    val rule: Rule,
    val activeNow: Boolean,
    val used: Long,
    val limit: Long?,
    val fraction: Float?,
    val status: String,
)

fun decide(
    config: Config,
    runtime: RuntimeState,
    today: DayUsage,
    foreground: Foreground,
    now: Moment,
): Decision {
    val scene = Scene(config, runtime, today, foreground, now)
    val states = config.rules.filter { matchesRule(it, config, foreground) }.map { ruleState(it, scene) }
    return focusBlock(scene, foreground)
        ?: bedtimeBlock(scene, foreground)
        ?: strongestBlock(states)
        ?: allowance(scene, foreground, states)
}

fun guardBlock(config: Config): Decision.Block? {
    if (!config.strictMode.enabled || !config.strictMode.guardsSettings) return null
    return Decision.Block(Cause.ByGuard, "guard", "Strict mode protects these settings", null, Bypass.None)
}

fun mutedPackages(
    config: Config,
    runtime: RuntimeState,
    today: DayUsage,
    installed: Set<String>,
    now: Moment,
): Set<String> {
    val scene = Scene(config, runtime, today, null, now)
    val mutingRules = config.rules.filter { it.mutesNotifications && blocksAt(ruleState(it, scene), now) }
    val focus = runtime.focus?.takeIf { it.profile.silencesNotifications && isFocusing(it, now) }
    val bedtime = config.bedtime.takeIf { it.silencesNotifications && isBedtime(it, now) }
    return installed.filter { packageName ->
        val app = Foreground(packageName, sessionStartedAt = now.epochMillis)
        val isRuleMuted = mutingRules.any {
            packageName !in it.excludedPackages && matchesApp(it.targets, config, packageName)
        }
        val isFocusMuted = focus != null && focusBlocks(focus.profile, config, app)
        isRuleMuted || isFocusMuted || (bedtime != null && !isAllowedAtBedtime(bedtime, config, app))
    }.toSet()
}

fun isBedtime(bedtime: Bedtime, now: Moment): Boolean =
    bedtime.enabled && isInWindows(listOf(bedtime.window), now)

fun earnedMillisLeft(runtime: RuntimeState): Long = runtime.earnedMillis.coerceAtLeast(0)

private fun focusBlock(scene: Scene, foreground: Foreground): Decision.Block? {
    val focus = scene.runtime.focus ?: return null
    if (!isFocusBlocking(scene, focus, foreground, scene.now)) return null
    val until = focusProgress(focus, scene.now).phaseEndsAt
    return Decision.Block(
        cause = Cause.ByFocus(focus),
        subject = FOCUS_SUBJECT,
        reason = "Focus until ${describeTime(until, scene.now)}",
        until = until,
        bypass = bypassFor(focusPolicy(focus.profile), FOCUS_SUBJECT, scene.config, scene.runtime, scene.now),
    )
}

private fun isFocusBlocking(scene: Scene, focus: ActiveFocus, foreground: Foreground, at: Moment): Boolean =
    isFocusing(focus, at) &&
        focusGrantEnd(scene, focus, at) == null &&
        focusBlocks(focus.profile, scene.config, foreground)

private fun focusGrantEnd(scene: Scene, focus: ActiveFocus, at: Moment): Long? {
    val grants = scene.runtime.grants.filter { it.grantedAt >= focus.startedAt }
    return activeGrantEnd(scene.runtime.copy(grants = grants), FOCUS_SUBJECT, at)
}

private fun bedtimeBlock(scene: Scene, foreground: Foreground): Decision.Block? {
    val bedtime = scene.config.bedtime
    if (!isBedtimeBlocking(scene, foreground, scene.now)) return null
    val until = windowsEnd(listOf(bedtime.window), scene.now)
    return Decision.Block(
        cause = Cause.ByBedtime,
        subject = BEDTIME_SUBJECT,
        reason = if (until == null) "Bedtime" else "Bedtime until ${describeTime(until, scene.now)}",
        until = until,
        bypass = bypassFor(bedtimePolicy(bedtime), BEDTIME_SUBJECT, scene.config, scene.runtime, scene.now),
    )
}

private fun isBedtimeBlocking(scene: Scene, foreground: Foreground, at: Moment): Boolean {
    val bedtime = scene.config.bedtime
    return bedtime.blocksApps &&
        isBedtime(bedtime, at) &&
        activeGrantEnd(scene.runtime, BEDTIME_SUBJECT, at) == null &&
        !isAllowedAtBedtime(bedtime, scene.config, foreground)
}

private fun isAllowedAtBedtime(bedtime: Bedtime, config: Config, foreground: Foreground): Boolean =
    isIgnored(config, foreground.packageName) || matchesAllowed(bedtime.allowed, config, foreground)

private fun strongestBlock(states: List<RuleState>): Decision.Block? = states
    .filter { blocksAt(it, it.scene.now) }
    .map { state -> state to blockEnd(state, state.scene.now) }
    .maxWithOrNull(
        compareBy<Pair<RuleState, Long?>>(
            { (state, _) -> state.rule.condition !is Condition.OpenDelay },
            { (state, _) -> state.rule.strictness },
            { (_, until) -> until ?: Long.MAX_VALUE },
        ),
    )
    ?.let { (state, until) -> ruleBlock(state, until) }

private fun ruleBlock(state: RuleState, until: Long?): Decision.Block {
    val scene = state.scene
    val policy = rulePolicy(state.rule)
    return Decision.Block(
        cause = Cause.ByRule(state.rule),
        subject = ruleSubject(state.rule),
        reason = blockReason(state, until),
        until = until,
        bypass = bypassFor(policy, ruleSubject(state.rule), scene.config, scene.runtime, scene.now),
        earnedMinutesUsable = earnedMinutesUsable(policy, scene.runtime),
    )
}

private fun blockReason(state: RuleState, until: Long?): String {
    val now = state.scene.now
    return when (val condition = state.rule.condition) {
        Condition.Always, is Condition.Schedule ->
            if (until == null) "Always blocked" else "Blocked until ${describeTime(until, now)}"
        is Condition.DailyLimit -> "Daily limit of ${formatDuration(dailyLimitMillis(state, condition, now))} reached"
        is Condition.HourlyLimit -> "Hourly limit of ${minutesLabel(condition.minutes)} reached"
        is Condition.OpenLimit -> "Daily limit of ${opensLabel(condition.opens.toLong())} reached"
        is Condition.SessionLimit -> "Session limit of ${minutesLabel(condition.minutes)} reached"
        is Condition.OpenDelay -> "Wait ${condition.seconds} s before opening"
    }
}

private fun allowance(scene: Scene, foreground: Foreground, states: List<RuleState>): Decision.Allow {
    val nextRule = states
        .mapNotNull { state -> nextRuleBlock(state)?.let { state.rule to it } }
        .minByOrNull { (_, blockedAt) -> blockedAt }
    val nextOther = listOfNotNull(nextFocusBlock(scene, foreground), nextBedtimeBlock(scene, foreground)).minOrNull()
    val next = listOfNotNull(nextRule?.second, nextOther).minOrNull() ?: return Decision.Allow()
    return Decision.Allow(next - scene.now.epochMillis, nextRule?.takeIf { it.second == next }?.first)
}

private fun nextFocusBlock(scene: Scene, foreground: Foreground): Long? {
    val focus = scene.runtime.focus ?: return null
    return firstBlock(
        now = scene.now,
        blocks = { isFocusBlocking(scene, focus, foreground, it) },
        changes = { listOf(focusProgress(focus, it).phaseEndsAt, focusGrantEnd(scene, focus, it)) },
    )
}

private fun nextBedtimeBlock(scene: Scene, foreground: Foreground): Long? {
    val bedtime = scene.config.bedtime
    if (!bedtime.enabled || !bedtime.blocksApps) return null
    return firstBlock(
        now = scene.now,
        blocks = { isBedtimeBlocking(scene, foreground, it) },
        changes = {
            listOf(nextWindowStart(listOf(bedtime.window), it), activeGrantEnd(scene.runtime, BEDTIME_SUBJECT, it))
        },
    )
}
