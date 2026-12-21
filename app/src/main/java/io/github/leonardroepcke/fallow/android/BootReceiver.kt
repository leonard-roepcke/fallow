package io.github.leonardroepcke.fallow.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.leonardroepcke.fallow.FallowApplication

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as FallowApplication).hub.refresh()
    }
}
