package io.github.leonardroepcke.fallow.ui.screens

import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.formatClock
import io.github.leonardroepcke.fallow.core.minutesText

enum class NumberSetting(
    val title: String,
    val text: String,
    val range: IntRange,
    val step: Int,
    val fallback: Int,
    val optional: Boolean,
    val format: (Int) -> String,
    val read: (Config) -> Int?,
    val write: (Config, Int?) -> Config,
) {
    SCREEN_TIME(
        title = "Screen time",
        text = "The most you want to use the phone per day.",
        range = 5..1440,
        step = 15,
        fallback = 180,
        optional = true,
        format = ::minutesText,
        read = { it.goals.dailyScreenMinutes },
        write = { config, value -> config.copy(goals = config.goals.copy(dailyScreenMinutes = value)) },
    ),
    UNLOCKS(
        title = "Unlocks",
        text = "The most times you want to unlock the phone per day.",
        range = 1..300,
        step = 5,
        fallback = 50,
        optional = true,
        format = Int::toString,
        read = { it.goals.dailyUnlocks },
        write = { config, value -> config.copy(goals = config.goals.copy(dailyUnlocks = value)) },
    ),
    FOCUS_TIME(
        title = "Focus time",
        text = "How long you want to focus per day.",
        range = 5..720,
        step = 15,
        fallback = 60,
        optional = true,
        format = ::minutesText,
        read = { it.goals.dailyFocusMinutes },
        write = { config, value -> config.copy(goals = config.goals.copy(dailyFocusMinutes = value)) },
    ),
    EARNED_TIME(
        title = "Earned time",
        text = "Extra app minutes you get for every focused hour.",
        range = 0..60,
        step = 5,
        fallback = 15,
        optional = false,
        format = ::minutesText,
        read = { it.goals.earnedMinutesPerFocusHour },
        write = { config, value ->
            config.copy(goals = config.goals.copy(earnedMinutesPerFocusHour = value ?: 0))
        },
    ),
    DAY_START(
        title = "Start of the day",
        text = "Limits and statistics reset at this hour.",
        range = 0..12,
        step = 1,
        fallback = 4,
        optional = false,
        format = { formatClock(it * 60) },
        read = { it.preferences.dayStartHour },
        write = { config, value ->
            config.copy(preferences = config.preferences.copy(dayStartHour = value ?: 4))
        },
    ),
    SOFT_WAIT(
        title = "Wait on soft blocks",
        text = "How long the countdown takes before you can choose more time.",
        range = 3..120,
        step = 5,
        fallback = 10,
        optional = false,
        format = { "$it s" },
        read = { it.preferences.softWaitSeconds },
        write = { config, value ->
            config.copy(preferences = config.preferences.copy(softWaitSeconds = value ?: 10))
        },
    ),
}

val goalSettings =
    listOf(NumberSetting.SCREEN_TIME, NumberSetting.UNLOCKS, NumberSetting.FOCUS_TIME, NumberSetting.EARNED_TIME)
val trackingSettings = listOf(NumberSetting.DAY_START, NumberSetting.SOFT_WAIT)
