package io.github.leonardroepcke.fallow.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val ICON_GRID = 24f

enum class Glyph(private val outline: String) {
    TODAY("M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"),
    CHART("M4 20V11M10 20V4M16 20v-6M2 20h20"),
    SHIELD("M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z"),
    TIMER("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M12 7v5l3 2"),
    SETTINGS(
        "M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1M13 6a2 2 0 1 0 4 0a2 2 0 1 0-4 0" +
            "M7 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M15 18a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
    ),
    BACK("M19 12H5M11 6l-6 6 6 6"),
    CLOSE("M6 6l12 12M18 6 6 18"),
    PLUS("M12 5v14M5 12h14"),
    MINUS("M5 12h14"),
    CHECK("M5 12.5l4.5 4.5L19 7.5"),
    CHEVRON_RIGHT("m9 6 6 6-6 6"),
    CHEVRON_LEFT("m15 6-6 6 6 6"),
    CHEVRON_DOWN("m6 9 6 6 6-6"),
    SEARCH("M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0M20 20l-3.5-3.5"),
    EDIT("M4 20h4L19 9a2.1 2.1 0 0 0-3-3L5 17zM14 7l3 3"),
    TRASH("M4 7h16M10 11v6M14 11v6M6 7l1 13a1 1 0 0 0 1 1h8a1 1 0 0 0 1-1l1-13M9 7V4h6v3"),
    MOON("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"),
    LOCK(
        "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z" +
            "M8 11V8a4 4 0 0 1 8 0v3",
    ),
    GLOBE("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18"),
    FOLDER("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"),
    PLAY("M8 5l11 7-11 7z"),
    STOP("M7.5 6h9a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1-1.5 1.5h-9a1.5 1.5 0 0 1-1.5-1.5v-9a1.5 1.5 0 0 1 1.5-1.5z"),
    PAUSE("M9 5v14M15 5v14"),
    BELL("M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4"),
    PHONE("M9 2h6a3 3 0 0 1 3 3v14a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3V5a3 3 0 0 1 3-3zM11 18h2"),
    DOWNLOAD("M12 4v12M7 11l5 5 5-5M4 16v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3"),
    UPLOAD("M12 16V4M7 9l5-5 5 5M4 16v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3"),
    WARNING("M12 3 2 20h20zM12 10v4M12 17h.01"),
    INFO("M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M12 11v5M12 8h.01"),
    ;

    internal val path: Path by lazy { PathParser().parsePathString(outline).toPath() }
}

@Composable
fun Icon(glyph: Glyph, modifier: Modifier = Modifier, tint: Color = palette.ink, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / ICON_GRID, pivot = Offset.Zero) {
            drawPath(glyph.path, tint, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
