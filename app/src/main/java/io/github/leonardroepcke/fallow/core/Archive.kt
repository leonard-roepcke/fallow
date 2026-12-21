package io.github.leonardroepcke.fallow.core

enum class ArchiveSource { EVENTS, COARSE, IMPORTED }

data class ArchivedDay(val usage: DayUsage, val source: ArchiveSource)

fun coversDay(events: List<UsageEvent>, bounds: LongRange): Boolean = events.any { it.at < bounds.first }

fun richestDay(candidates: List<ArchivedDay>): ArchivedDay? =
    candidates.maxWithOrNull(compareBy({ totalMillis(it.usage) }, { it.usage.apps.size }))

fun shouldStore(existing: ArchivedDay?, candidate: ArchivedDay): Boolean =
    existing == null || totalMillis(candidate.usage) > totalMillis(existing.usage)

fun chooseArchive(fromEvents: DayUsage, isCovered: Boolean, coarse: DayUsage?): ArchivedDay? {
    val measured = ArchivedDay(fromEvents, ArchiveSource.EVENTS)
    if (isCovered) return measured
    val partial = measured.takeIf { totalMillis(fromEvents) > 0 }
    return richestDay(listOfNotNull(partial, coarse?.let { ArchivedDay(it, ArchiveSource.COARSE) }))
}

fun withExtras(
    usage: DayUsage,
    sites: Map<String, Long>,
    sections: Map<Section, Long>,
    notifications: Map<String, Int>,
): DayUsage {
    val names = usage.apps.keys + notifications.keys
    return usage.copy(
        apps = names.associateWith { name ->
            (usage.apps[name] ?: AppUsage(name)).copy(notifications = notifications[name] ?: 0)
        },
        sites = sites,
        sections = sections,
    )
}

fun withoutExtras(usage: DayUsage): DayUsage =
    usage.copy(
        apps = usage.apps.mapValues { it.value.copy(notifications = 0) },
        sites = emptyMap(),
        sections = emptyMap()
    )

fun withoutPackages(usage: DayUsage, ignoredPackages: Set<String>): DayUsage =
    usage.copy(apps = usage.apps.filterKeys { it !in ignoredPackages })
