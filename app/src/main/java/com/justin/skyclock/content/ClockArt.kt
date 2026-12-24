package com.justin.skyclock.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

// Monoline figures share a 240 × 360 cap grid. All caps and joins are round.
private val outlines by lazy {
    listOf(
        "M120 0 C45 0 0 52 0 130 V230 C0 308 45 360 120 360 S240 308 240 230 V130 C240 52 195 0 120 0 Z",
        "M36 78 L136 0 V360 M50 360 H222",
        "M4 92 C24 -41 236 -24 236 93 C236 158 202 184 158 220 L0 360 H240",
        "M4 67 C40 -30 226 -24 226 86 C226 146 182 174 112 174 C183 174 240 196 240 263 C240 381 42 394 0 294",
        "M194 360 V0 L0 248 H245",
        "M224 0 H32 L10 174 C90 105 240 126 240 249 C240 373 71 394 0 315",
        "M215 26 C110 -45 0 25 0 179 V248 C0 398 240 398 240 248 C240 99 0 99 0 248",
        "M0 0 H240 L68 360",
        "M120 169 C-16 169 -16 0 120 0 C256 0 256 169 120 169 C-40 169 -40 360 120 360 C280 360 280 169 120 169 Z",
        "M25 334 C130 405 240 335 240 181 V112 C240 -38 0 -38 0 112 C0 261 240 261 240 112"
    ).map { PathParser().parsePathString(it).toPath() }
}

@Composable
fun ClockArt(face: Face, value: String, modifier: Modifier, countdown: Boolean, controlsVisible: Boolean) {
    val surface = modifier.semantics { contentDescription = value }
    when (face) {
        Face.ICE, Face.SUNSET, Face.GLASS -> SculptedFace(face, value, surface)
        Face.CLOUD -> {
            val current = rememberReading(face, value) ?: return
            Skywriting(current, countdown, surface, controlsVisible)
        }
    }
}

internal fun DrawScope.drawClock(face: Face, value: String) {
    val step = 359f
    val inner = 248f
    val scale = minOf(size.width / (2 * inner + 3 * step), size.height / 480f)
    translate(center.x, center.y) {
        scale(scale, scale, Offset.Zero) {
            val positions = floatArrayOf(-inner - step, -inner, 0f, inner, inner + step)
            value.forEachIndexed { i, ch ->
                val x = positions[i]
                if (ch == ':') {
                    separator(face, -79f)
                    separator(face, 79f)
                } else {
                    val digit = ch.digitToInt()
                    translate(x - 120f, -180f) { strokeNumber(outlines[digit], face) }
                }
            }
        }
    }
}

private fun DrawScope.strokeNumber(path: Path, face: Face) {
    val ice = face == Face.ICE
    fun line(thickness: Float) = Stroke(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val rim = if (ice) Color(0xFF15517B) else Color(0xFF713F3F)
    val colors = if (ice) listOf(Color.White, Color(0xFFE2FCFF), Color(0xFF8FDDFC))
        else listOf(Color(0xFFFFEDB4), Color(0xFFFFBC88), Color(0xFFFF8867))
    val width = if (ice) 68f else 46f
    translate(top = 6f) { drawPath(path, rim.copy(alpha = .46f), style = line(width + 10f)) }
    drawPath(path, rim, style = line(width + 4f))
    drawPath(path, Brush.verticalGradient(colors, 0f, 360f), style = line(width))
    if (!ice) {
        drawPath(path, Color(0xFF864539), style = line(12f))
        drawPath(path, Color(0xFFFFDEAB), style = line(3f))
    }
}

private fun DrawScope.separator(face: Face, y: Float) {
    val p = Offset(0f, y)
    val colors = when (face) {
        Face.ICE -> listOf(Color.White, Color(0xFFE1FAFF), Color(0xFF96DEFF))
        else -> listOf(Color(0xFFFFF4C4), Color(0xFFFFC883), Color(0xFFFA825A))
    }
    drawCircle(Color(0x66214465), 36f, p + Offset(0f, 3f))
    drawCircle(Brush.radialGradient(colors, p - Offset(12f, 15f), 49f), 35f, p)
}

