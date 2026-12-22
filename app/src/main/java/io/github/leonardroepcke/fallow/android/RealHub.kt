package io.github.leonardroepcke.fallow.android

import android.content.Context
import io.github.leonardroepcke.fallow.core.AppCategory
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.Backup
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.Foreground
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Outcome
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.Session
import io.github.leonardroepcke.fallow.core.changeConfig
import io.github.leonardroepcke.fallow.core.decide
import io.github.leonardroepcke.fallow.core.decodeBackup
import io.github.leonardroepcke.fallow.core.encodeBackup
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.grantBypass
import io.github.leonardroepcke.fallow.core.hashPin
import io.github.leonardroepcke.fallow.core.isBedtime
import io.github.leonardroepcke.fallow.core.isStrictBlockRunning
import io.github.leonardroepcke.fallow.core.logicalDay
import io.github.leonardroepcke.fallow.core.mergeFocusLogs
import io.github.leonardroepcke.fallow.core.recordAttempt
import io.github.leonardroepcke.fallow.core.restoredConfig
import io.github.leonardroepcke.fallow.core.tick
import io.github.leonardroepcke.fallow.core.toCsv
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZoneId
import io.github.leonardroepcke.fallow.core.pauseRules as pausedRules
import io.github.leonardroepcke.fallow.core.startFocus as startedFocus
import io.github.leonardroepcke.fallow.core.stopFocus as stoppedFocus

class RealHub(context: Context, private val scope: CoroutineScope) : Hub {
    val usage = UsageRepository(context)
    val catalog = AppCatalog(context)
    val access = Permissions(context)

    private val store = SessionStore(context.filesDir)
    private val lock = Any()
    private val loading = Mutex()
    private val session = MutableStateFlow(store.read())
    private val configState = MutableStateFlow(session.value.config)
    private val runtimeState = MutableStateFlow(session.value.runtime)
    private val todayState = MutableStateFlow(DayUsage(currentDay()))
    private val permissionState = MutableStateFlow(access.granted())

    @Volatile
    private var grantingUntil = 0L

    @Volatile
    var onRefresh: () -> Unit = {}

    override val config: StateFlow<Config> = configState
    override val runtime: StateFlow<RuntimeState> = runtimeState
    override val today: StateFlow<DayUsage> = todayState
    override val apps: StateFlow<List<AppInfo>> = catalog.apps
    override val permissions: StateFlow<Set<Permission>> = permissionState

    init {
        catalog.start(scope)
        scope.launch(Dispatchers.IO) { session.collect { store.write(it) } }
    }

    override fun now(): Moment = Moment(System.currentTimeMillis(), ZoneId.systemDefault())

    override suspend fun history(days: Int): List<DayUsage> = usage.history(days, now(), config.value.preferences)

    override fun change(transform: (Config) -> Config): ChangeResult =
        update { changeConfig(it, transform(it.config), today.value, now()) }

    override fun cancelPending() = updateRuntime { it.copy(pending = null) }

    override fun startFocus(profile: FocusProfile): ChangeResult = update { startedFocus(it, profile, now()) }

    override fun stopFocus(): ChangeResult = update { stoppedFocus(it, now()) }

    override fun grant(
        block: Decision.Block,
        packageName: String,
        minutes: Int,
        useEarnedTime: Boolean,
    ): ChangeResult = update { grantBypass(it, block, minutes, useEarnedTime, now()) }

    override fun walkAway(packageName: String) = countAttempt(packageName, walkedAway = true)

    fun countAttempt(packageName: String, walkedAway: Boolean) {
        update { Outcome(recordAttempt(it, packageName, walkedAway, now()), ChangeResult.Applied) }
    }

    override fun pauseRules(minutes: Int): ChangeResult = update { pausedRules(it, minutes, now()) }

    override fun resumeRules() = updateRuntime { it.copy(rulesPausedUntil = null) }

    override fun checkPin(pin: String): Boolean = config.value.strictMode.pinHash == hashPin(pin)

    override fun refresh() {
        permissionState.value = access.granted()
        onRefresh()
        scope.launch { reload() }
    }

    override fun request(permission: Permission) {
        if (!access.isGranted(permission)) grantingUntil = System.currentTimeMillis() + GRANTING_MILLIS
        access.request(permission)
    }

    fun isGranting(): Boolean = System.currentTimeMillis() < grantingUntil

    fun evaluate(foreground: Foreground): Decision {
        if (foreground.packageName in catalog.essentialPackages()) return Decision.Allow()
        val current = session.value
        return decide(current.config, current.runtime, today.value, foreground, now())
    }

    fun advance(foreground: Foreground?) {
        update { Outcome(tick(it, today.value, foreground, now()), ChangeResult.Applied) }
    }

    fun replace(next: Session) {
        update { Outcome(next, ChangeResult.Applied) }
    }

    suspend fun reload() = loading.withLock {
        if (!access.isGranted(Permission.USAGE_ACCESS)) return@withLock
        todayState.value = usage.loadDay(currentDay(), now(), config.value.preferences)
    }

    override suspend fun exportBackup(): String = withContext(Dispatchers.IO) {
        encodeBackup(Backup(config = config.value, focusLog = runtime.value.focusLog, days = allDays()))
    }

    override suspend fun importBackup(text: String): ChangeResult = withContext(Dispatchers.IO) {
        val backup = decodeBackup(text) ?: return@withContext ChangeResult.Refused("This is not a Fallow backup.")
        val result = change { restoredConfig(backup, it) }
        if (result is ChangeResult.Refused) return@withContext result
        updateRuntime { it.copy(focusLog = mergeFocusLogs(it.focusLog, backup.focusLog)) }
        usage.importDays(backup.days.filter { it.day < currentDay() })
        refresh()
        result
    }

    override suspend fun exportCsv(): String = withContext(Dispatchers.IO) {
        val days = allDays()
        val known = apps.value.map { it.packageName }.toSet()
        val others = days.flatMap { it.apps.keys }.distinct().filter { it !in known }
        toCsv(days, apps.value + others.map { AppInfo(it, catalog.installedLabel(it), AppCategory.OTHER, false) })
    }

    private suspend fun allDays(): List<DayUsage> {
        val current = today.value
        return usage.exportDays().filter { it.day != current.day } + current
    }

    fun labelOf(packageName: String): String =
        apps.value.firstOrNull { it.packageName == packageName }?.label ?: catalog.installedLabel(packageName)

    fun isStrictNow(): Boolean {
        val current = session.value
        val strictMode = current.config.strictMode
        if (strictMode.enabled && strictMode.guardsSettings) return true
        val now = now()
        val phase = current.runtime.focus?.let { focusProgress(it, now).phase }
        val bedtimeNow = isBedtime(current.config.bedtime, now)
        return isStrictBlockRunning(
            current.config,
            current.runtime.focus,
            phase,
            bedtimeNow,
            now
        ) { config, foreground ->
            decide(config, current.runtime.copy(focus = null), today.value, foreground, now)
        }
    }

    fun currentDay(): String = logicalDay(now(), session.value.config.preferences.dayStartHour)

    private fun updateRuntime(transform: (RuntimeState) -> RuntimeState) {
        update { Outcome(it.copy(runtime = transform(it.runtime)), ChangeResult.Applied) }
    }

    private fun update(transition: (Session) -> Outcome): ChangeResult = synchronized(lock) {
        val outcome = transition(session.value)
        session.value = outcome.session
        configState.value = outcome.session.config
        runtimeState.value = outcome.session.runtime
        outcome.result
    }

    private companion object {
        const val GRANTING_MILLIS = 45_000L
    }
}
