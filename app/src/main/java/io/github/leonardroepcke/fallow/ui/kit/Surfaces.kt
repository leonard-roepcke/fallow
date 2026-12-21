package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    holdsRows: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Radius.base)
    val tap = if (onClick == null) Modifier else Modifier.tappable(onClick, Radius.base)
    Column(
        modifier
            .fillMaxWidth()
            .then(tap)
            .background(palette.surface, shape)
            .border(1.dp, palette.line, shape)
            .padding(horizontal = Space.s4, vertical = if (holdsRows) 6.dp else Space.s4),
        content = content,
    )
}

@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(top = Space.s3).heightIn(min = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { heading() }, Type.lg)
        action()
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = Type.sm, color = palette.muted, maxLines = 2)
        Text(value, style = Type.xl, maxLines = 2)
        if (detail != null) Text(detail, style = Type.xs, color = palette.muted)
    }
}

@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val tap = if (onClick == null) Modifier else Modifier.tappable(onClick, bleed = Space.s2)
    Row(
        modifier.fillMaxWidth().then(tap).heightIn(min = 52.dp).padding(vertical = Space.s3),
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.base.copy(fontWeight = FontWeight.Medium), maxLines = 3)
            if (description != null) Text(description, style = Type.sm, color = palette.muted)
        }
        trailing()
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(palette.line))
}

enum class NoticeTone { INFO, SUCCESS, WARNING, DANGER }

private data class NoticeLook(val color: Color, val fill: Color, val glyph: Glyph, val name: String)

@Composable
private fun noticeLook(tone: NoticeTone): NoticeLook = when (tone) {
    NoticeTone.INFO -> NoticeLook(palette.info, palette.infoSoft, Glyph.INFO, "Information")
    NoticeTone.SUCCESS -> NoticeLook(palette.success, palette.successSoft, Glyph.CHECK, "Success")
    NoticeTone.WARNING -> NoticeLook(palette.warning, palette.warningSoft, Glyph.WARNING, "Warning")
    NoticeTone.DANGER -> NoticeLook(palette.danger, palette.dangerSoft, Glyph.WARNING, "Problem")
}

@Composable
fun Notice(
    text: String,
    tone: NoticeTone,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val look = noticeLook(tone)
    val shape = RoundedCornerShape(Radius.base)
    Row(
        modifier
            .fillMaxWidth()
            .background(look.fill, shape)
            .border(1.dp, look.color.copy(alpha = 0.3f), shape)
            .padding(horizontal = 14.dp, vertical = Space.s3),
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        Icon(look.glyph, Modifier.semantics { contentDescription = look.name }, look.color, 20.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.sm)
            action?.invoke()
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val line = palette.lineStrong
    Column(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                drawRoundRect(
                    color = line,
                    cornerRadius = CornerRadius(Radius.base.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = dash),
                )
            }
            .padding(horizontal = Space.s4, vertical = Space.s6),
        verticalArrangement = Arrangement.spacedBy(Space.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = Type.lg, align = TextAlign.Center)
        Text(text, Modifier.widthIn(max = 340.dp), Type.sm, palette.muted, align = TextAlign.Center)
        if (action != null) Box(Modifier.padding(top = Space.s2)) { action() }
    }
}

@Composable
fun Skeleton(modifier: Modifier = Modifier, height: Dp = 72.dp) {
    val pulse = rememberInfiniteTransition()
    val strength by pulse.animateFloat(1f, 0.55f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { alpha = strength }
            .background(palette.surfaceMuted, RoundedCornerShape(Radius.base))
            .semantics { contentDescription = "Loading" },
    )
}
