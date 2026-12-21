package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Screen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
): Unit = TODO()

@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
): Unit =
    TODO()

@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}): Unit = TODO()

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null): Unit = TODO()

@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
): Unit = TODO()

@Composable
fun Divider(modifier: Modifier = Modifier): Unit = TODO()

@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier, size: Dp = 36.dp): Unit = TODO()

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = palette.accent): Unit = TODO()

@Composable
fun ProgressRing(
    fraction: Float,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    content: @Composable () -> Unit,
): Unit = TODO()

data class Bar(val label: String, val value: Long, val description: String, val highlighted: Boolean = false)

@Composable
fun BarChart(
    bars: List<Bar>,
    modifier: Modifier = Modifier,
    goal: Long? = null,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
): Unit = TODO()

enum class NoticeTone { INFO, SUCCESS, WARNING, DANGER }

@Composable
fun Notice(
    text: String,
    tone: NoticeTone,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
): Unit =
    TODO()

@Composable
fun EmptyState(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
): Unit =
    TODO()

@Composable
fun Skeleton(modifier: Modifier = Modifier, height: Dp = 72.dp): Unit = TODO()

@Composable
fun Sheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
): Unit = TODO()

data class NavItem(val key: String, val label: String, val glyph: Glyph)

@Composable
fun BottomBar(
    items: List<NavItem>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
): Unit = TODO()

class Toaster {
    fun show(message: String): Unit = TODO()
}

@Composable
fun ToastHost(toaster: Toaster, modifier: Modifier = Modifier): Unit = TODO()
