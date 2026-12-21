package io.github.leonardroepcke.fallow.android

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.Permission

class RequestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        when (intent.getStringExtra(EXTRA_PERMISSION)) {
            Permission.DEVICE_ADMIN.name -> requestAdmin()
            Permission.POST_NOTIFICATIONS.name -> requestNotifications()
            else -> finish()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = close()

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        val isDenied = results.firstOrNull() != PackageManager.PERMISSION_GRANTED
        val canAskAgain = permissions.firstOrNull()?.let(::shouldShowRequestPermissionRationale) ?: true
        if (isDenied && !canAskAgain) openNotificationSettings()
        close()
    }

    private fun requestAdmin() {
        val request = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, AdminReceiver::class.java))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_description))
        startActivityForResult(request, 1)
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        } else {
            openNotificationSettings()
            finish()
        }
    }

    private fun openNotificationSettings() = startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
    )

    private fun close() {
        (application as FallowApplication).hub.refresh()
        finish()
    }

    companion object {
        private const val EXTRA_PERMISSION = "permission"

        fun intent(context: Context, permission: Permission): Intent =
            Intent(context, RequestActivity::class.java).putExtra(EXTRA_PERMISSION, permission.name)
    }
}
