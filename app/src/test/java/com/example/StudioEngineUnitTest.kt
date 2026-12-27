package com.example

import com.example.engine.filament.ProceduralGlbBuilder
import com.example.engine.filament.TerrainHeightfield
import com.example.engine.model.ColliderShape
import com.example.engine.model.PhysicsConfig
import com.example.engine.model.SceneObjectState
import com.example.engine.model.TerrainPreset
import com.example.engine.model.Vec3
import com.example.engine.model.VirtualInputState
import com.example.engine.physics.PhysicsWorld3D
import com.example.engine.scripting.RhinoScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteOrder

class StudioEngineUnitTest {

    @Test
    fun `procedural glb builder generates valid glTF 2 binary headers for terrain and explosion`() {
        val buffers = listOf(
            ProceduralGlbBuilder.buildGridGlb(),
            ProceduralGlbBuilder.buildCubeGlb(),
            ProceduralGlbBuilder.buildPyramidGlb(),
            ProceduralGlbBuilder.buildFloorGlb(),
            ProceduralGlbBuilder.buildTerrainGlb(TerrainPreset.HILLS),
            ProceduralGlbBuilder.buildTerrainGlb(TerrainPreset.MOUNTAINS),
            ProceduralGlbBuilder.buildExplosionGlb()
        )
        buffers.forEach { buffer ->
            val duplicate = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val magic = duplicate.getInt()
            val version = duplicate.getInt()
            val totalLength = duplicate.getInt()
            assertEquals(0x46546C67, magic)
            assertEquals(2, version)
            assertEquals(buffer.remaining(), totalLength)
            assertEquals(0, totalLength % 4)
        }
    }

    @Test
    fun `physics world simulates gravity, terrain contact, collisions, and raycast`() {
        val world = PhysicsWorld3D()
        val fallingCube = SceneObjectState(
            id = "cube_1",
            name = "Kubit_01",
            sourceLabel = "Primitiv",
            position = Vec3(0f, 3.0f, 0f),
            physics = PhysicsConfig(gravityEnabled = true, mass = 2f, colliderShape = ColliderShape.BOX)
        )
        val targetCube = SceneObjectState(
            id = "cube_2",
            name = "Nishon_01",
            sourceLabel = "Primitiv",
            position = Vec3(0f, 0.5f, -4.0f),
            physics = PhysicsConfig(gravityEnabled = true, mass = 2f, colliderShape = ColliderShape.SPHERE)
        )

        var objects = listOf(fallingCube, targetCube)
        world.reset(objects)

        repeat(90) {
            objects = world.step(1f / 60f, objects, TerrainPreset.FLAT)
        }

        val settledY = objects.first().position.y
        assertEquals(0.5f, settledY, 0.05f)

        val hit = world.raycast(0f, 0.5f, 0f, 0f, 0f, -1f, 15f, objects, TerrainPreset.FLAT)
        assertNotNull(hit)
        assertEquals("Nishon_01", hit?.name)
        assertTrue(TerrainHeightfield.sampleHeight(TerrainPreset.MOUNTAINS, 10f, 10f) >= 0f)
    }

    @Test
    fun `rhino phase 2 engine handles joystick, raycast, explosion, and syntax error lines`() {
        var objects = listOf(
            SceneObjectState(
                id = "cube_1",
                name = "Kubit_01",
                sourceLabel = "Primitiv",
                position = Vec3(0f, 0.5f, 0f),
                physics = PhysicsConfig(gravityEnabled = false, mass = 2f, colliderShape = ColliderShape.BOX)
            )
        )
        val input = VirtualInputState(joystickX = 1.0f, joystickY = 0f, pressedActions = setOf("OTISH"))
        val world = PhysicsWorld3D()
        world.reset(objects)
        var explosionTriggered = false
        val errors = mutableListOf<String>()

        val engine = RhinoScriptEngine(
            getObjects = { objects },
            getInputState = { input },
            updateObjectTransform = { id, pos, rot, scale ->
                objects = objects.map {
                    if (it.id == id) it.copy(position = pos, rotation = rot, scale = scale) else it
                }
            },
            onApplyForce = { id, fx, fy, fz -> world.applyForce(id, fx, fy, fz, 2f) },
            onRaycast = { ox, oy, oz, dx, dy, dz, maxD ->
                world.raycast(ox, oy, oz, dx, dy, dz, maxD, objects, TerrainPreset.FLAT)
            },
            onSpawnExplosion = { _, _, _, _, _ -> explosionTriggered = true },
            onPlayAnimation = { _, _ -> true },
            onConsoleLog = {},
            onConsoleError = { errors.add(it) }
        )

        val badScript = "var x = 1;\nvar y = (\nconsole.log(x);"
        val badValidation = engine.validateSyntax(badScript)
        assertFalse(badValidation.isValid)
        assertNotNull(badValidation.errorLine)

        val script = """
            function onUpdate(dt) {
                var kub = engine.getNode("Kubit_01");
                var joy = input.getJoystick();
                engine.move(kub, joy.x * 2.0 * dt, 0, 0);
                if (input.isButtonPressed("OTISH")) {
                    engine.spawnExplosion(0, 1, 0, 3, 10);
                }
            }
        """.trimIndent()

        assertTrue(engine.validateSyntax(script).isValid)
        assertTrue(engine.start(script).isValid)
        engine.stepUpdate(0.5f)
        engine.stop()

        assertTrue("Expected no script errors: $errors", errors.isEmpty())
        assertTrue(explosionTriggered)
        assertEquals(1.0f, objects.first().position.x, 0.01f)
    }

    @Test
    fun `default studio script runs onStart and onUpdate cleanly without Java reflection`() {
        var objects = listOf(
            SceneObjectState(
                id = "cube_1",
                name = "Kubit_01",
                sourceLabel = "Primitiv",
                position = Vec3(0f, 0.5f, 0f),
                physics = PhysicsConfig(gravityEnabled = false, mass = 2f, colliderShape = ColliderShape.BOX)
            ),
            SceneObjectState(
                id = "target_1",
                name = "Nishon_01",
                sourceLabel = "Primitiv",
                position = Vec3(0f, 0.5f, -3f),
                physics = PhysicsConfig(gravityEnabled = false, mass = 2f, colliderShape = ColliderShape.BOX)
            )
        )
        val input = VirtualInputState(joystickX = 0.5f, joystickY = -0.5f, pressedActions = setOf("OTISH", "SAKRASH"))
        val world = PhysicsWorld3D()
        world.reset(objects)
        val logs = mutableListOf<String>()
        val errors = mutableListOf<String>()
        var explosionCount = 0

        val engine = RhinoScriptEngine(
            getObjects = { objects },
            getInputState = { input },
            updateObjectTransform = { id, pos, rot, scale ->
                objects = objects.map {
                    if (it.id == id) it.copy(position = pos, rotation = rot, scale = scale) else it
                }
            },
            onApplyForce = { id, fx, fy, fz -> world.applyForce(id, fx, fy, fz, 2f) },
            onRaycast = { ox, oy, oz, dx, dy, dz, maxD ->
                world.raycast(ox, oy, oz, dx, dy, dz, maxD, objects, TerrainPreset.FLAT)
            },
            onSpawnExplosion = { _, _, _, _, _ -> explosionCount++ },
            onPlayAnimation = { _, _ -> true },
            onConsoleLog = { logs.add(it) },
            onConsoleError = { errors.add(it) }
        )

        val startRes = engine.start(com.example.engine.model.DEFAULT_STUDIO_SCRIPT)
        assertTrue("Expected DEFAULT_STUDIO_SCRIPT to start: ${startRes.message}", startRes.isValid)
        engine.stepUpdate(0.016f)
        engine.stop()

        assertTrue("Expected no script errors: $errors", errors.isEmpty())
        assertTrue("Expected onStart log", logs.any { it.contains("Kubit_01") })
        assertTrue("Expected raycast hit log", logs.any { it.contains("Nishon_01") })
        assertEquals(1, explosionCount)
    }
}
