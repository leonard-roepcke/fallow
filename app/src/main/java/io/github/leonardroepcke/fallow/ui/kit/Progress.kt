package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun safeFraction(fraction: Float): Float = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = palette.accent) {
    val target = safeFraction(fraction)
    val width by animateFloatAsState(target, Motion.spec(Motion.SLOW))
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) }
            .clip(CircleShape)
            .background(palette.surfaceMuted)
            .border(1.dp, palette.line, CircleShape),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(width).background(color, CircleShape))
    }
}

@Composable
fun ProgressRing(fraction: Float, modifier: Modifier = Modifier, size: Dp = 220.dp, content: @Composable () -> Unit) {
    val target = safeFraction(fraction)
    val sweep by animateFloatAsState(target, Motion.spec(Motion.SLOW))
    val track = palette.surfaceMuted
    val edge = palette.line
    val fill = palette.accent
    Box(
        modifier.sizeIn(minWidth = size, minHeight = size).semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val outer = Stroke(12.dp.toPx())
            val inner = Stroke(10.dp.toPx())
            val round = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
            val side = this.size.minDimension - outer.width
            val corner = Offset((this.size.width - side) / 2, (this.size.height - side) / 2)
            val area = Size(side, side)
            drawArc(edge, 0f, 360f, false, corner, area, style = outer)
            drawArc(track, 0f, 360f, false, corner, area, style = inner)
            if (sweep > 0f) drawArc(fill, -90f, 360f * sweep, false, corner, area, style = round)
        }
        Box(Modifier.padding(Space.s5), contentAlignment = Alignment.Center) { content() }
    }
}
