package io.github.leonardroepcke.fallow.android

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.core.logicalDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private val neverMuted = setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM)

class NoticeListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { UsageRepository(this) }
    private val seenKeys = mutableSetOf<String>()

    override fun onListenerConnected() {
        seenKeys += runCatching { activeNotifications }.getOrNull().orEmpty().map { it.key }
    }

    override fun onNotificationPosted(posted: StatusBarNotification?) {
        if (posted == null || posted.packageName == packageName || !posted.isClearable) return
        val isNew = seenKeys.add(posted.key)
        if (isNew && !isGroupSummary(posted)) count(posted.packageName)
        if (posted.packageName in muted.value && posted.notification.category !in neverMuted) {
            cancelNotification(posted.key)
        }
    }

    override fun onNotificationRemoved(removed: StatusBarNotification?) {
        seenKeys -= removed?.key ?: return
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun count(source: String) {
        val hub = (application as FallowApplication).hub
        val day = logicalDay(hub.now(), hub.config.value.preferences.dayStartHour)
        scope.launch { repository.addNotification(day, source) }
    }

    companion object {
        val muted = MutableStateFlow(emptySet<String>())
    }
}

private fun isGroupSummary(posted: StatusBarNotification): Boolean =
    posted.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
