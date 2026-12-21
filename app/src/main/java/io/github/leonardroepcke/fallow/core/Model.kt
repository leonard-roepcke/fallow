package io.github.leonardroepcke.fallow.core

import kotlinx.serialization.Serializable

enum class Weekday { MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY }

val everyDay: Set<Weekday> = Weekday.entries.toSet()

enum class Section { YOUTUBE_SHORTS, INSTAGRAM_REELS, FACEBOOK_REELS, SNAPCHAT_SPOTLIGHT }

enum class Strictness { SOFT, FIRM, STRICT }

@Serializable
sealed interface Target {
    @Serializable
    data class App(val packageName: String) : Target

    @Serializable
    data class Group(val groupId: String) : Target

    @Serializable
    data class Site(val domain: String) : Target

    @Serializable
    data class InApp(val section: Section) : Target

    @Serializable
    data object EveryApp : Target
}

@Serializable
data class AppGroup(val id: String, val name: String, val packages: Set<String> = emptySet())

@Serializable
data class TimeWindow(val startMinute: Int, val endMinute: Int, val days: Set<Weekday> = everyDay)

@Serializable
sealed interface Condition {
    @Serializable
    data object Always : Condition

    @Serializable
    data class DailyLimit(val minutes: Int, val minutesByDay: Map<Weekday, Int> = emptyMap()) : Condition

    @Serializable
    data class HourlyLimit(val minutes: Int) : Condition

    @Serializable
    data class OpenLimit(val opens: Int) : Condition

    @Serializable
    data class SessionLimit(val minutes: Int, val breakMinutes: Int) : Condition

    @Serializable
    data class Schedule(val windows: List<TimeWindow>) : Condition

    @Serializable
    data class OpenDelay(val seconds: Int) : Condition
}

@Serializable
data class Rule(
    val id: String,
    val name: String,
    val targets: List<Target>,
    val condition: Condition,
    val excludedPackages: Set<String> = emptySet(),
    val days: Set<Weekday> = everyDay,
    val strictness: Strictness = Strictness.SOFT,
    val extraMinutesPerDay: Int = 10,
    val acceptsEarnedTime: Boolean = false,
    val mutesNotifications: Boolean = false,
    val enabled: Boolean = true,
    val expiresAt: Long? = null,
)

enum class FocusMode { BLOCK_SELECTED, ALLOW_SELECTED }

@Serializable
data class FocusProfile(
    val id: String,
    val name: String,
    val mode: FocusMode = FocusMode.ALLOW_SELECTED,
    val targets: List<Target> = emptyList(),
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val rounds: Int = 1,
    val strictness: Strictness = Strictness.FIRM,
    val silencesNotifications: Boolean = true,
)

@Serializable
data class Bedtime(
    val enabled: Boolean = false,
    val window: TimeWindow = TimeWindow(startMinute = 23 * 60, endMinute = 7 * 60),
    val allowed: List<Target> = emptyList(),
    val blocksApps: Boolean = true,
    val greyscale: Boolean = false,
    val silencesNotifications: Boolean = true,
    val strictness: Strictness = Strictness.SOFT,
)

@Serializable
data class Goals(
    val dailyScreenMinutes: Int? = 180,
    val dailyUnlocks: Int? = null,
    val dailyFocusMinutes: Int? = null,
    val earnedMinutesPerFocusHour: Int = 15,
)

@Serializable
data class StrictMode(
    val enabled: Boolean = false,
    val cooldownHours: Int = 24,
    val guardsSettings: Boolean = true,
    val pinHash: String? = null,
)

enum class Appearance { SYSTEM, LIGHT, DARK }

@Serializable
data class Preferences(
    val appearance: Appearance = Appearance.SYSTEM,
    val dayStartHour: Int = 4,
    val ignoredPackages: Set<String> = emptySet(),
    val warningMinutes: Set<Int> = setOf(5, 1),
    val showsStatusNotification: Boolean = true,
    val sendsWeeklyReport: Boolean = true,
    val greyscaleWhenOverGoal: Boolean = false,
    val softWaitSeconds: Int = 10,
    val onboardingDone: Boolean = false,
)

@Serializable
data class Config(
    val version: Int = 1,
    val groups: List<AppGroup> = emptyList(),
    val rules: List<Rule> = emptyList(),
    val focusProfiles: List<FocusProfile> = listOf(FocusProfile(id = "focus", name = "Focus")),
    val bedtime: Bedtime = Bedtime(),
    val goals: Goals = Goals(),
    val strictMode: StrictMode = StrictMode(),
    val preferences: Preferences = Preferences(),
)
