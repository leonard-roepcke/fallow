package io.github.leonardroepcke.fallow.android.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.android.AppCatalog
import io.github.leonardroepcke.fallow.android.UsageRepository
import io.github.leonardroepcke.fallow.core.FocusPhase
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.core.focusProgress
import io.github.leonardroepcke.fallow.core.logicalDay
import io.github.leonardroepcke.fallow.core.quickStopRefusal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val toggleFocusAction = "io.github.leonardroepcke.fallow.TOGGLE_FOCUS"

class SmallWidget : UsageWidget()

class MediumWidget : UsageWidget()

class FocusWidget : UsageWidget() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != toggleFocusAction) return
        toggleFocus(hubOf(context))
        refreshLater(context)
    }
}

abstract class UsageWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) = refreshLater(context)
}

private fun BroadcastReceiver.refreshLater(context: Context) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            refreshWidgets(context.applicationContext)
        } finally {
            pending.finish()
        }
    }
}

private suspend fun refreshWidgets(context: Context) {
    val hub = hubOf(context)
    val config = hub.config.value
    val now = hub.now()
    val day = logicalDay(now, config.preferences.dayStartHour)
    val today = UsageRepository(context).loadDay(day, now, config.preferences)
    val apps = hub.apps.value.ifEmpty { AppCatalog(context).reload() }
    updateWidgets(context, today, config, hub.runtime.value, apps)
}

private fun toggleFocus(hub: Hub) {
    val focus = hub.runtime.value.focus
    if (focus != null && focusProgress(focus, hub.now()).phase != FocusPhase.DONE) {
        if (quickStopRefusal(focus) == null) hub.stopFocus()
        return
    }
    hub.config.value.focusProfiles.firstOrNull()?.let(hub::startFocus)
}

private fun hubOf(context: Context): Hub = (context.applicationContext as FallowApplication).hub
