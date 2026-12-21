package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodecTest {
    private val conditions = listOf(
        Condition.Always,
        Condition.DailyLimit(30, mapOf(Weekday.MONDAY to 10)),
        Condition.HourlyLimit(5),
        Condition.OpenLimit(3),
        Condition.SessionLimit(20, 5),
        Condition.Schedule(listOf(TimeWindow(1380, 420, setOf(Weekday.FRIDAY)))),
        Condition.OpenDelay(8),
    )
    private val targets = listOf(
        Target.App("com.chat"),
        Target.Group("media"),
        Target.Site("reddit.com"),
        Target.InApp(Section.YOUTUBE_SHORTS),
        Target.EveryApp,
    )
    private val config = Config(
        groups = listOf(AppGroup("media", "Media", setOf("com.video"))),
        rules = conditions.mapIndexed { i, condition ->
            Rule(
                "rule$i",
                "Rule $i",
                targets,
                condition,
                expiresAt = 9L * i
            )
        },
        strictMode = StrictMode(pinHash = hashPin("1234")),
    )

    @Test
    fun configSurvivesARoundTrip() = assertEquals(config, decodeConfig(encodeConfig(config)))

    @Test
    fun runtimeSurvivesARoundTrip() {
        val runtime = RuntimeState(
            focus = ActiveFocus(FocusProfile("deep", "Deep"), 5),
            focusLog = listOf(FocusRecord("2026-06-10", "Deep", 60, true)),
            grants = listOf(Grant("focus", "2026-06-10", 1, 2, false)),
            breaks = mapOf("limit" to 7),
            pending = PendingChange(config, 9),
            attempts = listOf(BlockAttempt("2026-06-10", "com.chat", 2, 1)),
            earnedMillis = 3,
            rulesPausedUntil = 4,
        )
        assertEquals(runtime, decodeRuntime(encodeRuntime(runtime)))
    }

    @Test
    fun toleratesUnknownKeysAndRejectsGarbage() {
        assertEquals(Config(), decodeConfig("""{"future": 1, "goals": {"other": true}}"""))
        val garbage = listOf("", "nope", "[]", """{"rules": 5}""", """{"rules": [{"id": "x"}]}""")
        assertEquals(garbage.map { null }, garbage.map(::decodeConfig))
        assertNull(decodeRuntime("{"))
    }

    @Test
    fun pinHashIsStableAndHidesThePin() {
        assertEquals(hashPin("1234"), hashPin("1234"))
        assertNotEquals(hashPin("1234"), hashPin("1235"))
        assertEquals(64, hashPin("1234").length)
    }

    @Test
    fun rebaseKeepsIndependentChangesOfBothSides() {
        val current = config.copy(rules = config.rules.drop(1), goals = Goals(dailyUnlocks = 40))
        val pending = config.copy(rules = config.rules.dropLast(1), goals = Goals(dailyFocusMinutes = 60))
        val merged = rebaseConfig(config, current, pending)
        assertEquals(config.rules.drop(1).dropLast(1), merged.rules)
        assertEquals(Goals(dailyUnlocks = 40, dailyFocusMinutes = 60), merged.goals)
    }

    @Test
    fun rebaseNeverMixesConditionTypes() {
        val withCondition = { condition: Condition -> Config(rules = listOf(Rule("one", "One", targets, condition))) }
        val merged = rebaseConfig(
            withCondition(Condition.DailyLimit(30)),
            withCondition(Condition.OpenLimit(2)),
            withCondition(Condition.DailyLimit(60)),
        )
        assertEquals(withCondition(Condition.OpenLimit(2)), merged)
    }
}
