package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DraftField
import io.github.leonardroepcke.fallow.core.FocusMode
import io.github.leonardroepcke.fallow.core.FocusProfile
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.needsAccessibility
import io.github.leonardroepcke.fallow.core.profileProblems
import io.github.leonardroepcke.fallow.core.withProfile
import io.github.leonardroepcke.fallow.core.withoutProfile
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.jsonSaver
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.HoldButton
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.util.UUID

private fun firstProfile(config: Config, profileId: String?): FocusProfile =
    config.focusProfiles.firstOrNull { it.id == profileId }
        ?: FocusProfile(profileId ?: UUID.randomUUID().toString(), "")

@Composable
fun ProfileEditorScreen(profileId: String?) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val saver = jsonSaver(FocusProfile.serializer())
    val initial by rememberSaveable(stateSaver = saver) { mutableStateOf(firstProfile(config, profileId)) }
    var profile by rememberSaveable(stateSaver = saver) { mutableStateOf(initial) }
    var picking by rememberSaveable { mutableStateOf(false) }
    Swapped(picking) {
        if (picking) {
            TargetPickerScreen(
                title = targetsTitle(profile.mode),
                kinds = TargetKind.entries,
                selected = profile.targets,
                onChange = { profile = profile.copy(targets = it) },
                onDone = { picking = false },
            )
        } else {
            WithChanges { changes ->
                ProfileForm(profile, initial, config, { profile = it }, { picking = true }, changes)
            }
        }
    }
}

private fun targetsTitle(mode: FocusMode): String = when (mode) {
    FocusMode.ALLOW_SELECTED -> "What stays open"
    FocusMode.BLOCK_SELECTED -> "What is blocked"
}

@Composable
private fun ProfileForm(
    profile: FocusProfile,
    initial: FocusProfile,
    config: Config,
    onChange: (FocusProfile) -> Unit,
    onPick: () -> Unit,
    changes: Changes,
) {
    val navigator = LocalNavigator.current
    var tried by rememberSaveable { mutableStateOf(false) }
    val exists = config.focusProfiles.any { it.id == profile.id }
    val problems = profileProblems(profile)
    val shown = if (tried) problems else emptyMap()
    val leave = { result: ChangeResult -> if (result !is ChangeResult.Refused) navigator.back() }
    val save = {
        tried = true
        if (problems.isEmpty()) changes.change("Profile saved.", leave) { withProfile(it, profile) }
    }
    EditorFrame(if (exists) "Edit profile" else "New profile", profile != initial, shown.values.firstOrNull(), save) {
        item(key = "name") {
            TextInput(
                value = profile.name,
                onChange = { onChange(profile.copy(name = it)) },
                label = "Name",
                placeholder = "Reading",
                error = shown[DraftField.NAME],
            )
        }
        item(key = "times") { ProfileTimes(profile, onChange) }
        item(key = "targets") { ProfileTargets(profile, shown[DraftField.TARGETS], onChange, onPick) }
        item(key = "strictness") {
            Stacked {
                SectionHeading("Getting around it")
                StrictnessOptions(profile.strictness) { onChange(profile.copy(strictness = it)) }
                Text("A strict session can't be stopped early.", color = palette.muted)
            }
        }
        item(key = "silence") { ProfileSilence(profile, onChange) }
        if (exists && config.focusProfiles.size > 1) {
            item(key = "delete") {
                HoldButton(
                    text = "Hold to delete this profile",
                    onConfirm = {
                        changes.change("Profile deleted.", leave) { withoutProfile(it, profile.id) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ProfileTimes(profile: FocusProfile, onChange: (FocusProfile) -> Unit) {
    Card {
        StepperRow("Focus time", profile.focusMinutes, 5..240, 5) { onChange(profile.copy(focusMinutes = it)) }
        Divider()
        StepperRow("Rounds", profile.rounds, 1..12, 1, format = Int::toString) { onChange(profile.copy(rounds = it)) }
        if (profile.rounds > 1) {
            Divider()
            StepperRow("Break", profile.breakMinutes, 1..60, 1, "Nothing is blocked during a break.") {
                onChange(profile.copy(breakMinutes = it))
            }
        }
    }
}

@Composable
private fun ProfileTargets(
    profile: FocusProfile,
    error: String?,
    onChange: (FocusProfile) -> Unit,
    onPick: () -> Unit,
) {
    val allows = profile.mode == FocusMode.ALLOW_SELECTED
    val text = if (allows) {
        "Everything is blocked except what you choose here. Phone and system settings always stay open."
    } else {
        "Only what you choose here is blocked."
    }
    Stacked {
        SectionHeading(targetsTitle(profile.mode))
        Segmented(
            options = listOf(FocusMode.ALLOW_SELECTED to "Allow only", FocusMode.BLOCK_SELECTED to "Block only"),
            selected = profile.mode,
            onSelect = { onChange(profile.copy(mode = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(text, color = palette.muted)
        TargetRows(profile.targets) { onChange(profile.copy(targets = profile.targets - it)) }
        FieldError(error)
        Button("Choose apps, groups or websites", onPick, Modifier.fillMaxWidth(), kind = ButtonKind.SECONDARY)
        if (needsAccessibility(profile.targets)) {
            PermissionHint(Permission.ACCESSIBILITY, "Websites and in-app sections need accessibility access.")
        }
    }
}

@Composable
private fun ProfileSilence(profile: FocusProfile, onChange: (FocusProfile) -> Unit) {
    Stacked {
        Card {
            SwitchRow("Do not disturb", "Silences the phone during focus time.", profile.silencesNotifications) {
                onChange(profile.copy(silencesNotifications = it))
            }
        }
        if (profile.silencesNotifications) {
            PermissionHint(Permission.DND_ACCESS, "Silencing needs access to do not disturb.")
        }
    }
}
