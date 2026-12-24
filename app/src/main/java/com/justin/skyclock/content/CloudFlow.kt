package com.justin.skyclock.content

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Only the translucent filaments travel on this grid. The body is drawn
 * separately at its original coordinates, even during a gust. */
internal class CloudFlow(slot: Int) {
    private val colon = slot == 2
    val width = if (colon) 96 else 336
    val height = if (colon) 214 else 456
    val columns = if (colon) 16 else 28
    val rows = if (colon) 36 else 38
    val xy = FloatArray(2 * (columns + 1) * (rows + 1))
    private val base = FloatArray(xy.size)
    private val waves = FloatArray(xy.size * 3)
    private var sampledAt = Double.NaN

    init {
        for (row in 0..rows) for (col in 0..columns) {
            val i = (row * (columns + 1) + col) * 2
            val x = width * col.toFloat() / columns
            val y = height * row.toFloat() / rows
            base[i] = x
            base[i+1] = y
            // Nothing crosses the outer edge. The two cloudlets have smaller
            // eddies and still centres, with independent motion at their edges.
            if (row == 0 || row == rows || col == 0 || col == columns) continue
            val radius = if (colon) hypot(x - 48f, abs(y - 107f) - 67f) else 0f
            val gain = if (colon) .52f * ramp(3f, 15f, radius) else 1f
            val u = if (colon) 2.8f * x else x + 317f * slot
            val v = if (colon) 2.8f * y else y
            val bend = sin(.023f * u + .031f * v)
            wave(i * 3,      gain, .031f * u + .041f * v + .84f * bend)
            wave(i * 3 + 2,  gain, .056f * u - .070f * v - .69f * bend)
            wave(i * 3 + 4,  gain, .104f * u + .063f * v + 1.2f * bend)
        }
    }

    private fun wave(k: Int, gain: Float, phase: Float) {
        waves[k] = gain * sin(phase)
        waves[k+1] = gain * cos(phase)
    }

    // Evaluate travelling waves by angle addition. Six trig calls per slot,
    // irrespective of resolution. Subpixel offsets never accumulate over time.
    fun sample(seconds: Double): Boolean {
        // During a dissolve, several frames (and both glyphs) share a wind tick.
        if (sampledAt == seconds) return false
        val a = seconds * (2 * PI / 21.7)
        val b = seconds * (2 * PI / 15.1)
        val c = seconds * (2 * PI / 10.9)
        val ca = cos(a).toFloat(); val sa = sin(a).toFloat()
        val cb = cos(b).toFloat(); val sb = sin(b).toFloat()
        val cc = cos(c).toFloat(); val sc = sin(c).toFloat()
        for (i in xy.indices step 2) {
            val k = i * 3
            val breeze = waves[k] * ca - waves[k+1] * sa
            val roll = waves[k+2] * cb - waves[k+3] * sb
            val curl = waves[k+4] * cc - waves[k+5] * sc
            val lift = waves[k+5] * cc + waves[k+4] * sc
            // Give the longest wave the most travel; keep small curls slow.
            xy[i] = base[i] + 3.75f * breeze + 2.05f * roll + 1.05f * curl
            xy[i+1] = base[i+1] + 1.50f * breeze - 1.78f * roll + .87f * lift
        }
        sampledAt = seconds
        return true
    }
}
