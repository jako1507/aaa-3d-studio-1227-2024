package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.view.TextureView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.filament.FilamentViewportController
import com.example.engine.filament.ProceduralGlbBuilder
import com.example.engine.model.ColliderShape
import com.example.engine.model.ConsoleEntry
import com.example.engine.model.ConsoleLevel
import com.example.engine.model.DEFAULT_STUDIO_SCRIPT
import com.example.engine.model.EnvironmentConfig
import com.example.engine.model.PhysicsConfig
import com.example.engine.model.PrimitiveType
import com.example.engine.model.SceneObjectState
import com.example.engine.model.StudioPanelTab
import com.example.engine.model.TerrainPreset
import com.example.engine.model.Vec3
import com.example.engine.model.VirtualInputState
import com.example.engine.physics.PhysicsWorld3D
import com.example.engine.scripting.RhinoScriptEngine
import com.example.engine.scripting.ScriptValidationResult
import com.example.engine.storage.ProjectPersistenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class StudioUiState(
    val projectName: String = "Sahna_01",
    val objects: List<SceneObjectState> = emptyList(),
    val selectedObjectId: String? = null,
    val selectedNodeEntityId: Int? = null,
    val environment: EnvironmentConfig = EnvironmentConfig(),
    val isPlaying: Boolean = false,
    val chaseCameraEnabled: Boolean = true,
    val showGrid: Boolean = true,
    val fps: Int = 60,
    val isPanelExpanded: Boolean = true,
    val activeTab: StudioPanelTab = StudioPanelTab.SCENE_TREE,
    val scriptCode: String = DEFAULT_STUDIO_SCRIPT,
    val scriptErrorLine: Int? = null,
    val consoleLogs: List<ConsoleEntry> = emptyList(),
    val showScriptDialog: Boolean = false,
    val showAiBridgeDialog: Boolean = false,
    val showProjectDialog: Boolean = false,
    val savedProjects: List<String> = emptyList(),
    val isLoadingAsset: Boolean = false,
    val statusBanner: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var logSequence = 0L
    private var primitiveCounter = 1
    private var hasSeededDefaultScene = false

    private val physicsWorld = PhysicsWorld3D()
    private val persistence = ProjectPersistenceManager(application)
    private var virtualInput = VirtualInputState()
    private var editorSnapshot: List<SceneObjectState> = emptyList()

    private val scriptEngine = RhinoScriptEngine(
        getObjects = { _uiState.value.objects },
        getInputState = { virtualInput },
        updateObjectTransform = { id, pos, rot, scale ->
            applyObjectTransformInternal(id, pos, rot, scale)
        },
        onApplyForce = { id, fx, fy, fz ->
            val target = _uiState.value.objects.firstOrNull { it.id == id }
            if (target != null && !target.physics.isStatic) {
                physicsWorld.applyForce(id, fx, fy, fz, target.physics.mass)
            }
        },
        onRaycast = { ox, oy, oz, dx, dy, dz, maxDist ->
            physicsWorld.raycast(
                ox, oy, oz, dx, dy, dz, maxDist,
                _uiState.value.objects,
                _uiState.value.environment.terrainPreset
            )
        },
        onSpawnExplosion = { x, y, z, radius, power ->
            viewportController.spawnExplosionVfx(x, y, z, radius)
            physicsWorld.applyRadialExplosion(x, y, z, radius, power, _uiState.value.objects)
            appendLog(ConsoleLevel.INFO, "Portlash VFX: (%.1f, %.1f, %.1f) R=%.1fm".format(x, y, z, radius))
        },
        onPlayAnimation = { id, animName ->
            val ok = viewportController.playAnimation(id, animName)
            if (!ok) {
                appendLog(ConsoleLevel.WARN, "Animatsiya topilmadi: $animName")
            }
            ok
        },
        onConsoleLog = { msg -> appendLog(ConsoleLevel.INFO, msg) },
        onConsoleError = { err -> appendLog(ConsoleLevel.ERROR, err) }
    )

    val viewportController = FilamentViewportController(
        onFrameTick = { dt, fps -> onEngineFrameTick(dt, fps) },
        onError = { message -> appendLog(ConsoleLevel.ERROR, message) }
    )

    init {
        _uiState.update { it.copy(savedProjects = persistence.listSavedProjects()) }
        appendLog(ConsoleLevel.INFO, "AAA 3D Studio (2-Bosqich) tayyor. Fizika, Relyef va AI Ko\u2018prik faol.")
    }

    fun attachTextureView(textureView: TextureView) {
        viewportController.attachToTextureView(
            textureView = textureView,
            initialObjects = _uiState.value.objects,
            initialEnvironment = _uiState.value.environment,
            onReady = {
                if (!hasSeededDefaultScene) {
                    hasSeededDefaultScene = true
                    seedDefaultScene()
                }
            }
        )
    }

    private fun seedDefaultScene() {
        val floorId = "obj_floor_default"
        val floorGlb = ProceduralGlbBuilder.buildFloorGlb(nodeName = "Zamin_01")
        saveBufferBytes(floorId, floorGlb)
        val floorInfo = viewportController.loadGlbObject(floorId, floorGlb)
        val floorObj = SceneObjectState(
            id = floorId,
            name = "Zamin_01",
            sourceLabel = "Primitiv • Zamin",
            primitiveType = PrimitiveType.FLOOR,
            position = Vec3(0f, 0f, 0f),
            rotation = Vec3(0f, 0f, 0f),
            scale = Vec3(1f, 1f, 1f),
            visible = true,
            physics = PhysicsConfig(
                gravityEnabled = false,
                isStatic = true,
                mass = 100f,
                friction = 0.8f,
                restitution = 0.1f,
                colliderShape = ColliderShape.BOX
            ),
            nodes = floorInfo.nodes,
            animations = floorInfo.animations
        )

        val cubeId = "obj_cube_default"
        val cubeGlb = ProceduralGlbBuilder.buildCubeGlb(nodeName = "Kubit_01")
        saveBufferBytes(cubeId, cubeGlb)
        val cubeInfo = viewportController.loadGlbObject(cubeId, cubeGlb)
        val cubeObj = SceneObjectState(
            id = cubeId,
            name = "Kubit_01",
            sourceLabel = "Primitiv • Kub",
            primitiveType = PrimitiveType.CUBE,
            position = Vec3(0f, 0.5f, 0f),
            rotation = Vec3(0f, 20f, 0f),
            scale = Vec3(1f, 1f, 1f),
            visible = true,
            physics = PhysicsConfig(
                gravityEnabled = true,
                isStatic = false,
                mass = 2.0f,
                friction = 0.6f,
                restitution = 0.35f,
                colliderShape = ColliderShape.BOX
            ),
            nodes = cubeInfo.nodes,
            animations = cubeInfo.animations
        )

        val targetId = "obj_target_default"
        val targetGlb = ProceduralGlbBuilder.buildPyramidGlb(nodeName = "Nishon_01")
        saveBufferBytes(targetId, targetGlb)
        val targetInfo = viewportController.loadGlbObject(targetId, targetGlb)
        val targetObj = SceneObjectState(
            id = targetId,
            name = "Nishon_01",
            sourceLabel = "Primitiv • Piramida",
            primitiveType = PrimitiveType.PYRAMID,
            position = Vec3(0f, 0.5f, -3.0f),
            rotation = Vec3(0f, 0f, 0f),
            scale = Vec3(1f, 1f, 1f),
            visible = true,
            physics = PhysicsConfig(
                gravityEnabled = true,
                isStatic = false,
                mass = 1.5f,
                friction = 0.5f,
                restitution = 0.4f,
                colliderShape = ColliderShape.BOX
            ),
            nodes = targetInfo.nodes,
            animations = targetInfo.animations
        )

        val seeded = listOf(cubeObj, targetObj, floorObj)
        seeded.forEach { viewportController.applyTransform(it.id, it.position, it.rotation, it.scale) }

        _uiState.update {
            it.copy(
                objects = seeded,
                selectedObjectId = cubeObj.id,
                selectedNodeEntityId = cubeObj.nodes.firstOrNull()?.entityId
            )
        }
        appendLog(ConsoleLevel.INFO, "Standart sahna yaratildi: Kubit_01, Nishon_01 va Zamin_01")
    }

    private fun saveBufferBytes(objectId: String, buffer: ByteBuffer) {
        val dup = buffer.duplicate()
        dup.rewind()
        val bytes = ByteArray(dup.remaining())
        dup.get(bytes)
        persistence.saveBinaryAsset(objectId, bytes)
    }

    fun addPrimitive(type: PrimitiveType) {
        if (_uiState.value.isPlaying) {
            appendLog(ConsoleLevel.WARN, "Sinov rejimida yangi obyekt qo\u2018shish uchun avval to\u2018xtating.")
            return
        }
        primitiveCounter++
        val name = "${type.defaultName}_%02d".format(primitiveCounter)
        val id = "obj_${UUID.randomUUID().toString().take(8)}"

        val glbBuffer = when (type) {
            PrimitiveType.CUBE -> ProceduralGlbBuilder.buildCubeGlb(nodeName = name)
            PrimitiveType.PYRAMID -> ProceduralGlbBuilder.buildPyramidGlb(nodeName = name)
            PrimitiveType.FLOOR -> ProceduralGlbBuilder.buildFloorGlb(nodeName = name)
        }
        saveBufferBytes(id, glbBuffer)

        val initialY = if (type == PrimitiveType.FLOOR) 0f else 1.5f
        val isFloor = type == PrimitiveType.FLOOR
        val info = viewportController.loadGlbObject(id, glbBuffer)
        val newObj = SceneObjectState(
            id = id,
            name = name,
            sourceLabel = "Primitiv • ${type.labelUz}",
            primitiveType = type,
            position = Vec3((primitiveCounter % 3 - 1) * 1.4f, initialY, 0f),
            rotation = Vec3(),
            scale = Vec3(1f, 1f, 1f),
            visible = true,
            physics = PhysicsConfig(
                gravityEnabled = !isFloor,
                isStatic = isFloor,
                mass = if (isFloor) 100f else 1.5f,
                friction = 0.6f,
                restitution = 0.3f,
                colliderShape = ColliderShape.BOX
            ),
            nodes = info.nodes,
            animations = info.animations
        )
        viewportController.applyTransform(newObj.id, newObj.position, newObj.rotation, newObj.scale)

        _uiState.update {
            it.copy(
                objects = it.objects + newObj,
                selectedObjectId = newObj.id,
                selectedNodeEntityId = info.nodes.firstOrNull()?.entityId
            )
        }
        appendLog(ConsoleLevel.INFO, "Yangi primitiv qo\u2018shildi: $name")
    }

    fun importGlbFromUri(uri: Uri) {
        if (_uiState.value.isPlaying) {
            appendLog(ConsoleLevel.WARN, "Model yuklashdan oldin Sinov rejimini to\u2018xtating.")
            return
        }
        val appContext = getApplication<Application>()
        _uiState.update { it.copy(isLoadingAsset = true) }

        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = queryDisplayName(appContext, uri) ?: "Model_${primitiveCounter++}.glb"
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Fayl oqimini ochib bo\u2018lmadi")
                    if (bytes.size < 12) error("Fayl hajmi juda kichik")
                    val direct = ByteBuffer.allocateDirect(bytes.size)
                    direct.put(bytes)
                    direct.flip()
                    Triple(fileName, bytes, direct)
                }
            }

            loaded.onSuccess { (fileName, rawBytes, buffer) ->
                val cleanName = fileName.substringBeforeLast('.').ifBlank { "GLB_Model" }
                val id = "glb_${UUID.randomUUID().toString().take(8)}"
                persistence.saveBinaryAsset(id, rawBytes)
                val info = viewportController.loadGlbObject(id, buffer)
                if (info.nodes.isNotEmpty()) {
                    val newObj = SceneObjectState(
                        id = id,
                        name = cleanName,
                        sourceLabel = ".GLB • $fileName",
                        primitiveType = null,
                        position = Vec3(0f, 0.5f, 0f),
                        rotation = Vec3(),
                        scale = Vec3(1f, 1f, 1f),
                        visible = true,
                        physics = PhysicsConfig(
                            gravityEnabled = true,
                            isStatic = false,
                            mass = 5.0f,
                            friction = 0.6f,
                            restitution = 0.25f,
                            colliderShape = ColliderShape.MESH
                        ),
                        nodes = info.nodes,
                        animations = info.animations
                    )
                    viewportController.applyTransform(newObj.id, newObj.position, newObj.rotation, newObj.scale)
                    _uiState.update {
                        it.copy(
                            objects = it.objects + newObj,
                            selectedObjectId = newObj.id,
                            selectedNodeEntityId = info.nodes.firstOrNull()?.entityId,
                            isLoadingAsset = false,
                            activeTab = StudioPanelTab.SCENE_TREE
                        )
                    }
                    val animSummary = if (info.animations.isNotEmpty()) ", ${info.animations.size} animatsiya" else ""
                    appendLog(ConsoleLevel.INFO, ".GLB yuklandi: $fileName (${info.nodes.size} tugun$animSummary)")
                } else {
                    persistence.deleteBinaryAsset(id)
                    _uiState.update {
                        it.copy(
                            isLoadingAsset = false,
                            statusBanner = "Xato: \"$fileName\" yaroqsiz .GLB modeli"
                        )
                    }
                }
            }.onFailure { err ->
                val msg = ".GLB yuklashda xatolik: ${err.message ?: "noma\u2018lum xato"}"
                _uiState.update {
                    it.copy(
                        isLoadingAsset = false,
                        statusBanner = msg
                    )
                }
                appendLog(ConsoleLevel.ERROR, msg)
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) cursor.getString(nameIdx) else null
        }
    }

    fun selectObject(objectId: String, nodeEntityId: Int? = null) {
        _uiState.update { state ->
            val obj = state.objects.firstOrNull { it.id == objectId }
            state.copy(
                selectedObjectId = objectId,
                selectedNodeEntityId = nodeEntityId ?: obj?.nodes?.firstOrNull()?.entityId
            )
        }
    }

    fun toggleObjectTreeExpand(objectId: String) {
        _uiState.update { state ->
            state.copy(
                objects = state.objects.map {
                    if (it.id == objectId) it.copy(isExpandedInTree = !it.isExpandedInTree) else it
                }
            )
        }
    }

    fun toggleObjectVisibility(objectId: String) {
        _uiState.update { state ->
            val updated = state.objects.map { obj ->
                if (obj.id == objectId) {
                    val nextVisible = !obj.visible
                    viewportController.setObjectVisibility(objectId, nextVisible)
                    obj.copy(visible = nextVisible)
                } else obj
            }
            state.copy(objects = updated)
        }
    }

    fun deleteObject(objectId: String) {
        if (_uiState.value.isPlaying) {
            appendLog(ConsoleLevel.WARN, "Sinov rejimida obyektni o\u2018chirib bo\u2018lmaydi.")
            return
        }
        val target = _uiState.value.objects.firstOrNull { it.id == objectId } ?: return
        viewportController.removeObject(objectId)
        persistence.deleteBinaryAsset(objectId)
        _uiState.update { state ->
            val remaining = state.objects.filterNot { it.id == objectId }
            val nextSelected = if (state.selectedObjectId == objectId) remaining.firstOrNull()?.id else state.selectedObjectId
            state.copy(
                objects = remaining,
                selectedObjectId = nextSelected,
                selectedNodeEntityId = remaining.firstOrNull { it.id == nextSelected }?.nodes?.firstOrNull()?.entityId
            )
        }
        appendLog(ConsoleLevel.INFO, "Obyekt o\u2018chirildi: ${target.name}")
    }

    fun updateSelectedTransform(position: Vec3? = null, rotation: Vec3? = null, scale: Vec3? = null) {
        val id = _uiState.value.selectedObjectId ?: return
        val current = _uiState.value.objects.firstOrNull { it.id == id } ?: return
        applyObjectTransformInternal(
            id = id,
            position = position ?: current.position,
            rotation = rotation ?: current.rotation,
            scale = scale ?: current.scale
        )
    }

    fun resetSelectedTransform() {
        val id = _uiState.value.selectedObjectId ?: return
        applyObjectTransformInternal(
            id = id,
            position = Vec3(0f, 0.5f, 0f),
            rotation = Vec3(0f, 0f, 0f),
            scale = Vec3(1f, 1f, 1f)
        )
    }

    fun updateSelectedPhysics(physics: PhysicsConfig) {
        val id = _uiState.value.selectedObjectId ?: return
        _uiState.update { state ->
            state.copy(
                objects = state.objects.map {
                    if (it.id == id) it.copy(physics = physics) else it
                }
            )
        }
    }

    fun updateEnvironment(env: EnvironmentConfig) {
        _uiState.update { it.copy(environment = env) }
        viewportController.applyEnvironment(env)
    }

    fun selectTerrainPreset(preset: TerrainPreset) {
        val updated = _uiState.value.environment.copy(terrainPreset = preset)
        updateEnvironment(updated)
        appendLog(ConsoleLevel.INFO, "Yer relyefi yangilandi: ${preset.labelUz}")
    }

    private fun applyObjectTransformInternal(id: String, position: Vec3, rotation: Vec3, scale: Vec3) {
        viewportController.applyTransform(id, position, rotation, scale)
        _uiState.update { state ->
            state.copy(
                objects = state.objects.map { obj ->
                    if (obj.id == id) obj.copy(position = position, rotation = rotation, scale = scale) else obj
                }
            )
        }
    }

    // Virtual Gamepad Input (Play Mode)
    fun updateJoystick(x: Float, y: Float) {
        virtualInput = virtualInput.copy(
            joystickX = x.coerceIn(-1f, 1f),
            joystickY = y.coerceIn(-1f, 1f)
        )
    }

    fun setActionButtonPressed(actionKey: String, pressed: Boolean) {
        val nextSet = if (pressed) {
            virtualInput.pressedActions + actionKey
        } else {
            virtualInput.pressedActions - actionKey
        }
        virtualInput = virtualInput.copy(pressedActions = nextSet)
    }

    fun toggleChaseCamera() {
        val next = !_uiState.value.chaseCameraEnabled
        _uiState.update { it.copy(chaseCameraEnabled = next) }
        val target = resolvePrimaryPlayerObject()
        viewportController.setChaseCameraMode(
            enabled = next && _uiState.value.isPlaying,
            target = target?.position,
            yawDeg = target?.rotation?.y ?: 0f
        )
    }

    fun togglePlayMode() {
        if (_uiState.value.isPlaying) {
            stopPlayMode()
        } else {
            startPlayMode()
        }
    }

    private fun startPlayMode() {
        val currentObjects = _uiState.value.objects
        editorSnapshot = currentObjects.map { it.copy() }
        physicsWorld.reset(currentObjects)
        virtualInput = VirtualInputState()

        val result = scriptEngine.start(_uiState.value.scriptCode)
        val target = resolvePrimaryPlayerObject()
        viewportController.setChaseCameraMode(
            enabled = _uiState.value.chaseCameraEnabled,
            target = target?.position,
            yawDeg = target?.rotation?.y ?: 0f
        )

        _uiState.update {
            it.copy(
                isPlaying = true,
                scriptErrorLine = result.errorLine
            )
        }
        if (result.isValid) {
            appendLog(ConsoleLevel.INFO, "▶ Jonli Sinov boshlandi (60 FPS Fizika + Rhino JS + Virtual Joystik).")
        } else {
            appendLog(ConsoleLevel.WARN, "▶ Sinov fizika bilan boshlandi: ${result.message}")
        }
    }

    private fun stopPlayMode() {
        scriptEngine.stop()
        viewportController.stopAllAnimations()
        viewportController.clearExplosions()
        viewportController.setChaseCameraMode(enabled = false)
        virtualInput = VirtualInputState()

        if (editorSnapshot.isNotEmpty()) {
            _uiState.update { it.copy(objects = editorSnapshot, isPlaying = false) }
            viewportController.syncSceneObjects(editorSnapshot)
            physicsWorld.reset(editorSnapshot)
        } else {
            _uiState.update { it.copy(isPlaying = false) }
        }
        appendLog(ConsoleLevel.INFO, "■ Sinov to\u2018xtatildi. Muharrir holati tiklandi.")
    }

    private fun resolvePrimaryPlayerObject(): SceneObjectState? {
        val objs = _uiState.value.objects
        val selected = objs.firstOrNull { it.id == _uiState.value.selectedObjectId && !it.physics.isStatic }
        return selected ?: objs.firstOrNull { !it.physics.isStatic } ?: objs.firstOrNull()
    }

    private fun onEngineFrameTick(dt: Float, fps: Int) {
        if (_uiState.value.fps != fps) {
            _uiState.update { it.copy(fps = fps) }
        }
        if (!_uiState.value.isPlaying) return

        // 1. Run Rhino JS onUpdate(dt)
        scriptEngine.stepUpdate(dt)

        // 2. Step 3D Rigid-Body Physics & Collisions
        val stepped = physicsWorld.step(
            dt = dt,
            objects = _uiState.value.objects,
            terrainPreset = _uiState.value.environment.terrainPreset
        )
        stepped.forEach { obj ->
            viewportController.applyTransform(obj.id, obj.position, obj.rotation, obj.scale)
        }
        _uiState.update { it.copy(objects = stepped) }

        // 3. Update Dynamic Follow/Chase Camera
        if (_uiState.value.chaseCameraEnabled) {
            val target = resolvePrimaryPlayerObject()
            if (target != null) {
                viewportController.updateChaseTarget(target.position, target.rotation.y)
            }
        }
    }

    fun toggleGrid() {
        val next = !_uiState.value.showGrid
        viewportController.setGridVisible(next)
        _uiState.update { it.copy(showGrid = next) }
    }

    fun resetCamera() {
        viewportController.resetCamera()
    }

    fun togglePanelExpanded() {
        _uiState.update { it.copy(isPanelExpanded = !it.isPanelExpanded) }
    }

    fun selectTab(tab: StudioPanelTab) {
        _uiState.update { it.copy(activeTab = tab, isPanelExpanded = true) }
    }

    fun openScriptDialog(open: Boolean) {
        _uiState.update { it.copy(showScriptDialog = open) }
    }

    fun openAiBridgeDialog(open: Boolean) {
        _uiState.update { it.copy(showAiBridgeDialog = open) }
    }

    fun openProjectDialog(open: Boolean) {
        if (open) {
            _uiState.update { it.copy(savedProjects = persistence.listSavedProjects(), showProjectDialog = true) }
        } else {
            _uiState.update { it.copy(showProjectDialog = false) }
        }
    }

    fun updateScriptCode(newCode: String) {
        _uiState.update { it.copy(scriptCode = newCode, scriptErrorLine = null) }
    }

    fun validateScript(): ScriptValidationResult {
        val res = scriptEngine.validateSyntax(_uiState.value.scriptCode)
        _uiState.update { it.copy(scriptErrorLine = res.errorLine) }
        if (res.isValid) {
            appendLog(ConsoleLevel.INFO, res.message)
        } else {
            appendLog(ConsoleLevel.ERROR, res.message)
        }
        return res
    }

    fun resetScriptTemplate() {
        _uiState.update { it.copy(scriptCode = DEFAULT_STUDIO_SCRIPT, scriptErrorLine = null) }
        appendLog(ConsoleLevel.INFO, "Skript standart namunaga qaytarildi.")
    }

    fun clearConsole() {
        _uiState.update { it.copy(consoleLogs = emptyList()) }
    }

    fun renameProject(newName: String) {
        val clean = newName.trim().ifBlank { "Sahna_01" }
        _uiState.update { it.copy(projectName = clean) }
    }

    fun saveProjectLocally(projectName: String) {
        val cleanName = projectName.trim().ifBlank { _uiState.value.projectName }
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                persistence.saveProject(
                    projectName = cleanName,
                    environment = _uiState.value.environment,
                    scriptCode = _uiState.value.scriptCode,
                    objects = _uiState.value.objects
                )
            }
            _uiState.update {
                it.copy(
                    projectName = cleanName,
                    savedProjects = persistence.listSavedProjects(),
                    statusBanner = "Loyiha saqlandi: ${savedFile.name}"
                )
            }
            appendLog(ConsoleLevel.INFO, "Loyiha telefon xotirasiga saqlandi: $cleanName")
        }
    }

    fun loadSavedProject(projectName: String) {
        if (_uiState.value.isPlaying) stopPlayMode()
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) {
                persistence.loadProject(projectName)
            }
            if (bundle == null) {
                appendLog(ConsoleLevel.ERROR, "Loyiha topilmadi: $projectName")
                return@launch
            }

            // Clear old scene objects
            _uiState.value.objects.forEach { viewportController.removeObject(it.id) }

            // Rebuild Filament assets from stored .glb bytes or procedural builders
            val restoredObjects = bundle.objects.map { obj ->
                val rawBytes = bundle.glbPayloads[obj.id]
                val buffer = if (rawBytes != null) {
                    ByteBuffer.allocateDirect(rawBytes.size).apply {
                        put(rawBytes)
                        flip()
                    }
                } else {
                    when (obj.primitiveType ?: PrimitiveType.CUBE) {
                        PrimitiveType.CUBE -> ProceduralGlbBuilder.buildCubeGlb(obj.name)
                        PrimitiveType.PYRAMID -> ProceduralGlbBuilder.buildPyramidGlb(obj.name)
                        PrimitiveType.FLOOR -> ProceduralGlbBuilder.buildFloorGlb(obj.name)
                    }
                }
                val info = viewportController.loadGlbObject(obj.id, buffer)
                viewportController.applyTransform(obj.id, obj.position, obj.rotation, obj.scale)
                viewportController.setObjectVisibility(obj.id, obj.visible)
                obj.copy(nodes = info.nodes, animations = info.animations)
            }

            viewportController.applyEnvironment(bundle.environment)
            _uiState.update {
                it.copy(
                    projectName = bundle.projectName,
                    environment = bundle.environment,
                    scriptCode = bundle.scriptCode,
                    objects = restoredObjects,
                    selectedObjectId = restoredObjects.firstOrNull()?.id,
                    selectedNodeEntityId = restoredObjects.firstOrNull()?.nodes?.firstOrNull()?.entityId,
                    showProjectDialog = false,
                    statusBanner = "Loyiha yuklandi: ${bundle.projectName}"
                )
            }
            appendLog(ConsoleLevel.INFO, "Loyiha yuklandi: ${bundle.projectName} (${restoredObjects.size} obyekt)")
        }
    }

    fun exportProjectZip(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    persistence.exportProjectZip(
                        targetUri = uri,
                        projectName = _uiState.value.projectName,
                        environment = _uiState.value.environment,
                        scriptCode = _uiState.value.scriptCode,
                        objects = _uiState.value.objects
                    )
                }
            }
            res.onSuccess { count ->
                appendLog(ConsoleLevel.INFO, ".ZIP eksport muvaffaqiyatli ($count ta fayl arxivlandi).")
                _uiState.update { it.copy(statusBanner = ".ZIP eksport tayyor ($count ta fayl)") }
            }.onFailure { err ->
                appendLog(ConsoleLevel.ERROR, ".ZIP eksport xatoligi: ${err.message}")
            }
        }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun buildAiBridgePrompt(userGoal: String): String {
        val state = _uiState.value
        val objsDesc = state.objects.joinToString("\n") { obj ->
            val nodesList = if (obj.nodes.isEmpty()) "yo\u2018q" else obj.nodes.joinToString(", ") { it.name }
            val animsList = if (obj.animations.isEmpty()) "yo\u2018q" else obj.animations.joinToString(", ")
            """
            - Obyekt: "${obj.name}" (${obj.sourceLabel})
              * Joylashuv: (${"%.2f".format(obj.position.x)}, ${"%.2f".format(obj.position.y)}, ${"%.2f".format(obj.position.z)})
              * Fizika: Collider=${obj.physics.colliderShape.labelUz}, Massa=${obj.physics.mass}kg, Gravitatsiya=${obj.physics.gravityEnabled}, Statik=${obj.physics.isStatic}
              * Ichki qismlar (Nodes): [$nodesList]
              * Animatsiyalar: [$animsList]
            """.trimIndent()
        }

        return """
            Sen AAA 3D Studio (Android / Google Filament PBR + Mozilla Rhino 1.7.14 ES6) uchun professional 3D o'yin mantiqi arxitektorisan.

            === SAHNA KONTEKSTI ===
            Loyiha: ${state.projectName}
            Muhit: Relyef=${state.environment.terrainPreset.labelUz}, Quyosh=${state.environment.sunElevationDeg.toInt()}°, Tuman=${"%.3f".format(state.environment.fogDensity)}
            Sahnadagi 3D modellar:
            $objsDesc

            === FOYDALANUVCHI G'OYASI ===
            ${userGoal.ifBlank { "Asosiy obyektni virtual joystik bilan boshqarish, otish tugmasida raycast va portlash effekti chiqarish." }}

            === DVIGATELNING TAYYOR JAVASCRIPT API BUYRUQLARI ===
            1. Hayot sikli:
               - function onStart() { ... }
               - function onUpdate(dt) { ... } // dt = sekunddagi kadr vaqti
            2. Dvigatel (engine):
               - engine.getNode("Nomi") -> obyekt yoki ichki node tutqichi (null bo'lishi mumkin)
               - engine.listNodes() -> barcha tugun nomlari massivi
               - engine.move(nodeOrName, dx, dy, dz) -> siljitish
               - engine.rotate(nodeOrName, rx, ry, rz) -> gradusda aylantirish
               - engine.applyForce(nodeOrName, fx, fy, fz) -> fizika kuchini qo'llash
               - engine.raycast(ox, oy, oz, dx, dy, dz, maxDist) -> { hit, name, distance, x, y, z } yoki null
               - engine.spawnExplosion(x, y, z, radius, power) -> 3D portlash effekti va zarba to'lqini
               - engine.playAnimation(nodeOrName, animNameOrIndex) -> glTF animatsiyasini ijro etish
               - Tutqich metodlari: node.getX(), node.getY(), node.getZ(), node.setPosition(x,y,z), node.setRotation(rx,ry,rz), node.setScale(sx,sy,sz)
            3. Boshqaruv (input):
               - input.getJoystick() -> { x: -1..1, y: -1..1 }
               - input.isButtonPressed("OTISH") | input.isButtonPressed("SAKRASH") | input.isButtonPressed("HARAKAT")
            4. Konsol:
               - console.log(matn) / console.error(matn)

            TALAB: Rhino 1.7.14 da xatosiz ishlaydigan, faqat tayyor JavaScript kodini (ES5/ES6, `var` yoki `let` bilan, tashqi kutubxonalarsiz) yozib ber.
        """.trimIndent()
    }

    private fun appendLog(level: ConsoleLevel, message: String) {
        val entry = ConsoleEntry(
            id = ++logSequence,
            timestamp = timeFormat.format(Date()),
            level = level,
            message = message
        )
        _uiState.update { state ->
            state.copy(consoleLogs = (state.consoleLogs + entry).takeLast(140))
        }
    }

    override fun onCleared() {
        scriptEngine.stop()
        viewportController.destroy()
        super.onCleared()
    }
}
