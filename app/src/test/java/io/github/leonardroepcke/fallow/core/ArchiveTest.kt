package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun usage(millis: Long) = DayUsage("2026-12-20", mapOf("video" to AppUsage("video", millis)))

class ArchiveTest {
    @Test
    fun dayIsCoveredWhenEventsReachBackBeforeIt() {
        fun events(vararg times: Long) = times.map { UsageEvent(it, UsageEventKind.SCREEN_ON) }
        assertTrue(coversDay(events(5, 25), 10L..20L))
        assertFalse(coversDay(events(12, 25), 10L..20L))
        assertTrue(coversDay(events(5, 15), 10L..20L))
        assertFalse(coversDay(emptyList(), 10L..20L))
    }

    @Test
    fun coveredDayWinsAndPartialDayYieldsToRicherCoarseData() {
        assertEquals(ArchivedDay(usage(5), ArchiveSource.EVENTS), chooseArchive(usage(5), true, usage(50)))
        assertEquals(ArchivedDay(usage(50), ArchiveSource.COARSE), chooseArchive(usage(5), false, usage(50)))
        assertEquals(ArchivedDay(usage(50), ArchiveSource.EVENTS), chooseArchive(usage(50), false, usage(5)))
        assertNull(chooseArchive(DayUsage("2026-12-20"), false, null))
    }

    @Test
    fun goodDataIsNotReplacedByLess() {
        val stored = ArchivedDay(usage(50), ArchiveSource.EVENTS)
        assertFalse(shouldStore(stored, ArchivedDay(usage(20), ArchiveSource.IMPORTED)))
        assertTrue(shouldStore(stored, ArchivedDay(usage(60), ArchiveSource.IMPORTED)))
        assertTrue(shouldStore(null, ArchivedDay(usage(0), ArchiveSource.EVENTS)))
    }

    @Test
    fun extrasCanBeAddedAndRemoved() {
        val full = withExtras(usage(5), mapOf("a.de" to 3L), mapOf(Section.YOUTUBE_SHORTS to 4L), mapOf("mail" to 2))
        assertEquals(2, full.apps.getValue("mail").notifications)
        assertEquals(5L, full.apps.getValue("video").millis)
        assertEquals(emptyMap<String, Long>(), withoutExtras(full).sites)
        assertEquals(setOf("mail"), withoutPackages(full, setOf("video")).apps.keys)
    }
}
