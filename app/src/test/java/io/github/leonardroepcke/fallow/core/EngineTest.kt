package io.github.leonardroepcke.fallow.core

import io.github.leonardroepcke.fallow.core.EngineFixtures.CHAT
import io.github.leonardroepcke.fallow.core.EngineFixtures.VIDEO
import io.github.leonardroepcke.fallow.core.EngineFixtures.allow
import io.github.leonardroepcke.fallow.core.EngineFixtures.app
import io.github.leonardroepcke.fallow.core.EngineFixtures.at
import io.github.leonardroepcke.fallow.core.EngineFixtures.block
import io.github.leonardroepcke.fallow.core.EngineFixtures.configOf
import io.github.leonardroepcke.fallow.core.EngineFixtures.grant
import io.github.leonardroepcke.fallow.core.EngineFixtures.later
import io.github.leonardroepcke.fallow.core.EngineFixtures.minutes
import io.github.leonardroepcke.fallow.core.EngineFixtures.opened
import io.github.leonardroepcke.fallow.core.EngineFixtures.rule
import io.github.leonardroepcke.fallow.core.EngineFixtures.usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val noon = at("2026-06-10T12:30")
    private val empty = usage()
    private val idle = RuntimeState()
    private val nightly = TimeWindow(23 * 60, 7 * 60)

    private fun decideAt(
        config: Config,
        now: Moment = noon,
        today: DayUsage = empty,
        runtime: RuntimeState = idle,
        foreground: Foreground = opened(now),
    ): Decision = decide(config, runtime, today, foreground, now)

    @Test
    fun allowsWithoutRules() = assertEquals(Decision.Allow(), decideAt(Config()))

    @Test
    fun dailyLimitCountsDownThenBlocksUntilDayEnd() {
        val limit = rule(Condition.DailyLimit(30))
        val open = allow(decideAt(configOf(limit), today = usage(app(CHAT, 20))))
        assertEquals(minutes(10), open.remainingMillis)
        assertEquals(limit, open.limitingRule)
        val blocked = block(decideAt(configOf(limit), today = usage(app(CHAT, 30))))
        assertEquals("Daily limit of 30 min reached", blocked.reason)
        assertEquals("rule:limit", blocked.subject)
        assertEquals(at("2026-06-11T04:00").epochMillis, blocked.until)
    }

    @Test
    fun weekdayOverrideUsesLogicalDay() {
        val limit = rule(Condition.DailyLimit(30, mapOf(Weekday.WEDNESDAY to 60)))
        val today = usage(app(CHAT, 40))
        val lateEvening = decideAt(configOf(limit), at("2026-06-11T02:00"), today)
        assertEquals(minutes(20), allow(lateEvening).remainingMillis)
    }

    @Test
    fun remainingTimeCrossesTheDayStart() {
        val now = at("2026-06-11T03:50")
        val open = allow(decideAt(configOf(rule(Condition.DailyLimit(30))), now, usage(app(CHAT, 5))))
        assertEquals(minutes(40), open.remainingMillis)
    }

    @Test
    fun usageOfAnEarlierDayDoesNotCount() {
        val open = decideAt(configOf(rule(Condition.DailyLimit(30))), at("2026-06-11T04:01"), usage(app(CHAT, 90)))
        assertEquals(minutes(30), allow(open).remainingMillis)
    }

    @Test
    fun groupSharesOneBudgetWithoutDoubleCounting() {
        val limit = rule(Condition.DailyLimit(30), Target.Group("media"), Target.App(CHAT))
        val config = configOf(limit).copy(groups = listOf(AppGroup("media", "Media", setOf(CHAT, VIDEO))))
        assertEquals(minutes(5), allow(decideAt(config, today = usage(app(CHAT, 10), app(VIDEO, 15)))).remainingMillis)
        block(decideAt(config, today = usage(app(CHAT, 10), app(VIDEO, 20))))
    }

    @Test
    fun everyAppSkipsIgnoredAndExcludedPackages() {
        val limit = rule(Condition.DailyLimit(30), Target.EveryApp).copy(excludedPackages = setOf(VIDEO))
        val config = configOf(limit).copy(preferences = Preferences(ignoredPackages = setOf("com.maps")))
        val today = usage(app(CHAT, 10), app(VIDEO, 100), app("com.maps", 100))
        assertEquals(minutes(20), allow(decideAt(config, today = today)).remainingMillis)
        val busy = usage(app(CHAT, 100))
        assertEquals(Decision.Allow(), decideAt(config, today = busy, foreground = opened(noon, VIDEO)))
        assertEquals(Decision.Allow(), decideAt(config, today = busy, foreground = opened(noon, "com.maps")))
    }

    @Test
    fun sitesMatchSubdomainsOnly() {
        val config = configOf(rule(Condition.Always, Target.Site("reddit.com")))
        val sites = listOf("old.reddit.com", "reddit.com", "www.reddit.com", "notreddit.com", null)
        val blocked = sites.map { decideAt(config, foreground = opened(noon, "browser", it)) is Decision.Block }
        assertEquals(listOf(true, true, true, false, false), blocked)
    }

    @Test
    fun siteAndSectionTimeCountsTowardsDailyLimit() {
        val targets = arrayOf(Target.Site("reddit.com"), Target.InApp(Section.YOUTUBE_SHORTS))
        val today = DayUsage(
            day = EngineFixtures.WEDNESDAY,
            sites = mapOf("old.reddit.com" to minutes(10), "news.org" to minutes(50)),
            sections = mapOf(Section.YOUTUBE_SHORTS to minutes(5)),
        )
        val config = configOf(rule(Condition.DailyLimit(30), *targets))
        val foreground = opened(noon, "com.google.android.youtube", section = Section.YOUTUBE_SHORTS)
        assertEquals(minutes(15), allow(decideAt(config, today = today, foreground = foreground)).remainingMillis)
        val elsewhere = foreground.copy(section = null)
        assertEquals(Decision.Allow(), decideAt(config, today = today, foreground = elsewhere))
    }

    @Test
    fun hourlyLimitResetsAtTheNextClockHour() {
        val config = configOf(rule(Condition.HourlyLimit(10)))
        val blocked = block(decideAt(config, today = usage(app(CHAT, 10))))
        assertEquals("Hourly limit of 10 min reached", blocked.reason)
        assertEquals(at("2026-06-10T13:00").epochMillis, blocked.until)
        assertEquals(minutes(6), allow(decideAt(config, today = usage(app(CHAT, 4)))).remainingMillis)
        val shortBeforeReset = decideAt(config, at("2026-06-10T12:58"), usage(app(CHAT, 4)))
        assertEquals(minutes(12), allow(shortBeforeReset).remainingMillis)
    }

    @Test
    fun hourlyLimitIgnoresSites() {
        val config = configOf(rule(Condition.HourlyLimit(0), Target.Site("reddit.com")))
        assertEquals(Decision.Allow(), decideAt(config, foreground = opened(noon, "browser", "reddit.com")))
    }

    @Test
    fun hourlyLimitSpansTheRepeatedHour() {
        val now = at("2026-10-25T02:30")
        val today = usage(app(CHAT, 10, hour = 2), day = "2026-10-24")
        val blocked = block(decideAt(configOf(rule(Condition.HourlyLimit(10))), now, today))
        assertEquals(at("2026-10-25T03:00").epochMillis, blocked.until)
    }

    @Test
    fun openLimitAllowsTheLastOpen() {
        val config = configOf(rule(Condition.OpenLimit(5)))
        assertEquals(Decision.Allow(), decideAt(config, today = usage(app(CHAT, 1, opens = 5))))
        val blocked = block(decideAt(config, today = usage(app(CHAT, 1, opens = 6))))
        assertEquals("Daily limit of 5 opens reached", blocked.reason)
    }

    @Test
    fun sessionLimitBlocksDuringBreakAndRestartsAfterIt() {
        val config = configOf(rule(Condition.SessionLimit(20, 5)))
        val foreground = opened(later(noon, -12))
        assertEquals(minutes(8), allow(decideAt(config, foreground = foreground)).remainingMillis)
        val onBreak = idle.copy(breaks = mapOf("limit" to later(noon, 3).epochMillis))
        assertEquals(later(noon, 3).epochMillis, block(decideAt(config, runtime = onBreak)).until)
        val afterBreak = idle.copy(breaks = mapOf("limit" to later(noon, -2).epochMillis))
        val oldSession = opened(later(noon, -60))
        val open = decideAt(config, runtime = afterBreak, foreground = oldSession)
        assertEquals(minutes(18), allow(open).remainingMillis)
    }

    @Test
    fun scheduleCrossesMidnightOnItsStartDay() {
        val window = nightly.copy(days = setOf(Weekday.MONDAY))
        val config = configOf(rule(Condition.Schedule(listOf(window))))
        val times = listOf(
            "2026-06-08T06:00",
            "2026-06-08T23:00",
            "2026-06-09T06:59",
            "2026-06-09T07:00",
            "2026-06-09T23:30"
        )
        assertEquals(
            listOf(false, true, true, false, false),
            times.map { decideAt(config, at(it)) is Decision.Block },
        )
        val blocked = block(decideAt(config, at("2026-06-08T23:30")))
        assertEquals("Blocked until 07:00", blocked.reason)
        assertEquals(minutes(60), allow(decideAt(config, at("2026-06-08T22:00"))).remainingMillis)
    }

    @Test
    fun scheduleFollowsClockChanges() {
        val config = configOf(rule(Condition.Schedule(listOf(nightly))))
        val spring = block(decideAt(config, at("2026-03-28T23:00")))
        assertEquals(7 * HOUR_MILLIS, spring.until!! - at("2026-03-28T23:00").epochMillis)
        val autumn = block(decideAt(config, at("2026-10-24T23:00")))
        assertEquals(9 * HOUR_MILLIS, autumn.until!! - at("2026-10-24T23:00").epochMillis)
    }

    @Test
    fun adjoiningWindowsFormOneBlock() {
        val windows = listOf(TimeWindow(720, 780), TimeWindow(780, 840))
        val blocked = block(decideAt(configOf(rule(Condition.Schedule(windows)))))
        assertEquals(at("2026-06-10T14:00").epochMillis, blocked.until)
        val always = block(decideAt(configOf(rule(Condition.Schedule(listOf(TimeWindow(0, 0)))))))
        assertNull(always.until)
        assertEquals("Always blocked", always.reason)
    }

    @Test
    fun wholeDayWindowCoversTheCalendarDay() {
        val window = TimeWindow(480, 480, setOf(Weekday.WEDNESDAY))
        val config = configOf(rule(Condition.Schedule(listOf(window))))
        val times = listOf("2026-06-10T00:00", "2026-06-10T23:59", "2026-06-11T00:00")
        assertEquals(listOf(true, true, false), times.map { decideAt(config, at(it)) is Decision.Block })
    }

    @Test
    fun ruleDaysUseTheLogicalDay() {
        val config = configOf(rule(Condition.Always).copy(days = setOf(Weekday.WEDNESDAY)))
        val blocked = block(decideAt(config, at("2026-06-11T03:00")))
        assertEquals(at("2026-06-11T04:00").epochMillis, blocked.until)
        assertEquals(Decision.Allow(), decideAt(config, at("2026-06-11T04:00")))
        assertEquals(minutes(30), allow(decideAt(config, at("2026-06-10T03:30"))).remainingMillis)
    }

    @Test
    fun openDelayAppliesToEverySession() {
        val config = configOf(rule(Condition.OpenDelay(8)).copy(strictness = Strictness.STRICT))
        val waiting = block(decideAt(config))
        assertEquals(Bypass.Wait(8, emptyList()), waiting.bypass)
        val granted = idle.copy(grants = listOf(grant(noon, 1)))
        val sameSession = decide(config, granted, empty, opened(noon), later(noon, 90))
        assertEquals(Decision.Allow(), sameSession)
        val nextSession = later(noon, 1).copy(epochMillis = noon.epochMillis + 5_000)
        block(decideAt(config, nextSession, runtime = granted))
    }

    @Test
    fun openDelayYieldsToRealLimits() {
        val delay = rule(Condition.OpenDelay(8), id = "delay").copy(strictness = Strictness.STRICT)
        val blocked = block(decideAt(configOf(delay, rule(Condition.DailyLimit(0)))))
        assertEquals("rule:limit", blocked.subject)
    }

    @Test
    fun grantSuppressesOnlyItsSubjectUntilItEnds() {
        val config = configOf(rule(Condition.DailyLimit(30)))
        val today = usage(app(CHAT, 40))
        val granted = idle.copy(grants = listOf(grant(later(noon, -2), 10)))
        assertEquals(minutes(8), allow(decideAt(config, today = today, runtime = granted)).remainingMillis)
        block(decideAt(config, later(noon, 8), today, granted))
        val foreign = idle.copy(grants = listOf(grant(noon, 10, "rule:other")))
        block(decideAt(config, today = today, runtime = foreign))
    }

    @Test
    fun grantWithUnusedLimitKeepsTheLaterEnd() {
        val granted = idle.copy(grants = listOf(grant(noon, 10)))
        val open = decideAt(configOf(rule(Condition.DailyLimit(30))), today = usage(app(CHAT, 25)), runtime = granted)
        assertEquals(minutes(10), allow(open).remainingMillis)
    }

    @Test
    fun pauseSparesStrictRulesAndEndsInStrictMode() {
        val paused = idle.copy(rulesPausedUntil = later(noon, 15).epochMillis)
        val config = configOf(rule(Condition.Always))
        assertEquals(minutes(15), allow(decideAt(config, runtime = paused)).remainingMillis)
        block(decideAt(configOf(rule(Condition.Always).copy(strictness = Strictness.STRICT)), runtime = paused))
        block(decideAt(config.copy(strictMode = StrictMode(enabled = true)), runtime = paused))
    }

    @Test
    fun strictestRuleWinsThenTheLongest() {
        val soft = rule(Condition.Always, id = "soft")
        val firmShort = rule(Condition.HourlyLimit(0), id = "short").copy(strictness = Strictness.FIRM)
        val firmLong = rule(Condition.DailyLimit(0), id = "long").copy(strictness = Strictness.FIRM)
        assertEquals("rule:long", block(decideAt(configOf(soft, firmLong, firmShort))).subject)
    }

    @Test
    fun focusBeatsBedtimeBeatsRules() {
        val rules = configOf(rule(Condition.Always).copy(strictness = Strictness.STRICT))
        val config = rules.copy(bedtime = Bedtime(enabled = true, window = TimeWindow(0, 0)))
        assertEquals("bedtime", block(decideAt(config)).subject)
        val focus = idle.copy(focus = ActiveFocus(FocusProfile("deep", "Deep"), noon.epochMillis))
        assertEquals("focus", block(decideAt(config, runtime = focus)).subject)
    }

    @Test
    fun bedtimeWarnsBeforeItStarts() {
        val bedtime = Bedtime(enabled = true, window = nightly, allowed = listOf(Target.App("com.clock")))
        val config = Config(bedtime = bedtime)
        val evening = at("2026-06-10T22:45")
        assertEquals(Decision.Allow(minutes(15)), decideAt(config, evening))
        val night = at("2026-06-11T01:00")
        assertEquals("Bedtime until 07:00", block(decideAt(config, night)).reason)
        assertEquals(Decision.Allow(), decideAt(config, night, foreground = opened(night, "com.clock")))
        val granted = idle.copy(grants = listOf(grant(night, 5, "bedtime")))
        assertEquals(minutes(5), allow(decideAt(config, night, runtime = granted)).remainingMillis)
        assertFalse(isBedtime(bedtime.copy(enabled = false), night))
    }

    @Test
    fun limitingRuleIsTheClosestOne() {
        val daily = rule(Condition.DailyLimit(60), id = "daily")
        val session = rule(Condition.SessionLimit(10, 5), id = "session")
        val open = allow(decideAt(configOf(daily, session)))
        assertEquals(minutes(10), open.remainingMillis)
        assertEquals("session", open.limitingRule?.id)
    }

    @Test
    fun firmBypassShrinksWithGrants() {
        val firm = rule(Condition.Always).copy(strictness = Strictness.FIRM, extraMinutesPerDay = 12)
        val fresh = block(decideAt(configOf(firm))).bypass as Bypass.Challenge
        assertEquals(listOf(1, 5, 10), fresh.minuteOptions)
        assertTrue(fresh.phrase.length in 40..70)
        val used = listOf(grant(later(noon, -60), 5), grant(later(noon, -50), 30, earned = true))
        val reduced = block(decideAt(configOf(firm), runtime = idle.copy(grants = used))).bypass as Bypass.Challenge
        assertEquals(7, reduced.minutesLeftToday)
        assertEquals(listOf(1, 5), reduced.minuteOptions)
        val spent = idle.copy(grants = listOf(grant(later(noon, -60), 12)))
        assertEquals(Bypass.None, block(decideAt(configOf(firm), runtime = spent)).bypass)
    }

    @Test
    fun everyChallengePhraseHasAUsableLength() {
        val firm = configOf(rule(Condition.Always).copy(strictness = Strictness.FIRM))
        val phrases = (0L until 12L).map { offset ->
            (block(decideAt(firm, later(noon, offset * 24 * 60))).bypass as Bypass.Challenge).phrase
        }
        assertEquals(12, phrases.toSet().size)
        assertTrue(phrases.all { it.length in 40..70 })
    }

    @Test
    fun earnedTimeIsOfferedOnStrictRules() {
        val strict = rule(Condition.Always).copy(strictness = Strictness.STRICT, acceptsEarnedTime = true)
        val runtime = idle.copy(earnedMillis = minutes(7) + 30_000)
        val blocked = block(decideAt(configOf(strict), runtime = runtime))
        assertEquals(Bypass.None, blocked.bypass)
        assertEquals(7, blocked.earnedMinutesUsable)
    }

    @Test
    fun expiredRuleNeverApplies() {
        val temporary = rule(Condition.Always).copy(expiresAt = noon.epochMillis, mutesNotifications = true)
        val config = configOf(temporary)
        assertEquals(Decision.Allow(), decideAt(config))
        assertEquals(emptySet<String>(), mutedPackages(config, idle, empty, setOf(CHAT), noon))
        val progress = ruleProgress(temporary, config, idle, empty, noon)
        assertFalse(progress.activeNow)
        assertEquals("Ended", progress.status)
    }

    @Test
    fun expiryCapsTheBlockEnd() {
        val end = later(noon, 45).epochMillis
        val rules = listOf(Condition.Always, Condition.DailyLimit(0), Condition.Schedule(listOf(TimeWindow(0, 0))))
        val ends = rules.map { block(decideAt(configOf(rule(it).copy(expiresAt = end)))).until }
        assertEquals(listOf(end, end, end), ends)
        val hourly = rule(Condition.HourlyLimit(0)).copy(expiresAt = end)
        assertEquals(at("2026-06-10T13:00").epochMillis, block(decideAt(configOf(hourly))).until)
    }

    @Test
    fun mutesBlockedAppsFocusAndBedtime() {
        val installed = setOf(CHAT, VIDEO)
        val muting = rule(Condition.DailyLimit(30)).copy(mutesNotifications = true)
        val muted = { config: Config, runtime: RuntimeState, used: Long ->
            mutedPackages(config, runtime, usage(app(CHAT, used)), installed, noon)
        }
        assertEquals(emptySet<String>(), muted(configOf(muting), idle, 10))
        assertEquals(setOf(CHAT), muted(configOf(muting), idle, 30))
        val profile = FocusProfile("deep", "Deep", targets = listOf(Target.App(CHAT)))
        val focus = idle.copy(focus = ActiveFocus(profile, noon.epochMillis))
        assertEquals(setOf(VIDEO), muted(Config(), focus, 0))
        val bedtime = Bedtime(enabled = true, window = TimeWindow(0, 0), allowed = listOf(Target.App(VIDEO)))
        assertEquals(setOf(CHAT), muted(Config(bedtime = bedtime), idle, 0))
    }

    @Test
    fun allowedSiteKeepsTheBrowserReachable() {
        val browser = "com.android.chrome"
        val site = listOf(Target.Site("wikipedia.org"))
        val blocked = { allowed: List<Target>, isFocus: Boolean ->
            val bedtime = Bedtime(enabled = !isFocus, window = TimeWindow(0, 0), allowed = allowed)
            val focus = ActiveFocus(FocusProfile("deep", "Deep", targets = allowed), noon.epochMillis)
            val runtime = idle.copy(focus = focus.takeIf { isFocus })
            listOf(browser to null, browser to "de.wikipedia.org", browser to "reddit.com", CHAT to null).map {
                val foreground = opened(noon, it.first, it.second)
                decideAt(Config(bedtime = bedtime), runtime = runtime, foreground = foreground) is Decision.Block
            }
        }
        assertEquals(listOf(false, false, true, true), blocked(site, true))
        assertEquals(listOf(false, false, true, true), blocked(site, false))
        assertEquals(listOf(true, true, true, false), blocked(listOf(Target.App(CHAT)), true))
    }

    @Test
    fun guardFollowsStrictMode() {
        assertNull(guardBlock(Config()))
        assertEquals(Cause.ByGuard, guardBlock(Config(strictMode = StrictMode(enabled = true)))?.cause)
    }
}
