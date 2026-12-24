package com.justin.skyclock.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.justin.skyclock.R
import com.pico.spatial.ui.foundation.layout.offset as spatialOffset

private val sweep = CubicBezierEasing(.37f, .04f, .24f, 1f)
internal val routes by lazy { cirrusPaths.map { PathParser().parsePathString(it).toPath() } }
internal val slots = floatArrayOf(-526f, -218f, 0f, 218f, 526f)
internal val anchors by lazy {
    routes.map { route ->
        val measure = PathMeasure().apply { setPath(route, false) }
        FloatArray(2 * SAMPLE_COUNT).also { points ->
            repeat(SAMPLE_COUNT) { i ->
                val p = measure.getPosition(measure.length * i / (SAMPLE_COUNT - 1))
                points[2 * i] = p.x
                points[2 * i + 1] = p.y
            }
        }
    }
}

internal fun warmRoutes() { anchors.size }

internal class SkyTransition(val previous: SkyFrame?, next: SkyFrame, countdown: Boolean) {
    val phase = SkyPhase(previous == null, countdown)
    val drifts = Array(5) { i ->
        val digit = next.value[i].digitToIntOrNull()
        val old = previous?.value?.get(i)?.digitToIntOrNull()
        if (digit == null || old == null || digit == old) null
        else Drift(countdown, 4921 + 37 * i + digit,
            anchors[old], anchors[digit])
    }

    fun penTime(i: Int, t: Float) = t * 2100f - i * 105f
}

// Read this clock only from the drawing pass. Keep the slow drift separate
// from the full-rate intro and digit transitions, including countdown ticks.
@Composable
private fun rememberCloudTime(): LongState {
    val elapsed = remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameNanos { it }
            while (true) {
                val frame = withFrameNanos { it }
                val delta = frame - last
                // 24 Hz at 72 Hz, 30 Hz at 90/120 Hz. Ignore suspended time.
                if (delta >= 30_000_000L) {
                    elapsed.longValue += delta.coerceAtMost(100_000_000L)
                    last = frame
                }
            }
        }
    }
    return elapsed
}

internal class CloudMesh {
    private val fields = Array(5) { CloudFlow(it) }
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

    fun draw(
        scope: DrawScope, slot: Int, image: SkyGlyph, alpha: Float, seconds: Double
    ) {
        if (alpha <= 0f) return
        val field = fields[slot]
        field.sample(seconds)
        paint.alpha = (255f * alpha + .5f).toInt()
        scope.translate(-field.width / 2f, -field.height / 2f) {
            drawContext.canvas.nativeCanvas.drawBitmapMesh(
                checkNotNull(image.filaments).asAndroidBitmap(),
                field.columns, field.rows, field.xy, 0, null, 0, paint
            )
            // The original full-resolution strokes and the two cloud centres
            // never pass through the moving mesh.
            drawImage(image.body, dstSize = IntSize(field.width, field.height),
                alpha = alpha, filterQuality = FilterQuality.High)
        }
    }
}

@Composable
internal fun Skywriting(current: SkyFrame, countdown: Boolean, modifier: Modifier, controlsVisible: Boolean) {
    val wisps = arrayOf(
        ImageBitmap.imageResource(R.drawable.wisp_0),
        ImageBitmap.imageResource(R.drawable.wisp_1),
        ImageBitmap.imageResource(R.drawable.wisp_2)
    )
    val mist = remember { MistMesh(wisps, CLOUD_COUNT) }
    val near = remember { SkyDepth(anchors, wisps) }
    val mesh = remember { CloudMesh() }
    val elapsed = rememberCloudTime()
    // Each new reading owns one finite animation. Opening the toolbar never restarts it.
    var last by remember(countdown) { mutableStateOf<SkyFrame?>(null) }
    val change = remember(current, countdown) {
        if (last == null && countdown) null else SkyTransition(last, current, countdown)
    }
    val progress = remember(change) { Animatable(if (change == null) 1f else 0f) }
    LaunchedEffect(current, countdown) {
        last = current
        if (change != null) progress.animateTo(1f, tween(change.phase.duration, easing = LinearEasing))
    }
    // A transparent spatialOffset surface can still win the pointer ray over
    // the attached toolbar. Flatten only the accents while controls are open.
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            drawSky(current, mist, mesh, elapsed.longValue * 1e-9, change, progress.value)
            if (controlsVisible) near.draw(this, current, change, progress.value)
        }
        if (!controlsVisible) {
            Canvas(Modifier.matchParentSize().spatialOffset(z = 9.dp)) {
                near.draw(this, current, change, progress.value)
            }
        }
    }
}

internal inline fun DrawScope.skyCoordinates(content: DrawScope.() -> Unit) {
    val fit = minOf(size.width / 1430f, size.height / 456f)
    translate(center.x, center.y) { scale(fit, fit, Offset.Zero, content) }
}

internal fun DrawScope.drawSky(
    frame: SkyFrame, mist: MistMesh, mesh: CloudMesh, seconds: Double,
    change: SkyTransition? = null, progress: Float = 1f
) {
    skyCoordinates {
        for (i in frame.value.indices) {
            val image = checkNotNull(frame.images[i])
            if (i == 2) {
                // The dots carry on moving independently of the changing digits.
                val alpha = if (change?.phase?.arrival == true) ramp(.2f, .5f, progress) else 1f
                mesh.draw(this, i, image, alpha, seconds)
                continue
            }
            translate(slots[i], 0f) {
                if (progress >= 1f || change == null || change.previous?.value?.get(i) == frame.value[i]) {
                    mesh.draw(this, i, image, 1f, seconds)
                } else if (change.phase.arrival) {
                    val time = change.penTime(i, progress)
                    mesh.draw(this, i, image, ramp(1040f, 1620f, time), seconds)
                    if (time in 0f..1620f) translate(-120f, -180f) {
                        trace(routes[frame.value[i].digitToInt()], time)
                    }
                } else {
                    val phase = change.phase
                    change.previous?.images?.get(i)?.let {
                        mesh.draw(this, i, it, phase.oldAlpha(progress), seconds)
                    }
                    val alpha = phase.particleAlpha(progress)
                    if (alpha > 0f) translate(-120f, -180f) {
                        val field = checkNotNull(change.drifts[i])
                        field.sample(progress)
                        mist.draw(drawContext.canvas.nativeCanvas, field, alpha)
                    }
                    mesh.draw(this, i, image, phase.newAlpha(progress), seconds)
                }
            }
        }
    }
}

private val pearl = Color(0xFFCBDAE6)

private fun DrawScope.trace(route: Path, time: Float) {
    val measure = PathMeasure().apply { setPath(route, false) }
    val fraction = sweep.transform((time / 1240f).coerceIn(0f, 1f))
    val distance = measure.length * fraction
    val ink = Path()
    if (!measure.getSegment(0f, distance, ink, true)) return
    val alpha = 1f - ramp(1040f, 1620f, time)
    fun line(width: Float, opacity: Float) {
        drawPath(ink, pearl, alpha = opacity * alpha,
            style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    line(18f, .10f)
    line(11f, .24f)
    line(7.5f, .60f)
    if (fraction < 1f) {
        val tip = measure.getPosition(distance)
        val glow = Brush.radialGradient(listOf(pearl, Color.Transparent), tip, 25f)
        drawCircle(glow, 25f, tip, alpha = .32f)
        drawCircle(pearl, 5f, tip, alpha = .65f)
    }
}
