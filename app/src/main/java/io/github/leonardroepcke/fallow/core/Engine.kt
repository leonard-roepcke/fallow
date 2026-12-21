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
): Decision = TODO()

fun mutedPackages(config: Config, runtime: RuntimeState, today: DayUsage, installed: Set<String>, now: Moment): Set<String> =
    TODO()

fun ruleProgress(rule: Rule, config: Config, runtime: RuntimeState, today: DayUsage, now: Moment): RuleProgress = TODO()

fun isBedtime(bedtime: Bedtime, now: Moment): Boolean = TODO()

fun focusProgress(focus: ActiveFocus, now: Moment): FocusProgress = TODO()

fun earnedMillisLeft(runtime: RuntimeState): Long = TODO()

fun describeCondition(condition: Condition): String = TODO()

fun describeTarget(target: Target, config: Config, apps: List<AppInfo>): String = TODO()
