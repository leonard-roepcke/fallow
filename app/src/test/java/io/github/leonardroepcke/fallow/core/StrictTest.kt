package io.github.leonardroepcke.fallow.core

import io.github.leonardroepcke.fallow.core.EngineFixtures.CHAT
import io.github.leonardroepcke.fallow.core.EngineFixtures.VIDEO
import io.github.leonardroepcke.fallow.core.EngineFixtures.at
import io.github.leonardroepcke.fallow.core.EngineFixtures.configOf
import io.github.leonardroepcke.fallow.core.EngineFixtures.rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictTest {
    private val media = AppGroup("media", "Media", setOf(CHAT, VIDEO))
    private val limit = rule(Condition.DailyLimit(30), Target.Group("media")).copy(strictness = Strictness.FIRM)
    private val bedtime = Bedtime(enabled = true, greyscale = true, allowed = listOf(Target.App("com.clock")))
    private val profile = FocusProfile("deep", "Deep", targets = listOf(Target.App("com.notes")))
    private val base = Config(
        groups = listOf(media),
        rules = listOf(limit),
        focusProfiles = listOf(profile),
        bedtime = bedtime,
        strictMode = StrictMode(enabled = true, pinHash = "abc"),
    )

    private fun withRule(change: Rule.() -> Rule): Config = base.copy(rules = listOf(limit.change()))

    private fun loosened(before: Condition, after: Condition): Boolean =
        isLoosening(configOf(rule(before)), configOf(rule(after)))

    private fun assertLoosening(vararg changes: Config) =
        changes.forEachIndexed { i, next -> assertTrue("change $i", isLoosening(base, next)) }

    private fun assertNotLoosening(vararg changes: Config) =
        changes.forEachIndexed { i, next -> assertFalse("change $i", isLoosening(base, next)) }

    @Test
    fun weakerRulesLoosen() = assertLoosening(
        base.copy(rules = emptyList()),
        withRule { copy(id = "renamed") },
        withRule { copy(enabled = false) },
        withRule { copy(strictness = Strictness.SOFT) },
        withRule { copy(days = everyDay - Weekday.SUNDAY) },
        withRule { copy(excludedPackages = setOf(CHAT)) },
        withRule { copy(extraMinutesPerDay = 11) },
        withRule { copy(acceptsEarnedTime = true) },
        withRule { copy(targets = listOf(Target.App(CHAT))) },
        withRule { copy(condition = Condition.DailyLimit(31)) },
        withRule { copy(condition = Condition.DailyLimit(30, mapOf(Weekday.SUNDAY to 40))) },
        withRule { copy(condition = Condition.HourlyLimit(1)) },
        withRule { copy(condition = Condition.Always) },
        base.copy(rules = listOf(limit, limit.copy(strictness = Strictness.SOFT))),
    )

    @Test
    fun indirectChangesLoosen() = assertLoosening(
        base.copy(groups = listOf(media.copy(packages = setOf(CHAT)))),
        base.copy(groups = emptyList()),
        base.copy(preferences = Preferences(dayStartHour = 5)),
        base.copy(preferences = Preferences(dayStartHour = 3)),
        base.copy(preferences = Preferences(softWaitSeconds = 9)),
        base.copy(preferences = Preferences(ignoredPackages = setOf(CHAT))),
        base.copy(strictMode = base.strictMode.copy(enabled = false)),
        base.copy(strictMode = base.strictMode.copy(cooldownHours = 23)),
        base.copy(strictMode = base.strictMode.copy(guardsSettings = false)),
        base.copy(strictMode = base.strictMode.copy(pinHash = null)),
        base.copy(strictMode = base.strictMode.copy(pinHash = "other")),
    )

    @Test
    fun weakerBedtimeAndFocusLoosen() = assertLoosening(
        base.copy(bedtime = bedtime.copy(enabled = false)),
        base.copy(bedtime = bedtime.copy(allowed = bedtime.allowed + Target.App(CHAT))),
        base.copy(bedtime = bedtime.copy(allowed = listOf(Target.EveryApp))),
        base.copy(bedtime = bedtime.copy(window = TimeWindow(23 * 60 + 5, 7 * 60))),
        base.copy(bedtime = bedtime.copy(window = bedtime.window.copy(days = everyDay - Weekday.FRIDAY))),
        base.copy(bedtime = bedtime.copy(blocksApps = false)),
        base.copy(bedtime = bedtime.copy(greyscale = false)),
        base.copy(focusProfiles = emptyList()),
        base.copy(focusProfiles = listOf(profile.copy(targets = profile.targets + Target.App(CHAT)))),
        base.copy(focusProfiles = listOf(profile.copy(mode = FocusMode.BLOCK_SELECTED))),
        base.copy(focusProfiles = listOf(profile.copy(focusMinutes = 24))),
        base.copy(focusProfiles = listOf(profile.copy(breakMinutes = 6))),
        base.copy(focusProfiles = listOf(profile.copy(strictness = Strictness.SOFT))),
    )

    @Test
    fun tighterAndNeutralChangesPass() = assertNotLoosening(
        base,
        withRule { copy(name = "Other", strictness = Strictness.STRICT, extraMinutesPerDay = 5) },
        withRule { copy(condition = Condition.DailyLimit(20)) },
        withRule { copy(targets = listOf(Target.App(CHAT), Target.App(VIDEO), Target.EveryApp)) },
        withRule { copy(mutesNotifications = true) },
        base.copy(rules = base.rules + rule(Condition.Always, id = "new")),
        base.copy(groups = listOf(media.copy(name = "Fun", packages = media.packages + "com.game"))),
        base.copy(bedtime = bedtime.copy(allowed = emptyList(), window = TimeWindow(22 * 60, 8 * 60))),
        base.copy(goals = Goals(dailyScreenMinutes = 500, earnedMinutesPerFocusHour = 60)),
        base.copy(focusProfiles = base.focusProfiles + FocusProfile("new", "New")),
        base.copy(strictMode = base.strictMode.copy(cooldownHours = 48)),
        base.copy(preferences = Preferences(Appearance.DARK, warningMinutes = emptySet(), sendsWeeklyReport = false)),
    )

    @Test
    fun conditionComparisons() {
        val night = TimeWindow(22 * 60, 6 * 60)
        val split = listOf(TimeWindow(22 * 60, 0), TimeWindow(0, 6 * 60))
        assertFalse(loosened(Condition.Schedule(listOf(night)), Condition.Schedule(split)))
        assertTrue(loosened(Condition.Schedule(split), Condition.Schedule(split.take(1))))
        assertFalse(loosened(Condition.SessionLimit(20, 5), Condition.SessionLimit(15, 10)))
        assertTrue(loosened(Condition.SessionLimit(20, 5), Condition.SessionLimit(15, 4)))
        assertTrue(loosened(Condition.OpenLimit(5), Condition.OpenLimit(6)))
        assertTrue(loosened(Condition.OpenDelay(10), Condition.OpenDelay(9)))
        assertTrue(loosened(Condition.HourlyLimit(5), Condition.HourlyLimit(6)))
    }

    @Test
    fun widerSiteCoversSubdomain() {
        val narrow = configOf(rule(Condition.Always, Target.Site("old.reddit.com")))
        val wide = configOf(rule(Condition.Always, Target.Site("reddit.com")))
        assertFalse(isLoosening(narrow, wide))
        assertTrue(isLoosening(wide, narrow))
    }

    @Test
    fun fasterEarningLoosensOnlyWhenRulesAcceptIt() {
        val faster = Goals(earnedMinutesPerFocusHour = 60)
        val earning = withRule { copy(acceptsEarnedTime = true) }
        assertTrue(isLoosening(earning, earning.copy(goals = faster)))
        assertFalse(isLoosening(base, base.copy(goals = faster)))
    }

    @Test
    fun disabledPartsMayChangeFreely() {
        val off = withRule { copy(enabled = false) }
        assertFalse(isLoosening(off, off.copy(rules = emptyList())))
        val relaxed = base.copy(bedtime = bedtime.copy(enabled = false))
        assertFalse(isLoosening(relaxed, relaxed.copy(bedtime = Bedtime(strictness = Strictness.SOFT))))
    }

    @Test
    fun expiryChanges() {
        val until = { end: Long? -> configOf(rule(Condition.Always).copy(expiresAt = end)) }
        assertEquals(
            listOf(true, true, false, false),
            listOf(
                isLoosening(until(null), until(500)),
                isLoosening(until(500), until(400)),
                isLoosening(until(500), until(600)),
                isLoosening(until(500), until(null)),
            ),
        )
        assertFalse(isLoosening(Config(), until(500)))
        val noon = at("2026-06-10T12:00")
        assertFalse(isLoosening(until(noon.epochMillis), Config(), noon))
        assertTrue(isLoosening(until(noon.epochMillis + 1), Config(), noon))
    }
}
