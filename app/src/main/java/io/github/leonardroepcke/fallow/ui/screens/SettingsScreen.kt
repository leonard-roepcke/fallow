package io.github.leonardroepcke.fallow.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.Appearance
import io.github.leonardroepcke.fallow.core.Bedtime
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Preferences
import io.github.leonardroepcke.fallow.core.formatClock
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Chip
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Sheet
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette

private enum class SettingsPage { MAIN, IGNORED, LICENCES }

private val warningChoices = listOf(15, 10, 5, 3, 1)

@Composable
fun SettingsScreen() {
    var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    val close = { page = SettingsPage.MAIN }
    WithChanges { changes ->
        Swapped(page == SettingsPage.MAIN) {
            when (page) {
                SettingsPage.MAIN -> SettingsMain(changes) { page = it }
                SettingsPage.IGNORED -> IgnoredApps(changes, close)
                SettingsPage.LICENCES -> Licences(close)
            }
        }
    }
}

@Composable
private fun SettingsMain(changes: Changes, onOpen: (SettingsPage) -> Unit) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val now by rememberNow(5000)
    var editing by rememberSaveable { mutableStateOf<NumberSetting?>(null) }
    val edit = { transform: (Preferences) -> Preferences ->
        changes.change { it.copy(preferences = transform(it.preferences)) }
    }
    Screen(title = "Settings") {
        item(key = "pending") { PendingNotice(config, now) }
        item(key = "blocking") { BlockingRows(config) }
        item(key = "goals") { NumberRows("Goals", goalSettings, config, { editing = it }) }
        item(key = "tracking") {
            NumberRows("Tracking and blocks", trackingSettings, config, { editing = it }) {
                Divider()
                LinkRow(
                    title = "Ignored apps",
                    description = "Not counted, and not blocked by rules for every app.",
                    value = config.preferences.ignoredPackages.size.toString(),
                ) { onOpen(SettingsPage.IGNORED) }
            }
        }
        item(key = "messages") { MessageRows(config.preferences, edit) }
        item(
            key = "appearance"
        ) { AppearanceRows(config.preferences.appearance) { edit { old -> old.copy(appearance = it) } } }
        item(key = "data") { DataRows(changes) }
        item(key = "about") { AboutRows { onOpen(SettingsPage.LICENCES) } }
    }
    NumberSheet(editing, config, { editing = null }) { setting, value ->
        editing = null
        changes.change { setting.write(it, value) }
    }
}

private fun bedtimeValue(bedtime: Bedtime): String =
    if (bedtime.enabled) formatClock(bedtime.window.startMinute) else "Off"

@Composable
private fun BlockingRows(config: Config) {
    val navigator = LocalNavigator.current
    val granted by LocalHub.current.permissions.collectAsStateWithLifecycle()
    val missing = (requiredPermissions + Permission.ACCESSIBILITY).count { it !in granted }
    Stacked {
        SectionHeading("Protection")
        Card {
            LinkRow("Bedtime", "Winds the phone down at night.", bedtimeValue(config.bedtime)) {
                navigator.open(Route.Bedtime)
            }
            Divider()
            LinkRow("Strict mode", "Makes weaker settings wait.", if (config.strictMode.enabled) "On" else "Off") {
                navigator.open(Route.StrictMode)
            }
            Divider()
            LinkRow("Permissions", "What Fallow may see and do.", if (missing == 0) null else "$missing missing") {
                navigator.open(Route.Permissions)
            }
        }
    }
}

@Composable
private fun NumberRows(
    title: String,
    settings: List<NumberSetting>,
    config: Config,
    onEdit: (NumberSetting) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Stacked {
        SectionHeading(title)
        Card {
            settings.forEachIndexed { i, setting ->
                if (i > 0) Divider()
                val value = setting.read(config)?.let(setting.format) ?: "None"
                LinkRow(setting.title, setting.text, value) { onEdit(setting) }
            }
            extra()
        }
    }
}

@Composable
private fun NumberSheet(
    setting: NumberSetting?,
    config: Config,
    onDismiss: () -> Unit,
    onSave: (NumberSetting, Int?) -> Unit,
) {
    var last by remember { mutableStateOf(setting) }
    if (setting != null) last = setting
    val shown = last ?: return
    var value by remember(shown, setting == null) { mutableIntStateOf(shown.read(config) ?: shown.fallback) }
    Sheet(setting != null, shown.title, onDismiss) {
        StepperRow("Value", value, shown.range, shown.step, shown.text, shown.format) { value = it }
        Button("Save", { onSave(shown, value) }, Modifier.fillMaxWidth())
        if (shown.optional) {
            Button("No goal", { onSave(shown, null) }, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageRows(preferences: Preferences, edit: ((Preferences) -> Preferences) -> Unit) {
    val navigator = LocalNavigator.current
    val warnings = preferences.warningMinutes
    Stacked {
        SectionHeading("Messages")
        Card {
            SettingRow("Warn before a limit", description = "Minutes before an app is blocked.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                (warningChoices + warnings).distinct().sortedDescending().forEach { minutes ->
                    val chosen = minutes in warnings
                    Chip("$minutes min", chosen, {
                        edit { it.copy(warningMinutes = if (chosen) warnings - minutes else warnings + minutes) }
                    })
                }
            }
            Divider()
            SwitchRow("Status notification", "Shows today's time.", preferences.showsStatusNotification) { shows ->
                edit { it.copy(showsStatusNotification = shows) }
            }
            Divider()
            SwitchRow("Weekly report", "A notification once a week.", preferences.sendsWeeklyReport) { sends ->
                edit { it.copy(sendsWeeklyReport = sends) }
            }
            Divider()
            LinkRow("Open the weekly report") { navigator.open(Route.Report) }
        }
        PermissionHint(Permission.POST_NOTIFICATIONS, "Fallow may not send notifications yet.")
        Card {
            SwitchRow(
                title = "Greyscale over the goal",
                description = "Removes colour once today's screen time goal is used up.",
                checked = preferences.greyscaleWhenOverGoal,
            ) { grey -> edit { it.copy(greyscaleWhenOverGoal = grey) } }
        }
        if (preferences.greyscaleWhenOverGoal) {
            PermissionHint(Permission.SECURE_SETTINGS, "Greyscale needs a one-time command from a computer.")
        }
    }
}

@Composable
private fun AppearanceRows(appearance: Appearance, onChange: (Appearance) -> Unit) {
    Stacked {
        SectionHeading("Appearance")
        Segmented(
            options = listOf(
                Appearance.SYSTEM to "System",
                Appearance.LIGHT to "Light",
                Appearance.DARK to "Dark",
            ),
            selected = appearance,
            onSelect = onChange,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun versionOf(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

@Composable
private fun AboutRows(onLicences: () -> Unit) {
    val context = LocalContext.current
    val version = remember { versionOf(context) }
    Stacked {
        SectionHeading("About")
        Card {
            SettingRow(
                title = "Fallow $version",
                description = "Your data stays on this phone. The app has no internet permission.",
            )
            Divider()
            LinkRow("Licences", "Fallow is open source under the MIT licence.", onClick = onLicences)
        }
    }
}

@Composable
private fun IgnoredApps(changes: Changes, onClose: () -> Unit) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val initial = config.preferences.ignoredPackages
    var chosen by rememberSaveable { mutableStateOf(initial.toList()) }
    PackagePickerScreen("Ignored apps", chosen.toSet(), { chosen = it.toList() }) {
        val next = chosen.toSet()
        onClose()
        if (next != initial) {
            changes.change("Ignored apps saved.") {
                it.copy(preferences = it.preferences.copy(ignoredPackages = next))
            }
        }
    }
}

private fun readRaw(context: Context, @RawRes resource: Int): String =
    context.resources.openRawResource(resource).bufferedReader().use { it.readText() }

@Composable
private fun Licences(onClose: () -> Unit) {
    val context = LocalContext.current
    val mit = remember { readRaw(context, R.raw.license_mit) }
    val outfit = remember { readRaw(context, R.raw.license_outfit) }
    BackHandler(onBack = onClose)
    Screen("Licences", onBack = onClose) {
        item { LicenceText("Fallow, MIT licence", mit) }
        item { LicenceText("Outfit typeface, SIL Open Font License", outfit) }
        item {
            LicenceText(
                "Kotlin, kotlinx and AndroidX",
                "Used under the Apache License 2.0, which is at apache.org/licenses/LICENSE-2.0.",
            )
        }
    }
}

@Composable
private fun LicenceText(title: String, text: String) {
    Stacked {
        SectionHeading(title)
        Text(text.trim(), style = Type.sm, color = palette.muted)
    }
}
