package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.Period
import io.github.leonardroepcke.fallow.core.Span
import io.github.leonardroepcke.fallow.core.averageOf
import io.github.leonardroepcke.fallow.core.compareDurations
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.periodTitle
import io.github.leonardroepcke.fallow.core.shortDate
import io.github.leonardroepcke.fallow.core.totalMillis
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.Bar
import io.github.leonardroepcke.fallow.ui.kit.BarChart
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.IconButton
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.Skeleton
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val HISTORY_DAYS = 365

@Composable
fun StatsScreen() {
    val hub = LocalHub.current
    val config by hub.config.collectAsStateWithLifecycle()
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val apps by hub.apps.collectAsStateWithLifecycle()
    val history by rememberHistory(HISTORY_DAYS)
    var span by rememberSaveable { mutableStateOf(Span.WEEK) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val stats by rememberComputed(history, span, offset, runtime.attempts, config, apps) {
        history?.let { statsFor(it, span, offset, config, runtime.attempts, apps) }
    }
    val spans = listOf(Span.DAY to "Day", Span.WEEK to "Week", Span.MONTH to "Month")
    Screen("Stats") {
        item(key = "span") {
            Segmented(
                spans,
                span,
                {
                    span = it
                    offset = 0
                },
                Modifier.fillMaxWidth(),
            )
        }
        val shown = stats
        if (shown == null) {
            items(3) { Skeleton(height = Space.s8 * 2) }
            return@Screen
        }
        item(key = "period") { PeriodRow(shown) { offset = maxOf(0, offset + it) } }
        periodSections(shown, config) { day ->
            span = Span.DAY
            offset = ChronoUnit.DAYS.between(LocalDate.parse(day), LocalDate.parse(shown.today)).toInt()
        }
        overallSections(shown)
    }
}

@Composable
private fun PeriodRow(stats: PeriodStats, onMove: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Glyph.CHEVRON_LEFT, "Previous", { onMove(1) }, enabled = stats.hasEarlier)
        Text(
            text = periodTitle(stats.period, stats.today),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = Type.label.copy(fontWeight = FontWeight.SemiBold),
            align = TextAlign.Center,
        )
        IconButton(Glyph.CHEVRON_RIGHT, "Next", { onMove(-1) }, enabled = stats.period.last < stats.today)
    }
}

private fun LazyListScope.periodSections(stats: PeriodStats, config: Config, onOpenDay: (String) -> Unit) {
    if (stats.days.isEmpty() || stats.total == 0L) {
        item(key = "empty") {
            EmptyState("Nothing recorded", "Fallow has no screen time for this ${stats.period.span.name.lowercase()}.")
        }
        return
    }
    item(key = "summary") { PeriodSummary(stats, config, onOpenDay) }
    if (stats.categories.isNotEmpty()) {
        item(key = "categories-heading") { SectionHeading("Categories") }
        item(key = "categories") { ShareCard(stats.categories) }
    }
    item(key = "apps-heading") { SectionHeading("Apps") }
    item(key = "apps") { AppUsageCard(stats.merged) }
    if (stats.sites.isNotEmpty()) {
        item(key = "sites-heading") { SectionHeading("Websites") }
        item(key = "sites") { ShareCard(stats.sites) }
    }
    if (stats.sections.isNotEmpty()) {
        item(key = "sections-heading") { SectionHeading("Inside apps") }
        item(key = "sections") { ShareCard(stats.sections) }
    }
    if (stats.attempts.isNotEmpty()) {
        item(key = "attempts-heading") { SectionHeading("Blocked opens") }
        item(key = "attempts") { AttemptsCard(stats.attempts) }
    }
}

private fun LazyListScope.overallSections(stats: PeriodStats) {
    if (stats.insights.isNotEmpty()) {
        item(key = "insights-heading") { SectionHeading("Patterns") }
        item(key = "insights") { InsightsCard(stats.insights) }
    }
    if (stats.streak != null) {
        item(key = "streak-heading") { SectionHeading("Days within your goal") }
        item(key = "streak") { StreakCard(stats.streak) }
    }
    item(key = "report") {
        val navigator = LocalNavigator.current
        LinkCard(Glyph.CHART, "Weekly report") { navigator.open(Route.Report) }
    }
}

@Composable
private fun PeriodSummary(stats: PeriodStats, config: Config, onOpenDay: (String) -> Unit) {
    val count = stats.days.size
    val isDay = stats.period.span == Span.DAY
    val average = averageOf(stats.total, count)
    Card {
        Text(if (isDay) "Screen time" else "Average a day", style = Type.sm, color = palette.muted)
        Text(formatDuration(average), style = Type.title)
        comparison(stats, average)?.let { Text(it, style = Type.sm, color = palette.muted) }
        if (isDay) {
            val now by rememberNow(MINUTE_MILLIS)
            val hour = Instant.ofEpochMilli(now.epochMillis).atZone(now.zone).hour
            val current = hour.takeIf { stats.period.first == stats.today }
            HourChart(stats.hours, config.preferences.dayStartHour, Modifier.padding(top = Space.s4), current)
        } else {
            DayChart(stats, config.goals.dailyScreenMinutes, Modifier.padding(top = Space.s4), onOpenDay)
        }
        Divider(Modifier.padding(vertical = Space.s4))
        TileGrid(summaryTiles(stats), columns = 2)
    }
}

private fun comparison(stats: PeriodStats, average: Long): String? {
    val previous = stats.previousAverage ?: return null
    val reference = "the ${stats.period.span.name.lowercase()} before"
    val isRunning = stats.today in stats.period.first..stats.period.last
    if (!isRunning) return compareDurations(average, previous, reference)
    val isDay = stats.period.span == Span.DAY
    return if (isDay) "${formatDuration(previous)} yesterday" else "${formatDuration(previous)} a day $reference"
}

private fun summaryTiles(stats: PeriodStats): List<Tile> {
    val count = stats.days.size
    val opens = stats.merged.apps.values.sumOf { it.opens }
    val notifications = stats.merged.apps.values.sumOf { it.notifications }
    val suffix = if (stats.period.span == Span.DAY) "" else " a day"
    return listOf(
        if (stats.period.span == Span.DAY) {
            Tile("Longest session", formatDuration(stats.longestSession))
        } else {
            Tile("Total", formatDuration(stats.total))
        },
        Tile("Unlocks$suffix", averageOf(stats.merged.unlocks.toLong(), count).toString()),
        Tile("App opens$suffix", averageOf(opens.toLong(), count).toString()),
        Tile("Notifications$suffix", averageOf(notifications.toLong(), count).toString()),
    )
}

private fun dayLabel(period: Period, day: String): String {
    val date = LocalDate.parse(day)
    return if (period.span == Span.WEEK) shortDate(day).take(3) else date.dayOfMonth.toString()
}

@Composable
private fun DayChart(stats: PeriodStats, goalMinutes: Int?, modifier: Modifier, onOpenDay: (String) -> Unit) {
    var selected by rememberSaveable(stats.period.first, stats.period.span) { mutableStateOf<Int?>(null) }
    val recorded = stats.days.associate { it.day to totalMillis(it) }
    val days = stats.period.days
    val bars = days.map { day ->
        val value = recorded[day]
        val text = value?.let(::formatDuration) ?: if (day > stats.today) "not yet" else "nothing recorded"
        Bar(dayLabel(stats.period, day), value ?: 0, "${shortDate(day)}: $text", day == stats.today)
    }
    val goal = goalMinutes?.let { it * MINUTE_MILLIS }
    BarChart(
        bars = bars,
        modifier = modifier,
        goal = goal,
        selected = selected,
        onSelect = { index -> selected = index.takeIf { it != selected } },
        axis = durationAxis(bars.map { it.value }, goal),
        goalLabel = goal?.let { "Goal ${formatDuration(it)}" },
    )
    val chosen = selected?.let(days::getOrNull)?.takeIf { it in recorded } ?: return
    Button("Open ${shortDate(chosen)}", { onOpenDay(chosen) }, kind = ButtonKind.GHOST, small = true)
}
