package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.leonardroepcke.fallow.core.formatClock
import kotlinx.coroutines.launch

private const val WHEEL_TURNS = 200
private const val WHEEL_ROWS = 5

@Composable
fun ClockField(minuteOfDay: Int, onChange: (Int) -> Unit, label: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.base)
    Column(
        modifier
            .semantics { contentDescription = label }
            .tappable({ open = true }, Radius.base, label = "change"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = Type.sm.copy(fontWeight = FontWeight.Medium))
        Row(
            Modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(1.5.dp, palette.lineStrong, shape)
                .heightIn(min = 46.dp)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(formatClock(minuteOfDay))
            Icon(Glyph.CHEVRON_DOWN, tint = palette.muted, size = 18.dp)
        }
    }
    Sheet(open, label, onDismiss = { open = false }) {
        ClockWheels(minuteOfDay) { chosen ->
            open = false
            onChange(chosen)
        }
    }
}

@Composable
private fun ClockWheels(minuteOfDay: Int, onDone: (Int) -> Unit) {
    var hour by remember { mutableIntStateOf(minuteOfDay / 60) }
    var minute by remember { mutableIntStateOf(minuteOfDay % 60) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.s2),
        horizontalArrangement = Arrangement.spacedBy(Space.s2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wheel(24, hour, "Hour") { hour = it }
        Text(":", style = Type.xl)
        Wheel(60, minute, "Minute") { minute = it }
    }
    Button("Set to ${formatClock(hour * 60 + minute)}", { onDone(hour * 60 + minute) }, Modifier.fillMaxWidth())
}

private fun centeredIndex(state: LazyListState, rowPixels: Float): Int =
    state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPixels / 2) 1 else 0

@Composable
private fun Wheel(count: Int, initial: Int, label: String, onSelect: (Int) -> Unit) {
    val rowHeight = with(LocalDensity.current) { maxOf(TouchTarget, 34.sp.toDp()) }
    val rowPixels = with(LocalDensity.current) { rowHeight.toPx() }
    val state = rememberLazyListState(count * WHEEL_TURNS / 2 + initial)
    val scope = rememberCoroutineScope()
    val select by rememberUpdatedState(onSelect)
    var centered by remember { mutableIntStateOf(count * WHEEL_TURNS / 2 + initial) }
    LaunchedEffect(state) {
        snapshotFlow { centeredIndex(state, rowPixels) }.collect { index ->
            centered = index
            select(index % count)
        }
    }
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(88.dp).height(rowHeight).background(palette.accentSoft, RoundedCornerShape(Radius.sm)),
        )
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = rowHeight * (WHEEL_ROWS / 2)),
            modifier = Modifier.width(88.dp).height(rowHeight * WHEEL_ROWS).clearAndSetSemantics {
                contentDescription = label
                stateDescription = (centered % count).toString()
                val last = (count - 1).toFloat()
                progressBarRangeInfo = ProgressBarRangeInfo((centered % count).toFloat(), 0f..last, count - 2)
                setProgress { target ->
                    scope.launch { state.scrollToItem(centered - centered % count + target.toInt()) }
                    true
                }
            },
        ) {
            items(count * WHEEL_TURNS) { index ->
                WheelRow(index % count, index == centered, rowHeight) {
                    scope.launch { state.animateScrollToItem(index) }
                }
            }
        }
    }
}

@Composable
private fun WheelRow(value: Int, selected: Boolean, height: Dp, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(height).clickable(null, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = value.toString().padStart(2, '0'),
            style = Type.xl,
            color = if (selected) palette.ink else palette.muted,
            align = TextAlign.Center,
        )
    }
}
