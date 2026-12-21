package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.AppUsage
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.RuleProgress
import io.github.leonardroepcke.fallow.core.averageOf
import io.github.leonardroepcke.fallow.core.daysBefore
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.mergeDays
import io.github.leonardroepcke.fallow.core.ruleProgress
import io.github.leonardroepcke.fallow.core.rulesForPackage
import io.github.leonardroepcke.fallow.core.shortDate
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.AppIcon
import io.github.leonardroepcke.fallow.ui.kit.Bar
import io.github.leonardroepcke.fallow.ui.kit.BarChart
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.Skeleton
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.time.LocalDate

private const val DETAIL_DAYS = 30

private data class AppPeriod(val today: String, val days: List<Pair<String, AppUsage?>>, val merged: AppUsage) {
    val recorded: Int = days.count { it.second != null }
}

private fun appPeriod(packageName: String, history: List<DayUsage>, count: Int): AppPeriod {
    val today = history.last().day
    val byDay = history.associateBy { it.day }
    val names = (count - 1 downTo 0).map { daysBefore(today, it) }
    val days = names.map { day -> day to byDay[day]?.let { it.apps[packageName] ?: AppUsage(packageName) } }
    val merged = mergeDays(names.mapNotNull(byDay::get)).apps[packageName] ?: AppUsage(packageName)
    return AppPeriod(today, days, merged)
}

@Composable
fun AppDetailScreen(packageName: String) {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    val config by hub.config.collectAsStateWithLifecycle()
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val today by hub.today.collectAsStateWithLifecycle()
    val history by rememberHistory(DETAIL_DAYS)
    val labels = rememberLabels()
    var span by rememberSaveable { mutableIntStateOf(7) }
    val now by rememberNow(MINUTE_MILLIS)
    val period by rememberComputed(packageName, history, span) { history?.let { appPeriod(packageName, it, span) } }
    val rules by rememberComputed(packageName, config, runtime, today, now) {
        if (today.day.isEmpty()) {
            emptyList()
        } else {
            rulesForPackage(packageName, config).map { ruleProgress(it, config, runtime, today, now) }
        }
    }
    val isIgnored = packageName in config.preferences.ignoredPackages
    Screen(labels(packageName), onBack = navigator.back) {
        item(key = "span") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(packageName, size = Space.s7)
                Segmented(listOf(7 to "7 days", 30 to "30 days"), span, { span = it }, Modifier.weight(1f))
            }
        }
        usageItems(period, isIgnored, config.preferences.dayStartHour)
        ruleItems(rules, isIgnored) { navigator.open(Route.RuleEditor(null, packageName)) }
        item(key = "ignored") { StatisticsSwitch(packageName, isIgnored) }
    }
}

private fun LazyListScope.usageItems(period: AppPeriod?, isIgnored: Boolean, dayStartHour: Int) {
    when {
        isIgnored -> item(key = "usage") {
            EmptyState("Left out of statistics", "Fallow doesn't show or count time in this app.")
        }
        period == null -> item(key = "usage") { Skeleton(height = Space.s8 * 4) }
        period.merged.millis == 0L && period.merged.opens == 0 -> item(key = "usage") {
            EmptyState("Not used", "No time in this app in the last ${period.days.size} days.")
        }
        else -> {
            item(key = "usage") { AppSummary(period) }
            item(key = "hours-heading") { SectionHeading("By hour") }
            item(key = "hours") { Card { HourChart(period.merged.hourlyMillis, dayStartHour) } }
        }
    }
}

private fun LazyListScope.ruleItems(rules: List<RuleProgress>?, isIgnored: Boolean, onAdd: () -> Unit) {
    if (rules == null) return
    item(key = "rules-heading") { SectionHeading("Rules for this app") }
    if (rules.isNotEmpty()) {
        item(key = "rules") {
            Card(holdsRows = true) { rules.forEach { RuleProgressRow(it) } }
        }
    } else if (!isIgnored) {
        item(key = "rules") { Text("No rule applies to this app.", style = Type.sm, color = palette.muted) }
    }
    item(key = "add") { Button("Add limit", onAdd, Modifier.fillMaxWidth(), glyph = Glyph.PLUS) }
}

@Composable
private fun StatisticsSwitch(packageName: String, isIgnored: Boolean) {
    WithChanges { changes ->
        Card(Modifier.padding(top = Space.s3), holdsRows = true) {
            SwitchRow(
                title = "Leave out of statistics",
                description = "For apps such as navigation or music. Rules for all apps skip it too.",
                checked = isIgnored,
                onChange = { leaveOut ->
                    changes.change { config -> withIgnored(config, packageName, leaveOut) }
                },
            )
        }
    }
}

private fun withIgnored(config: Config, packageName: String, leaveOut: Boolean): Config {
    val ignored = config.preferences.ignoredPackages
    val next = if (leaveOut) ignored + packageName else ignored - packageName
    return config.copy(preferences = config.preferences.copy(ignoredPackages = next))
}

@Composable
private fun AppSummary(period: AppPeriod) {
    val merged = period.merged
    val today = period.days.last().second?.millis ?: 0
    Card {
        Text("Average a day", style = Type.sm, color = palette.muted)
        Text(formatDuration(averageOf(merged.millis, period.recorded)), style = Type.title)
        Text("${formatDuration(today)} today", style = Type.sm, color = palette.muted)
        AppDayChart(period, Modifier.padding(top = Space.s4))
        Divider(Modifier.padding(vertical = Space.s4))
        TileGrid(
            listOf(
                Tile("Total", formatDuration(merged.millis)),
                Tile("Longest session", formatDuration(merged.longestSessionMillis)),
                Tile("Opens a day", averageOf(merged.opens.toLong(), period.recorded).toString()),
                Tile("Notifications a day", averageOf(merged.notifications.toLong(), period.recorded).toString()),
            ),
            columns = 2,
        )
    }
}

@Composable
private fun AppDayChart(period: AppPeriod, modifier: Modifier) {
    var selected by rememberSaveable(period.days.size) { mutableStateOf<Int?>(null) }
    val isWeek = period.days.size <= 7
    val bars = period.days.map { (day, usage) ->
        val label = if (isWeek) shortDate(day).take(3) else LocalDate.parse(day).dayOfMonth.toString()
        val text = usage?.let { "${formatDuration(it.millis)}, ${it.opens} opens" } ?: "nothing recorded"
        Bar(label, usage?.millis ?: 0, "${shortDate(day)}: $text", day == period.today)
    }
    BarChart(
        bars = bars,
        modifier = modifier,
        selected = selected,
        onSelect = { index -> selected = index.takeIf { it != selected } },
        axis = durationAxis(bars.map { it.value }),
    )
}
