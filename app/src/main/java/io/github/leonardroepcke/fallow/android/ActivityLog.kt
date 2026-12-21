package io.github.leonardroepcke.fallow.android

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import io.github.leonardroepcke.fallow.core.ActivityChange
import io.github.leonardroepcke.fallow.core.ActivityKey

class ActivityLog(context: Context) {
    private val stats = context.getSystemService(UsageStatsManager::class.java)

    fun changes(from: Long, to: Long): List<ActivityChange> {
        val events = runCatching { stats.queryEvents(from, to) }.getOrNull() ?: return emptyList()
        val event = UsageEvents.Event()
        return buildList {
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                changeOf(event)?.let(::add)
            }
        }
    }

    private fun changeOf(event: UsageEvents.Event): ActivityChange? {
        val isResumed = when (event.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> true
            UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> false
            else -> return null
        }
        return ActivityChange(event.timeStamp, ActivityKey(event.packageName, event.className.orEmpty()), isResumed)
    }
}
