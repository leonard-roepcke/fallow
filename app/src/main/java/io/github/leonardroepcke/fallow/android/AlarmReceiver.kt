package io.github.leonardroepcke.fallow.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.leonardroepcke.fallow.FallowApplication

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fallow:alarm")
            .acquire(WAKE_MILLIS)
        (context.applicationContext as FallowApplication).hub.refresh()
    }

    companion object {
        private const val WAKE_MILLIS = 5_000L

        fun schedule(context: Context, at: Long?, isExact: Boolean) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val intent = Intent(context, AlarmReceiver::class.java)
            val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            when {
                at == null -> alarms.cancel(pending)
                isExact -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 100, pending)
                else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 100, pending)
            }
        }
    }
}
