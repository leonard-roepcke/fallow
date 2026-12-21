package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.leonardroepcke.fallow.core.AppCategory
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.BlockAttempt
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.Period
import io.github.leonardroepcke.fallow.core.Span
import io.github.leonardroepcke.fallow.core.Target
import io.github.leonardroepcke.fallow.core.averageOf
import io.github.leonardroepcke.fallow.core.bestStreak
import io.github.leonardroepcke.fallow.core.categoryTotals
import io.github.leonardroepcke.fallow.core.describeTarget
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.goalStreak
import io.github.leonardroepcke.fallow.core.hourlyTotals
import io.github.leonardroepcke.fallow.core.insights
import io.github.leonardroepcke.fallow.core.mergeDays
import io.github.leonardroepcke.fallow.core.periodOf
import io.github.leonardroepcke.fallow.core.recordedIn
import io.github.leonardroepcke.fallow.core.timesText
import io.github.leonardroepcke.fallow.core.totalMillis
import io.github.leonardroepcke.fallow.ui.kit.AppIcon
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette

private const val ROWS_SHOWN = 10

data class Share(val name: String, val millis: Long)

data class Streak(val current: Int, val best: Int)

data class PeriodStats(
    val period: Period,
    val today: String,
    val days: List<DayUsage>,
    val merged: DayUsage,
    val total: Long,
    val hours: List<Long>,
    val longestSession: Long,
    val previousAverage: Long?,
    val hasEarlier: Boolean,
    val categories: List<Share>,
    val sites: List<Share>,
    val sections: List<Share>,
    val attempts: List<BlockAttempt>,
    val insights: List<String>,
    val streak: Streak?,
)

fun categoryName(category: AppCategory): String = when (category) {
    AppCategory.SOCIAL -> "Social"
    AppCategory.VIDEO -> "Video"
    AppCategory.GAME -> "Games"
    AppCategory.MUSIC -> "Music"
    AppCategory.NEWS -> "News"
    AppCategory.PRODUCTIVITY -> "Productivity"
    AppCategory.OTHER -> "Other"
}

private fun <Key> sharesOf(amounts: Map<Key, Long>, name: (Key) -> String): List<Share> =
    amounts.filterValues { it > 0 }.map { (key, millis) -> Share(name(key), millis) }.sortedByDescending { it.millis }

private fun attemptsIn(period: Period, attempts: List<BlockAttempt>): List<BlockAttempt> = attempts
    .filter { it.day >= period.first && it.day <= period.last && it.count > 0 }
    .groupBy { it.packageName }
    .map { (name, group) ->
        BlockAttempt(period.first, name, group.sumOf { it.count }, group.sumOf { it.walkedAway })
    }
    .sortedByDescending { it.count }

fun statsFor(
    history: List<DayUsage>,
    span: Span,
    offset: Int,
    config: Config,
    attempts: List<BlockAttempt>,
    apps: List<AppInfo>,
): PeriodStats {
    val today = history.last()
    val period = periodOf(span, today.day, offset)
    val days = recordedIn(period, history)
    val previous = recordedIn(periodOf(span, today.day, offset + 1), history)
    val merged = mergeDays(days)
    val hasGoal = config.goals.dailyScreenMinutes != null || config.goals.dailyUnlocks != null
    val finished = history.dropLast(1)
    return PeriodStats(
        period = period,
        today = today.day,
        days = days,
        merged = merged,
        total = totalMillis(merged),
        hours = hourlyTotals(merged),
        longestSession = merged.apps.values.maxOfOrNull { it.longestSessionMillis } ?: 0,
        previousAverage = previous.takeIf { it.isNotEmpty() }?.let { averageOf(it.sumOf(::totalMillis), it.size) },
        hasEarlier = history.first().day < period.first,
        categories = sharesOf(categoryTotals(merged, apps), ::categoryName),
        sites = sharesOf(merged.sites) { it }.take(ROWS_SHOWN),
        sections = sharesOf(merged.sections) { describeTarget(Target.InApp(it), config, apps) },
        attempts = attemptsIn(period, attempts),
        insights = if (offset == 0) insights(finished, today, apps) else emptyList(),
        streak = if (!hasGoal || finished.isEmpty()) {
            null
        } else {
            Streak(goalStreak(history, config.goals, today.day), bestStreak(finished, config.goals))
        },
    )
}

@Composable
fun ShareCard(shares: List<Share>) {
    val total = shares.sumOf { it.millis }.coerceAtLeast(1)
    Card(holdsRows = true) {
        shares.forEach { ShareRow(it.name, formatDuration(it.millis), it.millis.toFloat() / total) }
    }
}

@Composable
fun InsightsCard(insights: List<String>) {
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
            insights.forEachIndexed { i, insight ->
                if (i > 0) Divider()
                Text(insight)
            }
        }
    }
}

private fun dayCount(count: Int): String = if (count == 1) "1 day" else "$count days"

@Composable
fun StreakCard(streak: Streak) {
    Card {
        TileGrid(
            listOf(Tile("In a row now", dayCount(streak.current)), Tile("Best", dayCount(streak.best))),
            columns = 2
        )
    }
}

@Composable
fun AttemptsCard(attempts: List<BlockAttempt>) {
    val labels = rememberLabels()
    val opens = attempts.sumOf { it.count }
    val left = attempts.sumOf { it.walkedAway }
    Card {
        Text("You opened blocked apps ${timesText(opens)} and turned back ${timesText(left)}.")
        Column(Modifier.padding(top = Space.s2)) {
            attempts.take(ROWS_SHOWN).forEach { attempt ->
                Divider()
                SettingRow(
                    title = labels(attempt.packageName),
                    description = "Turned back ${timesText(attempt.walkedAway)}",
                    leading = { AppIcon(attempt.packageName) },
                    trailing = { Text(timesText(attempt.count), style = Type.sm, color = palette.muted) },
                )
            }
        }
    }
}
