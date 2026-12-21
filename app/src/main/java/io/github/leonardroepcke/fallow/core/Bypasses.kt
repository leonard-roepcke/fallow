package io.github.leonardroepcke.fallow.core

import java.time.LocalDate

const val BEDTIME_SUBJECT = "bedtime"

private const val DEFAULT_EXTRA_MINUTES = 10
private val minuteChoices = listOf(1, 5, 10, 15)

private val challengePhrases = listOf(
    "The train to the lake leaves from platform three at noon.",
    "A small wooden boat is tied to the end of the long pier.",
    "The library closes its side entrance during the winter.",
    "Seven grey stones mark the path between the two fields.",
    "The baker opens the shop before the first bus arrives.",
    "There is a blue bicycle leaning against the garden wall.",
    "The old map shows a bridge that is no longer standing.",
    "Rain is expected in the north and wind along the coast.",
    "The kitchen window faces a yard with two apple trees.",
    "Every second lamp on this street is switched off at one.",
    "The museum keeps its oldest clocks on the second floor.",
    "A narrow road follows the river from here to the mill.",
)

data class GrantPolicy(
    val strictness: Strictness,
    val extraMinutesPerDay: Int,
    val acceptsEarnedTime: Boolean = false,
    val delaySeconds: Int? = null,
)

fun rulePolicy(rule: Rule): GrantPolicy = GrantPolicy(
    strictness = rule.strictness,
    extraMinutesPerDay = rule.extraMinutesPerDay,
    acceptsEarnedTime = rule.acceptsEarnedTime,
    delaySeconds = (rule.condition as? Condition.OpenDelay)?.seconds,
)

fun focusPolicy(profile: FocusProfile): GrantPolicy = GrantPolicy(profile.strictness, DEFAULT_EXTRA_MINUTES)

fun bedtimePolicy(bedtime: Bedtime): GrantPolicy = GrantPolicy(bedtime.strictness, DEFAULT_EXTRA_MINUTES)

fun bypassFor(policy: GrantPolicy, subject: String, config: Config, runtime: RuntimeState, now: Moment): Bypass {
    if (policy.delaySeconds != null) return Bypass.Wait(policy.delaySeconds, emptyList())
    return when (policy.strictness) {
        Strictness.SOFT -> Bypass.Wait(config.preferences.softWaitSeconds, minuteChoices)
        Strictness.FIRM -> challenge(policy, subject, runtime, dayAt(config, now))
        Strictness.STRICT -> Bypass.None
    }
}

fun earnedMinutesUsable(policy: GrantPolicy, runtime: RuntimeState): Int {
    if (!policy.acceptsEarnedTime || policy.delaySeconds != null) return 0
    return (earnedMillisLeft(runtime) / MINUTE_MILLIS).toInt()
}

fun grantBypass(
    session: Session,
    block: Decision.Block,
    minutes: Int,
    useEarnedTime: Boolean,
    now: Moment,
): Outcome {
    val policy = policyFor(session, block.subject) ?: return refused(session, "This block can't be bypassed")
    val problem = grantProblem(session, policy, block.subject, minutes, useEarnedTime, now)
    if (problem != null) return refused(session, problem)
    val grant = Grant(
        subject = block.subject,
        day = dayAt(session.config, now),
        grantedAt = now.epochMillis,
        until = now.epochMillis + minutes.coerceAtLeast(0) * MINUTE_MILLIS,
        fromEarnedTime = useEarnedTime,
    )
    val spent = if (useEarnedTime) minutes * MINUTE_MILLIS else 0L
    val runtime = session.runtime.copy(
        grants = session.runtime.grants + grant,
        earnedMillis = earnedMillisLeft(session.runtime) - spent,
    )
    return Outcome(session.copy(runtime = runtime), ChangeResult.Applied)
}

private fun policyFor(session: Session, subject: String): GrantPolicy? = when (subject) {
    FOCUS_SUBJECT -> session.runtime.focus?.let { focusPolicy(it.profile) }
    BEDTIME_SUBJECT -> bedtimePolicy(session.config.bedtime)
    else -> session.config.rules.firstOrNull { ruleSubject(it) == subject }?.let(::rulePolicy)
}

private fun grantProblem(
    session: Session,
    policy: GrantPolicy,
    subject: String,
    minutes: Int,
    useEarnedTime: Boolean,
    now: Moment,
): String? {
    if (useEarnedTime) return earnedProblem(policy, session.runtime, minutes)
    if (policy.delaySeconds != null) return null
    if (minutes < 1) return "Choose at least 1 min"
    if (policy.strictness == Strictness.STRICT) return "This block is strict and can't be bypassed"
    if (policy.strictness == Strictness.SOFT) return null
    val left = firmMinutesLeft(policy, subject, session.runtime, dayAt(session.config, now))
    return when {
        left == 0 -> "No extra time left today"
        minutes > left -> "Only $left min of extra time left today"
        else -> null
    }
}

private fun earnedProblem(policy: GrantPolicy, runtime: RuntimeState, minutes: Int): String? {
    val usable = earnedMinutesUsable(policy, runtime)
    return when {
        minutes < 1 -> "Choose at least 1 min"
        !policy.acceptsEarnedTime || policy.delaySeconds != null -> "This block does not accept earned time"
        minutes > usable -> "Only $usable min of earned time left"
        else -> null
    }
}

private fun challenge(policy: GrantPolicy, subject: String, runtime: RuntimeState, day: String): Bypass {
    val left = firmMinutesLeft(policy, subject, runtime, day)
    if (left == 0) return Bypass.None
    return Bypass.Challenge(challengePhrase(runtime, day), minuteChoices.filter { it <= left }, left)
}

private fun challengePhrase(runtime: RuntimeState, day: String): String {
    val seed = LocalDate.parse(day).toEpochDay() * 5 + runtime.grants.count { it.day == day }
    return challengePhrases[Math.floorMod(seed, challengePhrases.size)]
}

private fun firmMinutesLeft(policy: GrantPolicy, subject: String, runtime: RuntimeState, day: String): Int {
    val used = runtime.grants
        .filter { it.subject == subject && it.day == day && !it.fromEarnedTime }
        .sumOf { (it.until - it.grantedAt + MINUTE_MILLIS - 1) / MINUTE_MILLIS }
    return (policy.extraMinutesPerDay - used).coerceAtLeast(0).toInt()
}
