package io.github.leonardroepcke.fallow.ui.kit

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val iconCache = LruCache<String, ImageBitmap>(200)

private fun loadIcon(context: Context, packageName: String, pixels: Int): ImageBitmap? = runCatching {
    context.packageManager.getApplicationIcon(packageName).toBitmap(pixels, pixels).asImageBitmap()
}.getOrNull()

@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val key = "$packageName@$pixels"
    val icon by produceState(iconCache.get(key), key) {
        value = iconCache.get(key) ?: withContext(Dispatchers.IO) { loadIcon(context, packageName, pixels) }
            ?.also { iconCache.put(key, it) }
    }
    val shape = RoundedCornerShape(Radius.sm)
    val bitmap = icon
    Box(modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap, null, Modifier.size(size).clip(shape))
        } else {
            Box(
                Modifier.size(size).background(palette.surfaceMuted, shape).border(1.dp, palette.line, shape),
                contentAlignment = Alignment.Center,
            ) {
                val letter = packageName.substringAfterLast('.').take(1).uppercase()
                Text(letter, style = Type.sm.copy(fontWeight = FontWeight.SemiBold), color = palette.muted)
            }
        }
    }
}
