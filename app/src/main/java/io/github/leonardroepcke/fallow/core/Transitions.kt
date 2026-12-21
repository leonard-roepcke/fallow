package io.github.leonardroepcke.fallow.core

private const val KEPT_DAYS = 400
private const val MIN_COOLDOWN_HOURS = 1

data class Session(val config: Config, val runtime: RuntimeState)

data class Outcome(val session: Session, val result: ChangeResult)

fun refused(session: Session, reason: String): Outcome = Outcome(session, ChangeResult.Refused(reason))

fun changeConfig(session: Session, next: Config, today: DayUsage, now: Moment): Outcome {
    if (next == session.config) return Outcome(session, ChangeResult.Applied)
    val loosens = isLoosening(session.config, next, now) || loosensStrictFocus(session, next, now)
    if (!loosens) return applyNow(session, next)
    val strictMode = session.config.strictMode
    if (strictMode.enabled && strictMode.cooldownHours > 0) return postpone(session, next, today, now)
    val hold = strictHold(session, next, today, now)
    return when {
        hold != null -> refused(session, hold)
        isHeldWithoutEnd(session, next, today, now) -> postpone(session, next, today, now)
        else -> applyNow(session, next)
    }
}

fun recordAttempt(session: Session, packageName: String, walkedAway: Boolean, now: Moment): Session {
    val day = dayAt(session.config, now)
    val attempts = session.runtime.attempts
    val previous = attempts.firstOrNull { it.day == day && it.packageName == packageName }
        ?: BlockAttempt(day, packageName, 0, 0)
    val walked = previous.walkedAway + if (walkedAway) 1 else 0
    val count = maxOf(previous.count + if (walkedAway) 0 else 1, walked)
    val updated = previous.copy(count = count, walkedAway = walked)
    return session.copy(runtime = session.runtime.copy(attempts = attempts - previous + updated))
}

fun pauseRules(session: Session, minutes: Int, now: Moment): Outcome {
    if (session.config.strictMode.enabled) return refused(session, "Rules can't be paused in strict mode")
    if (minutes < 1) return refused(session, "Choose at least 1 min")
    val until = now.epochMillis + minutes * MINUTE_MILLIS
    return Outcome(session.copy(runtime = session.runtime.copy(rulesPausedUntil = until)), ChangeResult.Applied)
}

fun tick(session: Session, today: DayUsage, foreground: Foreground?, now: Moment): Session {
    val settled = completeFocus(session, now)
    val updated = dropExpiredRules(applyPending(settled, now), now)
    return prune(startBreaks(updated, today, foreground, now), now)
}

private fun applyNow(session: Session, next: Config): Outcome {
    val pending = session.runtime.pending?.let { waiting ->
        waiting.copy(config = rebaseConfig(session.config, next, waiting.config))
    }?.takeIf { it.config != next }
    return Outcome(Session(next, session.runtime.copy(pending = pending)), ChangeResult.Applied)
}

private fun postpone(session: Session, next: Config, today: DayUsage, now: Moment): Outcome {
    val waiting = session.runtime.pending
    val combined = waiting?.let { rebaseConfig(session.config, next, it.config) } ?: next
    if (waiting != null && waiting.config == combined) {
        return Outcome(session, ChangeResult.Delayed(waiting.appliesAt))
    }
    val cooldownHours = session.config.strictMode.cooldownHours.coerceAtLeast(MIN_COOLDOWN_HOURS)
    val cooldownEnd = now.epochMillis + cooldownHours * HOUR_MILLIS
    val appliesAt = maxOf(cooldownEnd, strictHoldEnd(session, combined, today, now))
    val pending = PendingChange(combined, appliesAt)
    return Outcome(session.copy(runtime = session.runtime.copy(pending = pending)), ChangeResult.Delayed(appliesAt))
}

private fun applyPending(session: Session, now: Moment): Session {
    val pending = session.runtime.pending ?: return session
    if (now.epochMillis < pending.appliesAt) return session
    val config = keepTemporaryBlocks(session.config, pending.config, now)
    return Session(config, session.runtime.copy(pending = null))
}

private fun keepTemporaryBlocks(current: Config, next: Config, now: Moment): Config {
    val kept = current.rules.filter { rule ->
        val isRunning = rule.strictness == Strictness.STRICT && rule.expiresAt != null && !hasExpired(rule, now)
        isRunning && isRuleLoosened(rule, current, next)
    }
    val keptIds = kept.map { it.id }.toSet()
    return next.copy(rules = next.rules.filterNot { it.id in keptIds } + kept)
}

private fun dropExpiredRules(session: Session, now: Moment): Session {
    val config = withoutExpired(session.config, now)
    val pending = session.runtime.pending
        ?.let { it.copy(config = withoutExpired(it.config, now)) }
        ?.takeIf { it.config != config }
    return Session(config, session.runtime.copy(pending = pending))
}

private fun withoutExpired(config: Config, now: Moment): Config =
    config.copy(rules = config.rules.filterNot { hasExpired(it, now) })

private fun startBreaks(session: Session, today: DayUsage, foreground: Foreground?, now: Moment): Session {
    if (foreground == null) return session
    val scene = Scene(session.config, session.runtime, today, foreground, now)
    val started = session.config.rules
        .filter { it.condition is Condition.SessionLimit && matchesRule(it, session.config, foreground) }
        .map { ruleState(it, scene) }
        .filter { blocksAt(it, now) && breakEnd(it, now) == null }
        .associate { it.rule.id to breakLength(it.rule) + now.epochMillis }
    return session.copy(runtime = session.runtime.copy(breaks = session.runtime.breaks + started))
}

private fun breakLength(rule: Rule): Long =
    ((rule.condition as? Condition.SessionLimit)?.breakMinutes ?: 0) * MINUTE_MILLIS

private fun prune(session: Session, now: Moment): Session {
    val runtime = session.runtime
    val oldestDay = daysBefore(dayAt(session.config, now), KEPT_DAYS)
    val ruleIds = session.config.rules.map { it.id }.toSet()
    return session.copy(
        runtime = runtime.copy(
            focusLog = runtime.focusLog.filter { it.day >= oldestDay },
            grants = runtime.grants.filter { it.day >= oldestDay },
            attempts = runtime.attempts.filter { it.day >= oldestDay },
            breaks = runtime.breaks.filter { (id, end) -> id in ruleIds && end > now.epochMillis - DAY_MILLIS },
            rulesPausedUntil = runtime.rulesPausedUntil?.takeIf { it > now.epochMillis },
        ),
    )
}
