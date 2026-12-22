package io.github.leonardroepcke.fallow.core

const val FOCUS_SUBJECT = "focus"

fun focusProgress(focus: ActiveFocus, now: Moment): FocusProgress {
    val profile = focus.profile
    val rounds = profile.rounds.coerceAtLeast(1)
    val focusMillis = profile.focusMinutes.coerceAtLeast(0) * MINUTE_MILLIS
    val breakMillis = profile.breakMinutes.coerceAtLeast(0) * MINUTE_MILLIS
    val cycle = focusMillis + breakMillis
    val total = rounds * cycle - breakMillis
    val elapsed = (now.epochMillis - focus.startedAt).coerceAtLeast(0)
    if (focusMillis == 0L || elapsed >= total) {
        return FocusProgress(FocusPhase.DONE, rounds, focus.startedAt + total, rounds * focusMillis)
    }
    val finished = elapsed / cycle
    val cycleStart = focus.startedAt + finished * cycle
    val inCycle = elapsed % cycle
    val round = finished.toInt() + 1
    if (inCycle < focusMillis) {
        return FocusProgress(FocusPhase.FOCUS, round, cycleStart + focusMillis, finished * focusMillis + inCycle)
    }
    return FocusProgress(FocusPhase.BREAK, round, cycleStart + cycle, round * focusMillis)
}

fun isFocusing(focus: ActiveFocus, at: Moment): Boolean = focusProgress(focus, at).phase == FocusPhase.FOCUS

fun focusBlocks(profile: FocusProfile, config: Config, foreground: Foreground): Boolean {
    return when (profile.mode) {
        FocusMode.BLOCK_SELECTED -> matchesTargets(profile.targets, config, foreground)
        FocusMode.ALLOW_SELECTED ->
            !matchesAllowed(profile.targets, config, foreground) && !isIgnored(config, foreground.packageName)
    }
}

fun startFocus(session: Session, profile: FocusProfile, now: Moment): Outcome {
    val settled = completeFocus(session, now)
    if (settled.runtime.focus != null) return refused(settled, "A focus session is already running")
    if (profile.focusMinutes < 1 || profile.rounds < 1) return refused(settled, "The focus time is too short")
    val runtime = settled.runtime.copy(focus = ActiveFocus(profile, now.epochMillis))
    return Outcome(settled.copy(runtime = runtime), ChangeResult.Applied)
}

fun stopFocus(session: Session, now: Moment): Outcome {
    val settled = completeFocus(session, now)
    val focus = settled.runtime.focus ?: return Outcome(settled, ChangeResult.Applied)
    if (focus.profile.strictness == Strictness.STRICT) {
        return refused(settled, "This focus session is strict and can't be stopped early")
    }
    val focused = focusProgress(focus, now).focusedMillis
    val runtime = settled.runtime.copy(focus = null)
    val logged = if (focused > 0) withRecord(settled.copy(runtime = runtime), focus, focused, false, now) else runtime
    return Outcome(settled.copy(runtime = logged), ChangeResult.Applied)
}

const val HOLD_TO_STOP = "Firm focus: hold stop in Fallow"

fun quickStopRefusal(focus: ActiveFocus): String? = when (focus.profile.strictness) {
    Strictness.SOFT -> null
    Strictness.FIRM -> HOLD_TO_STOP
    Strictness.STRICT -> "This focus session is strict and can't be stopped early"
}

fun completeFocus(session: Session, now: Moment): Session {
    val focus = session.runtime.focus ?: return session
    val progress = focusProgress(focus, now)
    if (progress.phase != FocusPhase.DONE) return session
    val end = now.copy(epochMillis = progress.phaseEndsAt)
    val logged = withRecord(session, focus, progress.focusedMillis, true, end)
    val rate = session.config.goals.earnedMinutesPerFocusHour.coerceAtLeast(0)
    val earned = progress.focusedMillis * rate / 60
    return session.copy(runtime = logged.copy(focus = null, earnedMillis = earnedMillisLeft(logged) + earned))
}

private fun withRecord(
    session: Session,
    focus: ActiveFocus,
    focusedMillis: Long,
    completed: Boolean,
    end: Moment,
): RuntimeState {
    val day = logicalDay(end, session.config.preferences.dayStartHour)
    val record = FocusRecord(day, focus.profile.name, focusedMillis, completed)
    return session.runtime.copy(focusLog = session.runtime.focusLog + record)
}
