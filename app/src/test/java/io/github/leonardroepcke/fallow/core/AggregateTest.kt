package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

private val berlin = ZoneId.of("Europe/Berlin")
private const val video = "app.video"
private const val chat = "app.chat"
private const val second = 1_000L
private const val minute = 60 * second

private fun at(text: String): Long = LocalDateTime.parse(text).atZone(berlin).toInstant().toEpochMilli()

private fun noon(offset: Long = 0): Long = at("2026-12-21T12:00:00") + offset

private fun resumed(at: Long, packageName: String) = UsageEvent(at, UsageEventKind.RESUMED, packageName)

private fun paused(at: Long, packageName: String) = UsageEvent(at, UsageEventKind.PAUSED, packageName)

private fun screenOn(at: Long) = UsageEvent(at, UsageEventKind.SCREEN_ON)

private fun screenOff(at: Long) = UsageEvent(at, UsageEventKind.SCREEN_OFF)

private fun unlocked(at: Long) = UsageEvent(at, UsageEventKind.UNLOCKED)

private fun aggregate(
    vararg events: UsageEvent,
    day: String = "2026-12-21",
    now: Long = at("2026-12-21T20:00:00"),
    ignored: Set<String> = emptySet(),
): DayUsage = aggregateDay(events.toList(), day, Moment(now, berlin), 4, ignored)

class AggregateTest {
    @Test
    fun noEventsGiveAnEmptyDay() = assertEquals(DayUsage("2026-12-21"), aggregate())

    @Test
    fun simpleSession() {
        val usage = aggregate(resumed(noon(), video), paused(noon(10 * minute), video))
        val app = usage.apps.getValue(video)
        assertEquals(10 * minute, app.millis)
        assertEquals(1, app.opens)
        assertEquals(10 * minute, app.hourlyMillis[12])
        assertEquals(noon(), usage.firstUseAt)
        assertEquals(noon(10 * minute), usage.lastUseAt)
    }

    @Test
    fun returningFromTheBlockScreenIsNoNewOpen() {
        val usage = aggregate(
            resumed(noon(), video),
            paused(noon(minute), video),
            resumed(noon(minute + 100), COVER_PACKAGE),
            paused(noon(minute + 20 * second), COVER_PACKAGE),
            resumed(noon(minute + 20 * second + 100), video),
            paused(noon(3 * minute), video),
        )
        assertEquals(1, usage.apps.getValue(video).opens)
        assertEquals(listOf(video), usage.apps.keys.toList())
    }

    @Test
    fun overlappingActivitiesAreOneSession() {
        val app = aggregate(
            resumed(noon(), video),
            resumed(noon(minute), video),
            paused(noon(minute + 200), video),
            paused(noon(5 * minute), video),
        ).apps.getValue(video)
        assertEquals(5 * minute, app.millis)
        assertEquals(5 * minute, app.longestSessionMillis)
        assertEquals(1, app.opens)
    }

    @Test
    fun shortPauseBetweenActivitiesIsBridged() {
        val app = aggregate(
            resumed(noon(), video),
            paused(noon(minute), video),
            resumed(noon(minute + 400), video),
            paused(noon(3 * minute), video),
        ).apps.getValue(video)
        assertEquals(3 * minute, app.millis)
        assertEquals(3 * minute, app.longestSessionMillis)
        assertEquals(1, app.opens)
    }

    @Test
    fun longPauseInOneAppIsTwoSessionsButOneOpen() {
        val app = aggregate(
            resumed(noon(), video),
            paused(noon(minute), video),
            resumed(noon(2 * minute), video),
            paused(noon(5 * minute), video),
        ).apps.getValue(video)
        assertEquals(4 * minute, app.millis)
        assertEquals(3 * minute, app.longestSessionMillis)
        assertEquals(1, app.opens)
    }

    @Test
    fun missingPauseEndsWithTheNextApp() {
        val usage = aggregate(
            resumed(noon(), video),
            resumed(noon(2 * minute), chat),
            paused(noon(2 * minute + 100), video),
            paused(noon(3 * minute), chat),
        )
        assertEquals(2 * minute, usage.apps.getValue(video).millis)
        assertEquals(minute, usage.apps.getValue(chat).millis)
    }

    @Test
    fun screenOffAndShutdownEndSessions() {
        listOf(UsageEventKind.SCREEN_OFF, UsageEventKind.SHUTDOWN).forEach { kind ->
            val usage = aggregate(resumed(noon(), video), UsageEvent(noon(minute), kind))
            assertEquals(minute, usage.apps.getValue(video).millis)
        }
    }

    @Test
    fun latePauseAfterScreenOffChangesNothing() {
        val usage = aggregate(resumed(noon(), video), screenOff(noon(minute)), paused(noon(minute + 50), video))
        assertEquals(minute, usage.apps.getValue(video).millis)
    }

    @Test
    fun useAfterScreenOffIsANewOpenAndSession() {
        val app = aggregate(
            resumed(noon(), video),
            screenOff(noon(minute)),
            screenOn(noon(2 * minute)),
            resumed(noon(2 * minute), video),
            paused(noon(3 * minute), video),
        ).apps.getValue(video)
        assertEquals(2, app.opens)
        assertEquals(2 * minute, app.millis)
        assertEquals(minute, app.longestSessionMillis)
    }

    @Test
    fun resumeInTheDarkStartsWithTheScreen() {
        val events = arrayOf(screenOff(noon()), resumed(noon(minute), video))
        assertEquals(emptyMap<String, AppUsage>(), aggregate(*events).apps)
        val app = aggregate(*events, screenOn(noon(5 * minute)), paused(noon(6 * minute), video)).apps.getValue(video)
        assertEquals(minute, app.millis)
    }

    @Test
    fun appPausedInTheDarkDoesNotStart() {
        val usage = aggregate(
            screenOff(noon()),
            resumed(noon(10), video),
            paused(noon(20), video),
            screenOn(noon(minute)),
        )
        assertEquals(emptyMap<String, AppUsage>(), usage.apps)
    }

    @Test
    fun returningWithinFiveSecondsIsNoNewOpen() {
        fun opensAfter(away: Long): Int = aggregate(
            resumed(noon(), video),
            paused(noon(minute), video),
            resumed(noon(minute), chat),
            paused(noon(minute + away), chat),
            resumed(noon(minute + away), video),
            paused(noon(5 * minute), video),
        ).apps.getValue(video).opens
        assertEquals(1, opensAfter(3 * second))
        assertEquals(1, opensAfter(5 * second))
        assertEquals(2, opensAfter(6 * second))
    }

    @Test
    fun sessionIsSplitAtHours() {
        val app = aggregate(
            resumed(at("2026-12-21T12:50:00"), video),
            paused(at("2026-12-21T14:05:00"), video),
        ).apps.getValue(video)
        assertEquals(listOf(10, 60, 5).map { it * minute }, app.hourlyMillis.slice(12..14))
        assertEquals(app.millis, app.hourlyMillis.sum())
    }

    @Test
    fun sessionIsSplitAtTheDayStart() {
        val events = arrayOf(resumed(at("2026-12-21T03:50:00"), video), paused(at("2026-12-21T04:20:00"), video))
        val before = aggregate(*events, day = "2026-12-20").apps.getValue(video)
        val after = aggregate(*events).apps.getValue(video)
        assertEquals(10 * minute, before.millis)
        assertEquals(1, before.opens)
        assertEquals(20 * minute, after.millis)
        assertEquals(0, after.opens)
        assertEquals(at("2026-12-21T04:00:00"), aggregate(*events).firstUseAt)
    }

    @Test
    fun sessionEndingAtTheDayStartBelongsToTheDayBefore() {
        val events = arrayOf(resumed(at("2026-12-21T03:50:00"), video), paused(at("2026-12-21T04:00:00"), video))
        assertEquals(emptyMap<String, AppUsage>(), aggregate(*events).apps)
    }

    @Test
    fun openSessionCountsUntilNow() {
        val usage = aggregate(resumed(noon(), video), now = noon(7 * minute))
        assertEquals(7 * minute, usage.apps.getValue(video).millis)
        assertEquals(noon(7 * minute), usage.lastUseAt)
    }

    @Test
    fun eventsAfterNowAreIgnored() {
        val usage = aggregate(
            resumed(noon(), video),
            paused(noon(7 * minute), video),
            resumed(noon(8 * minute), chat),
            now = noon(5 * minute),
        )
        assertEquals(5 * minute, usage.apps.getValue(video).millis)
        assertEquals(setOf(video), usage.apps.keys)
    }

    @Test
    fun ignoredPackagesLeaveNoTraceButInterrupt() {
        val usage = aggregate(
            resumed(noon(), chat),
            resumed(noon(minute), video),
            resumed(noon(2 * minute), chat),
            resumed(noon(3 * minute), video),
            paused(noon(4 * minute), video),
            ignored = setOf(chat),
        )
        assertEquals(setOf(video), usage.apps.keys)
        assertEquals(2, usage.apps.getValue(video).opens)
        assertEquals(noon(minute), usage.firstUseAt)
    }

    @Test
    fun unlocksCountOncePerScreenPeriodAndDay() {
        val usage = aggregate(
            unlocked(at("2026-12-21T03:00:00")),
            screenOff(at("2026-12-21T03:01:00")),
            unlocked(noon()),
            unlocked(noon(300)),
            screenOff(noon(minute)),
            unlocked(noon(2 * minute)),
        )
        assertEquals(2, usage.unlocks)
    }

    @Test
    fun unsortedEventsAreSorted() {
        val usage = aggregate(paused(noon(minute), video), resumed(noon(), video))
        assertEquals(minute, usage.apps.getValue(video).millis)
    }

    @Test
    fun clockChangeKeepsTheTotal() {
        val app = aggregate(
            resumed(at("2026-10-25T01:30:00"), video),
            paused(at("2026-10-25T03:30:00"), video),
            day = "2026-10-24",
        ).apps.getValue(video)
        assertEquals(180 * minute, app.millis)
        assertEquals(120 * minute, app.hourlyMillis[2])
    }

    @Test
    fun openSessionStartOnlyForTheAppInFront() {
        val events = listOf(resumed(noon(), video), paused(noon(minute), video), resumed(noon(minute), chat))
        assertEquals(noon(minute), openSessionStart(events, chat))
        assertNull(openSessionStart(events, video))
        assertNull(openSessionStart(events + screenOff(noon(2 * minute)), chat))
        assertNull(openSessionStart(emptyList(), chat))
    }

    @Test
    fun openSessionStartBridgesActivityChanges() {
        val events = listOf(resumed(noon(), video), paused(noon(minute), video), resumed(noon(minute + 100), video))
        assertEquals(noon(), openSessionStart(events, video))
    }

    @Test
    fun foregroundPackageFollowsTheEvents() {
        val events = listOf(resumed(noon(), video))
        assertEquals(video, foregroundPackage(events))
        assertNull(foregroundPackage(events + paused(noon(minute), video)))
        assertNull(foregroundPackage(events + screenOff(noon(minute))))
        assertEquals(chat, foregroundPackage(events + resumed(noon(minute), chat)))
    }
}
