package io.github.leonardroepcke.fallow.android.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import io.github.leonardroepcke.fallow.MainActivity
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.ActiveFocus
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DayUsage
import io.github.leonardroepcke.fallow.core.FocusPhase
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.FocusProgress
import io.github.leonardroepcke.fallow.core.MINUTE_MILLIS
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.Strictness
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.labelOf
import io.github.leonardroepcke.fallow.core.totalMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

private const val barSteps = 1000
private const val topAppCount = 4

suspend fun updateWidgets(
    context: Context,
    today: DayUsage,
    config: Config,
    runtime: RuntimeState,
    apps: List<AppInfo>,
) = withContext(Dispatchers.IO) {
    val manager = AppWidgetManager.getInstance(context) ?: return@withContext
    fun update(provider: Class<out UsageWidget>, views: () -> RemoteViews) {
        val ids = manager.getAppWidgetIds(ComponentName(context, provider))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, views())
    }
    val goalMinutes = config.goals.dailyScreenMinutes
    update(SmallWidget::class.java) { usageViews(context, R.layout.widget_small, today, goalMinutes) }
    update(MediumWidget::class.java) { mediumViews(context, today, goalMinutes, apps) }
    update(FocusWidget::class.java) { focusViews(context, config, runtime) }
}

private fun usageViews(context: Context, layout: Int, today: DayUsage, goalMinutes: Int?): RemoteViews {
    val total = totalMillis(today)
    val goal = goalMinutes?.let { it * MINUTE_MILLIS }
    return RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.widget_total, formatDuration(total))
        setTextViewText(R.id.widget_goal, goalText(context, total, goal))
        setViewVisibility(R.id.widget_goal_bar, if (goal == null) View.GONE else View.VISIBLE)
        setProgressBar(R.id.widget_goal_bar, barSteps, barProgress(total, goal ?: 0), false)
        setOnClickPendingIntent(android.R.id.background, openApp(context))
    }
}

private fun goalText(context: Context, total: Long, goal: Long?): String = when {
    goal == null -> context.getString(R.string.widget_no_goal)
    total > goal -> context.getString(R.string.widget_over_goal, formatDuration(total - goal))
    else -> context.getString(R.string.widget_goal, formatDuration(goal))
}

private fun barProgress(value: Long, largest: Long): Int =
    if (largest <= 0) 0 else (value * barSteps / largest).coerceIn(0, barSteps.toLong()).toInt()

private fun mediumViews(context: Context, today: DayUsage, goalMinutes: Int?, apps: List<AppInfo>): RemoteViews {
    val top = today.apps.values.filter { it.millis > 0 }.sortedByDescending { it.millis }.take(topAppCount)
    val longest = top.maxOfOrNull { it.millis } ?: 0L
    val rows = top.map { app ->
        RemoteViews(context.packageName, R.layout.widget_row).apply {
            setTextViewText(R.id.row_name, labelOf(app.packageName, apps))
            setTextViewText(R.id.row_time, formatDuration(app.millis))
            setProgressBar(R.id.row_bar, barSteps, barProgress(app.millis, longest), false)
        }
    }
    val shown = rows.ifEmpty { listOf(RemoteViews(context.packageName, R.layout.widget_empty_row)) }
    return usageViews(context, R.layout.widget_medium, today, goalMinutes).apply {
        removeAllViews(R.id.widget_rows)
        shown.forEach { addView(R.id.widget_rows, it) }
    }
}

private fun focusViews(context: Context, config: Config, runtime: RuntimeState): RemoteViews {
    val now = Moment(System.currentTimeMillis(), ZoneId.systemDefault())
    val running = runtime.focus?.let { it to focusProgress(it, now) }?.takeIf { it.second.phase != FocusPhase.DONE }
    val views = RemoteViews(context.packageName, R.layout.widget_focus).apply {
        setOnClickPendingIntent(android.R.id.background, openApp(context))
        setOnClickPendingIntent(R.id.widget_focus_button, toggleFocusIntent(context))
    }
    return if (running == null) {
        views.apply { showIdle(this, context, config.focusProfiles.firstOrNull()) }
    } else {
        views.apply { showRunning(this, context, running.first, running.second, now) }
    }
}

private fun showIdle(views: RemoteViews, context: Context, profile: FocusProfile?) {
    val length = profile?.let { formatDuration(it.focusMinutes * MINUTE_MILLIS) }
    val state = if (length == null) R.string.widget_focus_missing else R.string.widget_focus_ready
    views.setTextViewText(R.id.widget_focus_name, profile?.name ?: context.getString(R.string.widget_focus_name))
    views.setTextViewText(R.id.widget_focus_state, context.getString(state, length))
    views.setViewVisibility(R.id.widget_focus_timer, View.GONE)
    views.setTextViewText(R.id.widget_focus_button, context.getString(R.string.widget_focus_start))
    views.setViewVisibility(R.id.widget_focus_button, if (profile == null) View.GONE else View.VISIBLE)
}

private fun showRunning(
    views: RemoteViews,
    context: Context,
    focus: ActiveFocus,
    progress: FocusProgress,
    now: Moment,
) {
    val state = if (progress.phase == FocusPhase.BREAK) R.string.widget_focus_break else R.string.widget_focus_running
    val endsAt = SystemClock.elapsedRealtime() + progress.phaseEndsAt - now.epochMillis
    val isStrict = focus.profile.strictness == Strictness.STRICT
    views.setTextViewText(R.id.widget_focus_name, focus.profile.name)
    views.setTextViewText(R.id.widget_focus_state, context.getString(state))
    views.setViewVisibility(R.id.widget_focus_timer, View.VISIBLE)
    views.setChronometerCountDown(R.id.widget_focus_timer, true)
    views.setChronometer(R.id.widget_focus_timer, endsAt, null, true)
    views.setTextViewText(R.id.widget_focus_button, context.getString(R.string.widget_focus_stop))
    views.setViewVisibility(R.id.widget_focus_button, if (isStrict) View.GONE else View.VISIBLE)
}

private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

private fun toggleFocusIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context,
    0,
    Intent(context, FocusWidget::class.java).setAction(toggleFocusAction),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)
