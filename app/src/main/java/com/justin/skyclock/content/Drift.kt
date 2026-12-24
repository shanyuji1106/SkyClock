package com.justin.skyclock.content

import kotlin.math.cos
import kotlin.math.sin

internal fun ramp(from: Float, to: Float, t: Float): Float {
    val u = ((t - from) / (to - from)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

// A particle keeps its identity when moving between two contours. Points sharing a
// stretch of the old stroke experience the same wind, with a smaller local eddy.
internal class Drift(
    private val compact: Boolean,
    seed: Int,
    source: FloatArray,
    target: FloatArray
) {
    private var state = seed
    private fun next(): Float {
        state = state * 1664525 + 1013904223
        return (state ushr 8) / 16777216f
    }

    val count = CLOUD_COUNT
    private val start = FloatArray(count * 2)
    private val end = FloatArray(count * 2)
    private val scatter = FloatArray(count * 2)
    private val delay = FloatArray(count)
    private val depth = FloatArray(count)
    val xy = FloatArray(count * 2)
    // Per-particle travel vectors and eddies have no quantized coordinates.
    private val shear = FloatArray(count)
    val diameter = FloatArray(count)
    val opacity = FloatArray(count)

    init {
        require(source.size == target.size && source.size > 1)
        val samples = source.size / 2
        val wind = next() * 6.28f
        repeat(count) { i ->
            val k = 2 * i
            val u = (i + next()) / count
            val a = 2 * (u * samples).toInt().coerceAtMost(samples - 1)
            // Offset the correspondence slightly so two loops don't collapse to a point.
            val b = 2 * (((u + .07f * sin(6.28f * u)) * samples).toInt().coerceIn(0, samples - 1))
            val z = next()
            depth[i] = z
            delay[i] = next() * .14f + .035f * sin(u * 19f + wind)
            start[k] = source[a]
            start[k + 1] = source[a + 1]
            end[k] = target[b]
            end[k + 1] = target[b + 1]
            shear[i] = 12f * sin(wind + 9f * u) + 4f * (z - .5f)
            val cx = (source[a] + target[b]) * .5f
            val cy = (source[a + 1] + target[b + 1]) * .5f
            val wave = 16f * u + wind
            scatter[k] = 120f + .73f * (cx - 120f) + 16f + 32f * cos(wave) + 36f * (next() - .5f)
            scatter[k + 1] = 165f + .79f * (cy - 180f) + 31f * sin(wave) + 47f * (next() - .5f)
        }
    }

    // Arrays are reused across frames. All coordinates are local to one number.
    fun sample(progress: Float) {
        repeat(count) { i -> cloud(i, 2 * i, progress) }
    }

    // One continuous streamline. A smooth displacement envelope replaces
    // the old two legs which both decelerated at the scatter point.
    private fun cloud(i: Int, k: Int, progress: Float) {
        val t = progress + 4f * progress * (1f - progress) * (.07f - delay[i])
        val u = t * t * (3f - 2f * t)
        val span = 4f * u * (1f - u)
        val air = span * if (compact) .48f else 1f
        val wind = (2f * u - 1f) * air
        val z = depth[i]
        val dx = scatter[k] - .5f * (start[k] + end[k])
        val dy = scatter[k + 1] - .5f * (start[k + 1] + end[k + 1])
        xy[k] = start[k] + (end[k] - start[k]) * u + dx * air + (26f + 29f * z) * wind
        xy[k + 1] = start[k + 1] + (end[k + 1] - start[k + 1]) * u + dy * air + shear[i] * wind
        diameter[i] = (16f + 13f * z) * (1f + 1.75f * air)
        opacity[i] = (.46f + .19f * z) * (1f - .665f * air)
    }
}

internal const val CLOUD_COUNT = 168
internal const val SAMPLE_COUNT = 640
internal const val CLOCK_CHANGE_MS = 1920
internal const val TIMER_CHANGE_MS = 420
internal const val INTRO_MS = 2040

internal class SkyPhase(val arrival: Boolean, val countdown: Boolean) {
    val duration = when {
        countdown -> TIMER_CHANGE_MS
        arrival -> INTRO_MS
        else -> CLOCK_CHANGE_MS
    }
    fun oldAlpha(t: Float) = if (arrival) 0f else 1f - ramp(.02f, .32f, t)
    fun newAlpha(t: Float) = ramp(if (arrival) .58f else .68f, 1f, t)
    fun particleAlpha(t: Float) = 1f - oldAlpha(t) - newAlpha(t)
}
