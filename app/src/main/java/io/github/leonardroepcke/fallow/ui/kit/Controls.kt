package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.leonardroepcke.fallow.core.Weekday

@Composable
fun Switch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) palette.accent else palette.lineStrong, Motion.spec(Motion.MEDIUM))
    val shift by animateDpAsState(if (checked) 22.dp else 0.dp, Motion.spec(Motion.MEDIUM))
    Box(
        modifier
            .toggleable(
                value = checked,
                interactionSource = null,
                indication = pressIndication(PillRadius),
                role = Role.Switch,
                onValueChange = onChange,
            )
            .semantics { contentDescription = label }
            .heightIn(min = TouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(52.dp, 30.dp).background(track, CircleShape).padding(3.dp)) {
            Box(Modifier.offset(x = shift).size(24.dp).background(palette.surface, CircleShape))
        }
    }
}

@Composable
fun CheckMark(checked: Boolean, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (checked) palette.accent else palette.surface, Motion.spec())
    val edge by animateColorAsState(if (checked) palette.accent else palette.lineStrong, Motion.spec())
    val shape = RoundedCornerShape(Radius.xs)
    Box(
        modifier.size(22.dp).background(fill, shape).border(2.dp, edge, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Glyph.CHECK, tint = palette.onAccent, size = 16.dp)
    }
}

@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Radius.base)
    Box(
        modifier.background(palette.surfaceMuted, shape).border(1.dp, palette.line, shape).padding(3.dp),
        propagateMinConstraints = true,
    ) {
        EvenRow(Modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
            options.forEach { (value, title) -> Segment(title, value == selected) { onSelect(value) } }
        }
    }
}

@Composable
private fun Segment(title: String, selected: Boolean, onSelect: () -> Unit) {
    val fill by animateColorAsState(if (selected) palette.surface else Color.Transparent, Motion.spec())
    val shape = RoundedCornerShape(Radius.sm)
    val edge = if (selected) palette.line else Color.Transparent
    Box(
        Modifier
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = pressIndication(Radius.sm),
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .background(fill, shape)
            .border(1.dp, edge, shape)
            .heightIn(min = TouchTarget - 6.dp)
            .padding(horizontal = 14.dp, vertical = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (selected) palette.ink else palette.muted
        Text(title, style = Type.sm.copy(fontWeight = FontWeight.Medium), color = color, maxLines = 1)
    }
}

@Composable
private fun EvenRow(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = 2.dp.roundToPx()
        val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val gaps = gap * (measurables.size - 1).coerceAtLeast(0)
        val spare = (constraints.minWidth - gaps - natural.sum()).coerceAtLeast(0) / measurables.size.coerceAtLeast(1)
        val height = measurables.maxOfOrNull { it.minIntrinsicHeight(Constraints.Infinity) } ?: 0
        val placeables = measurables.mapIndexed { i, measurable ->
            measurable.measure(Constraints.fixed(natural[i] + spare, height))
        }
        layout(maxOf(constraints.minWidth, placeables.sumOf { it.width } + gaps), height) {
            placeables.fold(0) { left, placeable ->
                placeable.place(left, 0)
                left + placeable.width + gap
            }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fill = if (selected) palette.accentSoft else palette.surface
    val edge = if (selected) palette.accent else palette.line
    val weight = if (selected) FontWeight.SemiBold else FontWeight.Medium
    Box(
        modifier
            .toggleable(
                value = selected,
                interactionSource = null,
                indication = pressIndication(PillRadius),
                role = Role.Checkbox,
                onValueChange = { onClick() },
            )
            .sizeIn(minWidth = TouchTarget, minHeight = TouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .background(fill, CircleShape)
                .border(1.dp, edge, CircleShape)
                .heightIn(min = 36.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = Type.sm.copy(fontWeight = weight), align = TextAlign.Center)
        }
    }
}

@Composable
fun WeekdayPicker(selected: Set<Weekday>, onChange: (Set<Weekday>) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
        Weekday.entries.forEach { day ->
            DayToggle(day, day in selected, Modifier.weight(1f)) { chosen ->
                onChange(if (chosen) selected + day else selected - day)
            }
        }
    }
}

@Composable
private fun DayToggle(day: Weekday, selected: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val fill by animateColorAsState(if (selected) palette.accentSoft else palette.surface, Motion.spec())
    val edge = if (selected) palette.accent else palette.line
    val shape = RoundedCornerShape(Radius.sm)
    val name = day.name.lowercase().replaceFirstChar(Char::uppercase)
    Box(
        modifier
            .toggleable(
                value = selected,
                interactionSource = null,
                indication = pressIndication(Radius.sm),
                role = Role.Checkbox,
                onValueChange = onChange,
            )
            .semantics { contentDescription = name }
            .background(fill, shape)
            .border(1.dp, edge, shape)
            .heightIn(min = TouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (selected) palette.ink else palette.muted
        Text(name.take(2), style = Type.sm.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
    }
}
