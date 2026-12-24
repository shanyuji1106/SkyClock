package com.justin.skyclock.content

import android.content.res.AssetManager
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import java.io.DataInputStream
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

private const val TAG = "SkyClockOptics"

/** Shared-space prototype. The renderer supplies the per-eye view and system IBL.
 * No pose tracking, scene capture or timed highlight animation is involved. */
@Composable
internal fun GlassFace(current: SkyFrame, modifier: Modifier) {
    var failed by remember { mutableStateOf(false) }
    if (failed) {
        FlatGlassFace(current, modifier)
        return
    }

    val assets = LocalContext.current.assets
    val scene = remember { GlassScene() }
    val reading by rememberUpdatedState(current.value)
    var size by remember { mutableStateOf(IntSize.Zero) }
    DisposableEffect(scene) { onDispose { scene.dispose() } }
    // Keep the caller's Compose click/semantics modifier. The glyphs are visual
    // only and have no collision or gesture components of their own.
    SpatialView(
        modifier = modifier.onSizeChanged { size = it },
        initial = { content, _ ->
            try {
                scene.load(assets)
                scene.attach(content, reading)
                if (size != IntSize.Zero) scene.display(content, reading, size)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.e(TAG, "Could not prepare 3D dial, using 2D dial", e)
                failed = true
            }
        },
        update = { content, _ ->
            if (!failed && size != IntSize.Zero) {
                try {
                    scene.display(content, reading, size)
                } catch (e: Exception) {
                    Log.e(TAG, "Could not display 3D dial, using 2D dial", e)
                    failed = true
                }
            }
        },
    )
}

// mesh.mjs writes ten digits followed by both colon dots in one mesh.
// Coordinates are metres in SpatialView axes with the pivot at the cell centre.
private fun readModels(assets: AssetManager): List<MeshModel> =
    DataInputStream(assets.open("optics.bin").buffered()).use { input ->
        fun vector() = Vector3(input.readFloat(), input.readFloat(), input.readFloat())
        List(11) {
            val vertices = input.readInt()
            val indices = input.readInt()
            require(vertices in 3..65535 && indices in 3..(vertices * 9) && indices % 3 == 0)
            val positions = List(vertices) { vector() }
            val normals = List(vertices) { vector() }
            val triangles = List(indices) { input.readInt() }
            MeshModel(positions = positions, triangleIndices = triangles, normals = normals)
        }
    }

private class GlassScene {
    private val placementOwner = Entity()
    private val fittedSceneRoot = Entity()
    private val meshes = ArrayList<MeshResource>(11)
    private val models = ArrayList<ModelComponent>(5)
    private var glass: PhysicallyBasedMaterial? = null
    private var previous = ""
    private var sizeKey = IntSize.Zero
    private var disposed = false

    init {
        placementOwner.addChild(fittedSceneRoot)
    }

    suspend fun load(assets: AssetManager) {
        val data = withContext(Dispatchers.IO) { readModels(assets) }
        if (disposed) return
        // A mesh can temporarily have zero users after the clock ticks. Keep
        // explicit ownership until this dial leaves composition.
        for ((i, model) in data.withIndex()) {
            if (disposed) return
            val mesh = MeshResource.createWithMeshModel(model = model, name = "sky-lens-$i")
            meshes.add(mesh)
            mesh.toGlobal()
            yield()
        }
    }

    fun attach(content: SpatialViewContent, value: String) {
        if (disposed) return
        val material = PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT)
        glass = material
        material.apply {
            toGlobal()
            setBaseColor(Color4(.73f, .86f, .97f, 1f))
            setMetallic(0f)
            setRoughness(.14f)
            setOpacity(.32f)
            setCullingMode(MaterialCullingMode.BACK)
            setSpecularAntiAliasingVariance(.08f)
        }
        for (i in slots.indices) {
            val glyph = ModelEntity(meshFor(value[i]), material)
            fittedSceneRoot.addChild(glyph)
            checkNotNull(glyph.components.get<TransformComponent>())
                .setPosition(Vector3(slots[i] / 1000f, 0f, 0f))
            models.add(checkNotNull(glyph.components.get<ModelComponent>()))
        }
        previous = value
        content.addEntity(placementOwner)
    }

    private fun meshFor(c: Char) = meshes[if (c == ':') 10 else c.digitToInt()]

    fun display(content: SpatialViewContent, value: String, size: IntSize) {
        if (disposed || models.size != slots.size) return
        if (value != previous) {
            for (i in models.indices) {
                if (value[i] != previous[i]) models[i].mesh = meshFor(value[i])
            }
            previous = value
        }
        if (size == sizeKey) return
        val corner = content.convertPosition(
            Vector3.ZERO, ViewCoordinateSpace.Local, content.localSpatialCoordinateSpace,
        )
        val x = abs(corner.x)
        val y = abs(corner.y)
        val z = abs(corner.z)
        // Match the 1430 × 456 design grid for every reading, including narrow
        // digits. The generator constrains depth to ±15 mm before the fit.
        val fit = minOf(x / .715f, y / .228f, z / .016f)
        check(fit.isFinite() && fit > 0f) { "Invalid SpatialView extent $corner" }
        // A planar window has 640 dp of depth. Centering a 3D scene in that
        // entire volume shifts the face toward the viewer and away from its
        // Compose hit target. Keep the rear shell just ahead of the UI plane.
        val offset = -z + fit * .016f
        checkNotNull(fittedSceneRoot.components.get<TransformComponent>()).apply {
            setScaleVector(Vector3(fit, fit, fit))
            setPosition(Vector3(0f, 0f, offset))
        }
        val bounds = fittedSceneRoot.getVisualBounds(relativeTo = placementOwner, recursive = true)
        if (!bounds.isEmpty()) {
            val c = bounds.center
            val r = bounds.halfExtent
            val epsilon = .0001f
            check(abs(c.x) + r.x <= x + epsilon && abs(c.y) + r.y <= y + epsilon &&
                abs(c.z) + r.z <= z + epsilon) { "Dial outside SpatialView $bounds" }
        }
        Log.i(TAG, "3D dial view=$corner scale=$fit bounds=$bounds")
        sizeKey = size
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        placementOwner.destroy(true)
        models.clear()
        meshes.forEach { it.close() }
        meshes.clear()
        glass?.close()
        glass = null
    }
}
