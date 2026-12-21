package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

data class Bar(val label: String, val value: Long, val description: String, val highlighted: Boolean = false)

private data class Plot(val width: Float, val height: Float, val slot: Float, val highest: Long) {
    fun offsetOf(value: Long): Float = height - height * value / highest
}

@Composable
fun BarChart(
    bars: List<Bar>,
    modifier: Modifier = Modifier,
    goal: Long? = null,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    axis: ChartAxis? = null,
    goalLabel: String? = null,
) {
    val chosen = selected?.let(bars::getOrNull)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        if (onSelect != null || goalLabel != null) {
            ChartCaption(chosen?.description, if (onSelect == null) "" else "Tap a bar for its value", goalLabel)
        }
        PlotArea(bars, goal, chosen, axis, onSelect)
    }
}

@Composable
private fun ChartCaption(value: String?, hint: String, goalLabel: String?) {
    val dash = palette.muted
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalAlignment = Alignment.CenterVertically) {
        val style = if (value == null) Type.sm else Type.sm.copy(fontWeight = FontWeight.Medium)
        Text(value ?: hint, Modifier.weight(1f), style, if (value == null) palette.muted else palette.ink)
        if (goalLabel == null) return@Row
        Canvas(Modifier.size(16.dp, 2.dp)) {
            val effect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            drawLine(dash, Offset(0f, center.y), Offset(size.width, center.y), 1.5.dp.toPx(), pathEffect = effect)
        }
        Text(goalLabel, style = Type.xs, color = palette.muted)
    }
}

@Composable
private fun PlotArea(bars: List<Bar>, goal: Long?, chosen: Bar?, axis: ChartAxis?, onSelect: ((Int) -> Unit)?) {
    val measurer = rememberTextMeasurer()
    val labelStyle = Type.xs.copy(color = palette.muted)
    val strongStyle = Type.xs.copy(color = palette.ink, fontWeight = FontWeight.SemiBold)
    val gutterPixels = axis?.let { scale -> scale.ticks.maxOfOrNull { measurer.widthOf(scale.format(it), labelStyle) } }
    val gutter = with(LocalDensity.current) { gutterPixels?.toDp()?.plus(Space.s2) ?: 0.dp }
    val labelHeight = with(LocalDensity.current) { measurer.measure("0", labelStyle).size.height.toDp() + 6.dp }
    val highest = maxOf(bars.maxOfOrNull { it.value } ?: 0, goal ?: 0, axis?.ticks?.maxOrNull() ?: 0, 1)
    val colors = palette
    Box(Modifier.fillMaxWidth().height(150.dp + labelHeight)) {
        Canvas(Modifier.fillMaxSize()) {
            val width = size.width - gutter.toPx()
            val top = 8.dp.toPx()
            val plot = Plot(width, size.height - labelHeight.toPx() - top, width / maxOf(bars.size, 1), highest)
            translated(top) {
                axis?.ticks?.forEach { tick -> gridline(plot, tick, axis.format(tick), measurer, labelStyle, colors) }
                bars.forEachIndexed { i, bar -> column(plot, i, bar, bar === chosen, chosen == null, colors) }
                drawLine(colors.lineStrong, Offset(0f, plot.height), Offset(width, plot.height), 1.dp.toPx())
                goal?.let { goalLine(plot, it, colors) }
                barLabels(plot, bars, chosen, measurer, labelStyle, strongStyle)
            }
        }
        Row(Modifier.fillMaxSize().padding(end = gutter)) {
            bars.forEachIndexed { i, bar -> BarTarget(bar, bar === chosen, Modifier.weight(1f), i, onSelect) }
        }
    }
}

private inline fun DrawScope.translated(top: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(0f, top)
    block()
    drawContext.transform.translate(0f, -top)
}

private fun TextMeasurer.widthOf(text: String, style: TextStyle): Int = measure(text, style).size.width

@Composable
private fun BarTarget(bar: Bar, selected: Boolean, modifier: Modifier, index: Int, onSelect: ((Int) -> Unit)?) {
    val tap = if (onSelect == null) {
        Modifier
    } else {
        Modifier.selectable(selected, null, pressIndication(Radius.xs), onClick = { onSelect(index) })
    }
    Box(modifier.fillMaxHeight().semantics { contentDescription = bar.description }.then(tap))
}

private fun DrawScope.gridline(
    plot: Plot,
    tick: Long,
    label: String,
    measurer: TextMeasurer,
    style: TextStyle,
    colors: Palette,
) {
    val level = plot.offsetOf(tick)
    drawLine(colors.line, Offset(0f, level), Offset(plot.width, level), 1.dp.toPx())
    val text = measurer.measure(label, style)
    drawText(text, topLeft = Offset(plot.width + 8.dp.toPx(), level - text.size.height / 2f))
}

private fun DrawScope.column(plot: Plot, i: Int, bar: Bar, isChosen: Boolean, noneChosen: Boolean, colors: Palette) {
    if (bar.value <= 0) return
    val gap = maxOf(2.dp.toPx(), plot.slot * 0.25f)
    val thickness = (plot.slot - gap).coerceIn(1.dp.toPx(), 24.dp.toPx())
    val left = plot.slot * i + (plot.slot - thickness) / 2
    val top = minOf(plot.offsetOf(bar.value), plot.height - 3.dp.toPx())
    val radius = CornerRadius(minOf(4.dp.toPx(), thickness / 2, plot.height - top))
    val shape = RoundRect(Rect(left, top, left + thickness, plot.height), topLeft = radius, topRight = radius)
    val strong = isChosen || (noneChosen && bar.highlighted)
    drawPath(Path().apply { addRoundRect(shape) }, if (strong) colors.accent else colors.barMuted)
}

private fun DrawScope.goalLine(plot: Plot, goal: Long, colors: Palette) {
    val level = plot.offsetOf(goal)
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    drawLine(colors.muted, Offset(0f, level), Offset(plot.width, level), 1.5.dp.toPx(), pathEffect = dash)
}

private fun DrawScope.barLabels(
    plot: Plot,
    bars: List<Bar>,
    chosen: Bar?,
    measurer: TextMeasurer,
    style: TextStyle,
    strong: TextStyle,
) {
    val widest = bars.maxOfOrNull { measurer.widthOf(it.label, strong) } ?: return
    val step = labelStep(bars.size, plot.slot, widest + 10.dp.toPx())
    bars.forEachIndexed { i, bar ->
        if (i % step != 0) return@forEachIndexed
        val text = measurer.measure(bar.label, if (bar === chosen) strong else style)
        val centered = plot.slot * (i + 0.5f) - text.size.width / 2f
        val left = maxOf(centered, -12.dp.toPx())
        drawText(text, topLeft = Offset(left, plot.height + 6.dp.toPx()))
    }
}
