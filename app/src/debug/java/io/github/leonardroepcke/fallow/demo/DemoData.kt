package io.github.leonardroepcke.fallow.demo

import io.github.leonardroepcke.fallow.core.ActiveFocus
import io.github.leonardroepcke.fallow.core.AppCategory
import io.github.leonardroepcke.fallow.core.AppGroup
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.AppUsage
import io.github.leonardroepcke.fallow.core.BlockAttempt
import io.github.leonardroepcke.fallow.core.Condition
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.FocusMode
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.FocusRecord
import io.github.leonardroepcke.fallow.core.HOUR_MILLIS
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.PendingChange
import io.github.leonardroepcke.fallow.core.Preferences
import io.github.leonardroepcke.fallow.core.Rule
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.Section
import io.github.leonardroepcke.fallow.core.Strictness
import io.github.leonardroepcke.fallow.core.Target
import io.github.leonardroepcke.fallow.core.TimeWindow
import io.github.leonardroepcke.fallow.core.Weekday
import io.github.leonardroepcke.fallow.core.daysBefore
import io.github.leonardroepcke.fallow.core.everyDay
import kotlin.random.Random

private data class Habit(
    val app: AppInfo,
    val minutes: Int,
    val opens: Int,
    val notifications: Int,
    val hours: List<Int>,
)

private fun habit(
    packageName: String,
    label: String,
    category: AppCategory,
    minutes: Int,
    opens: Int,
    notifications: Int,
    vararg hours: Int,
) = Habit(AppInfo(packageName, label, category, false), minutes, opens, notifications, hours.toList())

private val habits = listOf(
    habit("com.google.android.youtube", "YouTube", AppCategory.VIDEO, 52, 9, 4, 12, 18, 20, 21, 22),
    habit("com.instagram.android", "Instagram", AppCategory.SOCIAL, 41, 23, 18, 7, 9, 13, 17, 21),
    habit("com.whatsapp", "WhatsApp", AppCategory.SOCIAL, 34, 38, 61, 8, 11, 14, 16, 19, 22),
    habit("com.android.chrome", "Chrome", AppCategory.OTHER, 24, 17, 1, 10, 15, 19),
    habit("com.spotify.music", "Spotify", AppCategory.MUSIC, 11, 8, 0, 8, 17),
    habit("com.reddit.frontpage", "Reddit", AppCategory.NEWS, 19, 7, 5, 13, 23),
    habit("de.hafas.android.db", "DB Navigator", AppCategory.OTHER, 5, 3, 2, 8, 18),
    habit("com.supercell.clashroyale", "Clash Royale", AppCategory.GAME, 14, 5, 6, 12, 20),
    habit("com.google.android.gm", "Gmail", AppCategory.PRODUCTIVITY, 8, 11, 14, 9, 14),
    habit(
        "de.uni.konstanz.campus",
        "Universität Konstanz Campus and Timetable",
        AppCategory.PRODUCTIVITY,
        6,
        6,
        3,
        9,
        10,
        11,
    ),
    habit("com.android.settings", "Settings", AppCategory.OTHER, 2, 3, 0, 16),
)

val demoApps: List<AppInfo> = habits.map { it.app }

private fun demoUsage(habit: Habit, random: Random, scale: Double, untilHour: Int): AppUsage {
    val share = habit.minutes * scale * random.nextDouble(0.5, 1.5) / habit.hours.size
    val hourly = List(24) { hour ->
        val counts = hour in habit.hours && (hour + 20) % 24 <= (untilHour + 20) % 24
        val minutes = share * random.nextDouble(0.4, 1.6)
        if (counts) minOf((minutes * MINUTE_MILLIS).toLong(), 55 * MINUTE_MILLIS) else 0L
    }
    val done = hourly.count { it > 0 }.toDouble() / habit.hours.size
    return AppUsage(
        packageName = habit.app.packageName,
        millis = hourly.sum(),
        opens = (habit.opens * done * random.nextDouble(0.7, 1.3)).toInt(),
        notifications = (habit.notifications * done * random.nextDouble(0.6, 1.4)).toInt(),
        hourlyMillis = hourly,
        longestSessionMillis = (hourly.max() * random.nextDouble(0.5, 0.95)).toLong(),
    )
}

fun demoDay(day: String, untilHour: Int = 3): DayUsage {
    val random = Random(day.hashCode())
    val scale = random.nextDouble(0.55, 1.25)
    val apps = habits.map { demoUsage(it, random, scale, untilHour) }.filter { it.millis > 0 }
    val videos = apps.firstOrNull { it.packageName == "com.google.android.youtube" }?.millis ?: 0
    val reels = apps.firstOrNull { it.packageName == "com.instagram.android" }?.millis ?: 0
    val browser = apps.firstOrNull { it.packageName == "com.android.chrome" }?.millis ?: 0
    return DayUsage(
        day = day,
        apps = apps.associateBy { it.packageName },
        sites = mapOf("wikipedia.org" to browser * 4 / 10, "news.ycombinator.com" to browser * 3 / 10)
            .filterValues { it > 0 },
        sections = mapOf(Section.YOUTUBE_SHORTS to videos / 3, Section.INSTAGRAM_REELS to reels / 2)
            .filterValues { it > 0 },
        unlocks = apps.sumOf { it.opens } * 5 / 11,
    )
}

private val demoRules = listOf(
    Rule(
        "social",
        "Social media",
        listOf(Target.Group("social")),
        Condition.DailyLimit(60),
        strictness = Strictness.FIRM,
        acceptsEarnedTime = true,
    ),
    Rule("video", "YouTube", listOf(Target.App("com.google.android.youtube")), Condition.DailyLimit(20)),
    Rule(
        "shorts",
        "No Shorts or Reels",
        listOf(Target.InApp(Section.YOUTUBE_SHORTS), Target.InApp(Section.INSTAGRAM_REELS)),
        Condition.Always,
        strictness = Strictness.STRICT,
    ),
    Rule(
        "study",
        "Study hours",
        listOf(Target.EveryApp),
        Condition.Schedule(listOf(TimeWindow(9 * 60, 12 * 60, everyDay - Weekday.SATURDAY - Weekday.SUNDAY))),
        excludedPackages = setOf("de.uni.konstanz.campus", "com.spotify.music"),
    ),
    Rule("reddit", "Reddit pause", listOf(Target.App("com.reddit.frontpage")), Condition.OpenDelay(15)),
    Rule(
        "game",
        "Clash Royale",
        listOf(Target.App("com.supercell.clashroyale")),
        Condition.OpenLimit(5),
        enabled = false
    ),
)

val demoConfig = Config(
    groups = listOf(AppGroup("social", "Social media", setOf("com.instagram.android", "com.whatsapp"))),
    rules = demoRules,
    focusProfiles = listOf(
        FocusProfile("focus", "Focus", targets = listOf(Target.App("com.spotify.music"))),
        FocusProfile(
            "deep",
            "Deep work",
            FocusMode.BLOCK_SELECTED,
            listOf(Target.Group("social"), Target.Site("reddit.com")),
            focusMinutes = 50,
            breakMinutes = 10,
            rounds = 3,
            strictness = Strictness.STRICT,
        ),
    ),
    preferences = Preferences(onboardingDone = true),
)

fun demoRuntime(today: String): RuntimeState = RuntimeState(
    focusLog = (0..12).filter { it % 3 != 2 }.map { back ->
        FocusRecord(daysBefore(today, back), if (back % 2 == 0) "Focus" else "Deep work", HOUR_MILLIS / 2, back != 4)
    },
    attempts = (0..20).flatMap { back ->
        listOf(
            BlockAttempt(daysBefore(today, back), "com.instagram.android", 3 + back % 4, 2),
            BlockAttempt(daysBefore(today, back), "com.google.android.youtube", 1 + back % 3, 1),
        )
    },
    earnedMillis = 20 * MINUTE_MILLIS,
)

fun busyRuntime(config: Config, today: String, now: Long): RuntimeState = demoRuntime(today).copy(
    focus = ActiveFocus(demoConfig.focusProfiles[1], now - 18 * MINUTE_MILLIS),
    pending = PendingChange(config.copy(rules = demoRules.drop(1)), now + 19 * HOUR_MILLIS),
    rulesPausedUntil = now + 12 * MINUTE_MILLIS,
)
