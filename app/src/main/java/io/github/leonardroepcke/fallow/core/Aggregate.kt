package io.github.leonardroepcke.fallow.core

fun aggregateDay(
    events: List<UsageEvent>,
    day: String,
    now: Moment,
    dayStartHour: Int,
    ignoredPackages: Set<String>,
): DayUsage = TODO()

fun openSessionStart(events: List<UsageEvent>, packageName: String): Long? = TODO()
