package io.github.leonardroepcke.fallow.core

fun isLoosening(before: Config, after: Config): Boolean = isLoosening(before, after, null)

fun isLoosening(before: Config, after: Config, now: Moment?): Boolean {
    val running = before.rules.filterNot { now != null && hasExpired(it, now) }
    return hasDuplicateIds(after) ||
        running.any { isRuleLoosened(it, before, after) } ||
        before.focusProfiles.any { isProfileLoosened(it, before, after) } ||
        isBedtimeLoosened(before, after) ||
        isStrictModeLoosened(before.strictMode, after.strictMode) ||
        arePreferencesLoosened(before.preferences, after.preferences)
}

fun isRuleLoosened(old: Rule, before: Config, after: Config): Boolean {
    if (!old.enabled) return false
    val new = after.rules.firstOrNull { it.id == old.id } ?: return true
    val isWeaker = !new.enabled ||
        new.strictness < old.strictness ||
        !new.days.containsAll(old.days) ||
        !old.excludedPackages.containsAll(new.excludedPackages) ||
        endsEarlier(old.expiresAt, new.expiresAt) ||
        isSwitchedOff(old.mutesNotifications, new.mutesNotifications)
    return isWeaker ||
        allowsMoreExtraTime(old, new, before.goals, after.goals) ||
        !coversTargets(new.targets, after, old.targets, before) ||
        isConditionLoosened(old, new) ||
        (Target.EveryApp in old.targets && ignoresMore(before, after)) ||
        (dependsOnDayStart(old) && startsDayElsewhere(before, after))
}

fun strictHold(session: Session, next: Config, today: DayUsage, now: Moment): String? {
    val reason = heldRules(session, next, today, now).firstNotNullOfOrNull { ruleHoldReason(it, now) }
    if (reason != null) return reason
    if (isBedtimeHeld(session.config, next, now) && bedtimeEnd(session.config, now) != null) {
        return "Bedtime is strict and active right now"
    }
    return if (loosensStrictFocus(session, next, now)) "A strict focus session is running" else null
}

fun isHeldWithoutEnd(session: Session, next: Config, today: DayUsage, now: Moment): Boolean =
    heldRules(session, next, today, now).any { blockEnd(it, now) == null } ||
        (isBedtimeHeld(session.config, next, now) && bedtimeEnd(session.config, now) == null)

private fun isBedtimeHeld(before: Config, next: Config, now: Moment): Boolean =
    before.bedtime.strictness == Strictness.STRICT &&
        isBedtime(before.bedtime, now) &&
        isBedtimeLoosened(before, next)

private fun bedtimeEnd(config: Config, now: Moment): Long? = windowsEnd(listOf(config.bedtime.window), now)

fun loosensStrictFocus(session: Session, next: Config, now: Moment): Boolean {
    val focus = session.runtime.focus?.takeIf { it.profile.strictness == Strictness.STRICT } ?: return false
    val isRunning = focusProgress(focus, now).phase != FocusPhase.DONE
    return isRunning && isFocusReachReduced(focus.profile, focus.profile, session.config, next)
}

fun strictHoldEnd(session: Session, next: Config, today: DayUsage, now: Moment): Long =
    heldRules(session, next, today, now).mapNotNull { blockEnd(it, now) }.maxOrNull() ?: now.epochMillis

private fun heldRules(session: Session, next: Config, today: DayUsage, now: Moment): List<RuleState> {
    val scene = Scene(session.config, session.runtime, today, null, now)
    return session.config.rules
        .filter { it.strictness == Strictness.STRICT }
        .map { ruleState(it, scene) }
        .filter { isBlockingUnsuspended(it, now) && isRuleLoosened(it.rule, session.config, next) }
}

private fun ruleHoldReason(state: RuleState, now: Moment): String? {
    val end = blockEnd(state, now) ?: return null
    return "${state.rule.name} is strict and blocks until ${describeTime(end, now)}"
}

private fun hasDuplicateIds(config: Config): Boolean =
    config.rules.distinctBy { it.id }.size != config.rules.size ||
        config.focusProfiles.distinctBy { it.id }.size != config.focusProfiles.size

private fun isSwitchedOff(before: Boolean, after: Boolean): Boolean = before && !after

private fun endsEarlier(before: Long?, after: Long?): Boolean = after != null && (before == null || after < before)

private fun ignoresMore(before: Config, after: Config): Boolean =
    !before.preferences.ignoredPackages.containsAll(after.preferences.ignoredPackages)

private fun startsDayElsewhere(before: Config, after: Config): Boolean =
    before.preferences.dayStartHour != after.preferences.dayStartHour

private fun dependsOnDayStart(rule: Rule): Boolean {
    val hasDailyBudget = rule.condition is Condition.DailyLimit ||
        rule.condition is Condition.HourlyLimit ||
        rule.condition is Condition.OpenLimit
    return hasDailyBudget || rule.days.size < Weekday.entries.size || rule.strictness == Strictness.FIRM
}

private fun allowsMoreExtraTime(old: Rule, new: Rule, oldGoals: Goals, newGoals: Goals): Boolean {
    val hasHigherCap = old.strictness == Strictness.FIRM &&
        new.strictness == Strictness.FIRM &&
        new.extraMinutesPerDay > old.extraMinutesPerDay
    val earnsFaster = new.acceptsEarnedTime &&
        newGoals.earnedMinutesPerFocusHour > oldGoals.earnedMinutesPerFocusHour
    return hasHigherCap || earnsFaster || (new.acceptsEarnedTime && !old.acceptsEarnedTime)
}

private fun isConditionLoosened(old: Rule, new: Rule): Boolean {
    val before = old.condition
    val after = new.condition
    return when {
        before is Condition.Always && after is Condition.Always -> false
        before is Condition.DailyLimit && after is Condition.DailyLimit ->
            old.days.any { minutesOn(after, it) > minutesOn(before, it) }
        before is Condition.HourlyLimit && after is Condition.HourlyLimit -> after.minutes > before.minutes
        before is Condition.OpenLimit && after is Condition.OpenLimit -> after.opens > before.opens
        before is Condition.SessionLimit && after is Condition.SessionLimit ->
            after.minutes > before.minutes || after.breakMinutes < before.breakMinutes
        before is Condition.Schedule && after is Condition.Schedule -> !coversWindows(after.windows, before.windows)
        before is Condition.OpenDelay && after is Condition.OpenDelay -> after.seconds < before.seconds
        else -> true
    }
}

private fun isProfileLoosened(old: FocusProfile, before: Config, after: Config): Boolean {
    val new = after.focusProfiles.firstOrNull { it.id == old.id } ?: return true
    return new.focusMinutes < old.focusMinutes ||
        new.breakMinutes > old.breakMinutes ||
        new.rounds < old.rounds ||
        new.strictness < old.strictness ||
        isSwitchedOff(old.silencesNotifications, new.silencesNotifications) ||
        isFocusReachReduced(old, new, before, after)
}

private fun isFocusReachReduced(old: FocusProfile, new: FocusProfile, before: Config, after: Config): Boolean {
    if (new.mode != old.mode) return true
    return when (old.mode) {
        FocusMode.BLOCK_SELECTED ->
            !coversTargets(new.targets, after, old.targets, before) ||
                (Target.EveryApp in old.targets && ignoresMore(before, after))
        FocusMode.ALLOW_SELECTED ->
            !coversTargets(old.targets, before, new.targets, after) || ignoresMore(before, after)
    }
}

private fun isBedtimeLoosened(before: Config, after: Config): Boolean {
    val old = before.bedtime
    val new = after.bedtime
    if (!old.enabled) return false
    return !new.enabled ||
        new.strictness < old.strictness ||
        isSwitchedOff(old.blocksApps, new.blocksApps) ||
        isSwitchedOff(old.greyscale, new.greyscale) ||
        isSwitchedOff(old.silencesNotifications, new.silencesNotifications) ||
        !coversWindows(listOf(new.window), listOf(old.window)) ||
        !coversTargets(old.allowed, before, new.allowed, after) ||
        ignoresMore(before, after)
}

private fun isStrictModeLoosened(old: StrictMode, new: StrictMode): Boolean {
    val isPinReplaced = old.pinHash != null && new.pinHash != old.pinHash
    if (!old.enabled) return isPinReplaced
    return isPinReplaced ||
        !new.enabled ||
        new.cooldownHours < old.cooldownHours ||
        isSwitchedOff(old.guardsSettings, new.guardsSettings)
}

private fun arePreferencesLoosened(old: Preferences, new: Preferences): Boolean =
    new.dayStartHour != old.dayStartHour ||
        new.softWaitSeconds < old.softWaitSeconds ||
        !old.ignoredPackages.containsAll(new.ignoredPackages) ||
        isSwitchedOff(old.greyscaleWhenOverGoal, new.greyscaleWhenOverGoal)
