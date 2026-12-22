package io.github.leonardroepcke.fallow.core

import io.github.leonardroepcke.fallow.core.EngineFixtures.CHAT
import io.github.leonardroepcke.fallow.core.EngineFixtures.VIDEO
import io.github.leonardroepcke.fallow.core.EngineFixtures.allow
import io.github.leonardroepcke.fallow.core.EngineFixtures.at
import io.github.leonardroepcke.fallow.core.EngineFixtures.grant
import io.github.leonardroepcke.fallow.core.EngineFixtures.later
import io.github.leonardroepcke.fallow.core.EngineFixtures.minutes
import io.github.leonardroepcke.fallow.core.EngineFixtures.opened
import io.github.leonardroepcke.fallow.core.EngineFixtures.usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusTest {
    private val start = at("2026-06-10T09:00")
    private val profile = FocusProfile("deep", "Deep", focusMinutes = 25, breakMinutes = 5, rounds = 3)
    private val focus = ActiveFocus(profile, start.epochMillis)
    private val session = Session(Config(focusProfiles = listOf(profile)), RuntimeState())

    private fun decideAt(minute: Long, runtime: RuntimeState, packageName: String = CHAT): Decision {
        val now = later(start, minute)
        return decide(session.config, runtime, usage(), opened(now, packageName), now)
    }

    @Test
    fun onlySoftFocusStopsWithOneTap() {
        val refusals = Strictness.entries.map {
            quickStopRefusal(
                focus.copy(profile = focus.profile.copy(strictness = it))
            )
        }
        assertEquals(listOf(null, HOLD_TO_STOP), refusals.take(2))
        assertTrue(refusals[2] != null)
    }

    @Test
    fun walksThroughRounds() {
        val progress = listOf(0L, 24L, 25L, 30L, 84L, 85L, 500L).map { focusProgress(focus, later(start, it)) }
        val focusing = FocusPhase.FOCUS
        val phases = listOf(focusing, focusing, FocusPhase.BREAK, focusing, focusing, FocusPhase.DONE, FocusPhase.DONE)
        assertEquals(phases, progress.map { it.phase })
        assertEquals(listOf(1, 1, 1, 2, 3, 3, 3), progress.map { it.round })
        assertEquals(listOf(0L, 24L, 25L, 25L, 74L, 75L, 75L).map(::minutes), progress.map { it.focusedMillis })
        assertEquals(
            listOf(25L, 25L, 30L, 55L, 85L, 85L, 85L).map { later(start, it).epochMillis },
            progress.map { it.phaseEndsAt },
        )
    }

    @Test
    fun blocksOnlyWhileFocusing() {
        val runtime = RuntimeState(focus = focus)
        assertTrue(decideAt(10, runtime) is Decision.Block)
        assertEquals(minutes(3), allow(decideAt(27, runtime)).remainingMillis)
        assertEquals(Decision.Allow(), decideAt(90, runtime))
    }

    @Test
    fun modesSelectOppositeApps() {
        val targets = listOf(Target.App(VIDEO))
        val blocked = { mode: FocusMode, packageName: String ->
            val runtime = RuntimeState(focus = focus.copy(profile = profile.copy(mode = mode, targets = targets)))
            decideAt(1, runtime, packageName) is Decision.Block
        }
        assertEquals(listOf(true, false), listOf(CHAT, VIDEO).map { blocked(FocusMode.ALLOW_SELECTED, it) })
        assertEquals(listOf(false, true), listOf(CHAT, VIDEO).map { blocked(FocusMode.BLOCK_SELECTED, it) })
    }

    @Test
    fun grantOfAnEarlierSessionDoesNotCarryOver() {
        val old = RuntimeState(focus = focus, grants = listOf(grant(later(start, -2), 10, "focus")))
        assertTrue(decideAt(1, old) is Decision.Block)
        val current = old.copy(grants = listOf(grant(later(start, 1), 10, "focus")))
        assertEquals(minutes(9), allow(decideAt(2, current)).remainingMillis)
    }

    @Test
    fun strictFocusCannotBeStopped() {
        val strict = profile.copy(strictness = Strictness.STRICT)
        val running = startFocus(session, strict, start).session
        val outcome = stopFocus(running, later(start, 5))
        assertTrue(outcome.result is ChangeResult.Refused)
        assertEquals(running, outcome.session)
        assertNull(stopFocus(running, later(start, 100)).session.runtime.focus)
    }

    @Test
    fun stoppingEarlyLogsWithoutEarning() {
        val running = startFocus(session, profile, start).session
        val stopped = stopFocus(running, later(start, 40)).session.runtime
        assertEquals(listOf(FocusRecord("2026-06-10", "Deep", minutes(35), false)), stopped.focusLog)
        assertEquals(0L, stopped.earnedMillis)
        assertNull(stopped.focus)
    }

    @Test
    fun refusesASecondOrEmptySession() {
        val running = startFocus(session, profile, start).session
        assertTrue(startFocus(running, profile, later(start, 1)).result is ChangeResult.Refused)
        assertEquals(ChangeResult.Applied, startFocus(running, profile, later(start, 200)).result)
        assertTrue(startFocus(session, profile.copy(focusMinutes = 0), start).result is ChangeResult.Refused)
    }

    @Test
    fun completionAfterALongGapCountsOnce() {
        val running = startFocus(session, profile, start).session
        val days = later(start, 3 * 24 * 60)
        val ticked = tick(running, usage(), null, days)
        assertEquals(listOf(FocusRecord("2026-06-10", "Deep", minutes(75), true)), ticked.runtime.focusLog)
        assertEquals(minutes(75) / 4, ticked.runtime.earnedMillis)
        assertEquals(ticked, tick(ticked, usage(), null, days))
    }
}
