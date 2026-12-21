package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

object Motion {
    const val FAST = 150
    const val MEDIUM = 300
    const val SLOW = 450
    val ease = CubicBezierEasing(0.2f, 0.7f, 0.2f, 1f)

    fun <T> spec(millis: Int = FAST): FiniteAnimationSpec<T> = tween(millis, easing = ease)
}

val PillRadius = 999.dp
val TouchTarget = 44.dp

data class PressIndication(
    private val overlay: Color,
    private val focus: Color,
    private val radius: Dp,
    private val bleed: Dp,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressNode(interactionSource, overlay, focus, radius, bleed)
}

private class PressNode(
    private val source: InteractionSource,
    private val overlay: Color,
    private val focus: Color,
    private val radius: Dp,
    private val bleed: Dp,
) : Modifier.Node(), DrawModifierNode {
    private var presses = 0
    private var hovered = false
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses = maxOf(0, presses - 1)
                    is HoverInteraction.Enter -> hovered = true
                    is HoverInteraction.Exit -> hovered = false
                    is FocusInteraction.Focus -> focused = true
                    is FocusInteraction.Unfocus -> focused = false
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val side = bleed.toPx()
        val strength = if (presses > 0) 0.1f else if (hovered) 0.05f else 0f
        val corner = CornerRadius(minOf(radius.toPx(), size.minDimension / 2))
        if (strength > 0f) {
            drawRoundRect(
                overlay.copy(alpha = strength),
                Offset(-side, 0f),
                Size(size.width + 2 * side, size.height),
                corner,
            )
        }
        if (!focused) return
        val gap = 2.dp.toPx()
        drawRoundRect(
            color = focus,
            topLeft = Offset(-side - gap, -gap),
            size = Size(size.width + 2 * (side + gap), size.height + 2 * gap),
            cornerRadius = CornerRadius(corner.x + gap),
            style = Stroke(2.dp.toPx()),
        )
    }
}

@Composable
fun pressIndication(radius: Dp = Radius.sm, bleed: Dp = 0.dp): PressIndication =
    PressIndication(palette.ink, palette.accent, radius, bleed)

@Composable
fun Modifier.tappable(
    onClick: () -> Unit,
    radius: Dp = Radius.sm,
    bleed: Dp = 0.dp,
    enabled: Boolean = true,
    role: Role = Role.Button,
    label: String? = null,
    source: MutableInteractionSource? = null,
): Modifier = clickable(
    interactionSource = source,
    indication = pressIndication(radius, bleed),
    enabled = enabled,
    onClickLabel = label,
    role = role,
    onClick = onClick,
)
