package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.StrictMode
import io.github.leonardroepcke.fallow.core.hashPin
import io.github.leonardroepcke.fallow.core.hoursText
import io.github.leonardroepcke.fallow.core.pinProblem
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.HoldButton
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Sheet
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.palette

private val cooldowns = listOf(1, 6, 12, 24, 48, 72)

@Composable
fun StrictModeScreen() {
    WithChanges { changes -> StrictModeContent(changes) }
}

@Composable
private fun StrictModeContent(changes: Changes) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val now by rememberNow(5000)
    val strict = config.strictMode
    val edit = { message: String?, transform: (StrictMode) -> StrictMode ->
        changes.change(message) { it.copy(strictMode = transform(it.strictMode)) }
    }
    Screen(title = "Strict mode", onBack = navigator.back) {
        item(key = "state") {
            Stacked {
                val state = if (strict.enabled) "Strict mode is on." else "Strict mode is off."
                Notice(state, if (strict.enabled) NoticeTone.SUCCESS else NoticeTone.INFO)
                PendingNotice(config, now)
            }
        }
        item(key = "effects") { StrictEffects(strict) }
        item(key = "cooldown") {
            CooldownSection(strict.cooldownHours) { hours -> edit(null) { it.copy(cooldownHours = hours) } }
        }
        item(key = "guard") {
            GuardSection(strict.guardsSettings) { guards -> edit(null) { it.copy(guardsSettings = guards) } }
        }
        item(key = "pin") {
            PinSection(strict.pinHash != null, changes) { hash ->
                val message = if (hash == null) "PIN removed." else "PIN saved."
                changes.change(message, verified = true) { it.copy(strictMode = it.strictMode.copy(pinHash = hash)) }
            }
        }
        item(key = "toggle") {
            StrictToggle(strict) { enabled ->
                edit(if (enabled) "Strict mode is on." else "Strict mode is off.") { it.copy(enabled = enabled) }
            }
        }
    }
}

@Composable
private fun StrictEffects(strict: StrictMode) {
    val wait = hoursText(strict.cooldownHours)
    Stacked {
        SectionHeading("Still possible at once")
        Card {
            SettingRow("Add rules or make them stricter")
            Divider()
            SettingRow("Use the extra time a rule allows", description = "By waiting, typing or with earned time.")
            Divider()
            SettingRow("Cancel a waiting change")
        }
        SectionHeading("Only after $wait")
        Card {
            SettingRow(
                "Delete, turn off or weaken a rule",
                description = "The same goes for bedtime and focus profiles."
            )
            Divider()
            SettingRow("Change the PIN, shorten the waiting time or turn strict mode off")
            Divider()
            SettingRow("Ignore more apps")
        }
        SectionHeading("Not possible")
        Card {
            SettingRow("Pause all rules")
            if (strict.guardsSettings) {
                Divider()
                SettingRow(
                    title = "Remove Fallow or its permissions in system settings",
                    description = "Turn strict mode off first and wait $wait. Then you can uninstall it.",
                )
            }
        }
    }
}

@Composable
private fun CooldownSection(hours: Int, onChange: (Int) -> Unit) {
    val options = (cooldowns + hours).distinct().sorted()
    Stacked {
        SectionHeading("Waiting time")
        Text(
            "How long a change that makes a block weaker has to wait. Also used for strict rules without an end.",
            color = palette.muted,
        )
        Segmented(
            options.map { it to if (it < 24) "$it h" else "${it / 24} d" },
            hours,
            onChange,
            Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun GuardSection(guards: Boolean, onChange: (Boolean) -> Unit) {
    Stacked {
        SectionHeading("Protection")
        Card {
            SwitchRow(
                title = "Guard system settings",
                description = "In strict mode, closes the settings pages where Fallow could be removed.",
                checked = guards,
                onChange = onChange,
            )
        }
        if (guards) {
            PermissionHint(Permission.ACCESSIBILITY, "The guard only works with accessibility access.")
            PermissionHint(
                Permission.DEVICE_ADMIN,
                "Without device admin, the home screen can uninstall Fallow."
            )
        }
    }
}

@Composable
private fun PinSection(hasPin: Boolean, changes: Changes, onSave: (String?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val text = if (hasPin) {
        "A PIN is set. It is asked for whenever a block is made weaker."
    } else {
        "Optional. Let someone else choose it, so you can't weaken a block on your own."
    }
    Stacked {
        SectionHeading("PIN")
        Text(text, color = palette.muted)
        Text("Fallow can't recover a lost PIN.", color = palette.muted)
        Button(
            text = if (hasPin) "Change PIN" else "Set a PIN",
            onClick = { changes.guarded { editing = true } },
            modifier = Modifier.fillMaxWidth(),
            kind = ButtonKind.SECONDARY,
        )
        if (hasPin) {
            Button("Remove PIN", { changes.guarded { onSave(null) } }, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST)
        }
    }
    NewPinSheet(editing, { editing = false }) {
        editing = false
        onSave(it)
    }
}

@Composable
private fun NewPinSheet(visible: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember(visible) { mutableStateOf("") }
    var repeated by remember(visible) { mutableStateOf("") }
    var tried by remember(visible) { mutableStateOf(false) }
    val problem = pinProblem(pin, repeated)
    Sheet(visible, "Choose a PIN", onDismiss) {
        Text("Hand the phone over now if someone else should choose it.", color = palette.muted)
        TextInput(pin, { pin = it }, label = "New PIN", keyboard = KeyboardType.NumberPassword, secret = true)
        TextInput(
            value = repeated,
            onChange = { repeated = it },
            label = "Repeat the PIN",
            error = if (tried) problem else null,
            keyboard = KeyboardType.NumberPassword,
            secret = true,
        )
        Button("Save PIN", {
            tried = true
            if (problem == null) onSave(hashPin(pin))
        }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StrictToggle(strict: StrictMode, onChange: (Boolean) -> Unit) {
    val wait = hoursText(strict.cooldownHours)
    Stacked {
        if (strict.enabled) {
            Text("Turning it off takes $wait. You can cancel during that time.", color = palette.muted)
            HoldButton("Hold to turn strict mode off", { onChange(false) }, Modifier.fillMaxWidth())
        } else {
            Text("Once it is on, you can't turn it off for $wait after you ask for it.", color = palette.muted)
            HoldButton("Hold to turn strict mode on", { onChange(true) }, Modifier.fillMaxWidth())
        }
    }
}
