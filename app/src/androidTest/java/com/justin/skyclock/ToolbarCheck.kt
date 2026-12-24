package com.justin.skyclock

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.PixelCopy
import android.view.View
import android.view.inspector.WindowInspector
import com.justin.skyclock.content.BarLayout
import com.justin.skyclock.platform.LaunchActivity
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// Read just the app's attached toolbar buffer. No input or system screen capture.
internal fun Instrumentation.readToolbar(result: Bundle, showFacePicker: Boolean) {
    val output = File(targetContext.cacheDir, "toolbar.png")
    output.delete()
    targetContext.startActivity(Intent(targetContext, LaunchActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("showControls", true)
        .putExtra("showFacePicker", showFacePicker))
    var toolbar: View? = null
    val deadline = SystemClock.elapsedRealtime() + 5_000
    while (toolbar == null && SystemClock.elapsedRealtime() < deadline) {
        SystemClock.sleep(100)
        runOnMainSync {
            val roots = WindowInspector.getGlobalWindowViews()
            result.putString("windows", roots.joinToString { "${it.width}x${it.height}" })
            toolbar = roots.singleOrNull {
                val density = it.resources.displayMetrics.density
                val height = BarLayout.hit + 2 * (BarLayout.inset + BarLayout.margin)
                it.isAttachedToWindow && it.context.packageName == targetContext.packageName &&
                    kotlin.math.abs(it.width - BarLayout.host * density) <= 2 &&
                    kotlin.math.abs(it.height - height * density) <= 2
            }
        }
    }
    val root = checkNotNull(toolbar) { "No attached toolbar" }
    SystemClock.sleep(650)
    val pixels = CompletableFuture<PixelCopy.Result>()
    runOnMainSync {
        PixelCopy.request(PixelCopy.Request.Builder.ofWindow(root).build(), targetContext.mainExecutor) {
            pixels.complete(it)
        }
    }
    val frame = pixels.get(3, TimeUnit.SECONDS)
    val image = if (frame.status == PixelCopy.SUCCESS) {
        result.putString("source", "buffer")
        frame.bitmap
    } else {
        // Some spatial builds do not expose a conventional Android surface.
        result.putString("source", "offscreen view draw (PixelCopy ${frame.status})")
        Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also {
            runOnMainSync { root.draw(Canvas(it)) }
        }
    }
    output.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    result.putString("toolbar", "${image.width}x${image.height}")
}
