package com.example.engine.storage

import android.content.Context
import android.net.Uri
import com.example.engine.model.ColliderShape
import com.example.engine.model.EnvironmentColorPreset
import com.example.engine.model.EnvironmentConfig
import com.example.engine.model.PhysicsConfig
import com.example.engine.model.PrimitiveType
import com.example.engine.model.SceneObjectState
import com.example.engine.model.TerrainPreset
import com.example.engine.model.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class LoadedProjectBundle(
    val projectName: String,
    val environment: EnvironmentConfig,
    val scriptCode: String,
    val objects: List<SceneObjectState>,
    val glbPayloads: Map<String, ByteArray>
)

/**
 * Handles local project persistence in app-private storage (`filesDir/projects`)
 * and complete `.zip` bundle export via zero-permission SAF (`CreateDocument`).
 */
class ProjectPersistenceManager(private val context: Context) {

    private val projectsDir: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private val assetsDir: File
        get() = File(context.filesDir, "project_assets").apply { mkdirs() }

    fun saveBinaryAsset(objectId: String, bytes: ByteArray) {
        File(assetsDir, "$objectId.glb").writeBytes(bytes)
    }

    fun loadBinaryAsset(objectId: String): ByteBuffer? {
        val file = File(assetsDir, "$objectId.glb")
        if (!file.exists()) return null
        val bytes = file.readBytes()
        return ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            flip()
        }
    }

    fun deleteBinaryAsset(objectId: String) {
        File(assetsDir, "$objectId.glb").delete()
    }

    fun listSavedProjects(): List<String> {
        return projectsDir.listFiles { f -> f.extension == "json" }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            ?: emptyList()
    }

    fun saveProject(
        projectName: String,
        environment: EnvironmentConfig,
        scriptCode: String,
        objects: List<SceneObjectState>
    ): File {
        val safeName = sanitizeName(projectName)
        val json = serializeProjectJson(safeName, environment, scriptCode, objects)
        val outFile = File(projectsDir, "$safeName.json")
        outFile.writeText(json.toString(2))
        return outFile
    }

    fun loadProject(projectName: String): LoadedProjectBundle? {
        val safeName = sanitizeName(projectName)
        val file = File(projectsDir, "$safeName.json")
        if (!file.exists()) return null
        val root = JSONObject(file.readText())

        val envObj = root.optJSONObject("environment")
        val env = if (envObj != null) {
            EnvironmentConfig(
                sunElevationDeg = envObj.optDouble("sunElevationDeg", 52.0).toFloat(),
                sunIntensity = envObj.optDouble("sunIntensity", 95000.0).toFloat(),
                fogDensity = envObj.optDouble("fogDensity", 0.0).toFloat(),
                fogColor = enumByName(envObj.optString("fogColor"), EnvironmentColorPreset.DUSK_SLATE),
                skyboxColor = enumByName(envObj.optString("skyboxColor"), EnvironmentColorPreset.STUDIO_DARK),
                terrainPreset = enumByName(envObj.optString("terrainPreset"), TerrainPreset.NONE)
            )
        } else EnvironmentConfig()

        val scriptCode = root.optString("scriptCode", "")
        val objsArray = root.optJSONArray("objects") ?: JSONArray()
        val objects = ArrayList<SceneObjectState>()
        val payloads = HashMap<String, ByteArray>()

        for (i in 0 until objsArray.length()) {
            val item = objsArray.getJSONObject(i)
            val id = item.getString("id")
            val primName = item.optString("primitiveType", "")
            val primType = if (primName.isNotBlank()) runCatching { PrimitiveType.valueOf(primName) }.getOrNull() else null
            val physJson = item.optJSONObject("physics")
            val physics = if (physJson != null) {
                PhysicsConfig(
                    gravityEnabled = physJson.optBoolean("gravityEnabled", false),
                    isStatic = physJson.optBoolean("isStatic", false),
                    mass = physJson.optDouble("mass", 1.0).toFloat(),
                    friction = physJson.optDouble("friction", 0.6).toFloat(),
                    restitution = physJson.optDouble("restitution", 0.25).toFloat(),
                    colliderShape = enumByName(physJson.optString("colliderShape"), ColliderShape.BOX)
                )
            } else PhysicsConfig()

            val state = SceneObjectState(
                id = id,
                name = item.getString("name"),
                sourceLabel = item.optString("sourceLabel", "Obyekt"),
                primitiveType = primType,
                position = readVec3(item.optJSONObject("position"), Vec3()),
                rotation = readVec3(item.optJSONObject("rotation"), Vec3()),
                scale = readVec3(item.optJSONObject("scale"), Vec3(1f, 1f, 1f)),
                visible = item.optBoolean("visible", true),
                physics = physics
            )
            objects.add(state)

            val assetFile = File(assetsDir, "$id.glb")
            if (assetFile.exists()) {
                payloads[id] = assetFile.readBytes()
            }
        }

        return LoadedProjectBundle(
            projectName = root.optString("projectName", safeName),
            environment = env,
            scriptCode = scriptCode,
            objects = objects,
            glbPayloads = payloads
        )
    }

    fun exportProjectZip(
        targetUri: Uri,
        projectName: String,
        environment: EnvironmentConfig,
        scriptCode: String,
        objects: List<SceneObjectState>
    ): Long {
        val safeName = sanitizeName(projectName)
        val projectJson = serializeProjectJson(safeName, environment, scriptCode, objects).toString(2)
        var exportedEntries = 0L

        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            ZipOutputStream(out).use { zip ->
                // 1. project.json
                zip.putNextEntry(ZipEntry("project.json"))
                zip.write(projectJson.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                exportedEntries++

                // 2. scripts/game_logic.js
                zip.putNextEntry(ZipEntry("scripts/game_logic.js"))
                zip.write(scriptCode.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                exportedEntries++

                // 3. assets/*.glb
                objects.forEach { obj ->
                    val glbFile = File(assetsDir, "${obj.id}.glb")
                    if (glbFile.exists()) {
                        val safeObjName = sanitizeName(obj.name)
                        zip.putNextEntry(ZipEntry("assets/${safeObjName}_${obj.id}.glb"))
                        zip.write(glbFile.readBytes())
                        zip.closeEntry()
                        exportedEntries++
                    }
                }

                // 4. README_STUDIO.txt
                val readme = buildString {
                    appendLine("AAA 3D Studio — Eksport Qilingan O'yin Loyihasi")
                    appendLine("Loyiha nomi: $safeName")
                    appendLine("Obyektlar soni: ${objects.size}")
                    appendLine("Relyef: ${environment.terrainPreset.labelUz}")
                    appendLine("Tarkib:")
                    appendLine("  - project.json (Sahna, transformatsiya, fizika va muhit sozlamalari)")
                    appendLine("  - scripts/game_logic.js (Rhino JS o'yin mantig'i)")
                    appendLine("  - assets/*.glb (3D modellar)")
                }
                zip.putNextEntry(ZipEntry("README_STUDIO.txt"))
                zip.write(readme.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                exportedEntries++
            }
        } ?: error("Eksport faylini ochib bo\u2018lmadi")

        return exportedEntries
    }

    private fun serializeProjectJson(
        projectName: String,
        environment: EnvironmentConfig,
        scriptCode: String,
        objects: List<SceneObjectState>
    ): JSONObject {
        val envJson = JSONObject().apply {
            put("sunElevationDeg", environment.sunElevationDeg.toDouble())
            put("sunIntensity", environment.sunIntensity.toDouble())
            put("fogDensity", environment.fogDensity.toDouble())
            put("fogColor", environment.fogColor.name)
            put("skyboxColor", environment.skyboxColor.name)
            put("terrainPreset", environment.terrainPreset.name)
        }

        val objsArray = JSONArray()
        objects.forEach { obj ->
            objsArray.put(JSONObject().apply {
                put("id", obj.id)
                put("name", obj.name)
                put("sourceLabel", obj.sourceLabel)
                put("primitiveType", obj.primitiveType?.name ?: "")
                put("visible", obj.visible)
                put("position", writeVec3(obj.position))
                put("rotation", writeVec3(obj.rotation))
                put("scale", writeVec3(obj.scale))
                put("physics", JSONObject().apply {
                    put("gravityEnabled", obj.physics.gravityEnabled)
                    put("isStatic", obj.physics.isStatic)
                    put("mass", obj.physics.mass.toDouble())
                    put("friction", obj.physics.friction.toDouble())
                    put("restitution", obj.physics.restitution.toDouble())
                    put("colliderShape", obj.physics.colliderShape.name)
                })
            })
        }

        return JSONObject().apply {
            put("studio", "AAA 3D Studio")
            put("version", 2)
            put("projectName", projectName)
            put("environment", envJson)
            put("scriptCode", scriptCode)
            put("objects", objsArray)
        }
    }

    private fun writeVec3(v: Vec3): JSONObject = JSONObject().apply {
        put("x", v.x.toDouble())
        put("y", v.y.toDouble())
        put("z", v.z.toDouble())
    }

    private fun readVec3(json: JSONObject?, fallback: Vec3): Vec3 {
        if (json == null) return fallback
        return Vec3(
            x = json.optDouble("x", fallback.x.toDouble()).toFloat(),
            y = json.optDouble("y", fallback.y.toDouble()).toFloat(),
            z = json.optDouble("z", fallback.z.toDouble()).toFloat()
        )
    }

    private inline fun <reified T : Enum<T>> enumByName(name: String, default: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    private fun sanitizeName(raw: String): String {
        return raw.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "Sahna_01" }
    }
}
