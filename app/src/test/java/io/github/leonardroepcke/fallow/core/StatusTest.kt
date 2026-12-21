package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class StatusTest {
    private val now = Moment(1_000_000, ZoneOffset.UTC)
    private val block = Decision.Block(Cause.ByBedtime, "bedtime", "", null, Bypass.None)
    private val rule = Rule(
        "one",
        "Videos",
        listOf(Target.App("app.a")),
        Condition.Always,
        strictness = Strictness.STRICT
    )

    private fun isRunning(config: Config, focus: ActiveFocus? = null, phase: FocusPhase? = null): Boolean =
        isStrictBlockRunning(config, focus, phase, bedtimeNow = false, now) { ruleConfig, foreground ->
            if (ruleConfig.rules.any { Target.App(foreground.packageName) in it.targets }) block else Decision.Allow()
        }

    @Test
    fun `rounds the time left up`() {
        assertEquals("1 minute left", minutesLeft(1_000))
        assertEquals("5 minutes left", minutesLeft(5 * 60_000))
    }

    @Test
    fun `a running strict rule counts and a soft one does not`() {
        assertTrue(isRunning(Config(rules = listOf(rule))))
        assertFalse(isRunning(Config(rules = listOf(rule.copy(strictness = Strictness.SOFT)))))
        assertFalse(isRunning(Config(rules = listOf(rule.copy(enabled = false)))))
        assertFalse(isRunning(Config(rules = listOf(rule.copy(condition = Condition.OpenDelay(5))))))
        assertFalse(isRunning(Config(rules = listOf(rule.copy(targets = emptyList())))))
    }

    @Test
    fun `a strict focus counts in its breaks too`() {
        val focus = ActiveFocus(FocusProfile("focus", "Focus", strictness = Strictness.STRICT), 0)
        assertTrue(isRunning(Config(), focus, FocusPhase.BREAK))
        assertFalse(isRunning(Config(), focus, FocusPhase.DONE))
    }
}
