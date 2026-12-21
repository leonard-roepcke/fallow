package io.github.leonardroepcke.fallow.core

import kotlinx.coroutines.flow.StateFlow

enum class Permission {
    USAGE_ACCESS,
    OVERLAY,
    ACCESSIBILITY,
    POST_NOTIFICATIONS,
    NOTIFICATION_ACCESS,
    BATTERY,
    DEVICE_ADMIN,
    DND_ACCESS,
    SECURE_SETTINGS,
}

sealed interface ChangeResult {
    data object Applied : ChangeResult
    data class Delayed(val appliesAt: Long) : ChangeResult
    data class Refused(val reason: String) : ChangeResult
}

interface Hub {
    val config: StateFlow<Config>
    val runtime: StateFlow<RuntimeState>
    val today: StateFlow<DayUsage>
    val apps: StateFlow<List<AppInfo>>
    val permissions: StateFlow<Set<Permission>>

    fun now(): Moment
    suspend fun history(days: Int): List<DayUsage>
    fun change(transform: (Config) -> Config): ChangeResult
    fun cancelPending()
    fun startFocus(profile: FocusProfile): ChangeResult
    fun stopFocus(): ChangeResult
    fun grant(block: Decision.Block, packageName: String, minutes: Int, useEarnedTime: Boolean): ChangeResult
    fun walkAway(packageName: String)
    fun pauseRules(minutes: Int): ChangeResult
    fun resumeRules()
    fun checkPin(pin: String): Boolean
    fun refresh()
    fun request(permission: Permission)
    suspend fun exportBackup(): String
    suspend fun importBackup(text: String): ChangeResult
    suspend fun exportCsv(): String
}
