package io.github.leonardroepcke.fallow.android

import android.content.Context
import androidx.core.content.edit
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.FocusNews
import io.github.leonardroepcke.fallow.core.FocusPhase
import io.github.leonardroepcke.fallow.core.Foreground
import io.github.leonardroepcke.fallow.core.PhaseMark
import io.github.leonardroepcke.fallow.core.StatusText
import io.github.leonardroepcke.fallow.core.daysBefore
import io.github.leonardroepcke.fallow.core.describeTime
import io.github.leonardroepcke.fallow.core.effectsOf
import io.github.leonardroepcke.fallow.core.focusNews
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.isBedtime
import io.github.leonardroepcke.fallow.core.nextAlarm
import io.github.leonardroepcke.fallow.core.reportText
import io.github.leonardroepcke.fallow.core.reportWeek
import io.github.leonardroepcke.fallow.core.statusOf
import io.github.leonardroepcke.fallow.core.totalMillis
import io.github.leonardroepcke.fallow.core.weeklyReport

class Upkeep(private val application: FallowApplication) {
    private val hub = application.hub
    private val notices = application.notices
    private val marks = application.getSharedPreferences("marks", Context.MODE_PRIVATE)
    private val effects = DeviceEffects(application, hub.access, marks)
    private var shownStatus: StatusText? = null
    private var isStatusShown = false
    private var alarmAt: Long? = null
    private var archivedDay: String? = null

    suspend fun run(main: Foreground?, allowance: Decision.Allow?) {
        announceFocus()
        hub.advance(main)
        applyEffects()
        scheduleAlarm()
        showStatus(main, allowance)
        closeDay()
    }

    fun status(): StatusText? = if (isStatusShown) shownStatus else currentStatus(null, null)

    private fun announceFocus() {
        val focus = hub.runtime.value.focus
        val progress = focus?.let { focusProgress(it, hub.now()) }
        val after = if (focus == null || progress == null) null else PhaseMark(
            focus.startedAt,
            progress.round,
            progress.phase
        )
        val before = savedPhase()
        if (after == before) return
        savePhase(after?.takeIf { it.phase != FocusPhase.DONE })
        val name = focus?.profile?.name ?: return
        when (focusNews(before, after)) {
            FocusNews.FINISHED -> notices.focus(
                application.getString(R.string.focus_finished, name),
                application.getString(R.string.focus_focused, formatDuration(progress?.focusedMillis ?: 0)),
            )
            FocusNews.BREAK_STARTED -> notices.focus(
                application.getString(R.string.break_started),
                application.getString(R.string.break_until, describeTime(progress?.phaseEndsAt ?: 0, hub.now())),
            )
            FocusNews.BREAK_OVER -> notices.focus(
                application.getString(R.string.break_over),
                application.getString(R.string.focus_until, describeTime(progress?.phaseEndsAt ?: 0, hub.now())),
            )
            null -> Unit
        }
    }

    private fun savedPhase(): PhaseMark? {
        val parts = marks.getString(PHASE, null)?.split(':') ?: return null
        return runCatching { PhaseMark(parts[0].toLong(), parts[1].toInt(), FocusPhase.valueOf(parts[2])) }.getOrNull()
    }

    private fun savePhase(mark: PhaseMark?) = marks.edit {
        if (mark == null) remove(PHASE) else putString(PHASE, "${mark.startedAt}:${mark.round}:${mark.phase}")
    }

    private fun applyEffects() {
        val config = hub.config.value
        val focus = hub.runtime.value.focus
        val phase = focus?.let { focusProgress(it, hub.now()).phase }
        val bedtimeNow = isBedtime(config.bedtime, hub.now())
        effects.apply(effectsOf(config, bedtimeNow, phase, focus?.profile, totalMillis(hub.today.value)))
    }

    private fun scheduleAlarm() {
        val now = hub.now()
        val phaseEnd = hub.runtime.value.focus?.let { focusProgress(it, now).phaseEndsAt }
        val next = nextAlarm(hub.config.value, phaseEnd, now)
        if (next == alarmAt) return
        alarmAt = next
        AlarmReceiver.schedule(application, next, hub.access.canAlarmExactly())
    }

    private fun showStatus(main: Foreground?, allowance: Decision.Allow?) {
        val status = currentStatus(main, allowance)
        if (isStatusShown && status == shownStatus) return
        shownStatus = status
        isStatusShown = true
        notices.showStatus(status)
    }

    private fun currentStatus(main: Foreground?, allowance: Decision.Allow?): StatusText? {
        val config = hub.config.value
        if (!config.preferences.showsStatusNotification) return null
        val focus = hub.runtime.value.focus
        return statusOf(
            config = config,
            focus = focus,
            progress = focus?.let { focusProgress(it, hub.now()) },
            usedMillis = totalMillis(hub.today.value),
            remainingMillis = allowance?.remainingMillis,
            appLabel = main?.let { hub.labelOf(it.packageName) },
        )
    }

    private suspend fun closeDay() {
        val day = hub.currentDay()
        if (day == archivedDay) return
        hub.usage.archiveFinishedDays(hub.now(), hub.config.value.preferences)
        sendReport(day)
        archivedDay = day
    }

    private suspend fun sendReport(day: String) {
        val week = reportWeek(day)
        val previous = marks.getString(REPORTED_WEEK, null)
        if (previous == week) return
        marks.edit { putString(REPORTED_WEEK, week) }
        if (previous == null || !hub.config.value.preferences.sendsWeeklyReport) return
        val report = weeklyReport(
            history = hub.history(REPORT_DAYS).filter { it.day < week },
            focusLog = hub.runtime.value.focusLog,
            goals = hub.config.value.goals,
            today = daysBefore(week, 1),
        )
        if (report.daysCounted > 0) notices.report(application.getString(R.string.report_ready), reportText(report))
    }

    private companion object {
        const val PHASE = "phase"
        const val REPORTED_WEEK = "reportedWeek"
        const val REPORT_DAYS = 21
    }
}
