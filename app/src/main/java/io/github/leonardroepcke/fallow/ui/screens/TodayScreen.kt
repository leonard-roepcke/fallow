package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.ActiveFocus
import io.github.leonardroepcke.fallow.core.Bedtime
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.FocusPhase
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.RuleProgress
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.countdownText
import io.github.leonardroepcke.fallow.core.describeInstant
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.formatClock
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.isBedtime
import io.github.leonardroepcke.fallow.core.ruleProgress
import io.github.leonardroepcke.fallow.core.totalMillis
import io.github.leonardroepcke.fallow.core.weekdayOf
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.ProgressBar
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Skeleton
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.time.Instant

private const val NEARLY_USED = 0.7f
private const val LIMITS_SHOWN = 4

@Composable
fun TodayScreen() {
    val hub = LocalHub.current
    val config by hub.config.collectAsStateWithLifecycle()
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val today by hub.today.collectAsStateWithLifecycle()
    val granted by hub.permissions.collectAsStateWithLifecycle()
    val now by rememberNow()
    val minute = now.epochMillis / MINUTE_MILLIS
    val limits by rememberComputed(config, runtime, today, minute) { nearLimits(config, runtime, today, now) }
    val bedtimeNow = remember(config.bedtime, minute) { config.bedtime.enabled && isBedtime(config.bedtime, now) }
    val hour = Instant.ofEpochMilli(now.epochMillis).atZone(now.zone).hour
    Screen("Today") {
        if (requiredPermissions.any { it !in granted }) {
            item(key = "permissions") { MissingPermissions(granted) }
        }
        notices(config, runtime, now, hub::resumeRules)
        runtime.focus?.let { focus -> item(key = "focus") { FocusCard(focus, now) } }
        if (bedtimeNow) item(key = "bedtime") { BedtimeCard(config.bedtime) }
        if (today.day.isEmpty()) {
            item(key = "loading") { TodaySkeleton() }
            return@Screen
        }
        item(key = "summary") { SummaryCard(today, config.goals.dailyScreenMinutes) }
        val near = limits.orEmpty()
        if (near.isNotEmpty()) limitSection(near)
        usageSections(today, config.preferences.dayStartHour, hour)
    }
}

private fun nearLimits(config: Config, runtime: RuntimeState, today: DayUsage, now: Moment): List<RuleProgress> {
    if (today.day.isEmpty()) return emptyList()
    val weekday = weekdayOf(today.day)
    return config.rules
        .filter { it.enabled && weekday in it.days }
        .map { ruleProgress(it, config, runtime, today, now) }
        .filter { (it.fraction ?: 0f) >= NEARLY_USED }
        .sortedByDescending { it.fraction }
        .take(LIMITS_SHOWN)
}

private fun LazyListScope.notices(config: Config, runtime: RuntimeState, now: Moment, onResume: () -> Unit) {
    if (runtime.pending != null) item(key = "pending") { PendingNotice(config, now) }
    val pausedUntil = runtime.rulesPausedUntil?.takeIf { it > now.epochMillis } ?: return
    item(key = "paused") {
        Notice(
            text = "Rules are paused until ${describeInstant(pausedUntil, now).removePrefix("at ")}.",
            tone = NoticeTone.INFO,
            action = { Button("Resume rules", onResume, kind = ButtonKind.SECONDARY, small = true) },
        )
    }
}

@Composable
private fun MissingPermissions(granted: Set<Permission>) {
    if (Permission.USAGE_ACCESS !in granted) {
        PermissionHint(Permission.USAGE_ACCESS, "Fallow can't count screen time yet. It needs usage access.")
    } else {
        PermissionHint(Permission.OVERLAY, "Fallow can't show the block screen over other apps yet.")
    }
}

@Composable
private fun FocusCard(focus: ActiveFocus, now: Moment) {
    val navigator = LocalNavigator.current
    val progress = focusProgress(focus, now)
    if (progress.phase == FocusPhase.DONE) return
    val isBreak = progress.phase == FocusPhase.BREAK
    val minutes = if (isBreak) focus.profile.breakMinutes else focus.profile.focusMinutes
    val left = (progress.phaseEndsAt - now.epochMillis).coerceAtLeast(0)
    val fraction = 1f - left.toFloat() / (minutes * MINUTE_MILLIS).coerceAtLeast(1)
    val round = if (focus.profile.rounds > 1) ", round ${progress.round} of ${focus.profile.rounds}" else ""
    Card(onClick = { navigator.open(Route.Focus) }) {
        Text((if (isBreak) "Break" else focus.profile.name) + round, style = Type.sm, color = palette.muted)
        Text("${countdownText(left)} left", style = Type.xl)
        ProgressBar(fraction, Modifier.padding(top = Space.s3))
    }
}

@Composable
private fun BedtimeCard(bedtime: Bedtime) {
    val navigator = LocalNavigator.current
    LinkCard(
        glyph = Glyph.MOON,
        title = "Bedtime until ${formatClock(bedtime.window.endMinute)}",
        onClick = { navigator.open(Route.Bedtime) },
    )
}

@Composable
private fun SummaryCard(today: DayUsage, goalMinutes: Int?) {
    val total = remember(today) { totalMillis(today) }
    val opens = remember(today) { today.apps.values.sumOf { it.opens } }
    val notifications = remember(today) { today.apps.values.sumOf { it.notifications } }
    Card {
        Text("Screen time", style = Type.sm, color = palette.muted)
        Text(formatDuration(total), style = Type.display)
        if (goalMinutes != null) GoalProgress(total, goalMinutes * MINUTE_MILLIS)
        Divider(Modifier.padding(vertical = Space.s4))
        TileGrid(
            listOf(
                Tile("Unlocks", today.unlocks.toString()),
                Tile("App opens", opens.toString()),
                Tile("Notifications", notifications.toString()),
            ),
        )
    }
}

@Composable
private fun GoalProgress(total: Long, goal: Long) {
    val isOver = total > goal
    val fraction = if (goal <= 0) 1f else total.toFloat() / goal
    Column(Modifier.padding(top = Space.s3), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        ProgressBar(fraction, color = if (isOver) palette.danger else palette.accent)
        val text = if (isOver) {
            "${formatDuration(total - goal)} over your goal of ${formatDuration(goal)}"
        } else {
            "${formatDuration(goal - total)} left of your goal of ${formatDuration(goal)}"
        }
        Text(text, style = Type.sm, color = if (isOver) palette.danger else palette.muted)
    }
}

private fun LazyListScope.limitSection(limits: List<RuleProgress>) {
    item(key = "limits-heading") { SectionHeading("Limits almost used") }
    item(key = "limits") {
        Card(holdsRows = true) {
            limits.forEach { RuleProgressRow(it) }
        }
    }
}

private fun LazyListScope.usageSections(today: DayUsage, dayStartHour: Int, hour: Int) {
    if (today.apps.values.none { it.millis > 0 }) {
        item(key = "empty") {
            EmptyState("No screen time yet", "Apps show up here once you have used them today.")
        }
        return
    }
    item(key = "hours-heading") { SectionHeading("By hour") }
    item(key = "hours") { Card { HourChart(today, dayStartHour, hour) } }
    item(key = "apps-heading") { SectionHeading("Apps") }
    item(key = "apps") { AppUsageCard(today) }
}

@Composable
private fun TodaySkeleton() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Skeleton(height = Space.s8 * 3)
        Skeleton(height = Space.s8 * 3)
    }
}
