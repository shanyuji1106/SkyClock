package com.justin.skyclock.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.justin.skyclock.R

/** A translucent satin body with a sharper second reflection inside the polished edge.
 * Light traverses the face only when it is selected, never on a timer tick. */
@Composable
internal fun FlatGlassFace(current: SkyFrame, modifier: Modifier) {
    val dot = ImageBitmap.imageResource(R.drawable.lens_dot)
    val light = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        light.animateTo(1f, tween(1560, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) { drawGlass(current, dot, light.value) }
}

internal fun DrawScope.drawGlass(frame: SkyFrame, dot: ImageBitmap, light: Float = 1f) {
    val fit = minOf(size.width / 1430f, size.height / 456f)
    translate(center.x, center.y) {
        scale(fit, fit, Offset.Zero) {
            for (i in frame.value.indices) {
                if (i == 2) {
                    for (y in intArrayOf(-68, 68)) {
                        drawImage(dot, dstOffset = IntOffset(-48, y - 48),
                            dstSize = IntSize(96, 96), filterQuality = FilterQuality.High)
                    }
                    continue
                }
                val x = slots[i] - 120f
                translate(x, -180f) {
                    drawImage(checkNotNull(frame.images[i]).body, dstOffset = IntOffset(-48, -48),
                        dstSize = IntSize(336, 456), filterQuality = FilterQuality.High)
                    val u = light * 1880f - 940f - x
                    if (u in -300f..540f) {
                        val p = Offset(u, 180f)
                        val v = Offset(114f, 54f)
                        val ice = Color(0xFFE3F7FF)
                        val reflection = Brush.linearGradient(
                            0f to ice.copy(alpha = 0f), .35f to ice.copy(alpha = .09f),
                            .5f to Color.White.copy(alpha = .25f), .54f to Color.White.copy(alpha = .11f),
                            1f to ice.copy(alpha = 0f), start = p - v, end = p + v
                        )
                        drawPath(routes[frame.value[i].digitToInt()], reflection,
                            style = Stroke(46f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
        }
    }
}
