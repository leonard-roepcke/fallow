package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.ActiveFocus
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.FocusPhase
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.FocusRecord
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.Strictness
import io.github.leonardroepcke.fallow.core.countdownText
import io.github.leonardroepcke.fallow.core.daysOfWeekUntil
import io.github.leonardroepcke.fallow.core.describeInstant
import io.github.leonardroepcke.fallow.core.describeRecordDay
import io.github.leonardroepcke.fallow.core.earnedMillisLeft
import io.github.leonardroepcke.fallow.core.focusEndsAt
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.focusedMillis
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.logicalDay
import io.github.leonardroepcke.fallow.core.minutesText
import io.github.leonardroepcke.fallow.core.profileSummary
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.HoldButton
import io.github.leonardroepcke.fallow.ui.kit.ProgressRing
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.StatTile
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette

private const val LOG_ROWS = 20

@Composable
fun FocusScreen() {
    WithChanges { changes -> FocusContent(changes) }
}

@Composable
private fun FocusContent(changes: Changes) {
    val hub = LocalHub.current
    val config by hub.config.collectAsStateWithLifecycle()
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val now by rememberNow()
    val today = logicalDay(now, config.preferences.dayStartHour)
    val focus = runtime.focus
    Screen(title = "Focus") {
        if (focus == null) {
            item(key = "start") { StartSection(config.focusProfiles, changes) }
        } else {
            item(key = "running") { RunningFocus(focus, now, changes) }
        }
        item(key = "totals") { FocusTotals(config, runtime, now, today) }
        logItems(runtime.focusLog, today)
    }
}

@Composable
private fun RunningFocus(focus: ActiveFocus, now: Moment, changes: Changes) {
    val hub = LocalHub.current
    val profile = focus.profile
    val progress = focusProgress(focus, now)
    val left = (progress.phaseEndsAt - now.epochMillis).coerceAtLeast(0)
    val minutes = if (progress.phase == FocusPhase.BREAK) profile.breakMinutes else profile.focusMinutes
    val phase = when (progress.phase) {
        FocusPhase.FOCUS -> "Focus"
        FocusPhase.BREAK -> "Break"
        FocusPhase.DONE -> "Done"
    }
    val fraction = if (progress.phase == FocusPhase.DONE) 1f else 1f - left / (minutes * 60_000f).coerceAtLeast(1f)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProgressRing(fraction.coerceIn(0f, 1f)) {
            CountdownFace(phase, left, "Round ${progress.round} of ${profile.rounds}")
        }
        val end = describeInstant(focusEndsAt(focus), now)
        Text("${profile.name}, ends $end", color = palette.muted)
        if (profile.strictness == Strictness.STRICT) {
            Text("This profile is strict, so it can't be stopped early.", style = Type.sm, color = palette.muted)
        } else {
            HoldButton(
                text = "Hold to stop",
                onConfirm = { changes.report(hub.stopFocus(), "Focus stopped. The time so far is in the log.") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CountdownFace(phase: String, leftMillis: Long, round: String) {
    Column(
        Modifier.clearAndSetSemantics { contentDescription = "$phase, ${formatDuration(leftMillis)} left, $round" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(phase, style = Type.label, color = palette.muted)
        Text(countdownText(leftMillis), style = Type.display)
        Text(round, style = Type.sm, color = palette.muted)
    }
}

@Composable
private fun StartSection(profiles: List<FocusProfile>, changes: Changes) {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    var selectedId by rememberSaveable { mutableStateOf(profiles.firstOrNull()?.id) }
    val selected = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
    Stacked {
        SectionHeading("Start a session") {
            Button("New profile", {
                navigator.open(Route.ProfileEditor(null))
            }, kind = ButtonKind.GHOST, small = true)
        }
        if (selected == null) {
            EmptyState("No focus profile", "A profile says how long to focus and what stays open.")
            return@Stacked
        }
        if (profiles.size > 1) {
            Card {
                profiles.forEachIndexed { i, profile ->
                    if (i > 0) Divider()
                    OptionRow(profile.name, profileSummary(profile), profile == selected) { selectedId = profile.id }
                }
            }
        }
        StartCard(selected) { changes.report(hub.startFocus(it), null) }
        PermissionHint(Permission.USAGE_ACCESS, "Focus can't block anything without usage access.")
        PermissionHint(Permission.OVERLAY, "Focus can't show the block screen without the overlay permission.")
    }
}

@Composable
private fun StartCard(profile: FocusProfile, onStart: (FocusProfile) -> Unit) {
    val navigator = LocalNavigator.current
    var minutes by rememberSaveable(profile) { mutableIntStateOf(profile.focusMinutes) }
    var rounds by rememberSaveable(profile) { mutableIntStateOf(profile.rounds) }
    val adjusted = profile.copy(focusMinutes = minutes, rounds = rounds)
    Card {
        SettingRow(
            title = profile.name,
            description = "${profileSummary(adjusted)}. ${strictnessName(profile.strictness)}.",
            trailing = {
                Button("Edit", {
                    navigator.open(Route.ProfileEditor(profile.id))
                }, kind = ButtonKind.GHOST, small = true)
            },
        )
        Divider()
        StepperRow("Focus time", minutes, 5..240, 5) { minutes = it }
        Divider()
        StepperRow("Rounds", rounds, 1..12, 1, format = Int::toString) { rounds = it }
    }
    if (profile.strictness == Strictness.STRICT) {
        Text("Strict: once started, it can't be stopped early.", style = Type.sm, color = palette.muted)
    }
    Button("Start focus", { onStart(adjusted) }, Modifier.fillMaxWidth(), glyph = Glyph.PLAY)
}

@Composable
private fun FocusTotals(config: Config, runtime: RuntimeState, now: Moment, today: String) {
    val running = runtime.focus?.let { focusProgress(it, now).focusedMillis } ?: 0L
    val todayMillis = focusedMillis(runtime.focusLog, setOf(today)) + running
    val weekMillis = focusedMillis(runtime.focusLog, daysOfWeekUntil(today)) + running
    val goal = config.goals.dailyFocusMinutes?.let { "Goal ${minutesText(it)}" }
    val perHour = config.goals.earnedMinutesPerFocusHour
    Stacked {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            StatTile("Today", formatDuration(todayMillis), Modifier.weight(1f), goal)
            StatTile("This week", formatDuration(weekMillis), Modifier.weight(1f), "Since Monday")
        }
        if (perHour > 0) {
            val balance = formatDuration(earnedMillisLeft(runtime))
            StatTile("Earned time", balance, Modifier.fillMaxWidth(), "$perHour min for every focused hour")
        }
    }
}

private fun LazyListScope.logItems(log: List<FocusRecord>, today: String) {
    item(key = "log") {
        Stacked {
            SectionHeading("Log")
            if (log.isEmpty()) Text("Finished sessions appear here.", color = palette.muted)
            if (log.isNotEmpty()) FocusLog(log.takeLast(LOG_ROWS).reversed(), today)
        }
    }
}

@Composable
private fun FocusLog(records: List<FocusRecord>, today: String) {
    Card {
        records.forEachIndexed { i, record ->
            val day = describeRecordDay(record.day, today)
            if (i > 0) Divider()
            SettingRow(
                title = record.profileName,
                description = if (record.completed) day else "$day, stopped early",
                trailing = { Box { Text(formatDuration(record.focusedMillis), style = Type.label) } },
            )
        }
    }
}
