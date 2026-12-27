package com.example.engine.filament

import com.example.engine.model.TerrainPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared analytical heightfield used by both the 3D Terrain mesh builder and the 3D Physics / Raycast engine.
 */
object TerrainHeightfield {
    const val HALF_SIZE = 24f

    fun sampleHeight(preset: TerrainPreset, x: Float, z: Float): Float {
        return when (preset) {
            TerrainPreset.NONE -> 0f
            TerrainPreset.FLAT -> 0f
            TerrainPreset.HILLS -> {
                val h1 = sin(x * 0.22f) * cos(z * 0.22f) * 1.4f
                val h2 = sin((x + z) * 0.12f) * 0.65f
                (h1 + h2).coerceAtLeast(-0.8f)
            }
            TerrainPreset.MOUNTAINS -> {
                val distCenter = sqrt(x * x + z * z)
                val centerFlatten = ((distCenter - 3.0f) / 4.5f).coerceIn(0f, 1f)
                val ridge = kotlin.math.abs(sin(x * 0.18f) * cos(z * 0.16f)) * 4.8f
                val detail = sin(x * 0.45f + 1.2f) * sin(z * 0.42f) * 1.1f
                (ridge + detail) * centerFlatten
            }
        }
    }
}

/**
 * Pure Kotlin glTF 2.0 binary (.glb) generator for studio primitives, 3D grid, heightmap terrains, and explosion VFX.
 */
object ProceduralGlbBuilder {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val GLB_VERSION = 2
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    fun buildGridGlb(halfExtent: Int = 12, step: Float = 1.0f): ByteBuffer {
        val positions = ArrayList<Float>()
        val colors = ArrayList<Float>()

        val limit = halfExtent * step
        for (i in -halfExtent..halfExtent) {
            val offset = i * step
            val isOrigin = i == 0
            val isMajor = i % 5 == 0

            if (isOrigin) {
                addLine(
                    positions, colors,
                    0f, 0.004f, -limit,
                    0f, 0.004f, limit,
                    0.23f, 0.51f, 0.96f, 1.0f
                )
            } else {
                val c = if (isMajor) 0.28f else 0.17f
                addLine(
                    positions, colors,
                    offset, 0.002f, -limit,
                    offset, 0.002f, limit,
                    c, c, c + 0.02f, 1.0f
                )
            }

            if (isOrigin) {
                addLine(
                    positions, colors,
                    -limit, 0.004f, 0f,
                    limit, 0.004f, 0f,
                    0.94f, 0.27f, 0.27f, 1.0f
                )
            } else {
                val c = if (isMajor) 0.28f else 0.17f
                addLine(
                    positions, colors,
                    -limit, 0.002f, offset,
                    limit, 0.002f, offset,
                    c, c, c + 0.02f, 1.0f
                )
            }
        }

        val vertexCount = positions.size / 3
        val posArray = positions.toFloatArray()
        val colArray = colors.toFloatArray()

        val posBytes = posArray.size * 4
        val colBytes = colArray.size * 4
        val binPaddedSize = align4(posBytes + colBytes)

        val binBuffer = ByteBuffer.allocate(binPaddedSize).order(ByteOrder.LITTLE_ENDIAN)
        for (v in posArray) binBuffer.putFloat(v)
        for (v in colArray) binBuffer.putFloat(v)
        while (binBuffer.position() < binPaddedSize) binBuffer.put(0)

        val (minPos, maxPos) = computeBounds(posArray)

        val json = """
            {
              "asset": { "version": "2.0", "generator": "AAA 3D Studio" },
              "extensionsUsed": ["KHR_materials_unlit"],
              "scene": 0,
              "scenes": [{ "nodes": [0] }],
              "nodes": [{ "mesh": 0, "name": "ZaminTori" }],
              "meshes": [{
                "name": "ZaminToriMesh",
                "primitives": [{
                  "attributes": { "POSITION": 0, "COLOR_0": 1 },
                  "material": 0,
                  "mode": 1
                }]
              }],
              "materials": [{
                "name": "GridUnlitMaterial",
                "pbrMetallicRoughness": {
                  "baseColorFactor": [1.0, 1.0, 1.0, 1.0],
                  "metallicFactor": 0.0,
                  "roughnessFactor": 1.0
                },
                "extensions": { "KHR_materials_unlit": {} }
              }],
              "buffers": [{ "byteLength": $binPaddedSize }],
              "bufferViews": [
                { "buffer": 0, "byteOffset": 0, "byteLength": $posBytes, "target": 34962 },
                { "buffer": 0, "byteOffset": $posBytes, "byteLength": $colBytes, "target": 34962 }
              ],
              "accessors": [
                {
                  "bufferView": 0,
                  "componentType": 5126,
                  "count": $vertexCount,
                  "type": "VEC3",
                  "min": [${minPos[0]}, ${minPos[1]}, ${minPos[2]}],
                  "max": [${maxPos[0]}, ${maxPos[1]}, ${maxPos[2]}]
                },
                {
                  "bufferView": 1,
                  "componentType": 5126,
                  "count": $vertexCount,
                  "type": "VEC4"
                }
              ]
            }
        """.trimIndent()

        return packGlb(json, binBuffer.array())
    }

    fun buildTerrainGlb(preset: TerrainPreset, segments: Int = 36): ByteBuffer {
        val half = TerrainHeightfield.HALF_SIZE
        val step = (half * 2f) / segments
        val vertsPerRow = segments + 1
        val vertexCount = vertsPerRow * vertsPerRow

        val positions = FloatArray(vertexCount * 3)
        val normals = FloatArray(vertexCount * 3)

        for (rz in 0..segments) {
            val z = -half + rz * step
            for (rx in 0..segments) {
                val x = -half + rx * step
                val y = TerrainHeightfield.sampleHeight(preset, x, z)
                val idx = (rz * vertsPerRow + rx) * 3
                positions[idx] = x
                positions[idx + 1] = y
                positions[idx + 2] = z

                // Finite difference normal
                val eps = 0.25f
                val hL = TerrainHeightfield.sampleHeight(preset, x - eps, z)
                val hR = TerrainHeightfield.sampleHeight(preset, x + eps, z)
                val hD = TerrainHeightfield.sampleHeight(preset, x, z - eps)
                val hU = TerrainHeightfield.sampleHeight(preset, x, z + eps)
                val nx = hL - hR
                val ny = 2f * eps
                val nz = hD - hU
                val len = max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
                normals[idx] = nx / len
                normals[idx + 1] = ny / len
                normals[idx + 2] = nz / len
            }
        }

        val indices = ShortArray(segments * segments * 6)
        var ptr = 0
        for (rz in 0 until segments) {
            for (rx in 0 until segments) {
                val tl = (rz * vertsPerRow + rx).toShort()
                val tr = (tl + 1).toShort()
                val bl = ((rz + 1) * vertsPerRow + rx).toShort()
                val br = (bl + 1).toShort()
                indices[ptr++] = tl
                indices[ptr++] = bl
                indices[ptr++] = tr
                indices[ptr++] = tr
                indices[ptr++] = bl
                indices[ptr++] = br
            }
        }

        val color = when (preset) {
            TerrainPreset.FLAT -> floatArrayOf(0.20f, 0.22f, 0.25f, 1.0f)
            TerrainPreset.HILLS -> floatArrayOf(0.21f, 0.34f, 0.24f, 1.0f)
            TerrainPreset.MOUNTAINS -> floatArrayOf(0.32f, 0.31f, 0.30f, 1.0f)
            TerrainPreset.NONE -> floatArrayOf(0.2f, 0.2f, 0.2f, 1.0f)
        }
        return buildIndexedMeshGlb(
            nodeName = "Relyef_${preset.name}",
            positions = positions,
            normals = normals,
            indices = indices,
            colorRgba = color,
            metallic = 0.04f,
            roughness = 0.90f
        )
    }

    fun buildExplosionGlb(): ByteBuffer {
        // Low-poly icosahedron-style octahedral burst sphere
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val indices = ArrayList<Short>()

        val stacks = 6
        val slices = 10
        for (i in 0..stacks) {
            val phi = Math.PI * i / stacks
            for (j in 0..slices) {
                val theta = 2.0 * Math.PI * j / slices
                val x = (sin(phi) * cos(theta)).toFloat()
                val y = cos(phi).toFloat()
                val z = (sin(phi) * sin(theta)).toFloat()
                positions.add(x); positions.add(y); positions.add(z)
                normals.add(x); normals.add(y); normals.add(z)
            }
        }

        val row = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * row + j).toShort()
                val b = ((i + 1) * row + j).toShort()
                val c = ((i + 1) * row + j + 1).toShort()
                val d = (i * row + j + 1).toShort()
                indices.add(a); indices.add(b); indices.add(d)
                indices.add(b); indices.add(c); indices.add(d)
            }
        }

        return buildIndexedMeshGlb(
            nodeName = "PortlashVFX",
            positions = positions.toFloatArray(),
            normals = normals.toFloatArray(),
            indices = indices.toShortArray(),
            colorRgba = floatArrayOf(0.98f, 0.45f, 0.12f, 0.85f),
            metallic = 0.0f,
            roughness = 0.25f,
            emissiveFactor = floatArrayOf(0.95f, 0.35f, 0.06f)
        )
    }

    fun buildCubeGlb(
        nodeName: String = "Kubit",
        colorRgba: FloatArray = floatArrayOf(0.23f, 0.51f, 0.96f, 1.0f),
        metallic: Float = 0.25f,
        roughness: Float = 0.35f
    ): ByteBuffer {
        val h = 0.5f
        val positions = floatArrayOf(
            -h, -h,  h,   h, -h,  h,   h,  h,  h,  -h,  h,  h,
             h, -h, -h,  -h, -h, -h,  -h,  h, -h,   h,  h, -h,
            -h,  h,  h,   h,  h,  h,   h,  h, -h,  -h,  h, -h,
            -h, -h, -h,   h, -h, -h,   h, -h,  h,  -h, -h,  h,
             h, -h,  h,   h, -h, -h,   h,  h, -h,   h,  h,  h,
            -h, -h, -h,  -h, -h,  h,  -h,  h,  h,  -h,  h, -h
        )
        val normals = floatArrayOf(
            0f, 0f, 1f,   0f, 0f, 1f,   0f, 0f, 1f,   0f, 0f, 1f,
            0f, 0f,-1f,   0f, 0f,-1f,   0f, 0f,-1f,   0f, 0f,-1f,
            0f, 1f, 0f,   0f, 1f, 0f,   0f, 1f, 0f,   0f, 1f, 0f,
            0f,-1f, 0f,   0f,-1f, 0f,   0f,-1f, 0f,   0f,-1f, 0f,
            1f, 0f, 0f,   1f, 0f, 0f,   1f, 0f, 0f,   1f, 0f, 0f,
           -1f, 0f, 0f,  -1f, 0f, 0f,  -1f, 0f, 0f,  -1f, 0f, 0f
        )
        val indices = shortArrayOf(
            0, 1, 2,  0, 2, 3,
            4, 5, 6,  4, 6, 7,
            8, 9,10,  8,10,11,
           12,13,14, 12,14,15,
           16,17,18, 16,18,19,
           20,21,22, 20,22,23
        )
        return buildIndexedMeshGlb(nodeName, positions, normals, indices, colorRgba, metallic, roughness)
    }

    fun buildPyramidGlb(
        nodeName: String = "Piramida",
        colorRgba: FloatArray = floatArrayOf(0.85f, 0.52f, 0.22f, 1.0f),
        metallic: Float = 0.2f,
        roughness: Float = 0.45f
    ): ByteBuffer {
        val h = 0.5f
        val top = floatArrayOf(0f, h, 0f)
        val fl = floatArrayOf(-h, -h, h)
        val fr = floatArrayOf(h, -h, h)
        val br = floatArrayOf(h, -h, -h)
        val bl = floatArrayOf(-h, -h, -h)

        val posList = ArrayList<Float>()
        val normList = ArrayList<Float>()
        val idxList = ArrayList<Short>()

        fun addTri(a: FloatArray, b: FloatArray, c: FloatArray) {
            val base = (posList.size / 3).toShort()
            val u = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
            val v = floatArrayOf(c[0] - a[0], c[1] - a[1], c[2] - a[2])
            val nx = u[1] * v[2] - u[2] * v[1]
            val ny = u[2] * v[0] - u[0] * v[2]
            val nz = u[0] * v[1] - u[1] * v[0]
            val len = max(1e-5f, sqrt(nx * nx + ny * ny + nz * nz))
            for (pt in arrayOf(a, b, c)) {
                posList.add(pt[0]); posList.add(pt[1]); posList.add(pt[2])
                normList.add(nx / len); normList.add(ny / len); normList.add(nz / len)
            }
            idxList.add(base); idxList.add((base + 1).toShort()); idxList.add((base + 2).toShort())
        }

        addTri(fl, fr, top)
        addTri(fr, br, top)
        addTri(br, bl, top)
        addTri(bl, fl, top)
        addTri(bl, br, fr)
        addTri(bl, fr, fl)

        return buildIndexedMeshGlb(
            nodeName,
            posList.toFloatArray(),
            normList.toFloatArray(),
            idxList.toShortArray(),
            colorRgba,
            metallic,
            roughness
        )
    }

    fun buildFloorGlb(
        nodeName: String = "Zamin",
        colorRgba: FloatArray = floatArrayOf(0.22f, 0.23f, 0.26f, 1.0f),
        metallic: Float = 0.05f,
        roughness: Float = 0.85f
    ): ByteBuffer {
        val w = 3.5f
        val d = 3.5f
        val t = 0.06f
        val positions = floatArrayOf(
            -w, 0f,  d,   w, 0f,  d,   w, 0f, -d,  -w, 0f, -d,
            -w,-t, -d,   w,-t, -d,   w,-t,  d,  -w,-t,  d,
            -w,-t,  d,   w,-t,  d,   w, 0f,  d,  -w, 0f,  d,
             w,-t, -d,  -w,-t, -d,  -w, 0f, -d,   w, 0f, -d,
             w,-t,  d,   w,-t, -d,   w, 0f, -d,   w, 0f,  d,
            -w,-t, -d,  -w,-t,  d,  -w, 0f,  d,  -w, 0f, -d
        )
        val normals = floatArrayOf(
            0f, 1f, 0f,   0f, 1f, 0f,   0f, 1f, 0f,   0f, 1f, 0f,
            0f,-1f, 0f,   0f,-1f, 0f,   0f,-1f, 0f,   0f,-1f, 0f,
            0f, 0f, 1f,   0f, 0f, 1f,   0f, 0f, 1f,   0f, 0f, 1f,
            0f, 0f,-1f,   0f, 0f,-1f,   0f, 0f,-1f,   0f, 0f,-1f,
            1f, 0f, 0f,   1f, 0f, 0f,   1f, 0f, 0f,   1f, 0f, 0f,
           -1f, 0f, 0f,  -1f, 0f, 0f,  -1f, 0f, 0f,  -1f, 0f, 0f
        )
        val indices = shortArrayOf(
            0, 1, 2,  0, 2, 3,
            4, 5, 6,  4, 6, 7,
            8, 9,10,  8,10,11,
           12,13,14, 12,14,15,
           16,17,18, 16,18,19,
           20,21,22, 20,22,23
        )
        return buildIndexedMeshGlb(nodeName, positions, normals, indices, colorRgba, metallic, roughness)
    }

    private fun buildIndexedMeshGlb(
        nodeName: String,
        positions: FloatArray,
        normals: FloatArray,
        indices: ShortArray,
        colorRgba: FloatArray,
        metallic: Float,
        roughness: Float,
        emissiveFactor: FloatArray? = null
    ): ByteBuffer {
        val vertexCount = positions.size / 3
        val indexCount = indices.size

        val posBytes = positions.size * 4
        val normBytes = normals.size * 4
        val idxBytes = indices.size * 2
        val binPaddedSize = align4(posBytes + normBytes + idxBytes)

        val binBuffer = ByteBuffer.allocate(binPaddedSize).order(ByteOrder.LITTLE_ENDIAN)
        for (v in positions) binBuffer.putFloat(v)
        for (n in normals) binBuffer.putFloat(n)
        for (idx in indices) binBuffer.putShort(idx)
        while (binBuffer.position() < binPaddedSize) binBuffer.put(0)

        val (minPos, maxPos) = computeBounds(positions)
        val normOffset = posBytes
        val idxOffset = posBytes + normBytes
        val emissiveJson = if (emissiveFactor != null) {
            """, "emissiveFactor": [${emissiveFactor[0]}, ${emissiveFactor[1]}, ${emissiveFactor[2]}]"""
        } else ""

        val json = """
            {
              "asset": { "version": "2.0", "generator": "AAA 3D Studio" },
              "scene": 0,
              "scenes": [{ "nodes": [0] }],
              "nodes": [{ "mesh": 0, "name": "$nodeName" }],
              "meshes": [{
                "name": "${nodeName}_Mesh",
                "primitives": [{
                  "attributes": { "POSITION": 0, "NORMAL": 1 },
                  "indices": 2,
                  "material": 0,
                  "mode": 4
                }]
              }],
              "materials": [{
                "name": "${nodeName}_PBR",
                "pbrMetallicRoughness": {
                  "baseColorFactor": [${colorRgba[0]}, ${colorRgba[1]}, ${colorRgba[2]}, ${colorRgba[3]}],
                  "metallicFactor": $metallic,
                  "roughnessFactor": $roughness
                }$emissiveJson
              }],
              "buffers": [{ "byteLength": $binPaddedSize }],
              "bufferViews": [
                { "buffer": 0, "byteOffset": 0, "byteLength": $posBytes, "target": 34962 },
                { "buffer": 0, "byteOffset": $normOffset, "byteLength": $normBytes, "target": 34962 },
                { "buffer": 0, "byteOffset": $idxOffset, "byteLength": $idxBytes, "target": 34963 }
              ],
              "accessors": [
                {
                  "bufferView": 0,
                  "componentType": 5126,
                  "count": $vertexCount,
                  "type": "VEC3",
                  "min": [${minPos[0]}, ${minPos[1]}, ${minPos[2]}],
                  "max": [${maxPos[0]}, ${maxPos[1]}, ${maxPos[2]}]
                },
                {
                  "bufferView": 1,
                  "componentType": 5126,
                  "count": $vertexCount,
                  "type": "VEC3"
                },
                {
                  "bufferView": 2,
                  "componentType": 5123,
                  "count": $indexCount,
                  "type": "SCALAR"
                }
              ]
            }
        """.trimIndent()

        return packGlb(json, binBuffer.array())
    }

    private fun packGlb(jsonString: String, binBytes: ByteArray): ByteBuffer {
        val jsonRaw = jsonString.toByteArray(StandardCharsets.UTF_8)
        val jsonPaddedSize = align4(jsonRaw.size)
        val totalSize = 12 + 8 + jsonPaddedSize + 8 + binBytes.size

        val out = ByteBuffer.allocateDirect(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(GLB_MAGIC)
        out.putInt(GLB_VERSION)
        out.putInt(totalSize)

        out.putInt(jsonPaddedSize)
        out.putInt(CHUNK_JSON)
        out.put(jsonRaw)
        for (i in jsonRaw.size until jsonPaddedSize) {
            out.put(0x20.toByte())
        }

        out.putInt(binBytes.size)
        out.putInt(CHUNK_BIN)
        out.put(binBytes)

        out.flip()
        return out
    }

    private fun addLine(
        positions: MutableList<Float>,
        colors: MutableList<Float>,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        positions.add(x1); positions.add(y1); positions.add(z1)
        positions.add(x2); positions.add(y2); positions.add(z2)
        colors.add(r); colors.add(g); colors.add(b); colors.add(a)
        colors.add(r); colors.add(g); colors.add(b); colors.add(a)
    }

    private fun computeBounds(positions: FloatArray): Pair<FloatArray, FloatArray> {
        val minP = floatArrayOf(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        val maxP = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
        var i = 0
        while (i + 2 < positions.size) {
            minP[0] = min(minP[0], positions[i])
            minP[1] = min(minP[1], positions[i + 1])
            minP[2] = min(minP[2], positions[i + 2])
            maxP[0] = max(maxP[0], positions[i])
            maxP[1] = max(maxP[1], positions[i + 1])
            maxP[2] = max(maxP[2], positions[i + 2])
            i += 3
        }
        return minP to maxP
    }

    private fun align4(value: Int): Int = (value + 3) and 3.inv()
}
