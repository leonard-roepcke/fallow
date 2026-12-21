package io.github.leonardroepcke.fallow.core

import kotlinx.serialization.Serializable
import java.time.ZoneId

data class Moment(val epochMillis: Long, val zone: ZoneId)

@Serializable
data class ActiveFocus(val profile: FocusProfile, val startedAt: Long)

@Serializable
data class FocusRecord(val day: String, val profileName: String, val focusedMillis: Long, val completed: Boolean)

@Serializable
data class Grant(
    val subject: String,
    val day: String,
    val grantedAt: Long,
    val until: Long,
    val fromEarnedTime: Boolean
)

@Serializable
data class PendingChange(val config: Config, val appliesAt: Long)

@Serializable
data class BlockAttempt(val day: String, val packageName: String, val count: Int, val walkedAway: Int)

@Serializable
data class RuntimeState(
    val focus: ActiveFocus? = null,
    val focusLog: List<FocusRecord> = emptyList(),
    val grants: List<Grant> = emptyList(),
    val breaks: Map<String, Long> = emptyMap(),
    val pending: PendingChange? = null,
    val attempts: List<BlockAttempt> = emptyList(),
    val earnedMillis: Long = 0,
    val rulesPausedUntil: Long? = null,
)

data class Foreground(
    val packageName: String,
    val site: String? = null,
    val section: Section? = null,
    val sessionStartedAt: Long,
)

sealed interface Cause {
    data class ByRule(val rule: Rule) : Cause
    data class ByFocus(val focus: ActiveFocus) : Cause
    data object ByBedtime : Cause
    data object ByGuard : Cause
}

sealed interface Bypass {
    data object None : Bypass
    data class Wait(val seconds: Int, val minuteOptions: List<Int>) : Bypass
    data class Challenge(val phrase: String, val minuteOptions: List<Int>, val minutesLeftToday: Int) : Bypass
}

sealed interface Decision {
    data class Allow(val remainingMillis: Long? = null, val limitingRule: Rule? = null) : Decision
    data class Block(
        val cause: Cause,
        val subject: String,
        val reason: String,
        val until: Long?,
        val bypass: Bypass,
        val earnedMinutesUsable: Int = 0,
    ) : Decision
}

enum class FocusPhase { FOCUS, BREAK, DONE }

data class FocusProgress(val phase: FocusPhase, val round: Int, val phaseEndsAt: Long, val focusedMillis: Long)
