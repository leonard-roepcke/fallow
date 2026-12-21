package io.github.leonardroepcke.fallow.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

data class Effects(val greyscale: Boolean, val silence: Boolean)

fun effectsOf(config: Config, bedtimeNow: Boolean, phase: FocusPhase?, profile: FocusProfile?, usedMillis: Long): Effects {
    val goalMillis = config.goals.dailyScreenMinutes?.let { it * 60_000L }
    val isOverGoal = goalMillis != null && usedMillis > goalMillis
    val focusSilence = phase == FocusPhase.FOCUS && profile?.silencesNotifications == true
    return Effects(
        greyscale = bedtimeNow && config.bedtime.greyscale || config.preferences.greyscaleWhenOverGoal && isOverGoal,
        silence = bedtimeNow && config.bedtime.silencesNotifications || focusSilence,
    )
}

private fun localTime(moment: Moment): LocalDateTime =
    LocalDateTime.ofInstant(Instant.ofEpochMilli(moment.epochMillis), moment.zone)

fun nextWindowEdge(window: TimeWindow, now: Moment): Long? {
    val today = localTime(now).toLocalDate()
    return (0L..8L).flatMap { offset ->
        listOf(window.startMinute, window.endMinute).map { minute ->
            today.plusDays(offset).atStartOfDay(now.zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()
        }
    }.filter { it > now.epochMillis }.minOrNull()
}

fun nextAlarm(config: Config, phaseEndsAt: Long?, now: Moment): Long? {
    val bedtimeEdge = if (config.bedtime.enabled) nextWindowEdge(config.bedtime.window, now) else null
    return listOfNotNull(phaseEndsAt?.takeIf { it > now.epochMillis }, bedtimeEdge).minOrNull()
}

fun reportWeek(day: String): String =
    LocalDate.parse(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

data class PhaseMark(val startedAt: Long, val round: Int, val phase: FocusPhase)

enum class FocusNews { BREAK_STARTED, BREAK_OVER, FINISHED }

fun focusNews(before: PhaseMark?, after: PhaseMark?): FocusNews? = when {
    before == null || after == null || before == after -> null
    before.startedAt != after.startedAt -> null
    after.phase == FocusPhase.DONE -> FocusNews.FINISHED
    after.phase == FocusPhase.BREAK -> FocusNews.BREAK_STARTED
    else -> FocusNews.BREAK_OVER
}
