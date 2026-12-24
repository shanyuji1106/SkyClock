package com.justin.skyclock.content

import android.graphics.BitmapFactory
import android.content.res.Resources
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalResources
import com.justin.skyclock.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val vaporResources = intArrayOf(
    R.drawable.vapor_0, R.drawable.vapor_1, R.drawable.vapor_2, R.drawable.vapor_3,
    R.drawable.vapor_4, R.drawable.vapor_5, R.drawable.vapor_6, R.drawable.vapor_7,
    R.drawable.vapor_8, R.drawable.vapor_9, R.drawable.vapor_colon
)
private val filamentResources = intArrayOf(
    R.drawable.filament_0, R.drawable.filament_1, R.drawable.filament_2, R.drawable.filament_3,
    R.drawable.filament_4, R.drawable.filament_5, R.drawable.filament_6, R.drawable.filament_7,
    R.drawable.filament_8, R.drawable.filament_9, R.drawable.filament_colon
)

// The cloud colon is one texture. The glass fallback has its own paired lenses.
internal fun Face.textureIndex(symbol: Char): Int? =
    if (this == Face.CLOUD && symbol == ':') vaporResources.lastIndex else symbol.digitToIntOrNull()

private val lensResources = intArrayOf(
    R.drawable.lens_0, R.drawable.lens_1, R.drawable.lens_2, R.drawable.lens_3,
    R.drawable.lens_4, R.drawable.lens_5, R.drawable.lens_6, R.drawable.lens_7,
    R.drawable.lens_8, R.drawable.lens_9
)

internal class SkyGlyph(val body: ImageBitmap, val filaments: ImageBitmap? = null)
internal class SkyFrame(val value: String, val images: Array<SkyGlyph?>)

internal fun loadGlyph(resources: Resources, face: Face, index: Int): SkyGlyph {
    fun load(id: Int): ImageBitmap {
        val bitmap = BitmapFactory.decodeResource(resources, id)
        bitmap.prepareToDraw()
        return bitmap.asImageBitmap()
    }
    return when (face) {
        Face.CLOUD -> SkyGlyph(load(vaporResources[index]), load(filamentResources[index]))
        Face.GLASS -> SkyGlyph(load(lensResources[index]))
        else -> error("Expected a textured clock")
    }
}

// Only the active face is retained. Warm all ten digits, so a seconds countdown
// never pushes the next number out of a six-element cache.
@Composable
internal fun rememberReading(face: Face, reading: String): SkyFrame? {
    val resources = LocalResources.current
    var deck by remember(resources, face) { mutableStateOf<Array<SkyGlyph?>?>(null) }
    val initial = remember(resources, face) { reading }
    LaunchedEffect(resources, face) {
        val images = arrayOfNulls<SkyGlyph>(if (face == Face.CLOUD) vaporResources.size else lensResources.size)
        val priority = initial.mapNotNull { face.textureIndex(it) }.distinct()
        withContext(Dispatchers.Default) {
            if (face != Face.GLASS) warmRoutes()
            for (index in priority + (images.indices - priority.toSet())) {
                ensureActive()
                images[index] = loadGlyph(resources, face, index)
                // Publish an immutable snapshot as soon as the current time is ready.
                if (index == priority.last()) deck = images.copyOf()
            }
        }
        deck = images
    }
    val assets = deck ?: return null
    val ready = reading.all { it == ':' || assets[it.digitToInt()] != null }
    // Don't restart an animation when the background warming pass completes.
    val visible = if (ready) reading else initial
    return remember(face, resources, visible) {
        SkyFrame(visible, Array(5) { slot -> face.textureIndex(visible[slot])?.let { assets[it] } })
    }
}
