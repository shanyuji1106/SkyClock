package com.justin.skyclock.content

import android.content.res.AssetManager
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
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

@Composable
internal fun SculptedFace(face: Face, value: String, modifier: Modifier) = key(face) {
    SculptedDial(face, value, modifier)
}

@Composable
private fun SculptedDial(face: Face, value: String, modifier: Modifier) {
    var failed by remember { mutableStateOf(false) }
    if (failed) {
        if (face == Face.GLASS) {
            val flat = rememberReading(face, value) ?: return
            FlatGlassFace(flat, modifier)
        } else {
            Canvas(modifier) { drawClock(face, value) }
        }
        return
    }
    val assets = LocalContext.current.assets
    val scene = remember { DialScene(face) }
    val reading by rememberUpdatedState(value)
    var size by remember { mutableStateOf(IntSize.Zero) }
    DisposableEffect(scene) { onDispose { scene.dispose() } }

    // Retain the same clickable Compose plane and accessibility description as
    // every other dial. No collisions, input handlers or pose requests in 3D.
    Box(modifier) {
        SpatialView(
            modifier = Modifier.matchParentSize().onSizeChanged { size = it },
            initial = { content, _ ->
                try {
                    scene.load(assets)
                    scene.attach(content, reading)
                    for (attempt in 0..8) {
                        if (size != IntSize.Zero && scene.display(content, reading, size)) break
                        if (attempt == 8) error("No usable spatial extent")
                        withFrameNanos { }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Log.e(TAG, "3D setup failed, using flat dial", e)
                    failed = true
                }
            },
            update = { content, _ ->
                if (!failed && size != IntSize.Zero) {
                    try {
                        scene.display(content, reading, size)
                    } catch (e: Exception) {
                        Log.e(TAG, "3D update failed, using flat dial", e)
                        failed = true
                    }
                }
            }
        )
    }
}

private const val GLYPHS = 11

// Tint the actual mesh. Its profile and the PBR lighting do the rest.
private fun patina(face: Face, p: Vector3, n: Vector3): Color4 {
    val h = (.5f + p.y / .41f).coerceIn(0f, 1f)
    val front = abs(n.z)
    val crown = front * front
    return if (face == Face.ICE) {
        val frost = crown * (.50f + .50f * h)
        Color4(.12f + .73f * frost, .48f + .47f * frost, .78f + .22f * front, 1f)
    } else {
        val glint = .45f * crown + .55f * h
        Color4(.82f + .18f * front, .24f + .47f * glint, .085f + .30f * glint, 1f)
    }
}

private val Face.layerCount get() = if (this == Face.GLASS) 2 else 1

internal fun readModels(assets: AssetManager, face: Face): List<MeshModel> {
    val filename = when (face) {
        Face.ICE -> "ice.bin"
        Face.SUNSET -> "gold.bin"
        Face.GLASS -> "lenses.bin"
        else -> error("Expected a sculpted dial")
    }
    return DataInputStream(assets.open(filename).buffered(65536)).use { input ->
        fun vector() = Vector3(input.readFloat(), input.readFloat(), input.readFloat())
        List(GLYPHS * face.layerCount) {
            val vertices = input.readInt()
            val indices = input.readInt()
            require(vertices in 3..65535 && indices in 3..(vertices * 9) && indices % 3 == 0)
            val positions = List(vertices) { vector() }
            val normals = List(vertices) { vector() }
            val triangles = List(indices) { input.readInt() }
            val colors = if (face == Face.GLASS) null else
                List(vertices) { i -> patina(face, positions[i], normals[i]) }
            MeshModel(positions = positions, triangleIndices = triangles, normals = normals, colors = colors)
        }.also { check(input.read() == -1) }
    }
}

private class DialScene(private val face: Face) {
    private val transparent = face == Face.GLASS
    private val layers = face.layerCount
    private val placementOwner = Entity()
    private val fittedSceneRoot = Entity()
    private val meshes = ArrayList<MeshResource>(GLYPHS * layers)
    private val models = ArrayList<ModelComponent>(5 * layers)
    private val materials = ArrayList<PhysicallyBasedMaterial>(layers)
    private var lighting: TextureResource? = null
    private var previous = ""
    private var sizeKey = IntSize.Zero
    private var disposed = false

    init {
        placementOwner.addChild(fittedSceneRoot)
        fittedSceneRoot.enabled = false
    }

    suspend fun load(assets: AssetManager) {
        val data = withContext(Dispatchers.IO) { readModels(assets, face) }
        for ((i, model) in data.withIndex()) {
            if (disposed) return
            val mesh = MeshResource.createWithMeshModel(model = model, name = "sky-$face-$i")
            meshes.add(mesh)
            mesh.toGlobal()
            yield()
        }
        // Per-object light only. Never replace the shared-space skybox.
        if (disposed) return
        try {
            withContext(Dispatchers.IO) {
                val options = ImageBasedLightingGenerationOption().apply {
                    desiredCubemapFaceSize = 128L
                }
                val map = TextureResource.load("softbox.hdr", option = options)
                map.toGlobal()
                synchronized(this@DialScene) {
                    if (disposed) map.close() else lighting = map
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.w(TAG, "Using system IBL only", e)
        }
    }

    private fun finish(inner: Boolean): PhysicallyBasedMaterial {
        val m = PhysicallyBasedMaterial.create(if (transparent) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE)
        materials.add(m)
        return m.apply {
            toGlobal()
            when (face) {
                Face.GLASS -> {
                    setBaseColor(if (inner) Color4(.30f, .51f, .72f, 1f) else Color4(.74f, .86f, .96f, 1f))
                    setMetallic(if (inner) .24f else .035f)
                    setRoughness(if (inner) .235f else .125f)
                    setOpacity(if (inner) .13f else .28f)
                    setDepthWrite(false)
                }
                Face.ICE -> {
                    setBaseColor(Color4(.86f, .96f, 1f, 1f))
                    setMetallic(.085f)
                    setRoughness(.34f)
                    setEmissiveColor(Color4(.022f, .049f, .074f, 1f))
                }
                Face.SUNSET -> {
                    setBaseColor(Color4(1f, .83f, .68f, 1f))
                    setMetallic(.69f)
                    setRoughness(.255f)
                    setEmissiveColor(Color4(.068f, .024f, .007f, 1f))
                }
                else -> error("Invalid surface")
            }
            setCullingMode(MaterialCullingMode.BACK)
            setSpecularAntiAliasingVariance(.08f)
        }
    }

    fun attach(content: SpatialViewContent, value: String) {
        if (disposed) return
        val order = if (transparent) DrawOrderGroup.create() else null
        val keyLight = when (face) {
            Face.ICE -> 7.05f
            Face.SUNSET -> 7.45f
            else -> 6.9f
        }
        val lights = Array(layers) { layer ->
            finish(layer == 1)
            lighting?.let { tex ->
                Entity().apply {
                    placementOwner.addChild(this)
                    components.set(ImageBasedLightComponent(
                        ImageBasedLightSource.Single(tex), if (layer == 0) keyLight else 5.6f))
                }
            }
        }
        for (i in slots.indices) for (layer in 0 until layers) {
            val glyph = ModelEntity(meshFor(value[i], layer), materials[layer])
            fittedSceneRoot.addChild(glyph)
            checkNotNull(glyph.components.get<TransformComponent>())
                .setPosition(Vector3(slots[i] / 1000f, 0f, 0f))
            if (order != null) glyph.components.set(DrawOrderGroupComponent(order, layer + 1))
            lights[layer]?.let {
                glyph.components.set(ImageBasedLightReceiverComponent(it))
                glyph.components.set(EnvironmentLightingSettingsComponent(if (layer == 0) .74f else .14f))
            }
            models.add(checkNotNull(glyph.components.get<ModelComponent>()))
        }
        previous = value
        content.addEntity(placementOwner)
    }

    private fun meshFor(c: Char, layer: Int) =
        meshes[layers * (if (c == ':') 10 else c.digitToInt()) + layer]

    fun display(content: SpatialViewContent, value: String, size: IntSize): Boolean {
        if (disposed || models.size != layers * slots.size) return false
        if (value != previous) {
            for (i in slots.indices) {
                if (value[i] != previous[i]) for (layer in 0 until layers) {
                    models[layers * i + layer].mesh = meshFor(value[i], layer)
                }
            }
            previous = value
            Log.i(TAG, "Updated $face meshes")
        }
        if (size == sizeKey) return true
        val corner = content.convertPosition(
            Vector3.ZERO, ViewCoordinateSpace.Local, content.localSpatialCoordinateSpace)
        val x = abs(corner.x)
        val y = abs(corner.y)
        val z = abs(corner.z)
        val fit = minOf(x / .715f, y / .228f, z / .016f)
        if (!fit.isFinite() || fit <= 0f) return false
        // Keep the back of the dial just above the original click plane.
        val offset = -z + fit * .016f
        checkNotNull(fittedSceneRoot.components.get<TransformComponent>()).apply {
            setScaleVector(Vector3(fit, fit, fit))
            setPosition(Vector3(0f, 0f, offset))
        }
        fittedSceneRoot.enabled = true
        val bounds = fittedSceneRoot.getVisualBounds(relativeTo = placementOwner, recursive = true)
        if (bounds.isEmpty()) return false
        val c = bounds.center
        val r = bounds.halfExtent
        val epsilon = .0001f
        if (abs(c.x) + r.x > x + epsilon || abs(c.y) + r.y > y + epsilon ||
            abs(c.z) + r.z > z + epsilon) return false
        Log.i(TAG, "$face fitted models=${models.size} localLight=${lighting != null} view=$corner scale=$fit bounds=$bounds")
        sizeKey = size
        return true
    }

    fun dispose() {
        if (disposed) return
        synchronized(this) { disposed = true }
        placementOwner.destroy(true)
        models.clear()
        meshes.forEach { it.close() }
        meshes.clear()
        materials.forEach { it.close() }
        materials.clear()
        lighting?.close()
        lighting = null
    }
}
