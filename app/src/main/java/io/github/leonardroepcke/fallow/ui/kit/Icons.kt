package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Glyph {
    TODAY, CHART, SHIELD, TIMER, SETTINGS, BACK, CLOSE, PLUS, CHECK, CHEVRON_RIGHT, CHEVRON_LEFT, CHEVRON_DOWN,
    SEARCH, EDIT, TRASH, MOON, LOCK, GLOBE, FOLDER, PLAY, STOP, PAUSE, BELL, PHONE, DOWNLOAD, UPLOAD, WARNING, INFO,
}

@Composable
fun Icon(glyph: Glyph, modifier: Modifier = Modifier, tint: Color = palette.ink, size: Dp = 22.dp): Unit = TODO()
