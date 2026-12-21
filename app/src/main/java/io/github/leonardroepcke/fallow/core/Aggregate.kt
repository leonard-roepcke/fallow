package io.github.leonardroepcke.fallow.core

import java.time.Instant
import java.time.temporal.ChronoUnit

private const val mergeGapMillis = 1_000L
private const val sameOpenMillis = 5_000L

private data class Visit(val packageName: String, val start: Long, val end: Long?, val sleeps: Int)

private data class OpenedVisit(val visit: Visit, val isOpen: Boolean)

private data class Front(val packageName: String, val since: Long, val activities: Int)

private data class Track(
    val screenOn: Boolean = true,
    val front: Front? = null,
    val resumedInDark: Front? = null,
    val sleeps: Int = 0,
    val finished: Visit? = null,
)

fun aggregateDay(
    events: List<UsageEvent>,
    day: String,
    now: Moment,
    dayStartHour: Int,
    ignoredPackages: Set<String>,
): DayUsage {
    val bounds = dayBounds(day, now, dayStartHour)
    val range = bounds.first..minOf(bounds.last, now.epochMillis)
    val known = events.filter { it.at <= now.epochMillis }.sortedBy { it.at }
    val visits = withOpens(visitsOf(known))
        .filter { it.visit.packageName !in ignoredPackages && it.visit.packageName != COVER_PACKAGE }
        .mapNotNull { clip(it, range, now.epochMillis) }
    return DayUsage(
        day = day,
        apps = visits.groupBy { it.visit.packageName }.mapValues { (name, own) -> appUsage(name, own, now) },
        unlocks = countUnlocks(known, range),
        firstUseAt = visits.minOfOrNull { it.visit.start },
        lastUseAt = visits.maxOfOrNull { it.visit.end ?: now.epochMillis },
    )
}

fun openSessionStart(events: List<UsageEvent>, packageName: String): Long? =
    frontVisit(events)?.takeIf { it.packageName == packageName }?.start

fun foregroundPackage(events: List<UsageEvent>): String? = frontVisit(events)?.packageName

private fun frontVisit(events: List<UsageEvent>): Visit? =
    visitsOf(events.sortedBy { it.at }).lastOrNull()?.takeIf { it.end == null }

private fun visitsOf(sorted: List<UsageEvent>): List<Visit> {
    val steps = sorted.runningFold(Track(), ::advance)
    val finished = steps.mapNotNull { it.finished }
    val last = steps.last()
    val open = last.front?.let { Visit(it.packageName, it.since, end = null, sleeps = last.sleeps) }
    return mergeShortGaps(finished + listOfNotNull(open))
}

private fun advance(track: Track, event: UsageEvent): Track = when (event.kind) {
    UsageEventKind.RESUMED -> resumed(track.copy(finished = null), event)
    UsageEventKind.PAUSED -> paused(track.copy(finished = null), event)
    UsageEventKind.SCREEN_ON, UsageEventKind.UNLOCKED -> track.copy(
        screenOn = true,
        front = track.front ?: track.resumedInDark?.copy(since = event.at),
        resumedInDark = null,
        finished = null,
    )
    UsageEventKind.SCREEN_OFF -> asleep(track, event.at).copy(screenOn = false)
    UsageEventKind.SHUTDOWN -> asleep(track, event.at)
}

private fun resumed(track: Track, event: UsageEvent): Track {
    val name = event.packageName ?: return track
    if (!track.screenOn) return track.copy(resumedInDark = nextFront(track.resumedInDark, name, event.at))
    val next = nextFront(track.front, name, event.at)
    val finished = if (track.front?.packageName == name) null else finish(track, event.at)
    return track.copy(front = next, finished = finished)
}

private fun nextFront(front: Front?, packageName: String, at: Long): Front =
    if (front?.packageName == packageName) front.copy(activities = front.activities + 1) else Front(packageName, at, 1)

private fun paused(track: Track, event: UsageEvent): Track {
    val name = event.packageName
    if (!track.screenOn) return track.copy(resumedInDark = afterPause(track.resumedInDark, name))
    val next = afterPause(track.front, name)
    return track.copy(front = next, finished = if (next == null) finish(track, event.at) else null)
}

private fun afterPause(front: Front?, packageName: String?): Front? = when {
    front == null || front.packageName != packageName -> front
    front.activities > 1 -> front.copy(activities = front.activities - 1)
    else -> null
}

private fun asleep(track: Track, at: Long): Track =
    Track(screenOn = true, sleeps = track.sleeps + 1, finished = finish(track, at))

private fun finish(track: Track, at: Long): Visit? =
    track.front?.let { Visit(it.packageName, it.since, at, track.sleeps) }

private fun mergeShortGaps(visits: List<Visit>): List<Visit> {
    val merged = ArrayList<Visit>(visits.size)
    for (visit in visits) {
        val previous = merged.lastOrNull()
        val continues = previous != null && isSameStay(previous, visit) &&
            visit.start - (previous.end ?: visit.start) < mergeGapMillis
        if (previous != null && continues) {
            merged[merged.lastIndex] = previous.copy(end = visit.end)
        } else {
            merged += visit
        }
    }
    return merged
}

private fun isSameStay(previous: Visit, visit: Visit): Boolean =
    previous.packageName == visit.packageName && previous.sleeps == visit.sleeps

private fun withOpens(visits: List<Visit>): List<OpenedVisit> {
    val lastEnds = HashMap<String, Long>()
    return visits.mapIndexed { i, visit ->
        val arrives = i == 0 || !isSameStay(visits[i - 1], visit) && !returnsFromCover(visits, i)
        val lastEnd = lastEnds[visit.packageName]
        lastEnds[visit.packageName] = visit.end ?: visit.start
        OpenedVisit(visit, isOpen = arrives && (lastEnd == null || visit.start - lastEnd > sameOpenMillis))
    }
}

private fun returnsFromCover(visits: List<Visit>, index: Int): Boolean =
    index >= 2 && visits[index - 1].packageName == COVER_PACKAGE && isSameStay(visits[index - 2], visits[index])

private fun clip(opened: OpenedVisit, range: LongRange, now: Long): OpenedVisit? {
    val visit = opened.visit
    val end = visit.end ?: now
    if (end < range.first || visit.start > range.last) return null
    if (end == range.first && visit.start < range.first) return null
    val clipped = visit.copy(start = maxOf(visit.start, range.first), end = minOf(end, upperEdge(range, now)))
    return OpenedVisit(clipped, isOpen = opened.isOpen && visit.start in range)
}

private fun upperEdge(range: LongRange, now: Long): Long = if (range.last < now) range.last + 1 else now

private fun appUsage(packageName: String, visits: List<OpenedVisit>, now: Moment): AppUsage {
    val spans = visits.map { it.visit.start to (it.visit.end ?: now.epochMillis) }
    return AppUsage(
        packageName = packageName,
        millis = spans.sumOf { (start, end) -> end - start },
        opens = visits.count { it.isOpen },
        hourlyMillis = hourlyMillis(spans, now),
        longestSessionMillis = spans.maxOf { (start, end) -> end - start },
    )
}

private fun hourlyMillis(spans: List<Pair<Long, Long>>, now: Moment): List<Long> {
    val hours = LongArray(24)
    for ((start, end) in spans) {
        var from = start
        while (from < end) {
            val local = Instant.ofEpochMilli(from).atZone(now.zone)
            val nextHour = local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val to = minOf(end, maxOf(nextHour, from + 1))
            hours[local.hour] += to - from
            from = to
        }
    }
    return hours.toList()
}

private fun countUnlocks(sorted: List<UsageEvent>, range: LongRange): Int {
    val screenChanges = setOf(UsageEventKind.UNLOCKED, UsageEventKind.SCREEN_OFF, UsageEventKind.SHUTDOWN)
    val relevant = sorted.filter { it.kind in screenChanges }
    return relevant.filterIndexed { i, event ->
        val repeated = i > 0 && relevant[i - 1].kind == UsageEventKind.UNLOCKED
        event.kind == UsageEventKind.UNLOCKED && event.at in range && !repeated
    }.size
}
