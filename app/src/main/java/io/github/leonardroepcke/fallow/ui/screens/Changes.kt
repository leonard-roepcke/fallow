package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.Hub
import io.github.leonardroepcke.fallow.core.describeResult
import io.github.leonardroepcke.fallow.core.isLoosening
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalToaster
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.Sheet
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.palette

class Changes(
    private val hub: Hub,
    private val show: (String) -> Unit,
    private val askPin: (action: () -> Unit) -> Unit,
) {
    fun guarded(action: () -> Unit) = guardedIf(true, action)

    fun report(result: ChangeResult, message: String?) {
        describeResult(result, message, hub.now())?.let(show)
    }

    fun change(
        message: String? = null,
        onResult: (ChangeResult) -> Unit = {},
        verified: Boolean = false,
        transform: (Config) -> Config,
    ) {
        val current = hub.config.value
        guardedIf(!verified && isLoosening(current, transform(current))) {
            val result = hub.change(transform)
            report(result, message)
            onResult(result)
        }
    }

    private fun guardedIf(loosens: Boolean, action: () -> Unit) {
        val hasPin = hub.config.value.strictMode.pinHash != null
        if (loosens && hasPin) askPin(action) else action()
    }
}

@Composable
fun WithChanges(content: @Composable (Changes) -> Unit) {
    val hub = LocalHub.current
    val toaster = LocalToaster.current
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    val changes = remember(hub, toaster) { Changes(hub, toaster::show) { waiting = it } }
    content(changes)
    PinSheet(
        visible = waiting != null,
        onDismiss = { waiting = null },
        onAccepted = {
            val action = waiting
            waiting = null
            action?.invoke()
        },
    )
}

@Composable
private fun PinSheet(visible: Boolean, onDismiss: () -> Unit, onAccepted: () -> Unit) {
    val hub = LocalHub.current
    var pin by remember(visible) { mutableStateOf("") }
    var wrong by remember(visible) { mutableStateOf(false) }
    Sheet(visible, "Enter the PIN", onDismiss) {
        Text("This change makes a block weaker. The PIN is needed for that.", color = palette.muted)
        TextInput(
            value = pin,
            onChange = {
                pin = it
                wrong = false
            },
            label = "PIN",
            error = if (wrong) "This PIN is not correct." else null,
            keyboard = KeyboardType.NumberPassword,
            secret = true,
        )
        Button(
            text = "Continue",
            onClick = {
                if (hub.checkPin(pin)) onAccepted() else wrong = true
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = pin.isNotEmpty(),
        )
    }
}
