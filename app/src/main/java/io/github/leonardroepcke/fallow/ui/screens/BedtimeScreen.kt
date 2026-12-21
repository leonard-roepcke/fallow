package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Bedtime
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.DraftField
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.bedtimeProblems
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.jsonSaver
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.palette

private val allowedKinds = listOf(TargetKind.APPS, TargetKind.GROUPS)

@Composable
fun BedtimeScreen() {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val saver = jsonSaver(Bedtime.serializer())
    val initial by rememberSaveable(stateSaver = saver) { mutableStateOf(config.bedtime) }
    var bedtime by rememberSaveable(stateSaver = saver) { mutableStateOf(initial) }
    var picking by rememberSaveable { mutableStateOf(false) }
    Swapped(picking) {
        if (picking) {
            TargetPickerScreen(
                title = "Allowed at bedtime",
                kinds = allowedKinds,
                selected = bedtime.allowed,
                onChange = { bedtime = bedtime.copy(allowed = it) },
                onDone = { picking = false },
            )
        } else {
            WithChanges { changes -> BedtimeForm(bedtime, initial, { bedtime = it }, { picking = true }, changes) }
        }
    }
}

@Composable
private fun BedtimeForm(
    bedtime: Bedtime,
    initial: Bedtime,
    onChange: (Bedtime) -> Unit,
    onPick: () -> Unit,
    changes: Changes,
) {
    val navigator = LocalNavigator.current
    var tried by rememberSaveable { mutableStateOf(false) }
    val problems = if (bedtime.enabled) bedtimeProblems(bedtime) else emptyMap()
    val shown = if (tried) problems else emptyMap()
    val leave = { result: ChangeResult -> if (result !is ChangeResult.Refused) navigator.back() }
    val save = {
        tried = true
        if (problems.isEmpty()) changes.change("Bedtime saved.", leave) { it.copy(bedtime = bedtime) }
    }
    EditorFrame("Bedtime", bedtime != initial, shown.values.firstOrNull(), save) {
        item(key = "enabled") {
            Card {
                SwitchRow("Use bedtime", "Winds the phone down at fixed hours.", bedtime.enabled) {
                    onChange(bedtime.copy(enabled = it))
                }
            }
        }
        if (bedtime.enabled) {
            item(key = "hours") { BedtimeHours(bedtime, shown, onChange) }
            item(key = "effects") { BedtimeEffects(bedtime, onChange) }
            if (bedtime.blocksApps) {
                item(key = "allowed") { BedtimeAllowed(bedtime, onChange, onPick) }
                item(key = "strictness") {
                    Stacked {
                        SectionHeading("Getting around it")
                        StrictnessOptions(bedtime.strictness) { onChange(bedtime.copy(strictness = it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BedtimeHours(bedtime: Bedtime, shown: Map<DraftField, String>, onChange: (Bedtime) -> Unit) {
    Stacked {
        SectionHeading("Hours")
        WindowFields(bedtime.window) { onChange(bedtime.copy(window = it)) }
        FieldError(shown[DraftField.WINDOWS] ?: shown[DraftField.DAYS])
    }
}

@Composable
private fun BedtimeEffects(bedtime: Bedtime, onChange: (Bedtime) -> Unit) {
    Stacked {
        SectionHeading("What happens")
        Card {
            SwitchRow("Block apps", "All apps except the ones you allow.", bedtime.blocksApps) {
                onChange(bedtime.copy(blocksApps = it))
            }
            Divider()
            SwitchRow("Greyscale", "Removes colour from the whole screen.", bedtime.greyscale) {
                onChange(bedtime.copy(greyscale = it))
            }
            Divider()
            SwitchRow("Do not disturb", "Silences calls and notifications.", bedtime.silencesNotifications) {
                onChange(bedtime.copy(silencesNotifications = it))
            }
        }
        if (bedtime.greyscale) {
            PermissionHint(Permission.SECURE_SETTINGS, "Greyscale needs a one-time command from a computer.")
        }
        if (bedtime.silencesNotifications) {
            PermissionHint(Permission.DND_ACCESS, "Silencing needs access to do not disturb.")
        }
    }
}

@Composable
private fun BedtimeAllowed(bedtime: Bedtime, onChange: (Bedtime) -> Unit, onPick: () -> Unit) {
    Stacked {
        SectionHeading("Allowed apps")
        Text("Phone, home screen and system settings always stay open.", color = palette.muted)
        TargetRows(bedtime.allowed) { onChange(bedtime.copy(allowed = bedtime.allowed - it)) }
        Button("Choose allowed apps", onPick, Modifier.fillMaxWidth(), kind = ButtonKind.SECONDARY)
    }
}
