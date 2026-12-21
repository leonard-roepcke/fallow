package io.github.leonardroepcke.fallow.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.LocalToaster
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Icon
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette

private const val GREYSCALE_COMMAND =
    "adb shell pm grant io.github.leonardroepcke.fallow android.permission.WRITE_SECURE_SETTINGS"

val requiredPermissions = listOf(Permission.USAGE_ACCESS, Permission.OVERLAY)
private val recommendedPermissions =
    listOf(Permission.ACCESSIBILITY, Permission.BATTERY, Permission.POST_NOTIFICATIONS)
private val optionalPermissions = listOf(Permission.NOTIFICATION_ACCESS, Permission.DND_ACCESS, Permission.DEVICE_ADMIN)
private val restrictedPermissions = setOf(Permission.ACCESSIBILITY, Permission.NOTIFICATION_ACCESS)

private fun permissionText(permission: Permission): Pair<String, String> = when (permission) {
    Permission.USAGE_ACCESS -> "Usage access" to "Shows which app is open and for how long. Nothing works without it."
    Permission.OVERLAY -> "Display over other apps" to "Needed to put the block screen over a blocked app."
    Permission.ACCESSIBILITY ->
        "Accessibility" to
            "Reads the address bar and recognises Shorts and Reels, so websites and sections can be blocked. " +
            "Also needed to guard settings in strict mode. Nothing it reads is stored except time per website."
    Permission.BATTERY -> "Unrestricted battery" to "Keeps Android from stopping Fallow in the background."
    Permission.POST_NOTIFICATIONS -> "Notifications" to "For warnings before a limit and the weekly report."
    Permission.NOTIFICATION_ACCESS ->
        "Notification access" to "Counts notifications per app and hides those of blocked apps."
    Permission.DND_ACCESS -> "Do not disturb" to "Lets focus and bedtime silence the phone."
    Permission.DEVICE_ADMIN -> "Device admin" to "Prevents uninstalling Fallow in strict mode. It gets no other rights."
    Permission.SECURE_SETTINGS -> "Greyscale" to "Lets bedtime remove colour. Android only allows this from a computer."
}

@Composable
fun PermissionsScreen() {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    val granted by hub.permissions.collectAsStateWithLifecycle()
    RefreshOnResume()
    Screen(title = "Permissions", onBack = navigator.back) {
        item(key = "required") { PermissionGroup("Required", requiredPermissions, granted) }
        if (isRestricted(granted)) item(key = "restricted") { RestrictedHint() }
        item(key = "recommended") { PermissionGroup("Recommended", recommendedPermissions, granted) }
        item(key = "optional") { PermissionGroup("Optional", optionalPermissions, granted) }
        item(key = "greyscale") { GreyscaleSection(Permission.SECURE_SETTINGS in granted) }
    }
}

private fun isRestricted(granted: Set<Permission>): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted.containsAll(restrictedPermissions)

@Composable
fun RefreshOnResume() {
    val hub = LocalHub.current
    LifecycleResumeEffect(hub) {
        hub.refresh()
        onPauseOrDispose { }
    }
}

@Composable
private fun PermissionGroup(title: String, permissions: List<Permission>, granted: Set<Permission>) {
    Stacked {
        SectionHeading(title)
        PermissionRows(permissions, granted)
    }
}

@Composable
fun PermissionRows(permissions: List<Permission>, granted: Set<Permission>) {
    val hub = LocalHub.current
    Card {
        permissions.forEachIndexed { i, permission ->
            val (title, text) = permissionText(permission)
            if (i > 0) Divider()
            SettingRow(
                title = title,
                description = text,
                trailing = { PermissionState(permission in granted) { hub.request(permission) } },
            )
        }
    }
}

@Composable
private fun PermissionState(granted: Boolean, onRequest: () -> Unit) {
    if (granted) {
        Text("Allowed", style = Type.sm, color = palette.success)
    } else {
        Button("Allow", onRequest, kind = ButtonKind.SECONDARY, small = true)
    }
}

private fun openAppInfo(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    )
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        return
    }
}

@Composable
private fun RestrictedHint() {
    val context = LocalContext.current
    Notice(
        text = "If Android says \"restricted setting\": try to allow it once, then open the app info, tap the " +
            "three-dot menu and choose \"Allow restricted settings\". Android asks for this because Fallow " +
            "was not installed from an app store.",
        tone = NoticeTone.INFO,
        action = { Button("Open app info", { openAppInfo(context) }, kind = ButtonKind.SECONDARY, small = true) },
    )
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Command", text))
}

@Composable
private fun GreyscaleSection(granted: Boolean) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val (title, text) = permissionText(Permission.SECURE_SETTINGS)
    Stacked {
        SectionHeading("From a computer")
        Card {
            SettingRow(
                title = title,
                description = text,
                trailing = { if (granted) Icon(Glyph.CHECK, tint = palette.success) },
            )
            if (!granted) {
                Stacked {
                    Text("Turn on USB debugging, connect the phone and run:", style = Type.sm, color = palette.muted)
                    Text(GREYSCALE_COMMAND, style = Type.sm)
                    Button(
                        text = "Copy command",
                        onClick = {
                            copyText(context, GREYSCALE_COMMAND)
                            toaster.show("Command copied.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        kind = ButtonKind.SECONDARY,
                    )
                }
            }
        }
    }
}
