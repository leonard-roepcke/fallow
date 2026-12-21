package io.github.leonardroepcke.fallow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Strictness
import io.github.leonardroepcke.fallow.core.describeChanges
import io.github.leonardroepcke.fallow.core.describeInstant
import io.github.leonardroepcke.fallow.core.joinNames
import io.github.leonardroepcke.fallow.core.minutesText
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.CheckMark
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Icon
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.NumberStepper
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Sheet
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Switch
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import kotlinx.coroutines.delay

@Composable
fun rememberNow(periodMillis: Long = 1000): State<Moment> {
    val hub = LocalHub.current
    val owner = LocalLifecycleOwner.current
    return produceState(hub.now(), hub, owner, periodMillis) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = hub.now()
                delay(periodMillis)
            }
        }
    }
}

@Composable
fun Swapped(key: Boolean, content: @Composable () -> Unit) {
    rememberSaveableStateHolder().SaveableStateProvider(key) { content() }
}

@Composable
fun OptionRow(title: String, description: String?, chosen: Boolean, onSelect: () -> Unit) {
    SettingRow(
        title = title,
        modifier = Modifier.semantics {
            selected = chosen
            role = Role.RadioButton
        },
        description = description,
        onClick = onSelect,
        trailing = { CheckMark(chosen) },
    )
}

@Composable
fun CheckRow(
    title: String,
    description: String?,
    checked: Boolean,
    onToggle: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    SettingRow(
        title = title,
        modifier = Modifier.semantics {
            toggleableState = ToggleableState(checked)
            role = Role.Checkbox
        },
        description = description,
        onClick = onToggle,
        leading = leading,
        trailing = { CheckMark(checked) },
    )
}

@Composable
fun LinkRow(title: String, description: String? = null, value: String? = null, onClick: () -> Unit) {
    SettingRow(
        title = title,
        description = description,
        onClick = onClick,
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (value != null) Text(value, style = Type.sm, color = palette.muted)
                Icon(Glyph.CHEVRON_RIGHT, tint = palette.muted, size = Space.s4)
            }
        },
    )
}

@Composable
fun SwitchRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(title, description = description, trailing = { Switch(checked, onChange, title) })
}

@Composable
fun StepperRow(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    description: String? = null,
    format: (Int) -> String = ::minutesText,
    onChange: (Int) -> Unit,
) {
    SettingRow(
        title = title,
        description = description,
        trailing = { NumberStepper(value, onChange, range, step, format, title) },
    )
}

@Composable
fun FieldError(text: String?) {
    if (text != null) Text(text, style = Type.sm, color = palette.danger)
}

@Composable
fun PermissionHint(permission: Permission, text: String) {
    val granted by LocalHub.current.permissions.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    if (permission in granted) return
    Notice(
        text = text,
        tone = NoticeTone.WARNING,
        action = {
            Button("Set up", { navigator.open(Route.Permissions) }, kind = ButtonKind.SECONDARY, small = true)
        },
    )
}

@Composable
fun PendingNotice(config: Config, now: Moment) {
    val hub = LocalHub.current
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val pending = runtime.pending ?: return
    val details = joinNames(describeChanges(config, pending.config))
    Notice(
        text = "Waiting: ${details.ifEmpty { "a change" }}. Applies ${describeInstant(pending.appliesAt, now)}.",
        tone = NoticeTone.INFO,
        action = { Button("Cancel this change", hub::cancelPending, kind = ButtonKind.SECONDARY, small = true) },
    )
}

private fun strictnessText(strictness: Strictness, waitSeconds: Int, extraMinutes: Int?): Pair<String, String> =
    when (strictness) {
        Strictness.SOFT -> "Soft" to "Wait $waitSeconds seconds, then choose how many more minutes you want."
        Strictness.FIRM -> {
            val cap = extraMinutes?.let { ", at most ${minutesText(it)} a day" }.orEmpty()
            "Firm" to "Type a full sentence to get more minutes$cap."
        }
        Strictness.STRICT ->
            "Strict" to "No way past it until it ends. While it blocks, you can't delete it or make it weaker."
    }

fun strictnessName(strictness: Strictness): String = strictnessText(strictness, 0, null).first

@Composable
fun StrictnessOptions(selected: Strictness, extraMinutes: Int? = null, onSelect: (Strictness) -> Unit) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    Card {
        Strictness.entries.forEachIndexed { i, strictness ->
            if (i > 0) Divider()
            val (title, text) = strictnessText(strictness, config.preferences.softWaitSeconds, extraMinutes)
            OptionRow(title, text, strictness == selected) { onSelect(strictness) }
        }
    }
}

@Composable
fun Stacked(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s3)) { content() }
}

@Composable
fun EditorFrame(
    title: String,
    changed: Boolean,
    error: String?,
    onSave: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val navigator = LocalNavigator.current
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = changed && !leaving) { leaving = true }
    Screen(
        title = title,
        onBack = { if (changed) leaving = true else navigator.back() },
        footer = {
            Stacked {
                FieldError(error)
                Button("Save", onSave, Modifier.fillMaxWidth())
            }
        },
        content = content,
    )
    Sheet(leaving, "Discard changes?", { leaving = false }) {
        Text("What you changed here is not saved yet.", color = palette.muted)
        Button("Keep editing", { leaving = false }, Modifier.fillMaxWidth())
        Button("Discard", navigator.back, Modifier.fillMaxWidth(), kind = ButtonKind.DANGER)
    }
}
