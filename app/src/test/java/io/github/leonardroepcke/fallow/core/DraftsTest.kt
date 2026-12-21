package io.github.leonardroepcke.fallow.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

private val berlin: ZoneId = ZoneId.of("Europe/Berlin")
private val monday = Moment(millisAt(21, 10), berlin)

private fun millisAt(day: Int, hour: Int): Long =
    ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, berlin).toInstant().toEpochMilli()

private val chat = AppInfo("app.chat", "Chat", AppCategory.SOCIAL, false)
private val photos = AppInfo("app.photos", "Photos", AppCategory.SOCIAL, false)
private val chess = AppInfo("app.chess", "Chess", AppCategory.GAME, false)
private val apps = listOf(photos, chat, chess)

private fun chatRule(condition: Condition, strictness: Strictness = Strictness.SOFT) =
    Rule("one", "Chat", listOf(Target.App("app.chat")), condition, strictness = strictness)

class DraftsTest {
    @Test
    fun siteNamesKeepTheirCase() {
        val draft = RuleDraft("site", targets = listOf(Target.Site("en.wikipedia.org")))
        assertEquals("en.wikipedia.org", suggestedName(draft, Config(), apps))
    }

    @Test
    fun everyConditionSurvivesTheEditor() {
        val conditions = listOf(
            Condition.Always,
            Condition.DailyLimit(45, mapOf(Weekday.SUNDAY to 90)),
            Condition.HourlyLimit(5),
            Condition.OpenLimit(3),
            Condition.SessionLimit(20, 40),
            Condition.Schedule(listOf(TimeWindow(60, 120), TimeWindow(1380, 300, setOf(Weekday.FRIDAY)))),
            Condition.OpenDelay(15),
        )
        conditions.map(::chatRule).forEach { rule -> assertEquals(rule, ruleOf(draftOf(rule), Config(), apps)) }
    }

    @Test
    fun everythingKeepsItsExceptions() {
        val rule = Rule("all", "All", listOf(Target.EveryApp), Condition.Always, excludedPackages = setOf("app.chat"))
        assertEquals(rule, ruleOf(draftOf(rule), Config(), apps))
    }

    @Test
    fun switchingFromEverythingDropsExceptions() {
        val draft = RuleDraft("one", "Chat", listOf(Target.App("app.chat")), excludedPackages = setOf("app.chat"))
        assertEquals(emptySet<String>(), ruleOf(draft, Config(), apps).excludedPackages)
    }

    @Test
    fun openDelayIsNeverStrict() {
        val draft = RuleDraft("one", kind = ConditionKind.OPEN_DELAY, strictness = Strictness.STRICT)
        assertEquals(Strictness.SOFT, ruleOf(draft, Config(), apps).strictness)
    }

    @Test
    fun onlyPermanentBlocksHaveNoEnd() {
        val always = RuleDraft("one", kind = ConditionKind.ALWAYS)
        assertTrue(hasNoEnd(always))
        assertFalse(hasNoEnd(always.copy(days = setOf(Weekday.MONDAY))))
        assertFalse(hasNoEnd(always.copy(expiresAt = 5)))
        assertTrue(hasNoEnd(always.copy(kind = ConditionKind.SCHEDULE, windows = listOf(TimeWindow(0, 0)))))
        assertFalse(hasNoEnd(always.copy(kind = ConditionKind.SCHEDULE)))
    }

    @Test
    fun expiryAndAppOnlyKindsAreRespected() {
        val temporary = chatRule(Condition.Always).copy(expiresAt = 5)
        assertEquals(temporary, ruleOf(draftOf(temporary), Config(), apps))
        val site = RuleDraft("one", targets = listOf(Target.Site("reddit.com")), kind = ConditionKind.OPEN_LIMIT)
        assertEquals(setOf(DraftField.TARGETS), ruleProblems(site).keys)
    }

    @Test
    fun problemsNameTheField() {
        assertEquals(setOf(DraftField.TARGETS), ruleProblems(RuleDraft("one")).keys)
        val windows = RuleDraft("one", coversEverything = true, kind = ConditionKind.SCHEDULE, windows = emptyList())
        assertEquals(setOf(DraftField.WINDOWS), ruleProblems(windows).keys)
        val dayless = RuleDraft("one", coversEverything = true, days = emptySet())
        assertEquals(setOf(DraftField.DAYS), ruleProblems(dayless).keys)
    }

    @Test
    fun groupNamesAreUnique() {
        val config = Config(groups = listOf(AppGroup("one", "Social", setOf("app.chat"))))
        assertTrue(DraftField.NAME in groupProblems(AppGroup("two", " social ", setOf("app.chat")), config))
        assertTrue(groupProblems(config.groups.single(), config).isEmpty())
    }

    @Test
    fun domainsAreReducedToTheHost() {
        assertEquals("reddit.com", normalizeDomain(" https://www.Reddit.com/r/all?x=1 "))
        assertEquals("news.bbc.co.uk", normalizeDomain("news.bbc.co.uk:443"))
        assertEquals("münchen.de", normalizeDomain("münchen.de"))
        assertNull(normalizeDomain("reddit"))
        assertNull(normalizeDomain("not a site.com"))
        assertNull(normalizeDomain("-bad.com"))
    }

    @Test
    fun deletingAGroupRemovesItEverywhere() {
        val group = Target.Group("g")
        val config = Config(
            groups = listOf(AppGroup("g", "Social")),
            rules = listOf(
                Rule("only", "Only", listOf(group), Condition.Always),
                Rule("both", "Both", listOf(group, Target.App("app.chat")), Condition.Always),
            ),
            bedtime = Bedtime(allowed = listOf(group)),
        )
        val next = withoutGroup(config, "g")
        assertEquals(listOf("only"), rulesOnlyUsing(config, "g").map { it.id })
        assertEquals(listOf("both"), next.rules.map { it.id })
        assertEquals(listOf(Target.App("app.chat")), next.rules.single().targets)
        assertTrue(next.bedtime.allowed.isEmpty())
    }

    @Test
    fun savingReplacesInPlace() {
        val first = chatRule(Condition.Always)
        val config = withRule(withRule(Config(), first), first.copy(id = "two"))
        val next = withRule(config, first.copy(name = "Renamed"))
        assertEquals(listOf("Renamed", "Chat"), next.rules.map { it.name })
    }

    @Test
    fun appsAreSortedByUseThenName() {
        val sorted = appsByUse(apps, mapOf("app.chess" to 5L))
        assertEquals(listOf("Chess", "Chat", "Photos"), sorted.map { it.label })
        assertEquals(listOf("Chat"), appsByUse(apps, emptyMap(), " cha").map { it.label })
    }

    @Test
    fun templatesPickInstalledApps() {
        val draft = draftFrom(RuleTemplate.SOCIAL_LIMIT, "one", apps)
        assertEquals(listOf(Target.App("app.chat"), Target.App("app.photos")), draft.targets)
        RuleTemplate.entries
            .map { draftFrom(it, "one", apps + chess.copy(category = AppCategory.VIDEO)) }
            .forEach { assertTrue(ruleProblems(it).isEmpty()) }
    }

    @Test
    fun onboardingCanBeSkipped() {
        val skipped = finishedOnboarding(Config(), null, null, apps)
        assertTrue(skipped.preferences.onboardingDone)
        assertTrue(skipped.rules.isEmpty())
        assertEquals(Goals(), skipped.goals)
    }

    @Test
    fun pastingIsDetected() {
        assertTrue(isTyped("ab", "abc"))
        assertTrue(isTyped("abc", "a"))
        assertFalse(isTyped("", "I want this"))
        assertTrue(matchesPhrase("i want this ", "I want this"))
    }

    @Test
    fun pinNeedsFourMatchingDigits() {
        assertEquals("Use at least 4 digits.", pinProblem("123", "123"))
        assertEquals("The two PINs are not the same.", pinProblem("1234", "1235"))
        assertNull(pinProblem("1234", "1234"))
    }

    @Test
    fun earnedOptionsNeverExceedTheBalance() {
        assertEquals(emptyList<Int>(), earnedOptions(0))
        assertEquals(listOf(3), earnedOptions(3))
        assertEquals(listOf(5, 15), earnedOptions(15))
        assertEquals(listOf(5, 15, 30, 60), earnedOptions(200))
    }

    @Test
    fun focusEndIncludesOnlyBreaksBetweenRounds() {
        val profile = FocusProfile("one", "Deep", focusMinutes = 25, breakMinutes = 5, rounds = 2)
        assertEquals(55 * 60_000L, focusEndsAt(ActiveFocus(profile, 0)))
    }
}

class WordingTest {
    @Test
    fun instantsNameTheDay() {
        assertEquals("at 18:00", describeInstant(millisAt(21, 18), monday))
        assertEquals("tomorrow at 04:00", describeInstant(millisAt(22, 4), monday))
        assertEquals("on Thursday at 09:00", describeInstant(millisAt(24, 9), monday))
        assertEquals("on 30 December at 09:00", describeInstant(millisAt(30, 9), monday))
    }

    @Test
    fun resultsAreHonest() {
        assertEquals("Saved.", describeResult(ChangeResult.Applied, "Saved.", monday))
        assertTrue(describeResult(ChangeResult.Delayed(millisAt(22, 10)), "Saved.", monday)!!.contains("tomorrow"))
        assertEquals("Not changed. No.", describeResult(ChangeResult.Refused("No."), "Saved.", monday))
    }

    @Test
    fun daysReadNaturally() {
        assertEquals("on weekdays", describeDays(everyDay - setOf(Weekday.SATURDAY, Weekday.SUNDAY)))
        assertEquals("on Monday and Friday", describeDays(setOf(Weekday.FRIDAY, Weekday.MONDAY)))
    }

    @Test
    fun countdownRoundsUp() {
        assertEquals("25:00", countdownText(25 * 60_000L))
        assertEquals("00:01", countdownText(1))
        assertEquals("1:00:00", countdownText(3_600_000))
        assertEquals("00:00", countdownText(-5))
    }

    @Test
    fun longListsAreShortened() {
        assertEquals("One, Two and Three", shortNames(listOf("One", "Two", "Three")))
        assertEquals("One, Two and 2 more", shortNames(listOf("One", "Two", "Three", "Four")))
    }

    @Test
    fun summaryStatesLimitAndConsequence() {
        val soft = ruleSummary(chatRule(Condition.DailyLimit(30)), Config(), apps)
        assertEquals(
            "Limits Chat to 30 min a day, every day. " +
                "To get past it you wait 10 seconds and choose how many minutes you want.",
            soft,
        )
        val strict = ruleSummary(chatRule(Condition.OpenLimit(1), Strictness.STRICT), Config(), apps)
        assertEquals("Lets you open Chat once a day, every day. There is no way past it.", strict)
    }
}
