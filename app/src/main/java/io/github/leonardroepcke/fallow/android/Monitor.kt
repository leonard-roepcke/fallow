package io.github.leonardroepcke.fallow.android

import android.app.Notification
import android.os.PowerManager
import android.util.Log
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.android.widgets.updateWidgets
import io.github.leonardroepcke.fallow.core.ActivityKey
import io.github.leonardroepcke.fallow.core.BlockScope
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.Foreground
import io.github.leonardroepcke.fallow.core.Screen
import io.github.leonardroepcke.fallow.core.SessionMark
import io.github.leonardroepcke.fallow.core.Verdict
import io.github.leonardroepcke.fallow.core.Warning
import io.github.leonardroepcke.fallow.core.currentWarnings
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.foregroundsOf
import io.github.leonardroepcke.fallow.core.judge
import io.github.leonardroepcke.fallow.core.longestWaitMillis
import io.github.leonardroepcke.fallow.core.markSessions
import io.github.leonardroepcke.fallow.core.minutesLeft
import io.github.leonardroepcke.fallow.core.mutedPackages
import io.github.leonardroepcke.fallow.core.openSessionStart
import io.github.leonardroepcke.fallow.core.pollMillis
import io.github.leonardroepcke.fallow.core.resumedActivities
import io.github.leonardroepcke.fallow.core.screenOf
import io.github.leonardroepcke.fallow.core.waitMillis
import io.github.leonardroepcke.fallow.core.warningDue
import io.github.leonardroepcke.fallow.core.warningsUpTo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val nothingShown = Screen(emptyList())

class Monitor(private val application: FallowApplication) {
    private val hub = application.hub
    private val blocker = application.blocker
    private val log = ActivityLog(application)
    private val upkeep = Upkeep(application)
    private val power = application.getSystemService(PowerManager::class.java)
    private val signals = Channel<Unit>(Channel.CONFLATED)

    private var resumed = emptyList<ActivityKey>()
    private var readUntil = 0L
    private var screen = nothingShown
    private var screenSince = 0L
    private var sessions = emptyMap<String, SessionMark>()
    private var blockedBefore = emptySet<String>()
    private var sectionTries = 0
    private var enforced: Pair<String, BlockScope>? = null
    private var enforcedAt = 0L
    private var warned = emptySet<Warning>()
    private var evaluateAt = 0L
    private var settledAt = 0L
    private var widgetsAt = 0L
    private var widgetPhase: Pair<Long, Long>? = null

    @Volatile
    private var isStale = true

    fun wake() {
        isStale = true
        signals.trySend(Unit)
    }

    fun statusNotification(): Notification = application.notices.status(upkeep.status())

    suspend fun run() = coroutineScope {
        val changes: Flow<Any?> = merge(hub.config, hub.runtime, application.guardScreen, application.guard)
        launch { changes.collect { wake() } }
        while (isActive) {
            val wait = runCatching { step() }.getOrElse { failure ->
                if (failure is CancellationException) throw failure
                Log.w("Fallow", "Watching failed", failure)
                longestWaitMillis
            }
            withTimeoutOrNull(wait) { signals.receive() }
        }
    }

    private suspend fun step(): Long {
        if (!power.isInteractive) return rest()
        val now = System.currentTimeMillis()
        val next = readScreen(now)
        if (screenSince == 0L) sessions = runningSessions(next.packages, now)
        sessions = markSessions(sessions, next.packages + listOfNotNull(coveredPackage(next)), now)
        if (next != screen) settledAt = now + SETTLE_MILLIS
        if (next == screen && !isStale && now < evaluateAt) return pauseLength(evaluateAt - now)
        isStale = false
        recordTime(next, now)
        val wait = evaluate(next, now)
        evaluateAt = if (now < settledAt) minOf(now + wait, settledAt) else now + wait
        return pauseLength(evaluateAt - now)
    }

    private suspend fun runningSessions(packages: List<String>, now: Long): Map<String, SessionMark> {
        val events = hub.usage.events(now - FIRST_LOOK_MILLIS, now)
        return packages
            .associateWith { SessionMark(openSessionStart(events, it) ?: now, now) }
    }

    private suspend fun rest(): Long {
        recordTime(nothingShown, System.currentTimeMillis())
        isStale = false
        blockedBefore = emptySet()
        upkeep.run(null, null)
        refreshWidgets(widgetsAt)
        evaluateAt = 0
        return Long.MAX_VALUE
    }

    private fun pauseLength(wait: Long): Long =
        if (application.guard.value != null) wait else minOf(wait, pollMillis(hub.config.value, hub.runtime.value))

    private fun coveredPackage(screen: Screen): String? =
        blocker.shown.value?.foreground?.packageName?.takeIf { application.packageName in screen.packages }

    private fun readScreen(now: Long): Screen {
        val isGuarded = application.guard.value != null
        val seen = application.guardScreen.value.takeIf { isGuarded }
        if (seen != null) return seen
        val from = if (readUntil == 0L) now - FIRST_LOOK_MILLIS else readUntil - OVERLAP_MILLIS
        val changes = log.changes(from, now)
        resumed = resumedActivities(resumed, changes)
        readUntil = now
        return screenOf(resumed)
    }

    private suspend fun recordTime(next: Screen, now: Long) {
        val previous = screen
        val spent = now - screenSince
        screen = next
        screenSince = now
        if (spent !in 1..LONGEST_SPAN_MILLIS) return
        val day = hub.currentDay()
        previous.site?.let { hub.usage.addSiteTime(day, it, spent) }
        previous.section?.let { hub.usage.addSectionTime(day, it, spent) }
    }

    private suspend fun evaluate(screen: Screen, now: Long): Long {
        hub.reload()
        val essentials = hub.catalog.essentialPackages()
        val foregrounds = foregroundsOf(screen, sessions, now).filter { it.packageName !in essentials }
        val main = foregrounds.firstOrNull()
        val allowance = main?.let { hub.evaluate(it) as? Decision.Allow }
        upkeep.run(main, allowance)
        refreshWidgets(now)
        NoticeListener.muted.value = mutedNow(essentials)
        closeFloating(screen, now)
        val blocked = foregrounds.mapNotNull { shown -> judge(shown, hub::evaluate)?.let { shown to it } }
        if (blocked.isNotEmpty()) return enforce(blocked, screen, now)
        blockedBefore = emptySet()
        sectionTries = 0
        warn(main, allowance)
        return waitMillis(allowance?.remainingMillis, hub.config.value.preferences.warningMinutes)
    }

    private fun mutedNow(essentials: Set<String>): Set<String> {
        val installed = hub.apps.value.map { it.packageName }.toSet() - essentials
        return mutedPackages(hub.config.value, hub.runtime.value, hub.today.value, installed, hub.now())
    }

    private suspend fun enforce(blocked: List<Pair<Foreground, Verdict>>, screen: Screen, now: Long): Long {
        if (now < blocker.quietUntil) return blocker.quietUntil - now
        val (foreground, verdict) = blocked.first()
        val target = foreground.packageName to verdict.scope
        val waited = now - enforcedAt
        if (target == enforced && waited in 0 until RECHECK_MILLIS) return RECHECK_MILLIS - waited
        enforced = target
        enforcedAt = now
        if (foreground.packageName !in blockedBefore) hub.countAttempt(foreground.packageName, walkedAway = false)
        blockedBefore = blocked.map { it.first.packageName }.toSet()
        val block = ShownBlock(foreground, verdict, screen.isSplit)
        val canStepBack = verdict.scope == BlockScope.SECTION && sectionTries < MAX_SECTION_TRIES
        if (canStepBack && application.guard.value != null) {
            sectionTries += 1
            blocker.leaveSection(block)
        } else {
            sectionTries = 0
            blocker.show(block)
        }
        return RECHECK_MILLIS
    }

    private fun closeFloating(screen: Screen, now: Long) = screen.floating.forEach { packageName ->
        val floating = Foreground(packageName, sessionStartedAt = sessions[packageName]?.startedAt ?: now)
        if (hub.evaluate(floating) is Decision.Block) blocker.closeFloating(packageName)
    }

    private fun warn(main: Foreground?, allowance: Decision.Allow?) {
        val remaining = allowance?.remainingMillis ?: return
        val minutes = hub.config.value.preferences.warningMinutes
        val subject = "${main?.packageName}:${allowance.limitingRule?.id}"
        warned = currentWarnings(warned, subject, remaining)
        val due = warningDue(remaining, minutes) ?: return
        if (Warning(subject, due) in warned) return
        warned = warned + warningsUpTo(subject, due, minutes)
        val label = main?.let { hub.labelOf(it.packageName) }.orEmpty()
        val text = allowance.limitingRule?.name ?: nextBlockName()
        application.notices.warn("limit", "$label: ${minutesLeft(remaining)}", text)
    }

    private fun nextBlockName(): String = hub.runtime.value.focus?.profile?.name ?: "Bedtime"

    private suspend fun refreshWidgets(now: Long) {
        val phase = hub.runtime.value.focus?.let { it.startedAt to focusProgress(it, hub.now()).phaseEndsAt }
        if (phase == widgetPhase && now - widgetsAt < WIDGET_MILLIS) return
        widgetPhase = phase
        widgetsAt = now
        updateWidgets(application, hub.today.value, hub.config.value, hub.runtime.value, hub.apps.value)
    }

    private companion object {
        const val FIRST_LOOK_MILLIS = 2 * 60 * 60_000L
        const val OVERLAP_MILLIS = 2_000L
        const val SETTLE_MILLIS = 1_000L
        const val RECHECK_MILLIS = 1_500L
        const val WIDGET_MILLIS = 60_000L
        const val LONGEST_SPAN_MILLIS = 5 * 60_000L
        const val MAX_SECTION_TRIES = 2
    }
}
