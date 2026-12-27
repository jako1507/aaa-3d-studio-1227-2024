package com.example.engine.filament

import android.annotation.SuppressLint
import android.opengl.Matrix
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.example.engine.model.EnvironmentConfig
import com.example.engine.model.SceneNodeInfo
import com.example.engine.model.SceneObjectState
import com.example.engine.model.TerrainPreset
import com.example.engine.model.Vec3
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.GestureDetector
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class LoadedAssetInfo(
    val nodes: List<SceneNodeInfo>,
    val animations: List<String>
)

private data class ActiveExplosionVfx(
    val asset: FilamentAsset,
    val x: Float,
    val y: Float,
    val z: Float,
    val maxRadius: Float,
    var elapsed: Float = 0f,
    val duration: Float = 0.45f
)

private data class ActiveAnimState(
    val objectId: String,
    val animIndex: Int,
    var elapsed: Float = 0f
)

/**
 * Manages Google Filament Engine, Renderer, Scene, View, Camera, Lighting, Fog, Skybox,
 * Heightmap Terrain, Explosion VFX, glTF Animations, and Dynamic Chase / Orbit Camera.
 */
class FilamentViewportController(
    private val onFrameTick: (deltaSeconds: Float, fps: Int) -> Unit,
    private val onError: (String) -> Unit
) {

    companion object {
        init {
            Utils.init()
        }
    }

    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var swapChain: SwapChain? = null
    private var uiHelper: UiHelper? = null

    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null

    private var manipulator: Manipulator? = null
    private var gestureDetector: GestureDetector? = null

    private var sunLightEntity: Int = 0
    private var fillLightEntity: Int = 0
    private var indirectLight: IndirectLight? = null
    private var skybox: Skybox? = null
    private var gridAsset: FilamentAsset? = null
    private var terrainAsset: FilamentAsset? = null
    private var currentTerrainPreset: TerrainPreset = TerrainPreset.NONE

    private val loadedAssets = LinkedHashMap<String, FilamentAsset>()
    private val activeExplosions = ArrayList<ActiveExplosionVfx>()
    private val activeAnimations = HashMap<String, ActiveAnimState>()

    private val transformScratch = FloatArray(16)
    private val eyePos = DoubleArray(3)
    private val targetPos = DoubleArray(3)
    private val upward = DoubleArray(3)

    // Chase Camera State
    private var chaseCameraEnabled = false
    private var chaseTargetPos: Vec3? = null
    private var chaseTargetYawDeg = 0f
    private var chaseCamEye = Vec3(0f, 3.2f, 5.5f)
    private var chaseCamLook = Vec3(0f, 0.5f, 0f)

    private var isGridVisible = true
    private var isAttached = false
    private var lastFrameNanos = 0L
    private var fpsAccumulator = 0f
    private var fpsFrameCount = 0
    private var currentFps = 60

    private val choreographer = Choreographer.getInstance()
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttached) return
            choreographer.postFrameCallback(this)

            val dt = if (lastFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
            }
            lastFrameNanos = frameTimeNanos

            fpsAccumulator += dt
            fpsFrameCount++
            if (fpsAccumulator >= 0.5f) {
                currentFps = (fpsFrameCount / fpsAccumulator).toInt().coerceAtLeast(1)
                fpsAccumulator = 0f
                fpsFrameCount = 0
            }

            stepExplosions(dt)
            stepAnimations(dt)
            onFrameTick(dt, currentFps)
            updateCameraMatrix(dt)
            renderFrame(frameTimeNanos)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachToTextureView(
        textureView: TextureView,
        initialObjects: List<SceneObjectState>,
        initialEnvironment: EnvironmentConfig,
        onReady: () -> Unit
    ) {
        if (engine == null) {
            initEngine()
        }

        val currentEngine = engine ?: return
        val currentView = view ?: return

        manipulator = Manipulator.Builder()
            .targetPosition(0f, 0.45f, 0f)
            .orbitHomePosition(4.5f, 3.0f, 5.2f)
            .upVector(0f, 1f, 0f)
            .viewport(max(1, textureView.width), max(1, textureView.height))
            .build(Manipulator.Mode.ORBIT)

        manipulator?.let { manip ->
            gestureDetector = GestureDetector(textureView, manip)
            textureView.setOnTouchListener { _, event ->
                if (!chaseCameraEnabled) {
                    gestureDetector?.onTouchEvent(event)
                }
                true
            }
        }

        uiHelper?.detach()
        uiHelper = null

        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { currentEngine.destroySwapChain(it) }
                swapChain = currentEngine.createSwapChain(surface)
            }

            override fun onDetachedFromSurface() {
                swapChain?.let {
                    currentEngine.destroySwapChain(it)
                    swapChain = null
                }
            }

            override fun onResized(width: Int, height: Int) {
                if (width <= 0 || height <= 0) return
                currentView.viewport = Viewport(0, 0, width, height)
                manipulator?.setViewport(width, height)
                val aspect = width.toDouble() / height.toDouble()
                camera?.setProjection(48.0, aspect, 0.1, 300.0, Camera.Fov.VERTICAL)
            }
        }
        helper.attachTo(textureView)
        uiHelper = helper

        if (gridAsset == null) {
            createStudioGrid()
        }
        onReady()
        applyEnvironment(initialEnvironment)
        syncSceneObjects(initialObjects)
        resumeRendering()
    }

    private fun initEngine() {
        val e = Engine.create()
        engine = e
        renderer = e.createRenderer()
        val s = e.createScene()
        scene = s
        val v = e.createView()
        view = v

        val camEntity = EntityManager.get().create()
        val cam = e.createCamera(camEntity)
        cam.setExposure(16.0f, 1.0f / 125.0f, 100.0f)
        camera = cam

        v.scene = s
        v.camera = cam

        val sb = Skybox.Builder()
            .color(0.071f, 0.071f, 0.078f, 1.0f)
            .build(e)
        skybox = sb
        s.skybox = sb

        val irradianceSh = floatArrayOf(
            0.36f, 0.38f, 0.43f,
            0.10f, 0.11f, 0.14f,
            0.14f, 0.15f, 0.18f,
            0.06f, 0.06f, 0.08f,
            0.02f, 0.02f, 0.02f,
            0.02f, 0.02f, 0.03f,
            0.04f, 0.04f, 0.05f,
            -0.02f, -0.02f, -0.02f,
            0.03f, 0.03f, 0.04f
        )
        val ibl = IndirectLight.Builder()
            .irradiance(3, irradianceSh)
            .intensity(28_000f)
            .build(e)
        indirectLight = ibl
        s.indirectLight = ibl

        sunLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.97f, 0.93f)
            .intensity(95_000f)
            .direction(-0.55f, -0.85f, -0.45f)
            .castShadows(true)
            .build(e, sunLightEntity)
        s.addEntity(sunLightEntity)

        fillLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.72f, 0.84f, 1.0f)
            .intensity(32_000f)
            .direction(0.60f, -0.35f, 0.55f)
            .castShadows(false)
            .build(e, fillLightEntity)
        s.addEntity(fillLightEntity)

        val provider = UbershaderProvider(e)
        materialProvider = provider
        assetLoader = AssetLoader(e, provider, EntityManager.get())
        resourceLoader = ResourceLoader(e)
    }

    private fun createStudioGrid() {
        val loader = assetLoader ?: return
        val resLoader = resourceLoader ?: return
        val currentScene = scene ?: return
        val gridBuffer = ProceduralGlbBuilder.buildGridGlb(halfExtent = 12, step = 1.0f)
        val asset = loader.createAsset(gridBuffer) ?: return
        resLoader.loadResources(asset)
        asset.releaseSourceData()
        gridAsset = asset
        if (isGridVisible) {
            currentScene.addEntities(asset.entities)
        }
    }

    fun applyEnvironment(env: EnvironmentConfig) {
        val currentEngine = engine ?: return
        val currentScene = scene ?: return
        val currentView = view ?: return

        // 1. Update Sun Elevation & Intensity
        val lm = currentEngine.lightManager
        val sunInst = lm.getInstance(sunLightEntity)
        if (sunInst != 0) {
            val elevRad = Math.toRadians(env.sunElevationDeg.toDouble())
            val yawRad = Math.toRadians(-38.0)
            val dx = (cos(elevRad) * sin(yawRad)).toFloat()
            val dy = (-sin(elevRad)).toFloat()
            val dz = (cos(elevRad) * cos(yawRad)).toFloat()
            lm.setDirection(sunInst, dx, dy, dz)
            lm.setIntensity(sunInst, env.sunIntensity)
            // Warm sunset tint when sun is low
            val warmth = ((env.sunElevationDeg - 8f) / 40f).coerceIn(0f, 1f)
            lm.setColor(sunInst, 1.0f, 0.72f + 0.25f * warmth, 0.52f + 0.41f * warmth)
        }

        // 2. Update Skybox Color
        skybox?.let { currentEngine.destroySkybox(it) }
        val newSkybox = Skybox.Builder()
            .color(env.skyboxColor.r, env.skyboxColor.g, env.skyboxColor.b, 1.0f)
            .build(currentEngine)
        skybox = newSkybox
        currentScene.skybox = newSkybox

        // 3. Update Atmospheric Fog
        val fogOptions = View.FogOptions().apply {
            enabled = env.fogDensity > 0.001f
            distance = 4.0f
            cutOffDistance = 260.0f
            maximumOpacity = 0.94f
            density = env.fogDensity
            color = floatArrayOf(env.fogColor.r, env.fogColor.g, env.fogColor.b)
            fogColorFromIbl = false
        }
        currentView.fogOptions = fogOptions

        // 4. Update 3D Terrain Mesh if preset changed
        if (currentTerrainPreset != env.terrainPreset) {
            currentTerrainPreset = env.terrainPreset
            terrainAsset?.let { old ->
                currentScene.removeEntities(old.entities)
                assetLoader?.destroyAsset(old)
                terrainAsset = null
            }
            if (env.terrainPreset != TerrainPreset.NONE) {
                val loader = assetLoader ?: return
                val resLoader = resourceLoader ?: return
                val terrainBuffer = ProceduralGlbBuilder.buildTerrainGlb(env.terrainPreset)
                val asset = loader.createAsset(terrainBuffer)
                if (asset != null) {
                    resLoader.loadResources(asset)
                    asset.releaseSourceData()
                    terrainAsset = asset
                    currentScene.addEntities(asset.entities)
                }
            }
        }
    }

    fun loadGlbObject(objectId: String, glbBuffer: ByteBuffer): LoadedAssetInfo {
        val loader = assetLoader ?: run {
            onError("Filament AssetLoader tayyor emas")
            return LoadedAssetInfo(emptyList(), emptyList())
        }
        val resLoader = resourceLoader ?: return LoadedAssetInfo(emptyList(), emptyList())
        val currentScene = scene ?: return LoadedAssetInfo(emptyList(), emptyList())
        val currentEngine = engine ?: return LoadedAssetInfo(emptyList(), emptyList())

        removeObject(objectId)

        glbBuffer.rewind()
        if (glbBuffer.remaining() < 12) {
            onError("Fayl hajmi yaroqli .GLB / .GLTF modeli uchun juda kichik")
            return LoadedAssetInfo(emptyList(), emptyList())
        }

        val asset = try {
            loader.createAsset(glbBuffer)
        } catch (t: Throwable) {
            onError(".GLB faylini o\u2018qishda xatolik: ${t.message ?: "format noto\u2018g\u2018ri"}")
            return LoadedAssetInfo(emptyList(), emptyList())
        } ?: run {
            onError("Noto\u2018g\u2018ri .GLB formati yoki buzilgan 3D model fayli")
            return LoadedAssetInfo(emptyList(), emptyList())
        }

        try {
            resLoader.loadResources(asset)
            asset.releaseSourceData()
        } catch (t: Throwable) {
            loader.destroyAsset(asset)
            onError(".GLB tekstura/resurslarini yuklashda xatolik: ${t.message ?: "noma\u2018lum xato"}")
            return LoadedAssetInfo(emptyList(), emptyList())
        }

        loadedAssets[objectId] = asset
        currentScene.addEntities(asset.entities)

        val renderableManager = currentEngine.renderableManager
        val tm = currentEngine.transformManager
        val nodes = asset.entities.mapIndexed { index, entity ->
            val rawName = asset.getName(entity)?.takeIf { it.isNotBlank() } ?: "Qism_${index + 1}"
            val depth = computeEntityDepth(tm, entity, asset.root)
            SceneNodeInfo(
                entityId = entity,
                name = rawName,
                depth = depth,
                hasRenderable = renderableManager.hasComponent(entity)
            )
        }

        val animNames = ArrayList<String>()
        val animator = asset.instance?.animator
        if (animator != null) {
            for (i in 0 until animator.animationCount) {
                val animName = animator.getAnimationName(i)?.takeIf { it.isNotBlank() } ?: "Anim_$i"
                animNames.add(animName)
            }
        }

        return LoadedAssetInfo(nodes = nodes, animations = animNames)
    }

    fun playAnimation(objectId: String, animNameOrIndex: String): Boolean {
        val asset = loadedAssets[objectId] ?: return false
        val animator = asset.instance?.animator ?: return false
        if (animator.animationCount == 0) return false

        val parsedIdx = animNameOrIndex.toIntOrNull()
        val targetIndex = when {
            parsedIdx != null && parsedIdx in 0 until animator.animationCount -> parsedIdx
            else -> (0 until animator.animationCount).firstOrNull { idx ->
                animator.getAnimationName(idx)?.equals(animNameOrIndex, ignoreCase = true) == true
            } ?: 0
        }
        activeAnimations[objectId] = ActiveAnimState(objectId = objectId, animIndex = targetIndex, elapsed = 0f)
        return true
    }

    fun stopAllAnimations() {
        activeAnimations.clear()
    }

    private fun stepAnimations(dt: Float) {
        if (activeAnimations.isEmpty()) return
        for (state in activeAnimations.values) {
            val asset = loadedAssets[state.objectId] ?: continue
            val animator = asset.instance?.animator ?: continue
            if (state.animIndex < animator.animationCount) {
                state.elapsed += dt
                val duration = animator.getAnimationDuration(state.animIndex).coerceAtLeast(0.01f)
                animator.applyAnimation(state.animIndex, state.elapsed % duration)
                animator.updateBoneMatrices()
            }
        }
    }

    fun spawnExplosionVfx(x: Float, y: Float, z: Float, radius: Float) {
        val loader = assetLoader ?: return
        val resLoader = resourceLoader ?: return
        val currentScene = scene ?: return

        val glb = ProceduralGlbBuilder.buildExplosionGlb()
        val asset = loader.createAsset(glb) ?: return
        resLoader.loadResources(asset)
        asset.releaseSourceData()
        currentScene.addEntities(asset.entities)

        activeExplosions.add(
            ActiveExplosionVfx(
                asset = asset,
                x = x,
                y = y,
                z = z,
                maxRadius = radius.coerceIn(0.6f, 8.0f)
            )
        )
    }

    private fun stepExplosions(dt: Float) {
        if (activeExplosions.isEmpty()) return
        val currentEngine = engine ?: return
        val currentScene = scene ?: return
        val loader = assetLoader ?: return
        val tm = currentEngine.transformManager

        val iter = activeExplosions.iterator()
        while (iter.hasNext()) {
            val vfx = iter.next()
            vfx.elapsed += dt
            if (vfx.elapsed >= vfx.duration) {
                currentScene.removeEntities(vfx.asset.entities)
                loader.destroyAsset(vfx.asset)
                iter.remove()
                continue
            }
            val progress = (vfx.elapsed / vfx.duration).coerceIn(0f, 1f)
            val s = 0.25f + (vfx.maxRadius * progress)
            val rootInst = tm.getInstance(vfx.asset.root)
            if (rootInst != 0) {
                Matrix.setIdentityM(transformScratch, 0)
                Matrix.translateM(transformScratch, 0, vfx.x, vfx.y, vfx.z)
                Matrix.scaleM(transformScratch, 0, s, s, s)
                tm.setTransform(rootInst, transformScratch)
            }
        }
    }

    fun clearExplosions() {
        val currentScene = scene ?: return
        val loader = assetLoader ?: return
        activeExplosions.forEach { vfx ->
            currentScene.removeEntities(vfx.asset.entities)
            loader.destroyAsset(vfx.asset)
        }
        activeExplosions.clear()
    }

    private fun computeEntityDepth(
        tm: com.google.android.filament.TransformManager,
        entity: Int,
        rootEntity: Int
    ): Int {
        var depth = 0
        var cursor = entity
        while (cursor != 0 && cursor != rootEntity && depth < 12) {
            val inst = tm.getInstance(cursor)
            if (inst == 0) break
            val parent = tm.getParent(inst)
            if (parent == 0 || parent == cursor) break
            cursor = parent
            depth++
        }
        return depth
    }

    fun applyTransform(objectId: String, position: Vec3, rotation: Vec3, scale: Vec3) {
        val currentEngine = engine ?: return
        val asset = loadedAssets[objectId] ?: return
        val tm = currentEngine.transformManager
        val rootInstance = tm.getInstance(asset.root)
        if (rootInstance == 0) return

        Matrix.setIdentityM(transformScratch, 0)
        Matrix.translateM(transformScratch, 0, position.x, position.y, position.z)
        Matrix.rotateM(transformScratch, 0, rotation.y, 0f, 1f, 0f)
        Matrix.rotateM(transformScratch, 0, rotation.x, 1f, 0f, 0f)
        Matrix.rotateM(transformScratch, 0, rotation.z, 0f, 0f, 1f)
        Matrix.scaleM(
            transformScratch,
            0,
            scale.x.coerceAtLeast(0.05f),
            scale.y.coerceAtLeast(0.05f),
            scale.z.coerceAtLeast(0.05f)
        )
        tm.setTransform(rootInstance, transformScratch)
    }

    fun setObjectVisibility(objectId: String, visible: Boolean) {
        val currentScene = scene ?: return
        val asset = loadedAssets[objectId] ?: return
        if (visible) {
            currentScene.addEntities(asset.entities)
        } else {
            currentScene.removeEntities(asset.entities)
        }
    }

    fun removeObject(objectId: String) {
        val currentScene = scene ?: return
        val loader = assetLoader ?: return
        activeAnimations.remove(objectId)
        val existing = loadedAssets.remove(objectId) ?: return
        currentScene.removeEntities(existing.entities)
        loader.destroyAsset(existing)
    }

    fun syncSceneObjects(objects: List<SceneObjectState>) {
        objects.forEach { obj ->
            if (loadedAssets.containsKey(obj.id)) {
                applyTransform(obj.id, obj.position, obj.rotation, obj.scale)
                setObjectVisibility(obj.id, obj.visible)
            }
        }
    }

    fun setGridVisible(visible: Boolean) {
        if (isGridVisible == visible) return
        isGridVisible = visible
        val currentScene = scene ?: return
        val grid = gridAsset ?: return
        if (visible) {
            currentScene.addEntities(grid.entities)
        } else {
            currentScene.removeEntities(grid.entities)
        }
    }

    fun setChaseCameraMode(enabled: Boolean, target: Vec3? = null, yawDeg: Float = 0f) {
        chaseCameraEnabled = enabled
        chaseTargetPos = target
        chaseTargetYawDeg = yawDeg
    }

    fun updateChaseTarget(target: Vec3, yawDeg: Float) {
        chaseTargetPos = target
        chaseTargetYawDeg = yawDeg
    }

    fun resetCamera() {
        chaseCameraEnabled = false
        manipulator?.jumpToBookmark(manipulator?.homeBookmark ?: return)
    }

    fun resumeRendering() {
        if (!isAttached) {
            isAttached = true
            lastFrameNanos = 0L
            choreographer.postFrameCallback(frameCallback)
        }
    }

    fun pauseRendering() {
        isAttached = false
        choreographer.removeFrameCallback(frameCallback)
    }

    private fun updateCameraMatrix(dt: Float) {
        val cam = camera ?: return
        val target = chaseTargetPos
        if (chaseCameraEnabled && target != null) {
            val yawRad = Math.toRadians(chaseTargetYawDeg.toDouble())
            val followDist = 5.6f
            val followHeight = 2.6f
            val desiredEye = Vec3(
                x = target.x + (sin(yawRad) * followDist).toFloat(),
                y = target.y + followHeight,
                z = target.z + (cos(yawRad) * followDist).toFloat()
            )
            val desiredLook = Vec3(target.x, target.y + 0.55f, target.z)
            val smooth = (1f - kotlin.math.exp(-6.5f * dt)).coerceIn(0.05f, 1f)
            chaseCamEye = Vec3(
                chaseCamEye.x + (desiredEye.x - chaseCamEye.x) * smooth,
                chaseCamEye.y + (desiredEye.y - chaseCamEye.y) * smooth,
                chaseCamEye.z + (desiredEye.z - chaseCamEye.z) * smooth
            )
            chaseCamLook = Vec3(
                chaseCamLook.x + (desiredLook.x - chaseCamLook.x) * smooth,
                chaseCamLook.y + (desiredLook.y - chaseCamLook.y) * smooth,
                chaseCamLook.z + (desiredLook.z - chaseCamLook.z) * smooth
            )
            cam.lookAt(
                chaseCamEye.x.toDouble(), chaseCamEye.y.toDouble(), chaseCamEye.z.toDouble(),
                chaseCamLook.x.toDouble(), chaseCamLook.y.toDouble(), chaseCamLook.z.toDouble(),
                0.0, 1.0, 0.0
            )
        } else {
            manipulator?.let { manip ->
                manip.getLookAt(eyePos, targetPos, upward)
                cam.lookAt(
                    eyePos[0], eyePos[1], eyePos[2],
                    targetPos[0], targetPos[1], targetPos[2],
                    upward[0], upward[1], upward[2]
                )
            }
        }
    }

    private fun renderFrame(frameTimeNanos: Long) {
        val helper = uiHelper ?: return
        if (!helper.isReadyToRender) return

        val currentSwapChain = swapChain ?: return
        val currentRenderer = renderer ?: return
        val currentView = view ?: return

        if (currentRenderer.beginFrame(currentSwapChain, frameTimeNanos)) {
            currentRenderer.render(currentView)
            currentRenderer.endFrame()
        }
    }

    fun destroy() {
        pauseRendering()
        uiHelper?.detach()
        uiHelper = null

        clearExplosions()
        stopAllAnimations()

        val currentScene = scene
        val currentEngine = engine
        val loader = assetLoader

        if (currentScene != null && loader != null) {
            loadedAssets.values.forEach { asset ->
                currentScene.removeEntities(asset.entities)
                loader.destroyAsset(asset)
            }
            loadedAssets.clear()
            gridAsset?.let { grid ->
                currentScene.removeEntities(grid.entities)
                loader.destroyAsset(grid)
                gridAsset = null
            }
            terrainAsset?.let { terr ->
                currentScene.removeEntities(terr.entities)
                loader.destroyAsset(terr)
                terrainAsset = null
            }
        }

        resourceLoader?.destroy()
        resourceLoader = null
        assetLoader?.destroy()
        assetLoader = null
        materialProvider?.destroy()
        materialProvider = null

        if (currentEngine != null) {
            swapChain?.let { currentEngine.destroySwapChain(it) }
            swapChain = null
            if (sunLightEntity != 0) {
                currentScene?.removeEntity(sunLightEntity)
                currentEngine.destroyEntity(sunLightEntity)
                EntityManager.get().destroy(sunLightEntity)
                sunLightEntity = 0
            }
            if (fillLightEntity != 0) {
                currentScene?.removeEntity(fillLightEntity)
                currentEngine.destroyEntity(fillLightEntity)
                EntityManager.get().destroy(fillLightEntity)
                fillLightEntity = 0
            }
            indirectLight?.let { currentEngine.destroyIndirectLight(it) }
            indirectLight = null
            skybox?.let { currentEngine.destroySkybox(it) }
            skybox = null
            view?.let { currentEngine.destroyView(it) }
            view = null
            scene?.let { currentEngine.destroyScene(it) }
            scene = null
            camera?.let { cam ->
                val camEntity = cam.entity
                currentEngine.destroyCameraComponent(camEntity)
                EntityManager.get().destroy(camEntity)
            }
            camera = null
            renderer?.let { currentEngine.destroyRenderer(it) }
            renderer = null
            currentEngine.destroy()
            engine = null
        }
    }
}
