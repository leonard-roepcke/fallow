package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class ButtonKind { PRIMARY, SECONDARY, GHOST, DANGER }

private data class ButtonColors(val fill: Color, val content: Color, val border: Color)

@Composable
private fun buttonColors(kind: ButtonKind): ButtonColors = when (kind) {
    ButtonKind.PRIMARY -> ButtonColors(palette.accent, palette.onAccent, palette.accent)
    ButtonKind.SECONDARY -> ButtonColors(Color.Transparent, palette.ink, palette.lineStrong)
    ButtonKind.GHOST -> ButtonColors(Color.Transparent, palette.ink, Color.Transparent)
    ButtonKind.DANGER -> ButtonColors(palette.danger, palette.onStatus, palette.danger)
}

@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    enabled: Boolean = true,
    small: Boolean = false,
    glyph: Glyph? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val colors = buttonColors(kind)
    val radius = if (small) Radius.sm else Radius.base
    val shape = RoundedCornerShape(radius)
    val textStyle = (if (small) Type.sm else Type.label).copy(fontWeight = FontWeight.SemiBold)
    Box(
        modifier
            .tappable(onClick, radius, enabled = enabled, source = source, bleed = 0.dp)
            .heightIn(min = TouchTarget)
            .alpha(if (enabled) 1f else 0.5f)
            .offset(y = if (pressed) 1.dp else 0.dp),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true,
    ) {
        Row(
            Modifier
                .padding(vertical = if (small) 4.dp else 0.dp)
                .background(colors.fill, shape)
                .border(1.5.dp, colors.border, shape)
                .padding(horizontal = if (small) 14.dp else 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(Space.s2, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) Icon(glyph, tint = colors.content, size = 18.dp)
            Text(text, Modifier.weight(1f, fill = false), textStyle, colors.content, align = TextAlign.Center)
        }
    }
}

@Composable
fun IconButton(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(TouchTarget)
            .tappable(onClick, enabled = enabled)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(glyph, size = 20.dp)
    }
}

@Composable
fun HoldButton(text: String, onConfirm: () -> Unit, modifier: Modifier = Modifier, holdMillis: Int = 1200) {
    val source = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val confirm by rememberUpdatedState(onConfirm)
    var holding by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(holding) {
        fraction = 0f
        if (!holding) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (fraction < 1f) {
            fraction = withFrameMillis { frame -> ((frame - start).toFloat() / holdMillis).coerceIn(0f, 1f) }
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        holding = false
        confirm()
    }
    LaunchedEffect(armed) {
        if (!armed) return@LaunchedEffect
        delay(6000)
        armed = false
    }
    HoldFace(
        text = text,
        fraction = fraction,
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    holding = true
                    waitForUpOrCancellation()
                    holding = false
                }
            }
            .onKeyEvent { event ->
                val matches = event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Spacebar
                if (matches) holding = event.type == KeyEventType.KeyDown
                matches
            }
            .indication(source, pressIndication(Radius.base))
            .focusable(interactionSource = source)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = if (armed) "Activate again to confirm" else "Needs confirmation"
                onClick(if (armed) "confirm" else "arm") {
                    if (armed) confirm()
                    armed = !armed
                    true
                }
            },
    )
}

@Composable
private fun HoldFace(text: String, fraction: Float, modifier: Modifier) {
    val danger = palette.danger
    val shape = RoundedCornerShape(Radius.base)
    Box(
        modifier
            .defaultMinSize(minHeight = TouchTarget)
            .clip(shape)
            .drawBehind { drawRect(danger.copy(alpha = 0.22f), size = size.copy(width = size.width * fraction)) }
            .border(1.5.dp, danger.copy(alpha = 0.55f), shape)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.label.copy(fontWeight = FontWeight.SemiBold), color = danger, align = TextAlign.Center)
    }
}
