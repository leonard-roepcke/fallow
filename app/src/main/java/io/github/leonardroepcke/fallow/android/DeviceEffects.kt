package io.github.leonardroepcke.fallow.android

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import io.github.leonardroepcke.fallow.core.Effects
import io.github.leonardroepcke.fallow.core.Permission

class DeviceEffects(
    context: Context,
    private val access: Permissions,
    private val marks: SharedPreferences,
) {
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val resolver = context.contentResolver

    fun apply(effects: Effects) {
        if (access.isGranted(Permission.SECURE_SETTINGS)) applyGreyscale(effects.greyscale)
        if (access.isGranted(Permission.DND_ACCESS)) applySilence(effects.silence)
    }

    private fun applyGreyscale(wanted: Boolean) {
        val isOurs = marks.contains(GREY_BEFORE)
        if (wanted == isOurs) return
        if (wanted) {
            marks.edit(commit = true) { putString(GREY_BEFORE, "${secure(DALTONIZER_ENABLED)}:${secure(DALTONIZER)}") }
            Settings.Secure.putInt(resolver, DALTONIZER, MONOCHROME)
            Settings.Secure.putInt(resolver, DALTONIZER_ENABLED, 1)
            return
        }
        val (enabled, mode) = marks.getString(GREY_BEFORE, null).orEmpty().split(':').map { it.toIntOrNull() ?: 0 }
        val isUnchanged = secure(DALTONIZER_ENABLED) == 1 && secure(DALTONIZER) == MONOCHROME
        if (isUnchanged) {
            Settings.Secure.putInt(resolver, DALTONIZER, mode)
            Settings.Secure.putInt(resolver, DALTONIZER_ENABLED, enabled)
        }
        marks.edit { remove(GREY_BEFORE) }
    }

    private fun applySilence(wanted: Boolean) {
        val isOurs = marks.contains(FILTER_BEFORE)
        if (wanted == isOurs) return
        if (wanted) {
            val before = notifications.currentInterruptionFilter
            marks.edit(commit = true) { putInt(FILTER_BEFORE, before) }
            if (before == NotificationManager.INTERRUPTION_FILTER_ALL) {
                notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            }
            return
        }
        val before = marks.getInt(FILTER_BEFORE, NotificationManager.INTERRUPTION_FILTER_ALL)
        val isUnchanged = notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
        if (before == NotificationManager.INTERRUPTION_FILTER_ALL && (isUnchanged || ownsImplicitRule)) {
            notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        }
        marks.edit { remove(FILTER_BEFORE) }
    }

    private val ownsImplicitRule = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    private fun secure(name: String): Int = Settings.Secure.getInt(resolver, name, 0)

    private companion object {
        const val GREY_BEFORE = "greyBefore"
        const val FILTER_BEFORE = "filterBefore"
        const val DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
        const val DALTONIZER = "accessibility_display_daltonizer"
        const val MONOCHROME = 0
    }
}
