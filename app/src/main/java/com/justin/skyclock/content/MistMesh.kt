package com.justin.skyclock.content

import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap

/** One indexed triangle batch per wisp texture. All mesh storage is reused. */
internal class MistMesh(images: Array<ImageBitmap>, count: Int) {
    private val batches = Array(images.size) { index ->
        Batch(images[index], (count + images.lastIndex - index) / images.size)
    }

    fun draw(canvas: Canvas, field: Drift, alpha: Float) {
        batches.forEachIndexed { index, batch ->
            batch.draw(canvas, field, index, batches.size, alpha)
        }
    }

    private class Batch(image: ImageBitmap, count: Int) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        private val xy = FloatArray(count * 8)
        private val uv = FloatArray(count * 8)
        private val colors = IntArray(count * 4)
        private val indices = ShortArray(count * 6)
        init {
            val w = image.width.toFloat()
            val h = image.height.toFloat()
            val corners = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val order = intArrayOf(0, 1, 2, 0, 2, 3)
            repeat(count) { i ->
                corners.copyInto(uv, i * 8)
                repeat(6) { j -> indices[i * 6 + j] = (i * 4 + order[j]).toShort() }
            }
        }
        fun draw(canvas: Canvas, field: Drift, first: Int, stride: Int, alpha: Float) {
            var p = 0
            var c = 0
            for (i in first until field.count step stride) {
                val x = field.xy[i * 2]
                val y = field.xy[i * 2 + 1]
                val r = field.diameter[i] * .5f
                val h = r * .78f
                xy[p++] = x - r; xy[p++] = y - h
                xy[p++] = x + r; xy[p++] = y - h
                xy[p++] = x + r; xy[p++] = y + h
                xy[p++] = x - r; xy[p++] = y + h
                val tint = ((alpha * field.opacity[i] * 255f + .5f).toInt() shl 24) or 0xD3E3F1
                repeat(4) { colors[c++] = tint }
            }
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, xy.size, xy, 0, uv, 0,
                colors, 0, indices, 0, indices.size, paint)
        }
    }
}
