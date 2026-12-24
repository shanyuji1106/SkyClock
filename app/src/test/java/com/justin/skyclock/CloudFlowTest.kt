package com.justin.skyclock

import com.justin.skyclock.content.CloudFlow
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class CloudFlowTest {
    @Test fun repeatedAnimationFramesReuseTheSameWindWithoutChangingAnyVertex() {
        for (slot in 0..4) {
            val flow = CloudFlow(slot)
            val reference = CloudFlow(slot)
            var evaluations = 0
            repeat(90) { frame ->
                val t = (frame / 3) / 30.0
                if (flow.sample(t)) evaluations++
                reference.sample(-1.0)
                reference.sample(t)
                assertArrayEquals(reference.xy, flow.xy, 0f)
            }
            assertEquals(30, evaluations)
        }
    }

    @Test fun strandsTravelWithoutFoldingOrMovingTheColonCentres() {
        for (slot in 0..4) {
            val flow = CloudFlow(slot)
            val stride = 2 * (flow.columns + 1)
            val points = flow.xy
            var maxTravel = 0f
            for (step in 0..180) {
                flow.sample(step / 3.0)
                for (i in points.indices step 2) {
                    val x = (i % stride / 2) * flow.width.toFloat() / flow.columns
                    val y = (i / stride) * flow.height.toFloat() / flow.rows
                    val distance = hypot(points[i] - x, points[i+1] - y)
                    maxTravel = maxOf(distance, maxTravel)
                    if (x == 0f || y == 0f || x == flow.width.toFloat() || y == flow.height.toFloat()) {
                        assertEquals(0f, distance, .001f)
                    }
                    if (slot == 2 && x == 48f && abs(abs(y-107f)-67f) < 2f) {
                        assertEquals(0f, distance, .001f)
                    }
                    if (i % stride != 0) assertTrue(points[i] > points[i-2])
                    if (i >= stride) assertTrue(points[i+1] > points[i+1-stride])
                    if (i % stride != 0 && i >= stride) {
                        val tl = i - stride - 2
                        val tr = i - stride
                        val bl = i - 2
                        assertTrue(area(points, tl, tr, bl) > 0)
                        assertTrue(area(points, bl, tr, i) > 0)
                    }
                }
            }
            val range = if (slot == 2) 2.8f..4.2f else 5.5f..8.1f
            assertTrue("slot $slot travel $maxTravel", maxTravel in range)
        }
    }

    private fun area(xy: FloatArray, a: Int, b: Int, c: Int) =
        (xy[b] - xy[a]) * (xy[c+1] - xy[a+1]) - (xy[c] - xy[a]) * (xy[b+1] - xy[a+1])

    @Test fun motionIsContinuousEvenAfterALongSession() {
        val flow = CloudFlow(3)
        for (t in listOf(0.0, 10.89, 15.09, 21.69, 86400.0)) {
            flow.sample(t)
            val before = flow.xy.copyOf()
            flow.sample(t + 1.0 / 24)
            val step = before.indices.maxOf { abs(flow.xy[it] - before[it]) }
            assertTrue(step in .025f.. .11f)
            flow.sample(t)
            assertArrayEquals(before, flow.xy, 0f)
        }
    }
}
