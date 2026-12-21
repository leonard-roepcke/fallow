package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    error: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    leading: Glyph? = null,
) {
    val focus = LocalFocusManager.current
    val source = remember { MutableInteractionSource() }
    val name = label ?: placeholder
    val plainText = keyboard == KeyboardType.Text && !secret && leading == null
    val capitals = if (plainText) KeyboardCapitalization.Sentences else KeyboardCapitalization.None
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) Text(label, style = Type.sm.copy(fontWeight = FontWeight.Medium))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = name
                if (error != null) error(error)
            },
            textStyle = Type.base.copy(color = palette.ink),
            singleLine = true,
            interactionSource = source,
            cursorBrush = SolidColor(palette.accent),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = capitals,
                autoCorrectEnabled = plainText,
                keyboardType = keyboard,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { field ->
                FieldFrame(source, error != null, leading, placeholder.takeIf { value.isEmpty() }, field)
            },
        )
        if (error != null) Text(error, style = Type.xs.copy(fontWeight = FontWeight.Medium), color = palette.danger)
    }
}

@Composable
private fun FieldFrame(
    source: MutableInteractionSource,
    invalid: Boolean,
    leading: Glyph?,
    placeholder: String?,
    field: @Composable () -> Unit,
) {
    val focused by source.collectIsFocusedAsState()
    val radius = if (leading == Glyph.SEARCH) PillRadius else Radius.base
    val shape = RoundedCornerShape(radius)
    val active = if (invalid) palette.danger else palette.accent
    val edge by animateColorAsState(if (focused || invalid) active else palette.lineStrong, Motion.spec())
    val ring = active.copy(alpha = 0.22f)
    Row(
        Modifier
            .drawBehind {
                if (!focused) return@drawBehind
                val spread = 3.dp.toPx()
                val grown = Size(size.width + 2 * spread, size.height + 2 * spread)
                val corner = minOf(radius.toPx() + spread, grown.height / 2)
                drawRoundRect(ring, Offset(-spread, -spread), grown, CornerRadius(corner))
            }
            .background(palette.surface, shape)
            .border(1.5.dp, edge, shape)
            .heightIn(min = 46.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Icon(leading, tint = palette.muted, size = 20.dp)
        Box(Modifier.weight(1f)) {
            if (placeholder != null) Text(placeholder, color = palette.muted, maxLines = 1)
            field()
        }
    }
}

@Composable
fun NumberStepper(
    value: Int,
    onChange: (Int) -> Unit,
    range: IntRange,
    step: Int,
    format: (Int) -> String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val move = { direction: Int ->
        val next = steppedValue(current, direction, step, range)
        if (next != current) change(next)
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton(Glyph.MINUS, "Decrease $label", value > range.first) { move(-1) }
        Text(
            text = format(value),
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(min = 76.dp)
                .padding(horizontal = Space.s1)
                .semantics {
                    contentDescription = label
                    stateDescription = format(value)
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        value.toFloat(),
                        range.first.toFloat()..range.last.toFloat(),
                    )
                    setProgress { target ->
                        val direction = target.compareTo(current.toFloat())
                        if (direction != 0) move(direction)
                        direction != 0
                    }
                },
            style = Type.label.copy(fontWeight = FontWeight.SemiBold),
            align = TextAlign.Center,
        )
        StepButton(Glyph.PLUS, "Increase $label", value < range.last) { move(1) }
    }
}

fun steppedValue(value: Int, direction: Int, step: Int, range: IntRange): Int {
    val lower = Math.floorDiv(value, step) * step
    val next = when {
        direction > 0 -> lower + step
        lower == value -> value - step
        else -> lower
    }
    return next.coerceIn(range)
}

@Composable
private fun StepButton(glyph: Glyph, label: String, enabled: Boolean, onStep: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val stepped by rememberUpdatedState(onStep)
    val held by source.collectIsPressedAsState()
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(held, enabled) {
        if (!held || !enabled) return@LaunchedEffect
        delay(450)
        while (true) {
            repeated = true
            stepped()
            delay(90)
        }
    }
    val shape = RoundedCornerShape(Radius.sm)
    Box(
        Modifier
            .size(TouchTarget)
            .alpha(if (enabled) 1f else 0.4f)
            .tappable(
                onClick = {
                    if (!repeated) onStep()
                    repeated = false
                },
                enabled = enabled,
                source = source,
            )
            .semantics { contentDescription = label }
            .padding(2.dp)
            .background(palette.surface, shape)
            .border(1.dp, palette.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(glyph, size = 18.dp)
    }
}
