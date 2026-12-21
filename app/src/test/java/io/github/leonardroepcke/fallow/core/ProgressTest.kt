package io.github.leonardroepcke.fallow.core

import io.github.leonardroepcke.fallow.core.EngineFixtures.CHAT
import io.github.leonardroepcke.fallow.core.EngineFixtures.app
import io.github.leonardroepcke.fallow.core.EngineFixtures.at
import io.github.leonardroepcke.fallow.core.EngineFixtures.grant
import io.github.leonardroepcke.fallow.core.EngineFixtures.later
import io.github.leonardroepcke.fallow.core.EngineFixtures.minutes
import io.github.leonardroepcke.fallow.core.EngineFixtures.rule
import io.github.leonardroepcke.fallow.core.EngineFixtures.usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {
    private val noon = at("2026-06-10T12:30")

    private fun progress(rule: Rule, today: DayUsage = usage(), runtime: RuntimeState = RuntimeState()): RuleProgress =
        ruleProgress(rule, Config(rules = listOf(rule)), runtime, today, noon)

    @Test
    fun dailyLimitProgress() {
        val open = progress(rule(Condition.DailyLimit(40)), usage(app(CHAT, 10)))
        assertEquals(listOf(minutes(10), minutes(40)), listOf(open.used, open.limit))
        assertEquals(0.25f, open.fraction!!, 0.001f)
        assertEquals("30 min left", open.status)
        val reached = progress(rule(Condition.DailyLimit(0)))
        assertTrue(reached.activeNow)
        assertEquals(1f, reached.fraction!!, 0f)
        assertEquals("Limit reached until 04:00", reached.status)
    }

    @Test
    fun statusOfEachCondition() {
        val today = usage(app(CHAT, 4, opens = 3))
        val statuses = listOf(
            Condition.Always,
            Condition.HourlyLimit(10),
            Condition.OpenLimit(4),
            Condition.OpenLimit(3),
            Condition.SessionLimit(20, 5),
            Condition.Schedule(listOf(TimeWindow(18 * 60, 20 * 60))),
            Condition.OpenDelay(10),
        ).map { progress(rule(it), today).status }
        val expected = listOf(
            "Always blocked",
            "6 min left this hour",
            "1 open left",
            "Limit reached until 04:00",
            "20 min at a time, then 5 min break",
            "Starts 18:00",
            "10 s wait before opening",
        )
        assertEquals(expected, statuses)
    }

    @Test
    fun statusOfSuspendedRules() {
        val always = rule(Condition.Always)
        assertEquals("Off", progress(always.copy(enabled = false)).status)
        assertEquals("Not active today", progress(always.copy(days = setOf(Weekday.MONDAY))).status)
        val granted = RuntimeState(grants = listOf(grant(noon, 10)))
        assertEquals("Extra time until 12:40", progress(always, runtime = granted).status)
        val paused = RuntimeState(rulesPausedUntil = later(noon, 5).epochMillis)
        assertEquals("Paused until 12:35", progress(always, runtime = paused).status)
    }

    @Test
    fun describesConditionsAndTargets() {
        val limit = Condition.DailyLimit(90, mapOf(Weekday.SUNDAY to 120))
        assertEquals("1 h 30 min a day, varies by weekday", describeCondition(limit))
        val schedule = Condition.Schedule(listOf(TimeWindow(1380, 420), TimeWindow(0, 0)))
        assertEquals("Blocked 23:00 to 07:00, all day", describeCondition(schedule))
        val config = Config(groups = listOf(AppGroup("media", "Media")))
        val apps = listOf(AppInfo(CHAT, "Chat", AppCategory.SOCIAL, false))
        val targets = listOf(Target.App(CHAT), Target.App("gone"), Target.Group("media"), Target.EveryApp)
        assertEquals(listOf("Chat", "gone", "Media", "All apps"), targets.map { describeTarget(it, config, apps) })
    }
}
