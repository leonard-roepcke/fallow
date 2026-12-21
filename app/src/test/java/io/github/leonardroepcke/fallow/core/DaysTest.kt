package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DaysTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(local: String): Moment = Moment(
        LocalDateTime.parse(local).atZone(berlin).toInstant().toEpochMilli(),
        berlin
    )

    @Test
    fun dayStartsAtConfiguredHour() {
        assertEquals("2026-06-09", logicalDay(at("2026-06-10T03:59"), 4))
        assertEquals("2026-06-10", logicalDay(at("2026-06-10T04:00"), 4))
        assertEquals("2026-06-10", logicalDay(at("2026-06-10T00:00"), 0))
    }

    @Test
    fun dayLengthFollowsClockChanges() {
        val anchor = at("2026-06-10T12:00")
        assertEquals(23 * HOUR_MILLIS, lengthOf(dayBounds("2026-03-28", anchor, 4)))
        assertEquals(25 * HOUR_MILLIS, lengthOf(dayBounds("2026-10-24", anchor, 4)))
        assertEquals(24 * HOUR_MILLIS, lengthOf(dayBounds("2026-06-10", anchor, 4)))
    }

    @Test
    fun boundsAgreeWithLogicalDayWhenStartHourIsSkipped() {
        val bounds = dayBounds("2026-03-29", at("2026-03-29T12:00"), 2)
        assertEquals("2026-03-29", logicalDay(Moment(bounds.first, berlin), 2))
        assertEquals("2026-03-28", logicalDay(Moment(bounds.first - 1, berlin), 2))
        assertEquals("2026-03-29", logicalDay(Moment(bounds.last, berlin), 2))
    }

    @Test
    fun weekdaysAndOffsets() {
        assertEquals(Weekday.MONDAY, weekdayOf("2026-12-21"))
        assertEquals(Weekday.SUNDAY, weekdayOf("2026-12-20"))
        assertEquals("2026-02-28", daysBefore("2026-03-01", 1))
    }

    @Test
    fun formatsDurationsAndClock() {
        val durations = listOf(0L, 5_000L, 5 * MINUTE_MILLIS, HOUR_MILLIS, HOUR_MILLIS + 5 * MINUTE_MILLIS, -5L)
        assertEquals(listOf("0 min", "<1 min", "5 min", "1 h", "1 h 5 min", "0 min"), durations.map(::formatDuration))
        assertEquals(listOf("07:05", "00:00", "23:59"), listOf(425, 1440, -1).map(::formatClock))
    }

    private fun lengthOf(range: LongRange): Long = range.last - range.first + 1
}
