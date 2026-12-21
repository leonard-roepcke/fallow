package io.github.leonardroepcke.fallow.ui.kit

import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.Appearance

data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val lineStrong: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val onStatus: Color,
    val backdrop: Color,
    val isDark: Boolean,
) {
    val accentSoft: Color get() = accent.copy(alpha = 0.13f).compositeOver(surface)
    val dangerSoft: Color get() = danger.copy(alpha = 0.12f).compositeOver(surface)
    val successSoft: Color get() = success.copy(alpha = 0.13f).compositeOver(surface)
    val warningSoft: Color get() = warning.copy(alpha = 0.14f).compositeOver(surface)
    val infoSoft: Color get() = info.copy(alpha = 0.12f).compositeOver(surface)
    val barMuted: Color get() = accent.copy(alpha = 0.35f).compositeOver(surfaceMuted)
    val shadow: Color get() = if (isDark) Color.Black.copy(alpha = 0.45f) else ink.copy(alpha = 0.14f)
}

val mossPalette = Palette(
    background = Color(0xFFF3EFE6),
    surface = Color(0xFFFFFDF8),
    surfaceMuted = Color(0xFFEBE6DA),
    ink = Color(0xFF2F3A1F),
    muted = Color(0xFF62664F),
    line = Color(0xFFDDD5C3),
    lineStrong = Color(0xFF928669),
    accent = Color(0xFF5A6B3A),
    onAccent = Color(0xFFFFFDF8),
    danger = Color(0xFFB4452F),
    success = Color(0xFF3F7D3A),
    warning = Color(0xFF9A6110),
    info = Color(0xFF33687A),
    onStatus = Color(0xFFFFFDF8),
    backdrop = Color(0x731E2014),
    isDark = false,
)

val nightPalette = Palette(
    background = Color(0xFF1A1B26),
    surface = Color(0xFF24283B),
    surfaceMuted = Color(0xFF1F2231),
    ink = Color(0xFFC0CAF5),
    muted = Color(0xFF8B93BD),
    line = Color(0xFF343A5A),
    lineStrong = Color(0xFF6C739C),
    accent = Color(0xFFA3B57E),
    onAccent = Color(0xFF1A1B26),
    danger = Color(0xFFF7768E),
    success = Color(0xFF9ECE6A),
    warning = Color(0xFFE0AF68),
    info = Color(0xFF7DCFFF),
    onStatus = Color(0xFF1A1B26),
    backdrop = Color(0x990A0B12),
    isDark = true,
)

object Space {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 24.dp
    val s6 = 32.dp
    val s7 = 48.dp
    val s8 = 64.dp
}

object Radius {
    val xs = 6.dp
    val sm = 10.dp
    val base = 14.dp
    val lg = 20.dp
}

@OptIn(ExperimentalTextApi::class)
private fun outfit(weight: FontWeight) =
    Font(R.font.outfit, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

val Outfit = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map(::outfit),
)

private fun style(size: Int, weight: FontWeight, line: Float, tracking: Float = 0f) = TextStyle(
    fontFamily = Outfit,
    fontSize = size.sp,
    fontWeight = weight,
    lineHeight = line.em,
    letterSpacing = tracking.em,
    fontFeatureSettings = "tnum",
)

object Type {
    val xs = style(13, FontWeight.Normal, 1.4f)
    val sm = style(14, FontWeight.Normal, 1.45f)
    val base = style(16, FontWeight.Normal, 1.5f)
    val label = style(15, FontWeight.Medium, 1.35f)
    val lg = style(18, FontWeight.SemiBold, 1.3f, -0.015f)
    val xl = style(22, FontWeight.SemiBold, 1.25f, -0.015f)
    val title = style(28, FontWeight.SemiBold, 1.15f, -0.015f)
    val display = style(44, FontWeight.SemiBold, 1.1f, -0.025f)
}

val LocalPalette = staticCompositionLocalOf { mossPalette }

val palette: Palette
    @Composable get() = LocalPalette.current

@Composable
fun FallowTheme(appearance: Appearance = Appearance.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    SystemBarIcons(LocalActivity.current?.window, dark)
    CompositionLocalProvider(LocalPalette provides if (dark) nightPalette else mossPalette, content = content)
}

@Composable
internal fun SystemBarIcons(window: Window?, dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        if (window == null) return@SideEffect
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
    }
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.base,
    color: Color = palette.ink,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = align),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
