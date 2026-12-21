package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val ContentWidth = 640.dp
internal val BottomBarSpace = 88.dp

@Composable
internal fun bottomClearance(hasBottomBar: Boolean): Dp {
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    return maxOf(navigation + if (hasBottomBar) BottomBarSpace else 0.dp, keyboard)
}

@Composable
fun Screen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.canScrollBackward } }
    val clearance = bottomClearance(hasBottomBar = onBack == null && footer == null)
    val sides = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
    BoxWithConstraints(modifier.fillMaxSize().background(palette.background).windowInsetsPadding(sides)) {
        val gutter = maxOf(Space.s4, (maxWidth - ContentWidth) / 2)
        Column(Modifier.fillMaxSize()) {
            TopBar(title, gutter, onBack, actions)
            Box(Modifier.fillMaxWidth().heightIn(min = 1.dp)) { if (scrolled) Divider() }
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = gutter,
                    end = gutter,
                    top = Space.s2,
                    bottom = Space.s5 + if (footer == null) clearance else 0.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Space.s3),
                content = content,
            )
            if (footer != null) FooterBar(gutter, clearance, footer)
        }
    }
}

@Composable
private fun TopBar(title: String, gutter: Dp, onBack: (() -> Unit)?, actions: @Composable () -> Unit) {
    val top = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
    val start = if (onBack == null) gutter else gutter - Space.s3
    Row(
        Modifier
            .windowInsetsPadding(top)
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = start, end = gutter, top = Space.s1, bottom = Space.s1),
        horizontalArrangement = Arrangement.spacedBy(Space.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconButton(Glyph.BACK, "Back", onBack)
        Text(
            text = title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = if (onBack == null) Type.title else Type.xl,
            maxLines = 2,
        )
        actions()
    }
}

@Composable
private fun FooterBar(gutter: Dp, clearance: Dp, footer: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(palette.background)) {
        Divider()
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = gutter, end = gutter, top = Space.s3, bottom = Space.s3 + clearance),
            propagateMinConstraints = true,
        ) { footer() }
    }
}
