package io.github.leonardroepcke.fallow.core

import kotlinx.serialization.Serializable

@Serializable
data class AppUsage(
    val packageName: String,
    val millis: Long = 0,
    val opens: Int = 0,
    val notifications: Int = 0,
    val hourlyMillis: List<Long> = List(24) { 0L },
    val longestSessionMillis: Long = 0,
)

@Serializable
data class DayUsage(
    val day: String,
    val apps: Map<String, AppUsage> = emptyMap(),
    val sites: Map<String, Long> = emptyMap(),
    val sections: Map<Section, Long> = emptyMap(),
    val unlocks: Int = 0,
    val firstUseAt: Long? = null,
    val lastUseAt: Long? = null,
)

enum class UsageEventKind { RESUMED, PAUSED, SCREEN_ON, SCREEN_OFF, UNLOCKED, SHUTDOWN }

data class UsageEvent(val at: Long, val kind: UsageEventKind, val packageName: String? = null)

const val COVER_PACKAGE = ":cover"

data class AppInfo(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    val isLauncher: Boolean,
    val isEssential: Boolean = isLauncher,
)

enum class AppCategory { SOCIAL, VIDEO, GAME, MUSIC, NEWS, PRODUCTIVITY, OTHER }
