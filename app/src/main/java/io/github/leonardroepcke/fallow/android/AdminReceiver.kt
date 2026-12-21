package io.github.leonardroepcke.fallow.android

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import io.github.leonardroepcke.fallow.R

class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.admin_disable_warning)
}
