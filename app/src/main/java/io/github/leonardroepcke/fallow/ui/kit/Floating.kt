package io.github.leonardroepcke.fallow.ui.kit

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay

@Composable
private fun Modifier.floating(shape: Shape): Modifier =
    dropShadow(shape, Shadow(radius = 24.dp, color = palette.shadow, offset = DpOffset(0.dp, 8.dp)))

@Composable
fun Sheet(visible: Boolean, title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val presence = remember { MutableTransitionState(false) }
    presence.targetState = visible
    if (!visible && !presence.currentState && presence.isIdle) return
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PlainDialogWindow()
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(presence, enter = fadeIn(Motion.spec()), exit = fadeOut(Motion.spec())) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(palette.backdrop)
                        .clickable(null, null, onClick = onDismiss)
                        .clearAndSetSemantics {},
                )
            }
            AnimatedVisibility(
                visibleState = presence,
                modifier = Modifier.statusBarsPadding(),
                enter = slideInVertically(Motion.spec(Motion.MEDIUM)) { it },
                exit = slideOutVertically(Motion.spec()) { it },
            ) {
                SheetBody(title, onDismiss, content)
            }
        }
    }
}

@Composable
private fun PlainDialogWindow() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        window?.setDimAmount(0f)
        window?.setWindowAnimations(0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) window?.isNavigationBarContrastEnforced = false
    }
    SystemBarIcons(window, palette.isDark)
}

@Composable
private fun SheetBody(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)
    Column(
        Modifier
            .padding(top = Space.s5)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .floating(shape)
            .background(palette.surface, shape)
            .border(1.dp, palette.line, shape)
            .clickable(null, null) {}
            .padding(bottom = bottomClearance(hasBottomBar = false)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = Space.s4, end = Space.s2, top = Space.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f).semantics { heading() }, Type.xl, maxLines = 2)
            IconButton(Glyph.CLOSE, "Close", onDismiss)
        }
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = Space.s4, end = Space.s4, top = Space.s2, bottom = Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s3),
            content = content,
        )
    }
}

data class NavItem(val key: String, val label: String, val glyph: Glyph)

@Composable
fun BottomBar(items: List<NavItem>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Radius.lg)
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
        Row(
            modifier
                .padding(start = Space.s3, end = Space.s3, bottom = Space.s3 + inset)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .floating(shape)
                .background(palette.surface, shape)
                .border(1.dp, palette.line, shape)
                .padding(6.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s1),
        ) {
            items.forEach { item ->
                NavButton(item, item.key == selected, Modifier.weight(1f)) { onSelect(item.key) }
            }
        }
    }
}

@Composable
private fun NavButton(item: NavItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fill = if (selected) palette.accentSoft else palette.surface
    Column(
        modifier
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = pressIndication(Radius.base),
                role = Role.Tab,
                onClick = onClick,
            )
            .background(fill, RoundedCornerShape(Radius.base))
            .heightIn(min = 50.dp)
            .padding(horizontal = 2.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(item.glyph, tint = if (selected) palette.accent else palette.muted)
        Text(
            text = item.label,
            style = Type.xs.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) palette.ink else palette.muted,
            maxLines = 1,
            align = TextAlign.Center,
        )
    }
}

private data class ToastMessage(val text: String, val number: Int)

class Toaster {
    private var number = 0
    private var message by mutableStateOf<ToastMessage?>(null)

    fun show(message: String) {
        number += 1
        this.message = ToastMessage(message, number)
    }

    @Composable
    internal fun Content() {
        val current = message
        val accessibility = LocalAccessibilityManager.current
        LaunchedEffect(current) {
            if (current == null) return@LaunchedEffect
            val base = 4500L
            delay(accessibility?.calculateRecommendedTimeoutMillis(base, containsText = true) ?: base)
            message = null
        }
        var last by remember { mutableStateOf("") }
        SideEffect { if (current != null) last = current.text }
        AnimatedVisibility(
            visible = current != null,
            enter = fadeIn(Motion.spec()) + slideInVertically(Motion.spec(Motion.MEDIUM)) { it / 4 },
            exit = fadeOut(Motion.spec()),
        ) {
            ToastFace(current?.text ?: last)
        }
    }
}

@Composable
private fun ToastFace(text: String) {
    val shape = RoundedCornerShape(Radius.base)
    Box(
        Modifier
            .padding(horizontal = Space.s4)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .floating(shape)
            .background(palette.ink, shape)
            .padding(horizontal = Space.s4, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text, style = Type.sm.copy(fontWeight = FontWeight.Medium), color = palette.background)
    }
}

@Composable
fun ToastHost(toaster: Toaster, modifier: Modifier = Modifier) {
    Box(modifier.padding(bottom = bottomClearance(hasBottomBar = true)), contentAlignment = Alignment.BottomCenter) {
        toaster.Content()
    }
}
