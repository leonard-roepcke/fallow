package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.Goals
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.WeeklyReport
import io.github.leonardroepcke.fallow.core.compareDurations
import io.github.leonardroepcke.fallow.core.daysBefore
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.shortDate
import io.github.leonardroepcke.fallow.core.totalMillis
import io.github.leonardroepcke.fallow.core.weeklyReport
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.AppIcon
import io.github.leonardroepcke.fallow.ui.kit.Bar
import io.github.leonardroepcke.fallow.ui.kit.BarChart
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Skeleton
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette

private data class ReportPage(val today: String, val report: WeeklyReport, val days: List<Pair<String, DayUsage?>>)

@Composable
fun ReportScreen() {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    val config by hub.config.collectAsStateWithLifecycle()
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val history by rememberHistory(15)
    val page by rememberComputed(history, config.goals, runtime.focusLog) {
        history?.let { days ->
            val today = days.last().day
            val byDay = days.associateBy { it.day }
            val week = (7 downTo 1).map { daysBefore(today, it) }.map { it to byDay[it] }
            ReportPage(today, weeklyReport(days, runtime.focusLog, config.goals, today), week)
        }
    }
    Screen("Weekly report", onBack = navigator.back) {
        val shown = page
        when {
            shown == null -> item(key = "loading") { Skeleton(height = Space.s8 * 5) }
            shown.report.daysCounted == 0 -> item(key = "empty") {
                EmptyState("No report yet", "It needs at least one full day. Come back tomorrow.")
            }
            else -> reportItems(shown, config.goals)
        }
    }
}

private fun LazyListScope.reportItems(page: ReportPage, goals: Goals) {
    item(key = "summary") { ReportSummary(page, goals) }
    item(key = "facts") { ReportFacts(page.report, goals) }
    if (page.report.mostImproved != null || page.report.biggestIncrease != null) {
        item(key = "changes-heading") { SectionHeading("What changed") }
        item(key = "changes") { ReportChanges(page.report) }
    }
    if (page.report.topApps.isNotEmpty()) {
        item(key = "apps-heading") { SectionHeading("Most used") }
        item(key = "apps") { ReportApps(page.report) }
    }
}

@Composable
private fun ReportSummary(page: ReportPage, goals: Goals) {
    val report = page.report
    val goal = goals.dailyScreenMinutes?.let { it * MINUTE_MILLIS }
    val bars = page.days.map { (day, usage) ->
        val text = usage?.let { formatDuration(totalMillis(it)) } ?: "nothing recorded"
        Bar(shortDate(day).take(3), usage?.let(::totalMillis) ?: 0, "${shortDate(day)}: $text")
    }
    Card {
        Text(
            "${shortDate(page.days.first().first)} to ${shortDate(page.days.last().first)}",
            style = Type.sm,
            color = palette.muted,
        )
        Text("${formatDuration(report.dailyAverageMillis)} a day", Modifier.padding(top = Space.s1), Type.title)
        if (report.trend.previous > 0) {
            Text(
                compareDurations(report.trend.current, report.trend.previous, "the week before"),
                color = palette.muted
            )
        }
        BarChart(
            bars = bars,
            modifier = Modifier.padding(top = Space.s4),
            goal = goal,
            axis = durationAxis(bars.map { it.value }, goal),
            goalLabel = goal?.let { "Goal ${formatDuration(it)}" },
        )
    }
}

@Composable
private fun ReportFacts(report: WeeklyReport, goals: Goals) {
    val hasGoal = goals.dailyScreenMinutes != null || goals.dailyUnlocks != null
    val facts = listOfNotNull(
        Tile("Within your goal", "${report.goalDaysMet} of ${report.daysCounted} days").takeIf { hasGoal },
        Tile("Focused", formatDuration(report.focusedMillis)),
        Tile("Unlocks a day", report.unlocksPerDay.toString()),
    )
    Card { TileGrid(facts, columns = 2) }
}

@Composable
private fun ReportChanges(report: WeeklyReport) {
    val changes = listOfNotNull(
        report.mostImproved?.let { it to "Used less than the week before" },
        report.biggestIncrease?.let { it to "Used more than the week before" },
    )
    Card(holdsRows = true) {
        changes.forEachIndexed { i, (packageName, text) ->
            if (i > 0) Divider()
            ReportApp(packageName, text, null)
        }
    }
}

@Composable
private fun ReportApps(report: WeeklyReport) {
    Card(holdsRows = true) {
        report.topApps.forEachIndexed { i, app ->
            if (i > 0) Divider()
            ReportApp(app.packageName, null, formatDuration(app.millis))
        }
    }
}

@Composable
private fun ReportApp(packageName: String, description: String?, value: String?) {
    val navigator = LocalNavigator.current
    SettingRow(
        title = rememberLabels()(packageName),
        description = description,
        onClick = { navigator.open(Route.AppDetail(packageName)) },
        leading = { AppIcon(packageName) },
        trailing = { if (value != null) Text(value, style = Type.sm, color = palette.muted) },
    )
}
