package io.github.leonardroepcke.fallow.demo

import io.github.leonardroepcke.fallow.core.ActiveFocus
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Preferences
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.daysBefore
import io.github.leonardroepcke.fallow.core.logicalDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.ZoneId

enum class DemoState { NORMAL, BUSY, EMPTY }

class FakeHub(private val state: DemoState, start: Config) : Hub {
    private val dayStart = start.preferences.dayStartHour
    private val todayKey = logicalDay(now(), dayStart)
    private val currentHour = Instant.ofEpochMilli(now().epochMillis).atZone(now().zone).hour

    override val config = MutableStateFlow(start)
    override val runtime = MutableStateFlow(
        when (state) {
            DemoState.NORMAL -> demoRuntime(todayKey)
            DemoState.BUSY -> busyRuntime(start, todayKey, now().epochMillis)
            DemoState.EMPTY -> RuntimeState()
        },
    )
    override val today = MutableStateFlow(
        if (state == DemoState.EMPTY) DayUsage(todayKey) else demoDay(todayKey, maxOf(currentHour, 18)),
    )
    override val apps = MutableStateFlow(demoApps)
    override val permissions = MutableStateFlow(
        when (state) {
            DemoState.NORMAL -> Permission.entries.toSet()
            DemoState.BUSY -> Permission.entries.toSet() - Permission.OVERLAY
            DemoState.EMPTY -> emptySet()
        },
    )

    override fun now(): Moment = Moment(System.currentTimeMillis(), ZoneId.systemDefault())

    override suspend fun history(days: Int): List<DayUsage> {
        if (state == DemoState.EMPTY) return listOf(today.value)
        val ignored = config.value.preferences.ignoredPackages
        val past = (minOf(days, 120) - 1 downTo 1).map { demoDay(daysBefore(todayKey, it)) }
        return (past + today.value).map { it.copy(apps = it.apps - ignored) }
    }

    override fun change(transform: (Config) -> Config): ChangeResult {
        config.update(transform)
        return ChangeResult.Applied
    }

    override fun cancelPending() = runtime.update { it.copy(pending = null) }

    override fun startFocus(profile: FocusProfile): ChangeResult {
        runtime.update { it.copy(focus = ActiveFocus(profile, now().epochMillis)) }
        return ChangeResult.Applied
    }

    override fun stopFocus(): ChangeResult {
        runtime.update { it.copy(focus = null) }
        return ChangeResult.Applied
    }

    override fun grant(
        block: Decision.Block,
        packageName: String,
        minutes: Int,
        useEarnedTime: Boolean,
    ): ChangeResult = ChangeResult.Applied

    override fun walkAway(packageName: String) = Unit

    override fun pauseRules(minutes: Int): ChangeResult {
        runtime.update { it.copy(rulesPausedUntil = now().epochMillis + minutes * MINUTE_MILLIS) }
        return ChangeResult.Applied
    }

    override fun resumeRules() = runtime.update { it.copy(rulesPausedUntil = null) }

    override fun checkPin(pin: String): Boolean = pin == "1234"

    override fun refresh() = Unit

    override fun request(permission: Permission) = permissions.update { it + permission }

    override suspend fun exportBackup(): String = "{}"

    override suspend fun importBackup(text: String): ChangeResult = ChangeResult.Refused("The demo has no import.")

    override suspend fun exportCsv(): String = "day,package,label,minutes,opens,notifications\n"
}

fun demoHub(state: DemoState, preferences: Preferences): FakeHub {
    val base = if (state == DemoState.EMPTY) Config() else demoConfig
    return FakeHub(state, base.copy(preferences = preferences))
}
