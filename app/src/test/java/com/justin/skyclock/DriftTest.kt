package com.justin.skyclock

import com.justin.skyclock.content.*
import org.junit.Assert.*
import org.junit.Test

class DriftTest {
    @Test fun cloudMotionCarriesThroughTheMidpoint() {
        // Use widely separated strokes so a pause or reversal at the handoff
        // between dispersal and reassembly is easy to detect.
        val from = FloatArray(2 * SAMPLE_COUNT) { if (it % 2 == 0) 10f else 180f }
        val to = FloatArray(2 * SAMPLE_COUNT) { if (it % 2 == 0) 230f else 180f }
        for (compact in listOf(false, true)) {
            val field = Drift(compact, 911, from, to)
            val dt = 1000f / (90 * SkyPhase(false, compact).duration)
            fun positions(t: Float): FloatArray {
                field.sample(t)
                return field.xy.copyOf()
            }
            val before = positions(.5f - dt)
            val middle = positions(.5f)
            val after = positions(.5f + dt)
            for (i in middle.indices step 2) {
                val incoming = middle[i] - before[i]
                val outgoing = after[i] - middle[i]
                assertTrue(incoming > 100f * dt)
                assertEquals(incoming, outgoing, .20f * incoming)
            }
        }
    }

    @Test fun dissolvesBeforeReforming() {
        val clock = SkyPhase(false, false)
        assertEquals(1f, clock.oldAlpha(0f))
        assertEquals(0f, clock.oldAlpha(.5f))
        assertEquals(1f, clock.particleAlpha(.5f))
        assertEquals(0f, clock.newAlpha(.5f))
        assertEquals(1f, clock.newAlpha(1f))
        assertEquals(0f, clock.particleAlpha(1f))
        assertEquals(0f, SkyPhase(true, false).oldAlpha(0f))
        assertTrue(SkyPhase(false, true).duration < 500)
        for (i in 0..100) {
            val t = i / 100f
            assertTrue(clock.oldAlpha(t) + clock.newAlpha(t) + clock.particleAlpha(t) >= .95f)
            assertTrue(clock.oldAlpha(t) * clock.newAlpha(t) == 0f)
        }
    }

    @Test fun particlesKeepTheirOwnLocalPaths() {
        val p = FloatArray(2 * SAMPLE_COUNT) { if (it % 2 == 0) 10f else 20f }
        val q = FloatArray(2 * SAMPLE_COUNT) { if (it % 2 == 0) 225f else 340f }
        for (compact in listOf(true, false)) {
            val field = Drift(compact, 911, p, q)
            field.sample(0f)
            assertEquals(10f, field.xy[0], 1f)
            field.sample(.5f)
            assertTrue(field.xy.toSet().size > field.count)
            for (step in 0..100) {
                field.sample(step / 100f)
                assertTrue(field.xy.all { it.isFinite() })
                assertTrue(field.opacity.all { it in 0f..1f })
            }
            field.sample(1f)
            for (i in 0 until field.count) {
                assertEquals(225f, field.xy[i * 2], 1f)
                assertEquals(340f, field.xy[i * 2 + 1], 1f)
            }
        }
    }
}
