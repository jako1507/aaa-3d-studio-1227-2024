package com.example.engine.model

enum class ColliderShape(val labelUz: String) {
    NONE("Yo\u2018q"),
    BOX("Box (Quti)"),
    SPHERE("Sphere (Sfera)"),
    MESH("Mesh (Aniq)")
}

enum class TerrainPreset(val labelUz: String) {
    NONE("Yo\u2018q"),
    FLAT("Tekis yer"),
    HILLS("Adirlik"),
    MOUNTAINS("Tog\u2018li yer")
}

enum class EnvironmentColorPreset(
    val labelUz: String,
    val r: Float,
    val g: Float,
    val b: Float
) {
    STUDIO_DARK("To\u2018q studiya", 0.071f, 0.071f, 0.078f),
    DUSK_SLATE("Shom ko\u2018ki", 0.11f, 0.14f, 0.21f),
    DAYLIGHT_SKY("Kunduzgi osmon", 0.34f, 0.51f, 0.72f),
    DESERT_HAZE("Cho\u2018l tumani", 0.38f, 0.32f, 0.26f),
    NIGHT_MIST("Tungi tuman", 0.04f, 0.05f, 0.08f)
}

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

data class PhysicsConfig(
    val gravityEnabled: Boolean = false,
    val isStatic: Boolean = false,
    val mass: Float = 1.0f,
    val friction: Float = 0.6f,
    val restitution: Float = 0.25f,
    val colliderShape: ColliderShape = ColliderShape.BOX
)

data class EnvironmentConfig(
    val sunElevationDeg: Float = 52f,
    val sunIntensity: Float = 95_000f,
    val fogDensity: Float = 0.0f,
    val fogColor: EnvironmentColorPreset = EnvironmentColorPreset.DUSK_SLATE,
    val skyboxColor: EnvironmentColorPreset = EnvironmentColorPreset.STUDIO_DARK,
    val terrainPreset: TerrainPreset = TerrainPreset.NONE
)

enum class PrimitiveType(val labelUz: String, val defaultName: String) {
    CUBE("Kub", "Kubit"),
    PYRAMID("Piramida", "Piramida"),
    FLOOR("Zamin tekisligi", "Zamin")
}

data class SceneNodeInfo(
    val entityId: Int,
    val name: String,
    val depth: Int,
    val hasRenderable: Boolean
)

data class SceneObjectState(
    val id: String,
    val name: String,
    val sourceLabel: String,
    val primitiveType: PrimitiveType? = null,
    val position: Vec3 = Vec3(),
    val rotation: Vec3 = Vec3(),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val visible: Boolean = true,
    val physics: PhysicsConfig = PhysicsConfig(),
    val nodes: List<SceneNodeInfo> = emptyList(),
    val animations: List<String> = emptyList(),
    val isExpandedInTree: Boolean = true
)

enum class ConsoleLevel {
    INFO,
    WARN,
    ERROR
}

data class ConsoleEntry(
    val id: Long,
    val timestamp: String,
    val level: ConsoleLevel,
    val message: String
)

enum class StudioPanelTab(val labelUz: String) {
    SCENE_TREE("Sahna"),
    INSPECTOR("Inspektor"),
    ENVIRONMENT("Muhit"),
    CONSOLE("Konsol")
}

enum class GameActionButton(val key: String, val labelUz: String) {
    ACTION("HARAKAT", "Harakat"),
    FIRE("OTISH", "Otish"),
    JUMP("SAKRASH", "Sakrash")
}

data class VirtualInputState(
    val joystickX: Float = 0f,
    val joystickY: Float = 0f,
    val pressedActions: Set<String> = emptySet()
)

data class RaycastHit(
    val hit: Boolean,
    val objectId: String,
    val name: String,
    val distance: Float,
    val x: Float,
    val y: Float,
    val z: Float
)

const val DEFAULT_STUDIO_SCRIPT: String = """// AAA 3D Studio — Rhino JS O'yin Dvigateli (2-Bosqich)
// API: engine.getNode(nomi), engine.move(obyekt, dx, dy, dz), engine.rotate(obyekt, rx, ry, rz),
// engine.applyForce(obyekt, fx, fy, fz), engine.raycast(ox, oy, oz, dx, dy, dz, masofa),
// engine.spawnExplosion(x, y, z, radius, kuch), engine.playAnimation(obyekt, animatsiya),
// input.getJoystick() -> {x, y}, input.isButtonPressed("OTISH" | "SAKRASH" | "HARAKAT")

var vaqt = 0;
var otishCooldown = 0;

function onStart() {
    console.log("AAA O'yin mantiqi ishga tushdi. Tugunlar: " + engine.listNodes().join(", "));
}

function onUpdate(dt) {
    vaqt += dt;
    if (otishCooldown > 0) otishCooldown -= dt;

    var kub = engine.getNode("Kubit_01");
    if (kub == null) return;

    // Virtual joystik bilan boshqarish
    var joy = input.getJoystick();
    var tezlik = 4.5;
    if (Math.abs(joy.x) > 0.05 || Math.abs(joy.y) > 0.05) {
        engine.move(kub, joy.x * tezlik * dt, 0, joy.y * tezlik * dt);
        engine.rotate(kub, 0, joy.x * 120 * dt, 0);
    }

    // Sakrash tugmasi
    if (input.isButtonPressed("SAKRASH")) {
        engine.applyForce(kub, 0, 18 * dt, 0);
    }

    // Otish (Raycast + Portlash)
    if (input.isButtonPressed("OTISH") && otishCooldown <= 0) {
        otishCooldown = 0.45;
        var hit = engine.raycast(kub.getX(), kub.getY() + 0.5, kub.getZ(), 0, 0, -1, 15);
        if (hit != null) {
            console.log("Nishon urildi: " + hit.name + " (" + hit.distance.toFixed(2) + "m)");
            engine.spawnExplosion(hit.x, hit.y, hit.z, 3.0, 12.0);
        } else {
            engine.spawnExplosion(kub.getX(), kub.getY() + 0.5, kub.getZ() - 2.0, 2.5, 8.0);
        }
    }
}
"""
