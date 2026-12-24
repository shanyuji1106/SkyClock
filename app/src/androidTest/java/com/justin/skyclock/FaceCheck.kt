package com.justin.skyclock

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.justin.skyclock.content.*
import java.io.File

/** Exercise the same drawing code as the clock without collecting the rest of the user's space. */
class FaceCheck : Instrumentation() {
    private var checkToolbar: String? = null

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        checkToolbar = arguments?.getString("toolbar")
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            if (checkToolbar != null) {
                readToolbar(result, showFacePicker = checkToolbar == "faces")
                finish(Activity.RESULT_OK, result)
                return
            }
            val width = 1800
            val height = 680
            for (face in Face.entries) {
                val sky = face == Face.CLOUD
                val glass = face == Face.GLASS
                fun load(id: Int) = BitmapFactory.decodeResource(targetContext.resources, id).asImageBitmap()
                val wisps = arrayOf(load(R.drawable.wisp_0), load(R.drawable.wisp_1), load(R.drawable.wisp_2))
                val mist = MistMesh(wisps, CLOUD_COUNT)
                val flow = if (sky) CloudMesh() else null
                val near = if (sky) SkyDepth(anchors, wisps) else null
                if (!sky) {
                    val meshes = readModels(targetContext.assets, face)
                    check(meshes.size == if (glass) 22 else 11)
                    for (mesh in meshes) {
                        val n = mesh.positions.size
                        check(mesh.normals?.size == n)
                        check(if (glass) mesh.colors == null else mesh.colors?.size == n)
                        check(mesh.triangleIndices.all { it in 0 until n })
                    }
                    result.putInt(face.name + "_meshes", meshes.size)
                }
                val dot = load(R.drawable.lens_dot)
                var last: SkyFrame? = null
                val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val scope = CanvasDrawScope()
                for (sample in listOf("01:23", "45:67", "89:00", "10:48")) {
                    val frame = if (sky || glass) SkyFrame(sample, Array(5) { i ->
                        face.textureIndex(sample[i])?.let { loadGlyph(targetContext.resources, face, it) }
                    }) else null
                    val change = if (sky) SkyTransition(last, checkNotNull(frame), false) else null
                    if (face == Face.CLOUD && sample == "45:67") {
                        // Four simultaneous changes at the maximum 2x-density canvas.
                        // Measures CPU display-list recording, not compositor FPS.
                        val node = android.graphics.RenderNode("clock-bench")
                        node.setPosition(0, 0, 5400, 2040)
                        val times = LongArray(180)
                        for (j in -16 until times.size) {
                            val start = System.nanoTime()
                            val canvas = node.beginRecording()
                            try {
                                scope.draw(Density(2f), LayoutDirection.Ltr, Canvas(canvas), Size(5400f, 2040f)) {
                                    val progress = if (j < 0) .5f else j / 179f
                                    drawSky(checkNotNull(frame), mist, checkNotNull(flow), j / 90.0, change, progress)
                                    checkNotNull(near).draw(this, frame, change, progress)
                                }
                            } finally {
                                node.endRecording()
                            }
                            if (j >= 0) times[j] = System.nanoTime() - start
                        }
                        node.discardDisplayList()
                        times.sort()
                        result.putLong("record_p95_us", times[170] / 1000L)
                        result.putLong("record_max_us", times.last() / 1000L)
                    }
                    for (fraction in listOf(.25f, .52f, .83f, 1f)) {
                        image.eraseColor(0)
                        scope.draw(Density(1f), LayoutDirection.Ltr, Canvas(image.asImageBitmap()),
                            Size(width.toFloat(), height.toFloat())) {
                            if (glass) drawGlass(checkNotNull(frame), dot, fraction)
                            else if (frame != null) {
                                drawSky(frame, mist, checkNotNull(flow), fraction * 2.0, change, fraction)
                                checkNotNull(near).draw(this, frame, change, fraction)
                            }
                            else drawClock(face, sample)
                        }
                        if (face == Face.CLOUD && last != null && fraction == .52f) {
                            val pixel = IntArray(width * height)
                            image.getPixels(pixel, 0, width, 0, 0, width, height)
                            val ink = pixel.count { it ushr 24 > 12 }
                            check(ink > 10000) { "Cloud batch produced only $ink pixels" }
                            if (sample == "45:67") File(targetContext.cacheDir, "transition.png").outputStream().use {
                                image.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                        }
                        if (sky && (last != null || fraction >= .5f)) {
                            // Two dense cloud centres, soft edges, clear gap.
                            val mid = width / 2
                            for (cy in listOf(height / 2 - 84, height / 2 + 84)) {
                                val opacity = (mid - 38..mid + 38).map { x -> image.getPixel(x, cy) ushr 24 }
                                check(opacity.max() > 145 && opacity.count { it in 20..140 } >= 6) {
                                    "Missing cloud or soft edge at $cy during $sample at $fraction"
                                }
                            }
                            check(image.getPixel(mid, height / 2) ushr 24 == 0)
                        }
                    }
                    last = frame
                    val pixels = IntArray(width * height)
                    image.getPixels(pixels, 0, width, 0, 0, width, height)
                    if (sky && sample == "10:48") {
                        // Same reading with four more seconds of wind. Each digit
                        // and both halves of the colon should move independently.
                        val later = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        scope.draw(Density(1f), LayoutDirection.Ltr, Canvas(later.asImageBitmap()),
                            Size(width.toFloat(), height.toFloat())) {
                            drawSky(checkNotNull(frame), mist, checkNotNull(flow), 6.0)
                            checkNotNull(near).draw(this, frame, null, 1f)
                        }
                        val after = IntArray(width * height)
                        later.getPixels(after, 0, width, 0, 0, width, height)
                        later.recycle()
                        fun checkFlow(name: String, x: Int, y: Int, w: Int, h: Int) {
                            var edge = 0
                            var moved = 0
                            var core = 0
                            var retained = 0
                            var mass = 0L
                            var difference = 0L
                            for (row in y until y+h) for (column in x until x+w) {
                                val p = row*width + column
                                val a = pixels[p] ushr 24
                                val b = after[p] ushr 24
                                // Measure motion where the translucent strands
                                // live, separately from the dense silhouette.
                                if (maxOf(a,b) >= 165) {
                                    core++
                                    if (minOf(a,b) >= 165) retained++
                                }
                                if (maxOf(a,b) in 8..110) {
                                    edge++
                                    if (kotlin.math.abs(b-a) > 5) moved++
                                }
                                difference += b-a
                                mass += a
                            }
                            val overlap = retained.toDouble() / core
                            val active = moved.toDouble() / edge
                            result.putString("flow_" + name, "core=$overlap edge=$active")
                            check(overlap >= .99 && active >= .15 && kotlin.math.abs(difference) < .05 * mass) {
                                "Unexpected change $name, overlap=$overlap active=$active mass=$mass delta=$difference"
                            }
                        }
                        for (x in listOf(238, 626, 1174, 1562)) checkFlow("digit$x", x-192, 0, 384, height)
                        checkFlow("top", 846, 210, 108, 92)
                        checkFlow("bottom", 846, 378, 108, 92)
                    }
                    for (slot in listOf(0, 1, 3, 4)) {
                        val c = listOf(205, 615, 900, 1185, 1595)[slot]
                        check((0 until height).any { y ->
                            (c - 138..c + 138).any { x -> (pixels[y * width + x] ushr 24) > 145 }
                        }) { "Missing $face digit $slot of $sample" }
                    }
                    check((0 until width).all { pixels[it] == 0 && pixels[pixels.size - 1 - it] == 0 })
                }
                File(targetContext.cacheDir, "${face.name}.png").outputStream().use {
                    check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                result.putString(face.name, "OK")
            }
            finish(Activity.RESULT_OK, result)
        } catch (e: Throwable) {
            result.putString("failure", e.stackTraceToString())
            finish(Activity.RESULT_CANCELED, result)
        }
    }
}
