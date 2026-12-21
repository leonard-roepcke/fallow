package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class EffectsTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun moment(text: String) = Moment(LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli(), zone)

    private val profile = FocusProfile("focus", "Focus")

    @Test
    fun `finds the next start or end of bedtime`() {
        val window = TimeWindow(23 * 60, 7 * 60)
        assertEquals(moment("2026-03-10T23:00").epochMillis, nextWindowEdge(window, moment("2026-03-10T12:00")))
        assertEquals(moment("2026-03-11T07:00").epochMillis, nextWindowEdge(window, moment("2026-03-10T23:00")))
    }

    @Test
    fun `alarms at the earlier of phase end and bedtime`() {
        val config = Config(bedtime = Bedtime(enabled = true))
        val now = moment("2026-03-10T22:50")
        assertEquals(now.epochMillis + 60_000, nextAlarm(config, now.epochMillis + 60_000, now))
        assertEquals(moment("2026-03-10T23:00").epochMillis, nextAlarm(config, now.epochMillis + 3_600_000, now))
        assertNull(nextAlarm(Config(), null, now))
    }

    @Test
    fun `silences only the focus phase`() {
        assertEquals(true, effectsOf(Config(), false, FocusPhase.FOCUS, profile, 0).silence)
        assertEquals(false, effectsOf(Config(), false, FocusPhase.BREAK, profile, 0).silence)
        assertEquals(Effects(greyscale = false, silence = true), effectsOf(Config(), true, null, null, 0))
    }

    @Test
    fun `turns grey only over the goal`() {
        val config = Config(
            preferences = Preferences(greyscaleWhenOverGoal = true),
            goals = Goals(dailyScreenMinutes = 60)
        )
        assertEquals(false, effectsOf(config, false, null, null, 60 * 60_000L).greyscale)
        assertEquals(true, effectsOf(config, false, null, null, 60 * 60_000L + 1).greyscale)
        assertEquals(false, effectsOf(config.copy(goals = Goals(null)), false, null, null, Long.MAX_VALUE).greyscale)
    }

    @Test
    fun `reports each focus phase change once`() {
        val focus = PhaseMark(1, 1, FocusPhase.FOCUS)
        val rest = PhaseMark(1, 1, FocusPhase.BREAK)
        assertEquals(FocusNews.BREAK_STARTED, focusNews(focus, rest))
        assertEquals(FocusNews.BREAK_OVER, focusNews(rest, PhaseMark(1, 2, FocusPhase.FOCUS)))
        assertEquals(FocusNews.FINISHED, focusNews(focus, focus.copy(phase = FocusPhase.DONE)))
        assertNull(focusNews(focus, null))
        assertNull(focusNews(focus, focus))
        assertNull(focusNews(null, focus))
    }

    @Test
    fun `a report belongs to the week that starts on Monday`() {
        assertEquals("2026-03-09", reportWeek("2026-03-09"))
        assertEquals("2026-03-09", reportWeek("2026-03-15"))
    }
}
