package com.example.engine.scripting

import com.example.engine.model.RaycastHit
import com.example.engine.model.SceneObjectState
import com.example.engine.model.Vec3
import com.example.engine.model.VirtualInputState
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function as RhinoFunction
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined

data class ScriptValidationResult(
    val isValid: Boolean,
    val errorLine: Int? = null,
    val message: String
)

/**
 * Native Kotlin <-> Mozilla Rhino 1.7.14 JavaScript Engine.
 *
 * Uses pure Rhino [ScriptableObject] + [BaseFunction] + [Context.newArray] bindings
 * instead of `Context.javaToJS` / `NativeJavaObject`, avoiding `org.mozilla.javascript.JavaMembers`
 * which references `javax.lang.model.SourceVersion` (not present in Android ART).
 */
class RhinoScriptEngine(
    private val getObjects: () -> List<SceneObjectState>,
    private val getInputState: () -> VirtualInputState,
    private val updateObjectTransform: (id: String, position: Vec3, rotation: Vec3, scale: Vec3) -> Unit,
    private val onApplyForce: (id: String, fx: Float, fy: Float, fz: Float) -> Unit,
    private val onRaycast: (ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float) -> RaycastHit?,
    private val onSpawnExplosion: (x: Float, y: Float, z: Float, radius: Float, power: Float) -> Unit,
    private val onPlayAnimation: (id: String, animNameOrIndex: String) -> Boolean,
    private val onConsoleLog: (String) -> Unit,
    private val onConsoleError: (String) -> Unit
) {
    private var scope: Scriptable? = null
    private var updateFunction: RhinoFunction? = null
    private var isRunning = false

    fun validateSyntax(scriptSource: String): ScriptValidationResult {
        val ctx = Context.enter()
        return try {
            ctx.optimizationLevel = -1 // Required on Android ART/Dalvik
            ctx.languageVersion = Context.VERSION_ES6
            ctx.wrapFactory.isJavaPrimitiveWrap = false
            ctx.compileString(scriptSource, "studio_script.js", 1, null)
            ScriptValidationResult(
                isValid = true,
                errorLine = null,
                message = "Sintaksis to\u2018g\u2018ri (0 ta xato)"
            )
        } catch (e: RhinoException) {
            val line = e.lineNumber().coerceAtLeast(1)
            ScriptValidationResult(
                isValid = false,
                errorLine = line,
                message = "$line-qator, ${e.columnNumber()}-ustun: ${e.details()}"
            )
        } catch (e: Exception) {
            ScriptValidationResult(
                isValid = false,
                errorLine = 1,
                message = e.message ?: "Noma\u2018lum sintaksis xatosi"
            )
        } finally {
            Context.exit()
        }
    }

    fun start(scriptSource: String): ScriptValidationResult {
        stop()
        val ctx = Context.enter()
        return try {
            ctx.optimizationLevel = -1
            ctx.languageVersion = Context.VERSION_ES6
            ctx.wrapFactory.isJavaPrimitiveWrap = false
            val newScope = ctx.initStandardObjects()

            val engineObj = buildEngineScriptObject(ctx, newScope)
            val inputObj = buildInputScriptObject(ctx, newScope)
            val consoleObj = buildConsoleScriptObject(ctx, newScope)

            ScriptableObject.putProperty(newScope, "engine", engineObj)
            ScriptableObject.putProperty(newScope, "scene", engineObj)
            ScriptableObject.putProperty(newScope, "input", inputObj)
            ScriptableObject.putProperty(newScope, "console", consoleObj)

            ctx.evaluateString(newScope, scriptSource, "studio_script.js", 1, null)

            val onStartProp = newScope.get("onStart", newScope)
            if (onStartProp is RhinoFunction) {
                onStartProp.call(ctx, newScope, newScope, emptyArray())
            }

            val onUpdateProp = newScope.get("onUpdate", newScope)
            updateFunction = onUpdateProp as? RhinoFunction
            scope = newScope
            isRunning = true
            ScriptValidationResult(isValid = true, message = "Skript ishga tushdi")
        } catch (e: RhinoException) {
            val line = e.lineNumber().coerceAtLeast(1)
            val msg = "Skript xatosi ($line-qator): ${e.details()}"
            onConsoleError(msg)
            ScriptValidationResult(isValid = false, errorLine = line, message = msg)
        } catch (e: Exception) {
            val msg = "Skript xatosi: ${e.message ?: "Noma\u2018lum xato"}"
            onConsoleError(msg)
            ScriptValidationResult(isValid = false, errorLine = 1, message = msg)
        } finally {
            Context.exit()
        }
    }

    fun stepUpdate(dt: Float) {
        if (!isRunning) return
        val currentScope = scope ?: return
        val fn = updateFunction ?: return

        val ctx = Context.enter()
        try {
            ctx.optimizationLevel = -1
            ctx.languageVersion = Context.VERSION_ES6
            ctx.wrapFactory.isJavaPrimitiveWrap = false
            fn.call(ctx, currentScope, currentScope, arrayOf(dt.toDouble()))
        } catch (e: RhinoException) {
            onConsoleError("Runtime xatolik (${e.lineNumber()}-qator): ${e.details()}")
            stop()
        } catch (e: Exception) {
            onConsoleError("Runtime xatolik: ${e.message ?: "Noma\u2018lum xato"}")
            stop()
        } finally {
            Context.exit()
        }
    }

    fun stop() {
        scope = null
        updateFunction = null
        isRunning = false
    }

    private fun buildConsoleScriptObject(ctx: Context, rootScope: Scriptable): Scriptable {
        val obj = ctx.newObject(rootScope)
        ScriptableObject.putProperty(obj, "log", jsFn { _, _, _, args ->
            val msg = args.firstOrNull()?.let { Context.toString(it) } ?: "null"
            onConsoleLog(msg)
            Undefined.instance
        })
        ScriptableObject.putProperty(obj, "error", jsFn { _, _, _, args ->
            val msg = args.firstOrNull()?.let { Context.toString(it) } ?: "null"
            onConsoleError(msg)
            Undefined.instance
        })
        return obj
    }

    private fun buildInputScriptObject(ctx: Context, rootScope: Scriptable): Scriptable {
        val obj = ctx.newObject(rootScope)
        ScriptableObject.putProperty(obj, "getJoystick", jsFn { cx, s, _, _ ->
            val input = getInputState()
            val joy = cx.newObject(s)
            ScriptableObject.putProperty(joy, "x", input.joystickX.toDouble())
            ScriptableObject.putProperty(joy, "y", input.joystickY.toDouble())
            joy
        })
        ScriptableObject.putProperty(obj, "isButtonPressed", jsFn { _, _, _, args ->
            val rawName = args.firstOrNull()?.let { Context.toString(it) } ?: ""
            val normalized = rawName.trim().uppercase()
            val mapped = when (normalized) {
                "FIRE", "SHOOT", "OTISH" -> "OTISH"
                "JUMP", "SAKRASH" -> "SAKRASH"
                "ACTION", "MOVE", "HARAKAT" -> "HARAKAT"
                else -> normalized
            }
            getInputState().pressedActions.contains(mapped)
        })
        return obj
    }

    private fun buildEngineScriptObject(ctx: Context, rootScope: Scriptable): Scriptable {
        val obj = ctx.newObject(rootScope)

        val getNodeFn = jsFn { cx, s, _, args ->
            val name = args.firstOrNull()?.let { Context.toString(it) } ?: return@jsFn null
            resolveNodeByName(name)?.let { (objectId, nodeName) ->
                buildNodeHandle(cx, s, objectId, nodeName)
            }
        }
        ScriptableObject.putProperty(obj, "getNode", getNodeFn)
        ScriptableObject.putProperty(obj, "getObject", getNodeFn)

        ScriptableObject.putProperty(obj, "listNodes", jsFn { cx, s, _, _ ->
            val names = getObjects().flatMap { item ->
                listOf(item.name) + item.nodes.map { it.name }
            }.distinct()
            cx.newArray(s, names.toTypedArray<Any?>())
        })

        ScriptableObject.putProperty(obj, "listObjects", jsFn { cx, s, _, _ ->
            val names = getObjects().map { it.name }
            cx.newArray(s, names.toTypedArray<Any?>())
        })

        ScriptableObject.putProperty(obj, "move", jsFn { _, _, _, args ->
            val id = resolveObjectId(args.getOrNull(0)) ?: return@jsFn Undefined.instance
            val current = getObjects().firstOrNull { it.id == id } ?: return@jsFn Undefined.instance
            val dx = argDouble(args, 1).toFloat()
            val dy = argDouble(args, 2).toFloat()
            val dz = argDouble(args, 3).toFloat()
            updateObjectTransform(
                id,
                Vec3(current.position.x + dx, current.position.y + dy, current.position.z + dz),
                current.rotation,
                current.scale
            )
            Undefined.instance
        })

        ScriptableObject.putProperty(obj, "rotate", jsFn { _, _, _, args ->
            val id = resolveObjectId(args.getOrNull(0)) ?: return@jsFn Undefined.instance
            val current = getObjects().firstOrNull { it.id == id } ?: return@jsFn Undefined.instance
            val rx = argDouble(args, 1).toFloat()
            val ry = argDouble(args, 2).toFloat()
            val rz = argDouble(args, 3).toFloat()
            updateObjectTransform(
                id,
                current.position,
                Vec3(
                    (current.rotation.x + rx) % 360f,
                    (current.rotation.y + ry) % 360f,
                    (current.rotation.z + rz) % 360f
                ),
                current.scale
            )
            Undefined.instance
        })

        ScriptableObject.putProperty(obj, "applyForce", jsFn { _, _, _, args ->
            val id = resolveObjectId(args.getOrNull(0)) ?: return@jsFn Undefined.instance
            onApplyForce(
                id,
                argDouble(args, 1).toFloat(),
                argDouble(args, 2).toFloat(),
                argDouble(args, 3).toFloat()
            )
            Undefined.instance
        })

        ScriptableObject.putProperty(obj, "raycast", jsFn { cx, s, _, args ->
            val hit = onRaycast(
                argDouble(args, 0).toFloat(),
                argDouble(args, 1).toFloat(),
                argDouble(args, 2).toFloat(),
                argDouble(args, 3).toFloat(),
                argDouble(args, 4).toFloat(),
                argDouble(args, 5).toFloat(),
                argDouble(args, 6, default = 25.0).toFloat()
            ) ?: return@jsFn null
            val hitObj = cx.newObject(s)
            ScriptableObject.putProperty(hitObj, "hit", true)
            ScriptableObject.putProperty(hitObj, "name", hit.name)
            ScriptableObject.putProperty(hitObj, "distance", hit.distance.toDouble())
            ScriptableObject.putProperty(hitObj, "x", hit.x.toDouble())
            ScriptableObject.putProperty(hitObj, "y", hit.y.toDouble())
            ScriptableObject.putProperty(hitObj, "z", hit.z.toDouble())
            hitObj
        })

        ScriptableObject.putProperty(obj, "spawnExplosion", jsFn { _, _, _, args ->
            onSpawnExplosion(
                argDouble(args, 0).toFloat(),
                argDouble(args, 1).toFloat(),
                argDouble(args, 2).toFloat(),
                argDouble(args, 3, default = 3.0).toFloat(),
                argDouble(args, 4, default = 10.0).toFloat()
            )
            Undefined.instance
        })

        ScriptableObject.putProperty(obj, "playAnimation", jsFn { _, _, _, args ->
            val id = resolveObjectId(args.getOrNull(0)) ?: return@jsFn false
            val anim = args.getOrNull(1)?.let { Context.toString(it) } ?: "0"
            onPlayAnimation(id, anim)
        })

        return obj
    }

    private fun buildNodeHandle(
        ctx: Context,
        rootScope: Scriptable,
        objectId: String,
        nodeName: String
    ): Scriptable {
        val handle = ctx.newObject(rootScope)
        ScriptableObject.putProperty(handle, "__objectId", objectId)

        fun current(): SceneObjectState? = getObjects().firstOrNull { it.id == objectId }

        ScriptableObject.putProperty(handle, "getName", jsFn { _, _, _, _ ->
            current()?.name ?: nodeName
        })
        ScriptableObject.putProperty(handle, "getX", jsFn { _, _, _, _ ->
            (current()?.position?.x ?: 0f).toDouble()
        })
        ScriptableObject.putProperty(handle, "getY", jsFn { _, _, _, _ ->
            (current()?.position?.y ?: 0f).toDouble()
        })
        ScriptableObject.putProperty(handle, "getZ", jsFn { _, _, _, _ ->
            (current()?.position?.z ?: 0f).toDouble()
        })
        ScriptableObject.putProperty(handle, "setPosition", jsFn { _, _, _, args ->
            val obj = current() ?: return@jsFn Undefined.instance
            updateObjectTransform(
                obj.id,
                Vec3(argDouble(args, 0).toFloat(), argDouble(args, 1).toFloat(), argDouble(args, 2).toFloat()),
                obj.rotation,
                obj.scale
            )
            Undefined.instance
        })
        ScriptableObject.putProperty(handle, "translate", jsFn { _, _, _, args ->
            val obj = current() ?: return@jsFn Undefined.instance
            updateObjectTransform(
                obj.id,
                Vec3(
                    obj.position.x + argDouble(args, 0).toFloat(),
                    obj.position.y + argDouble(args, 1).toFloat(),
                    obj.position.z + argDouble(args, 2).toFloat()
                ),
                obj.rotation,
                obj.scale
            )
            Undefined.instance
        })
        ScriptableObject.putProperty(handle, "setRotation", jsFn { _, _, _, args ->
            val obj = current() ?: return@jsFn Undefined.instance
            updateObjectTransform(
                obj.id,
                obj.position,
                Vec3(argDouble(args, 0).toFloat(), argDouble(args, 1).toFloat(), argDouble(args, 2).toFloat()),
                obj.scale
            )
            Undefined.instance
        })
        ScriptableObject.putProperty(handle, "rotate", jsFn { _, _, _, args ->
            val obj = current() ?: return@jsFn Undefined.instance
            updateObjectTransform(
                obj.id,
                obj.position,
                Vec3(
                    (obj.rotation.x + argDouble(args, 0).toFloat()) % 360f,
                    (obj.rotation.y + argDouble(args, 1).toFloat()) % 360f,
                    (obj.rotation.z + argDouble(args, 2).toFloat()) % 360f
                ),
                obj.scale
            )
            Undefined.instance
        })
        ScriptableObject.putProperty(handle, "setScale", jsFn { _, _, _, args ->
            val obj = current() ?: return@jsFn Undefined.instance
            updateObjectTransform(
                obj.id,
                obj.position,
                obj.rotation,
                Vec3(
                    argDouble(args, 0, default = 1.0).toFloat().coerceAtLeast(0.05f),
                    argDouble(args, 1, default = 1.0).toFloat().coerceAtLeast(0.05f),
                    argDouble(args, 2, default = 1.0).toFloat().coerceAtLeast(0.05f)
                )
            )
            Undefined.instance
        })
        ScriptableObject.putProperty(handle, "applyForce", jsFn { _, _, _, args ->
            onApplyForce(
                objectId,
                argDouble(args, 0).toFloat(),
                argDouble(args, 1).toFloat(),
                argDouble(args, 2).toFloat()
            )
            Undefined.instance
        })

        return handle
    }

    private fun resolveNodeByName(name: String): Pair<String, String>? {
        val objects = getObjects()
        val byRoot = objects.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (byRoot != null) return byRoot.id to byRoot.name

        val byChildNode = objects.firstOrNull { obj ->
            obj.nodes.any { it.name.equals(name, ignoreCase = true) }
        }
        return byChildNode?.let { it.id to name }
    }

    private fun resolveObjectId(arg: Any?): String? {
        return when (arg) {
            is Scriptable -> {
                val idVal = ScriptableObject.getProperty(arg, "__objectId")
                if (idVal != Scriptable.NOT_FOUND && idVal != null) Context.toString(idVal) else null
            }
            is String -> resolveNodeByName(arg)?.first
            else -> null
        }
    }

    private fun argDouble(args: Array<out Any?>, index: Int, default: Double = 0.0): Double {
        val raw = args.getOrNull(index) ?: return default
        val num = Context.toNumber(raw)
        return if (num.isNaN() || num.isInfinite()) default else num
    }

    private inline fun jsFn(
        crossinline block: (ctx: Context, scope: Scriptable, thisObj: Scriptable?, args: Array<out Any?>) -> Any?
    ): BaseFunction {
        return object : BaseFunction() {
            override fun call(
                cx: Context,
                scope: Scriptable,
                thisObj: Scriptable?,
                args: Array<out Any?>
            ): Any? = block(cx, scope, thisObj, args)
        }
    }
}
