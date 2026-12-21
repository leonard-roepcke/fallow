package io.github.leonardroepcke.fallow.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val DAYS_AHEAD = 8L
private const val MINUTES_IN_DAY = 24 * 60
private const val MINUTES_IN_WEEK = 7 * MINUTES_IN_DAY

fun isInWindows(windows: List<TimeWindow>, at: Moment): Boolean =
    intervalsAround(windows, at, 0).any { at.epochMillis in it }

fun windowsEnd(windows: List<TimeWindow>, at: Moment): Long? {
    val intervals = intervalsAround(windows, at, DAYS_AHEAD).sortedBy { it.first }
    val end = intervals.fold(at.epochMillis) { reached, interval ->
        if (interval.first <= reached) maxOf(reached, interval.last + 1) else reached
    }
    return end.takeIf { it - at.epochMillis < (DAYS_AHEAD - 1) * DAY_MILLIS }
}

fun nextWindowStart(windows: List<TimeWindow>, at: Moment): Long? =
    intervalsAround(windows, at, DAYS_AHEAD).map { it.first }.filter { it > at.epochMillis }.minOrNull()

fun coversWindows(wide: List<TimeWindow>, narrow: List<TimeWindow>): Boolean {
    val covered = weekMinutes(wide)
    return weekMinutes(narrow).withIndex().all { (index, isBlocked) -> !isBlocked || covered[index] }
}

fun hourEnd(at: Moment): Long {
    val hourStart = localTime(at).truncatedTo(ChronoUnit.HOURS)
    val next = hourStart.plusHours(1)
    val end = if (next.hour == hourStart.hour) next.plusHours(1) else next
    return end.toInstant().toEpochMilli()
}

fun describeTime(epochMillis: Long, now: Moment): String {
    val then = localTime(now.copy(epochMillis = epochMillis))
    val clock = formatClock(then.hour * 60 + then.minute)
    val days = ChronoUnit.DAYS.between(localTime(now).toLocalDate(), then.toLocalDate())
    val weekday = weekdayOf(then.toLocalDate()).name.lowercase().replaceFirstChar(Char::uppercaseChar)
    return when {
        days == 0L || epochMillis - now.epochMillis < DAY_MILLIS -> clock
        days < 7 -> "$weekday $clock"
        else -> "${then.toLocalDate()} $clock"
    }
}

private fun intervalsAround(windows: List<TimeWindow>, at: Moment, daysAhead: Long): List<LongRange> {
    val today = localTime(at).toLocalDate()
    return (-1L..daysAhead).flatMap { offset ->
        val date = today.plusDays(offset)
        windows.filter { weekdayOf(date) in it.days }.map { intervalOn(it, date, at.zone) }
    }
}

private fun intervalOn(window: TimeWindow, date: LocalDate, zone: ZoneId): LongRange {
    val (start, end) = minuteSpan(window)
    return instantOf(date, start, zone) until instantOf(date, end, zone)
}

private fun minuteSpan(window: TimeWindow): Pair<Int, Int> = when {
    window.startMinute == window.endMinute -> 0 to MINUTES_IN_DAY
    window.startMinute < window.endMinute -> window.startMinute to window.endMinute
    else -> window.startMinute to window.endMinute + MINUTES_IN_DAY
}

private fun instantOf(date: LocalDate, minute: Int, zone: ZoneId): Long =
    date.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()

private fun weekMinutes(windows: List<TimeWindow>): BooleanArray {
    val minutes = BooleanArray(MINUTES_IN_WEEK)
    for (window in windows) {
        val (start, end) = minuteSpan(window)
        for (day in window.days) {
            val offset = day.ordinal * MINUTES_IN_DAY
            for (minute in start until end) minutes[Math.floorMod(offset + minute, MINUTES_IN_WEEK)] = true
        }
    }
    return minutes
}
