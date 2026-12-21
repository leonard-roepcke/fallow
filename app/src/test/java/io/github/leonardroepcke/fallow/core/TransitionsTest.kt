package io.github.leonardroepcke.fallow.core

import io.github.leonardroepcke.fallow.core.EngineFixtures.CHAT
import io.github.leonardroepcke.fallow.core.EngineFixtures.VIDEO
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionsTest {
    private val noon = at("2026-06-10T12:30")
    private val limit = rule(Condition.DailyLimit(30))
    private val strictMode = StrictMode(enabled = true, cooldownHours = 24)
    private val strictSession = Session(configOf(limit).copy(strictMode = strictMode), RuntimeState())
    private val temporary = rule(Condition.Always, Target.App(VIDEO), id = "block-$VIDEO")
        .copy(strictness = Strictness.STRICT, expiresAt = later(noon, 30 * 60).epochMillis)

    private fun change(session: Session, now: Moment = noon, transform: (Config) -> Config): Outcome =
        changeConfig(session, transform(session.config), usage(), now)

    private fun tickAt(session: Session, now: Moment): Session = tick(session, usage(), null, now)

    private fun withLimit(minutes: Int): (Config) -> Config = { config ->
        config.copy(
            rules = config.rules.map {
                if (it.id == "limit") {
                    it.copy(
                        condition = Condition.DailyLimit(minutes)
                    )
                } else {
                    it
                }
            }
        )
    }

    private fun grantOn(session: Session, minutes: Int, earned: Boolean = false, now: Moment = noon): Outcome {
        val decision = decide(session.config, session.runtime, usage(), opened(now), now)
        return grantBypass(session, block(decision), minutes, earned, now)
    }

    @Test
    fun looseningWaitsForTheCooldown() {
        val outcome = change(strictSession, transform = withLimit(60))
        val appliesAt = noon.epochMillis + 24 * HOUR_MILLIS
        assertEquals(ChangeResult.Delayed(appliesAt), outcome.result)
        assertEquals(strictSession.config, outcome.session.config)
        assertEquals(outcome.session, tickAt(outcome.session, later(noon, 24 * 60 - 1)))
        val applied = tickAt(outcome.session, later(noon, 10 * 24 * 60))
        assertEquals(Condition.DailyLimit(60), applied.config.rules.single().condition)
        assertNull(applied.runtime.pending)
    }

    @Test
    fun tighteningAppliesAtOnceAndSurvivesThePendingChange() {
        val waiting = change(strictSession, transform = withLimit(60)).session
        val tightened = change(waiting) { it.copy(rules = it.rules + temporary) }
        assertEquals(ChangeResult.Applied, tightened.result)
        val applied = tickAt(tightened.session, later(noon, 24 * 60))
        assertEquals(listOf("limit", temporary.id), applied.config.rules.map { it.id })
        assertEquals(Condition.DailyLimit(60), applied.config.rules.first().condition)
    }

    @Test
    fun temporaryBlockSurvivesAStalePendingConfig() {
        val stale = PendingChange(Config(), noon.epochMillis)
        val session = Session(configOf(limit, temporary), RuntimeState(pending = stale))
        assertEquals(listOf(temporary), tickAt(session, noon).config.rules)
    }

    @Test
    fun expiredRulesLeaveConfigAndPending() {
        val config = strictSession.config.copy(rules = listOf(limit, temporary))
        val waiting = change(Session(config, RuntimeState()), transform = withLimit(60)).session
        val pending = waiting.runtime.pending!!
        val stretched = waiting.copy(
            runtime = waiting.runtime.copy(pending = pending.copy(appliesAt = later(noon, 100 * 60).epochMillis)),
        )
        val ticked = tickAt(stretched, later(noon, 30 * 60))
        assertEquals(listOf("limit"), ticked.config.rules.map { it.id })
        assertEquals(listOf("limit"), ticked.runtime.pending!!.config.rules.map { it.id })
    }

    @Test
    fun removingATemporaryBlockWaitsUntilItEnds() {
        val session = Session(strictSession.config.copy(rules = listOf(temporary)), RuntimeState())
        assertEquals(
            ChangeResult.Delayed(temporary.expiresAt!!),
            change(session) { it.copy(rules = emptyList()) }.result
        )
    }

    @Test
    fun tighteningTheSameRuleReplacesItsPendingChange() {
        val waiting = change(strictSession, transform = withLimit(60)).session
        val tightened = change(waiting, transform = withLimit(20)).session
        assertEquals(Condition.DailyLimit(20), tightened.config.rules.single().condition)
        assertNull(tightened.runtime.pending)
    }

    @Test
    fun secondLooseningRestartsTheCooldownAndRepeatsDoNot() {
        val first = change(strictSession, transform = withLimit(60)).session
        val hour = later(noon, 60)
        val repeated = change(first, hour, withLimit(60))
        assertEquals(ChangeResult.Delayed(noon.epochMillis + 24 * HOUR_MILLIS), repeated.result)
        val second = change(first, hour) { it.copy(preferences = it.preferences.copy(softWaitSeconds = 1)) }
        assertEquals(ChangeResult.Delayed(hour.epochMillis + 24 * HOUR_MILLIS), second.result)
        val pending = second.session.runtime.pending!!.config
        assertEquals(1, pending.preferences.softWaitSeconds)
        assertEquals(Condition.DailyLimit(60), pending.rules.single().condition)
    }

    @Test
    fun blockingStrictRuleCannotBeLoosened() {
        val strict = limit.copy(strictness = Strictness.STRICT)
        val session = Session(configOf(strict), RuntimeState())
        val attempt = { used: Long, next: Config -> changeConfig(session, next, usage(app(CHAT, used)), noon).result }
        assertTrue(attempt(30, Config()) is ChangeResult.Refused)
        assertTrue(
            attempt(30, session.config.copy(preferences = Preferences(dayStartHour = 12))) is ChangeResult.Refused
        )
        assertEquals(ChangeResult.Applied, attempt(29, Config()))
        assertEquals(
            ChangeResult.Applied,
            attempt(30, session.config.copy(preferences = Preferences(softWaitSeconds = 1)))
        )
    }

    @Test
    fun strictBedtimeAndFocusHoldTheirSettings() {
        val bedtime = Bedtime(enabled = true, window = TimeWindow(720, 840), strictness = Strictness.STRICT)
        val asleep = Session(Config(bedtime = bedtime), RuntimeState())
        assertTrue(change(asleep) { Config() }.result is ChangeResult.Refused)
        val profile = FocusProfile("deep", "Deep", targets = listOf(Target.Group("ok")), strictness = Strictness.STRICT)
        val config = Config(groups = listOf(AppGroup("ok", "Ok")), focusProfiles = emptyList())
        val focusing = startFocus(Session(config, RuntimeState()), profile, noon).session
        val widened = config.copy(groups = listOf(AppGroup("ok", "Ok", setOf(CHAT))))
        assertTrue(change(focusing) { widened }.result is ChangeResult.Refused)
        assertEquals(ChangeResult.Applied, change(focusing, later(noon, 60)) { widened }.result)
    }

    @Test
    fun endlessStrictBlocksCanBeLoosenedAfterTheCooldown() {
        val endless = rule(Condition.Always).copy(strictness = Strictness.STRICT)
        val delayed = ChangeResult.Delayed(noon.epochMillis + 24 * HOUR_MILLIS)
        val removal = change(Session(configOf(endless), RuntimeState())) { Config() }
        assertEquals(delayed, removal.result)
        assertEquals(listOf(endless), removal.session.config.rules)
        assertEquals(removal.session, tickAt(removal.session, later(noon, 24 * 60 - 1)))
        assertEquals(Config(), tickAt(removal.session, later(noon, 24 * 60)).config)
        val bedtime = Bedtime(enabled = true, window = TimeWindow(0, 0), strictness = Strictness.STRICT)
        assertEquals(delayed, change(Session(Config(bedtime = bedtime), RuntimeState())) { Config() }.result)
        val mixed = change(Session(configOf(endless, temporary), RuntimeState())) { Config() }
        assertTrue(mixed.result is ChangeResult.Refused)
        val instant = Session(configOf(endless).copy(strictMode = StrictMode(cooldownHours = 0)), RuntimeState())
        assertEquals(ChangeResult.Delayed(later(noon, 60).epochMillis), change(instant) { Config() }.result)
    }

    @Test
    fun grantsRespectStrictness() {
        val always = rule(Condition.Always)
        val sessionWith = { rule: Rule, earned: Long -> Session(configOf(rule), RuntimeState(earnedMillis = earned)) }
        val soft = grantOn(sessionWith(always, 0), 5)
        assertEquals(listOf(grant(noon, 5)), soft.session.runtime.grants)
        val strict = always.copy(strictness = Strictness.STRICT, acceptsEarnedTime = true)
        assertTrue(grantOn(sessionWith(strict, minutes(20)), 5).result is ChangeResult.Refused)
        val earned = grantOn(sessionWith(strict, minutes(20)), 5, earned = true)
        assertEquals(minutes(15), earned.session.runtime.earnedMillis)
        assertTrue(grantOn(sessionWith(strict, minutes(4)), 5, earned = true).result is ChangeResult.Refused)
        assertTrue(grantOn(sessionWith(always, minutes(20)), 5, earned = true).result is ChangeResult.Refused)
    }

    @Test
    fun firmGrantsStopAtTheDailyCap() {
        val firm = rule(Condition.Always).copy(strictness = Strictness.FIRM, extraMinutesPerDay = 10)
        val first = grantOn(Session(configOf(firm), RuntimeState()), 6).session
        val hour = later(noon, 60)
        assertTrue(grantOn(first, 5, now = hour).result is ChangeResult.Refused)
        assertEquals(ChangeResult.Applied, grantOn(first, 4, now = hour).result)
        assertEquals(ChangeResult.Applied, grantOn(first, 10, now = later(noon, 24 * 60)).result)
    }

    @Test
    fun openDelayGrantNeedsNoMinutes() {
        val session = Session(configOf(rule(Condition.OpenDelay(5))), RuntimeState())
        val granted = grantOn(session, 0).session
        assertEquals(Decision.Allow(), decide(granted.config, granted.runtime, usage(), opened(noon), later(noon, 5)))
    }

    @Test
    fun pausingIsRefusedInStrictMode() {
        assertTrue(pauseRules(strictSession, 5, noon).result is ChangeResult.Refused)
        val paused = pauseRules(Session(Config(), RuntimeState()), 5, noon).session
        assertEquals(later(noon, 5).epochMillis, paused.runtime.rulesPausedUntil)
        assertNull(tickAt(paused, later(noon, 5)).runtime.rulesPausedUntil)
    }

    @Test
    fun countsAttemptsPerDayAndApp() {
        val steps = listOf(CHAT to false, CHAT to false, CHAT to true, VIDEO to false)
        val session = steps.fold(strictSession) { state, (name, walked) -> recordAttempt(state, name, walked, noon) }
        val expected = setOf(BlockAttempt("2026-06-10", CHAT, 2, 1), BlockAttempt("2026-06-10", VIDEO, 1, 0))
        assertEquals(expected, session.runtime.attempts.toSet())
    }

    @Test
    fun tickStartsOneBreakPerSession() {
        val session = Session(configOf(rule(Condition.SessionLimit(20, 5))), RuntimeState())
        val foreground = opened(later(noon, -20))
        val onBreak = tick(session, usage(), foreground, noon)
        assertEquals(mapOf("limit" to later(noon, 5).epochMillis), onBreak.runtime.breaks)
        assertEquals(onBreak, tick(onBreak, usage(), foreground, later(noon, 1)))
        val afterBreak = tick(onBreak, usage(), foreground, later(noon, 6))
        assertEquals(onBreak.runtime.breaks, afterBreak.runtime.breaks)
        val again = tick(onBreak, usage(), foreground, later(noon, 25))
        assertEquals(later(noon, 30).epochMillis, again.runtime.breaks["limit"])
        val early = tick(session, usage(), foreground, later(noon, -1))
        assertTrue(early.runtime.breaks.isEmpty())
    }

    @Test
    fun grantDelaysTheBreak() {
        val runtime = RuntimeState(grants = listOf(grant(later(noon, -1), 10)))
        val session = Session(configOf(rule(Condition.SessionLimit(20, 5))), runtime)
        assertTrue(tick(session, usage(), opened(later(noon, -20)), noon).runtime.breaks.isEmpty())
    }

    @Test
    fun tickPrunesOldEntriesAfterALongGap() {
        val runtime = RuntimeState(
            focusLog = listOf(FocusRecord("2026-06-10", "Deep", 1, true)),
            grants = listOf(grant(noon, 5)),
            attempts = listOf(BlockAttempt("2026-06-10", CHAT, 1, 0)),
            breaks = mapOf("limit" to noon.epochMillis),
        )
        val session = Session(configOf(limit), runtime)
        assertEquals(session, tickAt(session, later(noon, 60)))
        val kept = tickAt(session, later(noon, 400L * 24 * 60)).runtime
        assertEquals(runtime.copy(breaks = emptyMap()), kept)
        assertEquals(RuntimeState(), tickAt(session, later(noon, 401L * 24 * 60)).runtime)
    }

    @Test
    fun everythingDueIsSettledInOneTick() {
        val profile = FocusProfile("deep", "Deep", focusMinutes = 60)
        val waiting = change(strictSession, transform = withLimit(60)).session
        val busy = startFocus(waiting, profile, noon).session
        assertNotNull(busy.runtime.pending)
        val late = later(noon, 5 * 24 * 60)
        val settled = tickAt(busy, late)
        assertNull(settled.runtime.pending)
        assertNull(settled.runtime.focus)
        assertEquals(minutes(15), settled.runtime.earnedMillis)
        assertEquals(settled, tickAt(settled, late))
    }
}
