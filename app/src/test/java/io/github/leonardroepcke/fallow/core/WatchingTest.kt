package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchingTest {
    private val feed = ActivityKey("app.a", "Feed")
    private val detail = ActivityKey("app.a", "Detail")
    private val other = ActivityKey("app.b", "Main")
    private val block = Decision.Block(Cause.ByBedtime, "bedtime", "", null, Bypass.None)

    @Test
    fun `an app stays visible while it switches its own screens`() {
        val changes = listOf(
            ActivityChange(1, feed, true),
            ActivityChange(2, detail, true),
            ActivityChange(3, feed, false),
        )
        assertEquals(listOf("app.a"), screenOf(resumedActivities(emptyList(), changes)).packages)
    }

    @Test
    fun `reading the last event again changes nothing`() {
        val changes = listOf(
            ActivityChange(1, feed, true),
            ActivityChange(2, feed, false),
            ActivityChange(2, other, true)
        )
        val once = resumedActivities(emptyList(), changes)
        assertEquals(once, resumedActivities(once, changes.drop(1)))
    }

    @Test
    fun `split screen lists both apps with the latest first`() {
        assertEquals(listOf("app.b", "app.a"), screenOf(listOf(feed, other)).packages)
    }

    @Test
    fun `a short absence keeps the session and a long one ends it`() {
        val started = markSessions(emptyMap(), listOf("app.a"), 0)
        val back = markSessions(started, listOf("app.a"), sessionGapMillis)
        assertEquals(0L, back.getValue("app.a").startedAt)
        val late = markSessions(back, listOf("app.a"), 3 * sessionGapMillis)
        assertEquals(3 * sessionGapMillis, late.getValue("app.a").startedAt)
    }

    @Test
    fun `tells what caused a block`() {
        val shorts = Foreground("app.a", "youtube.com", Section.YOUTUBE_SHORTS, 0)
        val allow = Decision.Allow()
        assertNull(judge(shorts) { allow })
        assertEquals(BlockScope.APP, judge(shorts) { block }?.scope)
        assertEquals(BlockScope.SECTION, judge(shorts) { if (it.section != null) block else allow }?.scope)
        assertEquals(BlockScope.SITE, judge(shorts) { if (it.site != null) block else allow }?.scope)
    }

    @Test
    fun `wakes for the next warning and then for the limit`() {
        assertEquals(10_050L, waitMillis(5 * 60_000L + 10_000, setOf(5, 1)))
        assertEquals(20_050L, waitMillis(20_000, setOf(5, 1)))
        assertEquals(longestWaitMillis, waitMillis(null, setOf(5)))
        assertEquals(longestWaitMillis, waitMillis(3_600_000, setOf(5)))
    }

    @Test
    fun `picks the tightest warning that applies`() {
        assertNull(warningDue(6 * 60_000, setOf(5, 1)))
        assertEquals(5, warningDue(5 * 60_000, setOf(5, 1)))
        assertEquals(1, warningDue(30_000, setOf(5, 1)))
    }

    @Test
    fun `warns again only after the limit has moved away`() {
        val warned = warningsUpTo("rule:a", 1, setOf(5, 1))
        assertEquals(setOf(Warning("rule:a", 5), Warning("rule:a", 1)), warned)
        assertEquals(warned, currentWarnings(warned, "rule:a", 30_000))
        assertEquals(setOf(Warning("rule:a", 5)), currentWarnings(warned, "rule:a", 4 * 60_000))
        assertEquals(warned, currentWarnings(warned, "rule:b", 60 * 60_000))
    }
}
