package io.github.leonardroepcke.fallow.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

const val MINUTE_MILLIS = 60_000L
const val HOUR_MILLIS = 60 * MINUTE_MILLIS
const val DAY_MILLIS = 24 * HOUR_MILLIS

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val LAST_HOUR = 23

fun logicalDay(moment: Moment, dayStartHour: Int): String {
    val local = localTime(moment)
    val startsToday = local.hour >= dayStartHour.coerceIn(0, LAST_HOUR)
    val date = if (startsToday) local.toLocalDate() else local.toLocalDate().minusDays(1)
    return date.toString()
}

fun dayBounds(day: String, moment: Moment, dayStartHour: Int): LongRange {
    val date = LocalDate.parse(day)
    val start = dayStart(date, dayStartHour, moment.zone)
    val end = dayStart(date.plusDays(1), dayStartHour, moment.zone)
    return start until end
}

fun weekdayOf(day: String): Weekday = weekdayOf(LocalDate.parse(day))

fun weekdayOf(date: LocalDate): Weekday = Weekday.entries[date.dayOfWeek.ordinal]

fun daysBefore(day: String, count: Int): String = LocalDate.parse(day).minusDays(count.toLong()).toString()

fun formatDuration(millis: Long): String {
    val minutes = millis.coerceAtLeast(0) / MINUTE_MILLIS
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        millis in 1 until MINUTE_MILLIS -> "<1 min"
        hours == 0L -> "$rest min"
        rest == 0L -> "$hours h"
        else -> "$hours h $rest min"
    }
}

fun formatClock(minuteOfDay: Int): String {
    val minutes = Math.floorMod(minuteOfDay, MINUTES_PER_DAY)
    return String.format(Locale.ROOT, "%02d:%02d", minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
}

fun localTime(moment: Moment): ZonedDateTime = Instant.ofEpochMilli(moment.epochMillis).atZone(moment.zone)

private fun dayStart(date: LocalDate, dayStartHour: Int, zone: ZoneId): Long =
    date.atTime(dayStartHour.coerceIn(0, LAST_HOUR), 0).atZone(zone).toInstant().toEpochMilli()
