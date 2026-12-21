package io.github.leonardroepcke.fallow.android

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.Permission

class Permissions(private val context: Context) {
    private val packageName = context.packageName
    private val admin = ComponentName(context, AdminReceiver::class.java)
    private val listener = ComponentName(context, NoticeListener::class.java)
    private val guard = ComponentName(context, GuardService::class.java)

    fun granted(): Set<Permission> = Permission.entries.filter(::isGranted).toSet()

    fun isGranted(permission: Permission): Boolean = when (permission) {
        Permission.USAGE_ACCESS -> hasUsageAccess()
        Permission.OVERLAY -> Settings.canDrawOverlays(context)
        Permission.ACCESSIBILITY -> isGuardEnabled()
        Permission.POST_NOTIFICATIONS -> notificationManager.areNotificationsEnabled()
        Permission.NOTIFICATION_ACCESS -> notificationManager.isNotificationListenerAccessGranted(listener)
        Permission.BATTERY -> context.getSystemService(
            PowerManager::class.java
        ).isIgnoringBatteryOptimizations(packageName)
        Permission.DEVICE_ADMIN -> context.getSystemService(DevicePolicyManager::class.java).isAdminActive(admin)
        Permission.DND_ACCESS -> notificationManager.isNotificationPolicyAccessGranted
        Permission.SECURE_SETTINGS -> hasPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
    }

    fun canAlarmExactly(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun request(permission: Permission) {
        if (permission == Permission.SECURE_SETTINGS) return copyAdbCommand()
        val opened = pagesFor(permission).any(::open)
        if (!opened) Toast.makeText(context, R.string.permission_page_missing, Toast.LENGTH_LONG).show()
    }

    private fun pagesFor(permission: Permission): List<Intent> = when (permission) {
        Permission.USAGE_ACCESS -> listOf(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        )
        Permission.OVERLAY -> listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
        )
        Permission.ACCESSIBILITY -> listOf(highlighted(Settings.ACTION_ACCESSIBILITY_SETTINGS, guard))
        Permission.POST_NOTIFICATIONS, Permission.DEVICE_ADMIN -> listOf(RequestActivity.intent(context, permission))
        Permission.NOTIFICATION_ACCESS -> listOf(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener.flattenToString()),
            highlighted(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, listener),
        )
        Permission.BATTERY -> listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )
        Permission.DND_ACCESS -> listOf(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        Permission.SECURE_SETTINGS -> emptyList()
    }

    private fun highlighted(action: String, component: ComponentName): Intent {
        val key = component.flattenToString()
        return Intent(action)
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    }

    private fun open(intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    private fun copyAdbCommand() {
        val command = "adb shell pm grant $packageName ${Manifest.permission.WRITE_SECURE_SETTINGS}"
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", command))
        Toast.makeText(context, R.string.adb_command_copied, Toast.LENGTH_LONG).show()
    }

    private fun hasUsageAccess(): Boolean {
        val mode = context.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        if (mode == AppOpsManager.MODE_DEFAULT) return hasPermission(Manifest.permission.PACKAGE_USAGE_STATS)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun isGuardEnabled(): Boolean =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty()
            .split(':')
            .any { ComponentName.unflattenFromString(it) == guard }

    private fun hasPermission(name: String): Boolean =
        context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

    private val packageUri: Uri get() = Uri.fromParts("package", packageName, null)

    private val notificationManager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)
}
