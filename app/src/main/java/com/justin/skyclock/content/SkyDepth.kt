package com.justin.skyclock.content

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.atan2
import kotlin.random.Random

/** Sparse near plane. Keep the texture atlas, moving particles and separator on the back plane. */
internal class SkyDepth(
    private val anchors: List<FloatArray>,
    private val wisps: Array<ImageBitmap>
) {
    private class Accent(val position: Offset, val angle: Float, val weight: Float)

    private val details = arrayOfNulls<Array<Accent>>(slots.size * 10)
    private val mistTint = ColorFilter.tint(Color(0xFFB5CDDF), BlendMode.SrcIn)

    // Stable per slot and glyph so other digits keep their original wisps.
    private fun detail(slot: Int, digit: Int): Array<Accent> {
        val key = slot * 10 + digit
        details[key]?.let { return it }
        val random = Random(8251 + key * 71)
        val path = anchors[digit]
        val count = if (digit == 1) 2 else 4
        val accents = Array(count) { i ->
            val k = 2 * (((i + .16f + random.nextFloat() * .68f) / count) * SAMPLE_COUNT).toInt()
            val dx = path[k + 2] - path[k - 2]
            val dy = path[k + 3] - path[k - 1]
            val dir = atan2(dy, dx)
            val side = (if ((i + slot) % 2 == 0) -1f else 1f) *
                (8f + random.nextFloat() * 4f)
            val pos = Offset(path[k], path[k + 1]) + Offset(-kotlin.math.sin(dir), kotlin.math.cos(dir)) * side
            Accent(pos, dir * 57.29578f, .66f + .37f * random.nextFloat())
        }
        details[key] = accents
        return accents
    }

    fun draw(scope: DrawScope, frame: SkyFrame, change: SkyTransition?, progress: Float) {
        scope.skyCoordinates {
            for (i in frame.value.indices) {
                if (i == 2) continue
                val old = change?.previous?.value?.get(i)
                val now = frame.value[i]
                translate(slots[i] - 120f, -180f) {
                    if (change == null || progress >= 1f || old == now) {
                        accents(i, now, 1f)
                    } else if (change.phase.arrival) {
                        accents(i, now, ramp(1040f, 1620f, change.penTime(i, progress)))
                    } else {
                        if (old != null) accents(i, old, change.phase.oldAlpha(progress))
                        accents(i, now, change.phase.newAlpha(progress))
                    }
                }
            }
        }
    }

    private fun DrawScope.accents(slot: Int, digit: Char, alpha: Float) {
        if (alpha <= 0f) return
        detail(slot, digit.digitToInt()).forEachIndexed { index, accent ->
            translate(accent.position.x, accent.position.y) {
                scale(accent.weight, accent.weight, Offset.Zero) {
                    rotate(accent.angle, Offset.Zero) {
                        drawImage(wisps[index % wisps.size], dstOffset = IntOffset(-34, -12),
                            dstSize = IntSize(68, 24), alpha = .16f * alpha,
                            colorFilter = mistTint, filterQuality = FilterQuality.Medium)
                    }
                }
            }
        }
    }
}
