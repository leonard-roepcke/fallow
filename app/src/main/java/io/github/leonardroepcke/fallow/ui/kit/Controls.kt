package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

enum class ButtonKind { PRIMARY, SECONDARY, GHOST, DANGER }

@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PRIMARY,
    enabled: Boolean = true,
    small: Boolean = false,
    glyph: Glyph? = null,
): Unit = TODO()

@Composable
fun HoldButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 1200
): Unit = TODO()

@Composable
fun IconButton(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier): Unit = TODO()

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier): Unit = TODO()

@Composable
fun CheckMark(checked: Boolean, modifier: Modifier = Modifier): Unit = TODO()

@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
): Unit = TODO()

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier): Unit = TODO()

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
): Unit = TODO()

@Composable
fun NumberStepper(
    value: Int,
    onChange: (Int) -> Unit,
    range: IntRange,
    step: Int,
    format: (Int) -> String,
    label: String,
    modifier: Modifier = Modifier,
): Unit = TODO()

@Composable
fun ClockField(minuteOfDay: Int, onChange: (Int) -> Unit, label: String, modifier: Modifier = Modifier): Unit = TODO()

@Composable
fun WeekdayPicker(
    selected: Set<io.github.leonardroepcke.fallow.core.Weekday>,
    onChange: (Set<io.github.leonardroepcke.fallow.core.Weekday>) -> Unit,
    modifier: Modifier = Modifier,
): Unit = TODO()
