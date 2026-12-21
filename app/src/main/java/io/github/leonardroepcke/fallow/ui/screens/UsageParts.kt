package io.github.leonardroepcke.fallow.ui.screens

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.AppUsage
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.RuleProgress
import io.github.leonardroepcke.fallow.core.formatClock
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.hourlyTotals
import io.github.leonardroepcke.fallow.core.hoursFrom
import io.github.leonardroepcke.fallow.core.withToday
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.AppIcon
import io.github.leonardroepcke.fallow.ui.kit.Bar
import io.github.leonardroepcke.fallow.ui.kit.BarChart
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.ChartAxis
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Icon
import io.github.leonardroepcke.fallow.ui.kit.ProgressBar
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.StatTile
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.durationTicks
import io.github.leonardroepcke.fallow.ui.kit.palette
import io.github.leonardroepcke.fallow.ui.kit.tappable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val APPS_SHOWN = 8

@Composable
fun <Value> rememberComputed(vararg keys: Any?, compute: () -> Value): State<Value?> =
    produceState<Value?>(null, *keys) { value = withContext(Dispatchers.Default) { compute() } }

@Composable
fun rememberHistory(days: Int): State<List<DayUsage>?> {
    val hub = LocalHub.current
    val today = hub.today.collectAsStateWithLifecycle()
    val config by hub.config.collectAsStateWithLifecycle()
    val stored = produceState<List<DayUsage>?>(null, today.value.day, days, config.preferences.ignoredPackages) {
        value = withContext(Dispatchers.Default) { hub.history(days) }
    }
    return remember(stored, today) {
        derivedStateOf { stored.value?.takeIf { today.value.day.isNotEmpty() }?.let { withToday(it, today.value) } }
    }
}

@Composable
fun rememberLabels(): (String) -> String {
    val apps by LocalHub.current.apps.collectAsStateWithLifecycle()
    val packageManager = LocalContext.current.packageManager
    return remember(apps, packageManager) {
        val labels = apps.associate { it.packageName to it.label }.toMutableMap()
        val find = { name: String -> labels.getOrPut(name) { installedLabel(packageManager, name) } }
        find
    }
}

private fun installedLabel(packageManager: PackageManager, packageName: String): String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString().trim()
}.getOrNull()?.ifEmpty { null } ?: packageName

data class Tile(val label: String, val value: String, val detail: String? = null)

@Composable
fun TileGrid(tiles: List<Tile>, modifier: Modifier = Modifier, columns: Int = 3) {
    val roomy = if (LocalDensity.current.fontScale > 1.2f) minOf(columns, 2) else columns
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
        tiles.chunked(roomy).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
                row.forEach { StatTile(it.label, it.value, Modifier.weight(1f), it.detail) }
                repeat(roomy - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ShareRow(
    title: String,
    value: String,
    fraction: Float,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val tap = if (onClick == null) Modifier else Modifier.tappable(onClick, bleed = Space.s2)
    Row(
        Modifier.fillMaxWidth().then(tap).heightIn(min = 52.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
                val medium = Type.label.copy(fontWeight = FontWeight.Medium)
                Text(title, Modifier.weight(1f).alignByBaseline(), medium, maxLines = 1)
                Text(value, Modifier.alignByBaseline(), Type.sm.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            }
            ProgressBar(fraction)
            if (detail != null) Text(detail, style = Type.xs, color = palette.muted)
        }
    }
}

@Composable
fun RuleProgressRow(progress: RuleProgress) {
    val navigator = LocalNavigator.current
    val isFull = (progress.fraction ?: 0f) >= 1f
    Column(
        Modifier
            .fillMaxWidth()
            .tappable({ navigator.open(Route.RuleEditor(progress.rule.id)) }, bleed = Space.s2)
            .heightIn(min = 52.dp)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text(progress.rule.name, style = Type.label)
        progress.fraction?.let { ProgressBar(it, color = if (isFull) palette.danger else palette.accent) }
        Text(progress.status, style = Type.xs, color = palette.muted)
    }
}

@Composable
fun LinkCard(glyph: Glyph, title: String, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(glyph, tint = palette.muted, size = 20.dp)
            Text(title, Modifier.weight(1f), Type.label)
            Icon(Glyph.CHEVRON_RIGHT, tint = palette.muted, size = Space.s4)
        }
    }
}

private fun plural(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"

private fun appDetail(usage: AppUsage): String = listOfNotNull(
    plural(usage.opens, "open"),
    usage.notifications.takeIf { it > 0 }?.let { plural(it, "notification") },
).joinToString(", ")

@Composable
fun AppUsageCard(usage: DayUsage) {
    val navigator = LocalNavigator.current
    val labels = rememberLabels()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val sorted = remember(usage) { usage.apps.values.filter { it.millis > 0 }.sortedByDescending { it.millis } }
    val total = remember(sorted) { sorted.sumOf { it.millis }.coerceAtLeast(1) }
    Card(holdsRows = true) {
        (if (expanded) sorted else sorted.take(APPS_SHOWN)).forEach { app ->
            ShareRow(
                title = labels(app.packageName),
                value = formatDuration(app.millis),
                fraction = app.millis.toFloat() / total,
                detail = appDetail(app),
                onClick = { navigator.open(Route.AppDetail(app.packageName)) },
                leading = { AppIcon(app.packageName) },
            )
        }
        if (sorted.size > APPS_SHOWN) {
            Button(
                text = if (expanded) "Show fewer" else "Show all ${sorted.size} apps",
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth(),
                kind = ButtonKind.GHOST,
                small = true,
            )
        }
    }
}

fun durationAxis(values: List<Long>, goal: Long? = null): ChartAxis =
    ChartAxis(durationTicks(maxOf(values.maxOrNull() ?: 0, goal ?: 0)), ::formatDuration)

@Composable
fun HourChart(hours: List<Long>, dayStartHour: Int, modifier: Modifier = Modifier, currentHour: Int? = null) {
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val bars = remember(hours, dayStartHour, currentHour) {
        hoursFrom(dayStartHour).map { hour ->
            val value = hours.getOrElse(hour) { 0L }
            val span = "${formatClock(hour * 60)} to ${formatClock((hour + 1) % 24 * 60)}"
            Bar(formatClock(hour * 60).take(2), value, "$span: ${formatDuration(value)}", hour == currentHour)
        }
    }
    BarChart(
        bars = bars,
        modifier = modifier,
        selected = selected,
        onSelect = { index -> selected = index.takeIf { it != selected } },
        axis = remember(hours) { durationAxis(hours) },
    )
}

@Composable
fun HourChart(usage: DayUsage, dayStartHour: Int, currentHour: Int? = null) {
    val hours by rememberComputed(usage) { hourlyTotals(usage) }
    hours?.let { HourChart(it, dayStartHour, currentHour = currentHour) }
}
