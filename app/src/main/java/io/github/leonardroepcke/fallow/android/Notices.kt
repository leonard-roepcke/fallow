package io.github.leonardroepcke.fallow.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.leonardroepcke.fallow.MainActivity
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.StatusText

class Notices(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun createChannels() = manager.createNotificationChannels(
        listOf(
            channel("status", R.string.channel_status, NotificationManager.IMPORTANCE_LOW),
            channel("quiet", R.string.channel_quiet, NotificationManager.IMPORTANCE_MIN),
            channel("warnings", R.string.channel_warnings, NotificationManager.IMPORTANCE_HIGH),
            channel("focus", R.string.channel_focus, NotificationManager.IMPORTANCE_HIGH),
            channel("report", R.string.channel_report, NotificationManager.IMPORTANCE_DEFAULT),
        ),
    )

    fun status(status: StatusText?): Notification {
        val text = status ?: StatusText(context.getString(R.string.status_quiet), null)
        val builder = builder(if (status == null) "quiet" else "status", text.title, text.text, "today")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
        val end = text.countsDownTo ?: return builder.setShowWhen(false).build()
        return builder.setShowWhen(true).setWhen(end).setUsesChronometer(true).setChronometerCountDown(true).build()
    }

    fun showStatus(status: StatusText?) = manager.notify(STATUS_ID, status(status))

    fun warn(tag: String, title: String, text: String) = show("warnings", tag, title, text, "rules", 60_000)

    fun focus(title: String, text: String) = show("focus", "focus", title, text, "focus", 10 * 60_000L)

    fun report(title: String, text: String) = show("report", "report", title, text, "report", null)

    private fun show(channel: String, tag: String, title: String, text: String, route: String, timeout: Long?) {
        val builder = builder(channel, title, text, route).setAutoCancel(true)
        if (timeout != null) builder.setTimeoutAfter(timeout)
        manager.notify(tag, EVENT_ID, builder.build())
    }

    private fun builder(channel: String, title: String, text: String?, route: String): Notification.Builder =
        Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.accent))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent(route))

    private fun openIntent(route: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction("open.$route")
            .putExtra(MainActivity.EXTRA_ROUTE, route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun channel(id: String, name: Int, importance: Int): NotificationChannel =
        NotificationChannel(id, context.getString(name), importance).apply { setShowBadge(false) }

    companion object {
        const val STATUS_ID = 1
        private const val EVENT_ID = 2
    }
}
