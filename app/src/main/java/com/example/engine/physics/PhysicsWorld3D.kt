package com.example.engine.physics

import com.example.engine.filament.TerrainHeightfield
import com.example.engine.model.ColliderShape
import com.example.engine.model.RaycastHit
import com.example.engine.model.SceneObjectState
import com.example.engine.model.TerrainPreset
import com.example.engine.model.Vec3
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 60 FPS 3D rigid-body physics simulator supporting Gravity, Mass, Friction, Restitution,
 * Box/Sphere/Mesh AABB collisions, Terrain contact, Radial Explosions, and 3D Raycasting.
 */
class PhysicsWorld3D {

    private val velocities = HashMap<String, Vec3>()
    private val groundedMap = HashMap<String, Boolean>()

    fun reset(objects: List<SceneObjectState>) {
        velocities.clear()
        groundedMap.clear()
        objects.forEach {
            velocities[it.id] = Vec3()
            groundedMap[it.id] = false
        }
    }

    fun applyForce(objectId: String, fx: Float, fy: Float, fz: Float, mass: Float) {
        val safeMass = mass.coerceAtLeast(0.1f)
        val current = velocities[objectId] ?: Vec3()
        velocities[objectId] = Vec3(
            x = current.x + fx / safeMass,
            y = current.y + fy / safeMass,
            z = current.z + fz / safeMass
        )
    }

    fun applyRadialExplosion(
        originX: Float,
        originY: Float,
        originZ: Float,
        radius: Float,
        power: Float,
        objects: List<SceneObjectState>
    ) {
        val safeRadius = radius.coerceAtLeast(0.5f)
        for (obj in objects) {
            if (obj.physics.isStatic || obj.physics.colliderShape == ColliderShape.NONE) continue
            val dx = obj.position.x - originX
            val dy = (obj.position.y - originY) + 0.35f
            val dz = obj.position.z - originZ
            val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.15f)
            if (dist <= safeRadius) {
                val falloff = 1f - (dist / safeRadius)
                val impulse = power * falloff
                applyForce(
                    objectId = obj.id,
                    fx = (dx / dist) * impulse,
                    fy = (dy / dist) * impulse + impulse * 0.4f,
                    fz = (dz / dist) * impulse,
                    mass = obj.physics.mass
                )
            }
        }
    }

    fun isGrounded(objectId: String): Boolean = groundedMap[objectId] == true

    fun step(
        dt: Float,
        objects: List<SceneObjectState>,
        terrainPreset: TerrainPreset
    ): List<SceneObjectState> {
        if (objects.isEmpty()) return objects

        val mutable = objects.toMutableList()
        val indexById = HashMap<String, Int>(mutable.size)
        mutable.forEachIndexed { idx, obj -> indexById[obj.id] = idx }

        // 1. Integrate gravity, damping, and terrain/ground contact
        for (i in mutable.indices) {
            val obj = mutable[i]
            val p = obj.physics
            if (p.isStatic || p.colliderShape == ColliderShape.NONE) {
                velocities[obj.id] = Vec3()
                groundedMap[obj.id] = true
                continue
            }

            var v = velocities[obj.id] ?: Vec3()
            if (p.gravityEnabled) {
                v = v.copy(y = v.y - 9.81f * dt)
            }

            // Air damping
            val airDrag = (1f - 0.12f * dt).coerceIn(0.8f, 1f)
            v = Vec3(v.x * airDrag, v.y, v.z * airDrag)

            var nextPos = Vec3(
                x = obj.position.x + v.x * dt,
                y = obj.position.y + v.y * dt,
                z = obj.position.z + v.z * dt
            )

            // Terrain / Ground contact
            val halfH = halfExtents(obj).y
            val floorY = TerrainHeightfield.sampleHeight(terrainPreset, nextPos.x, nextPos.z)
            var isOnGround = false
            if (nextPos.y - halfH <= floorY) {
                nextPos = nextPos.copy(y = floorY + halfH)
                isOnGround = true
                if (v.y < -0.55f && p.restitution > 0.02f) {
                    v = v.copy(y = -v.y * p.restitution.coerceIn(0f, 0.95f))
                } else if (v.y < 0f) {
                    v = v.copy(y = 0f)
                }
                // Ground friction on XZ plane
                val frictionFactor = (1f - (p.friction * 8.5f * dt)).coerceIn(0f, 1f)
                v = v.copy(x = v.x * frictionFactor, z = v.z * frictionFactor)
            }

            velocities[obj.id] = v
            groundedMap[obj.id] = isOnGround
            mutable[i] = obj.copy(position = nextPos)
        }

        // 2. Pairwise 3D Collision Detection & Impulse Resolution (Box / Sphere / Mesh AABB)
        for (i in 0 until mutable.size) {
            for (j in i + 1 until mutable.size) {
                val a = mutable[i]
                val b = mutable[j]
                if (!a.visible || !b.visible) continue
                if (a.physics.colliderShape == ColliderShape.NONE || b.physics.colliderShape == ColliderShape.NONE) continue
                if (a.physics.isStatic && b.physics.isStatic) continue

                val resolution = resolvePair(a, b) ?: continue
                val normal = resolution.first
                val penetration = resolution.second

                val invMassA = if (a.physics.isStatic) 0f else 1f / a.physics.mass.coerceAtLeast(0.1f)
                val invMassB = if (b.physics.isStatic) 0f else 1f / b.physics.mass.coerceAtLeast(0.1f)
                val invMassSum = invMassA + invMassB
                if (invMassSum <= 0f) continue

                // Positional correction along minimum penetration normal
                val corr = penetration / invMassSum
                val nextPosA = if (invMassA > 0f) {
                    Vec3(
                        a.position.x - normal.x * corr * invMassA,
                        a.position.y - normal.y * corr * invMassA,
                        a.position.z - normal.z * corr * invMassA
                    )
                } else a.position

                val nextPosB = if (invMassB > 0f) {
                    Vec3(
                        b.position.x + normal.x * corr * invMassB,
                        b.position.y + normal.y * corr * invMassB,
                        b.position.z + normal.z * corr * invMassB
                    )
                } else b.position

                mutable[i] = a.copy(position = nextPosA)
                mutable[j] = b.copy(position = nextPosB)

                if (normal.y > 0.6f) groundedMap[b.id] = true
                if (normal.y < -0.6f) groundedMap[a.id] = true

                // Relative velocity impulse
                var va = velocities[a.id] ?: Vec3()
                var vb = velocities[b.id] ?: Vec3()
                val rvx = vb.x - va.x
                val rvy = vb.y - va.y
                val rvz = vb.z - va.z
                val velAlongNormal = rvx * normal.x + rvy * normal.y + rvz * normal.z

                if (velAlongNormal < 0f) {
                    val e = min(1f, max(a.physics.restitution, b.physics.restitution))
                    val jImpulse = -(1f + e) * velAlongNormal / invMassSum
                    val impulseVec = Vec3(normal.x * jImpulse, normal.y * jImpulse, normal.z * jImpulse)

                    if (invMassA > 0f) {
                        va = Vec3(
                            va.x - impulseVec.x * invMassA,
                            va.y - impulseVec.y * invMassA,
                            va.z - impulseVec.z * invMassA
                        )
                    }
                    if (invMassB > 0f) {
                        vb = Vec3(
                            vb.x + impulseVec.x * invMassB,
                            vb.y + impulseVec.y * invMassB,
                            vb.z + impulseVec.z * invMassB
                        )
                    }

                    // Tangential friction
                    val mu = (a.physics.friction + b.physics.friction) * 0.5f
                    if (mu > 0.01f) {
                        val damp = (1f - mu * 0.15f).coerceIn(0.6f, 1f)
                        if (invMassA > 0f) va = va.copy(x = va.x * damp, z = va.z * damp)
                        if (invMassB > 0f) vb = vb.copy(x = vb.x * damp, z = vb.z * damp)
                    }

                    velocities[a.id] = va
                    velocities[b.id] = vb
                }
            }
        }

        return mutable
    }

    /**
     * Returns pair(normalFromAtoB, penetrationDepth) if overlapping, null otherwise.
     */
    private fun resolvePair(a: SceneObjectState, b: SceneObjectState): Pair<Vec3, Float>? {
        val bothSpheres = a.physics.colliderShape == ColliderShape.SPHERE &&
            b.physics.colliderShape == ColliderShape.SPHERE

        return if (bothSpheres) {
            val rA = maxExtent(a)
            val rB = maxExtent(b)
            val dx = b.position.x - a.position.x
            val dy = b.position.y - a.position.y
            val dz = b.position.z - a.position.z
            val distSq = dx * dx + dy * dy + dz * dz
            val radiusSum = rA + rB
            if (distSq >= radiusSum * radiusSum) return null
            val dist = sqrt(distSq)
            val normal = if (dist > 1e-4f) Vec3(dx / dist, dy / dist, dz / dist) else Vec3(0f, 1f, 0f)
            normal to (radiusSum - dist)
        } else {
            // AABB vs AABB (covers Box and Mesh bounds)
            val extA = halfExtents(a)
            val extB = halfExtents(b)
            val dx = b.position.x - a.position.x
            val dy = b.position.y - a.position.y
            val dz = b.position.z - a.position.z

            val overlapX = (extA.x + extB.x) - abs(dx)
            if (overlapX <= 0f) return null
            val overlapY = (extA.y + extB.y) - abs(dy)
            if (overlapY <= 0f) return null
            val overlapZ = (extA.z + extB.z) - abs(dz)
            if (overlapZ <= 0f) return null

            when {
                overlapY <= overlapX && overlapY <= overlapZ -> {
                    Vec3(0f, if (dy >= 0f) 1f else -1f, 0f) to overlapY
                }
                overlapX <= overlapZ -> {
                    Vec3(if (dx >= 0f) 1f else -1f, 0f, 0f) to overlapX
                }
                else -> {
                    Vec3(0f, 0f, if (dz >= 0f) 1f else -1f) to overlapZ
                }
            }
        }
    }

    fun raycast(
        ox: Float,
        oy: Float,
        oz: Float,
        dx: Float,
        dy: Float,
        dz: Float,
        maxDistance: Float,
        objects: List<SceneObjectState>,
        terrainPreset: TerrainPreset
    ): RaycastHit? {
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-5f) return null
        val ndx = dx / len
        val ndy = dy / len
        val ndz = dz / len

        var closestDist = maxDistance.coerceAtLeast(0.1f)
        var bestHit: RaycastHit? = null

        for (obj in objects) {
            if (!obj.visible || obj.physics.colliderShape == ColliderShape.NONE) continue
            val t = if (obj.physics.colliderShape == ColliderShape.SPHERE) {
                intersectRaySphere(ox, oy, oz, ndx, ndy, ndz, obj.position, maxExtent(obj))
            } else {
                intersectRayAabb(ox, oy, oz, ndx, ndy, ndz, obj.position, halfExtents(obj))
            }
            if (t != null && t >= 0.05f && t < closestDist) {
                closestDist = t
                bestHit = RaycastHit(
                    hit = true,
                    objectId = obj.id,
                    name = obj.name,
                    distance = t,
                    x = ox + ndx * t,
                    y = oy + ndy * t,
                    z = oz + ndz * t
                )
            }
        }

        // Raymarch against Terrain heightfield
        if (terrainPreset != TerrainPreset.NONE) {
            val stepSize = 0.35f
            var t = 0.2f
            while (t < closestDist) {
                val px = ox + ndx * t
                val py = oy + ndy * t
                val pz = oz + ndz * t
                val groundY = TerrainHeightfield.sampleHeight(terrainPreset, px, pz)
                if (py <= groundY) {
                    bestHit = RaycastHit(
                        hit = true,
                        objectId = "terrain",
                        name = "Relyef_${terrainPreset.labelUz}",
                        distance = t,
                        x = px,
                        y = groundY,
                        z = pz
                    )
                    break
                }
                t += stepSize
            }
        }

        return bestHit
    }

    private fun intersectRaySphere(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        center: Vec3, radius: Float
    ): Float? {
        val ocx = ox - center.x
        val ocy = oy - center.y
        val ocz = oz - center.z
        val b = ocx * dx + ocy * dy + ocz * dz
        val c = ocx * ocx + ocy * ocy + ocz * ocz - radius * radius
        val disc = b * b - c
        if (disc < 0f) return null
        val t = -b - sqrt(disc)
        return if (t >= 0f) t else (-b + sqrt(disc)).takeIf { it >= 0f }
    }

    private fun intersectRayAabb(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        center: Vec3, ext: Vec3
    ): Float? {
        var tMin = 0f
        var tMax = Float.POSITIVE_INFINITY

        fun slab(o: Float, d: Float, minB: Float, maxB: Float): Boolean {
            if (abs(d) < 1e-6f) {
                return o in minB..maxB
            }
            var t1 = (minB - o) / d
            var t2 = (maxB - o) / d
            if (t1 > t2) {
                val tmp = t1; t1 = t2; t2 = tmp
            }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            return tMin <= tMax
        }

        if (!slab(ox, dx, center.x - ext.x, center.x + ext.x)) return null
        if (!slab(oy, dy, center.y - ext.y, center.y + ext.y)) return null
        if (!slab(oz, dz, center.z - ext.z, center.z + ext.z)) return null
        return tMin
    }

    private fun halfExtents(obj: SceneObjectState): Vec3 {
        val isFloor = obj.sourceLabel.contains("Zamin", ignoreCase = true)
        return if (isFloor) {
            Vec3(3.5f * obj.scale.x, 0.05f * obj.scale.y, 3.5f * obj.scale.z)
        } else {
            Vec3(0.5f * obj.scale.x, 0.5f * obj.scale.y, 0.5f * obj.scale.z)
        }
    }

    private fun maxExtent(obj: SceneObjectState): Float {
        val h = halfExtents(obj)
        return max(h.x, max(h.y, h.z))
    }
}
