package com.gamemaster4x.forge3d.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.gamemaster4x.forge3d.NativeEngine
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class ImportResult(
    val success: Boolean,
    val importedObjectIds: List<Int> = emptyList(),
    val thumbnails: Map<String, Bitmap> = emptyMap(),
    val summary: String = ""
)

object ModelImporter {

    private data class DecodedImage(
        val width: Int,
        val height: Int,
        val rgba: ByteArray,
        val thumb: Bitmap
    )

    private data class ParsedMat(
        val name: String = "Material",
        val r: Float = 0.72f,
        val g: Float = 0.74f,
        val b: Float = 0.78f,
        val metallic: Float = 0.05f,
        val roughness: Float = 0.45f,
        val emission: Float = 0.0f,
        val opacity: Float = 1.0f,
        val alphaMode: Int = 0,
        val doubleSided: Boolean = false,
        val normalStrength: Float = 1.0f,
        val mapBytes: MutableMap<Int, ByteArray> = mutableMapOf() // 0=Albedo,1=Normal,2=Rough,3=Metal,4=AO,5=Emit
    )

    fun importBytes(fileName: String, bytes: ByteArray): ImportResult {
        if (bytes.isEmpty()) return ImportResult(false, summary = "Empty file")
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val baseName = fileName.substringBeforeLast('.').ifBlank { "Imported" }

        // Magic header sniffing so even renamed files import cleanly!
        val isGlbMagic = bytes.size >= 12 &&
            bytes[0] == 'g'.code.toByte() && bytes[1] == 'l'.code.toByte() &&
            bytes[2] == 'T'.code.toByte() && bytes[3] == 'F'.code.toByte()
        val isZipMagic = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())

        return when {
            ext == "glb" || isGlbMagic -> importGlb(bytes, baseName, emptyMap())
            ext == "zip" || isZipMagic -> importZipBundle(bytes, baseName)
            ext == "gltf" -> importGltfJson(bytes.toString(Charsets.UTF_8), null, baseName, emptyMap())
            ext == "ply" -> importPly(bytes, baseName)
            ext == "obj" -> importObjWithMtl(bytes.toString(Charsets.UTF_8), baseName, emptyMap())
            ext == "stl" -> {
                val id = NativeEngine.importSTL(bytes, baseName)
                ImportResult(id >= 0, if (id >= 0) listOf(id) else emptyList(), summary = "STL imported")
            }
            ext == "f3d" -> {
                val ok = NativeEngine.loadF3D(bytes.toString(Charsets.UTF_8))
                ImportResult(ok, summary = "F3D scene loaded")
            }
            else -> {
                val text = bytes.toString(Charsets.UTF_8)
                val trimmed = text.trimStart()
                when {
                    trimmed.startsWith("{") && trimmed.contains("\"asset\"") ->
                        importGltfJson(text, null, baseName, emptyMap())
                    trimmed.startsWith("{") -> {
                        val ok = NativeEngine.loadF3D(text)
                        ImportResult(ok, summary = "F3D scene loaded")
                    }
                    trimmed.startsWith("ply") -> importPly(bytes, baseName)
                    text.contains("\nv ") || trimmed.startsWith("v ") ->
                        importObjWithMtl(text, baseName, emptyMap())
                    else -> {
                        val id = NativeEngine.importSTL(bytes, baseName)
                        ImportResult(id >= 0, if (id >= 0) listOf(id) else emptyList(), summary = "STL imported")
                    }
                }
            }
        }
    }

    private fun importZipBundle(zipBytes: ByteArray, baseName: String): ImportResult {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && !entry.name.startsWith("__MACOSX")) {
                    val norm = entry.name.replace('\\', '/').trimStart('/')
                    entries[norm] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (entries.isEmpty()) return ImportResult(false, summary = "Empty ZIP archive")

        // Phase 1.13.5-part4: Multi-Asset ZIP Bundle Importer
        // Collect ALL supported 3D models inside the ZIP (.glb, .gltf, .obj, .ply, .stl)
        // Skip unsupported/junk files automatically, and de-duplicate same-stem .glb vs .gltf/.obj in the same folder!
        val supportedExts = listOf("glb", "gltf", "obj", "ply", "stl")
        val priority = mapOf("glb" to 0, "gltf" to 1, "obj" to 2, "ply" to 3, "stl" to 4)

        val candidatesByStem = LinkedHashMap<String, Pair<String, ByteArray>>()
        for ((path, data) in entries) {
            val fileOnly = path.substringAfterLast('/')
            if (fileOnly.startsWith(".")) continue
            val ext = fileOnly.substringAfterLast('.', "").lowercase()
            if (ext !in supportedExts) continue
            val stemKey = path.substringBeforeLast('.').lowercase()
            val existing = candidatesByStem[stemKey]
            if (existing == null) {
                candidatesByStem[stemKey] = path to data
            } else {
                val curExt = existing.first.substringAfterLast('.', "").lowercase()
                if ((priority[ext] ?: 9) < (priority[curExt] ?: 9)) {
                    candidatesByStem[stemKey] = path to data
                }
            }
        }

        if (candidatesByStem.isEmpty()) {
            return ImportResult(false, summary = "No supported 3D model found inside ZIP")
        }

        val allIds = mutableListOf<Int>()
        val allThumbs = LinkedHashMap<String, Bitmap>()
        var importedFiles = 0

        for ((path, data) in candidatesByStem.values) {
            val ext = path.substringAfterLast('.', "").lowercase()
            val modelName = path.substringAfterLast('/').substringBeforeLast('.').ifBlank { baseName }
            val res = when (ext) {
                "glb" -> importGlb(data, modelName, entries)
                "gltf" -> importGltfJson(data.toString(Charsets.UTF_8), null, modelName, entries)
                "obj" -> importObjWithMtl(data.toString(Charsets.UTF_8), modelName, entries)
                "ply" -> importPly(data, modelName)
                "stl" -> {
                    val id = NativeEngine.importSTL(data, modelName)
                    ImportResult(id >= 0, if (id >= 0) listOf(id) else emptyList(), summary = "STL")
                }
                else -> ImportResult(false)
            }
            if (res.success) {
                importedFiles++
                allIds.addAll(res.importedObjectIds)
                allThumbs.putAll(res.thumbnails)
            }
        }

        return if (importedFiles > 0) {
            val label = if (importedFiles == 1) "${allIds.size} mesh(es) imported" else "$importedFiles models (${allIds.size} meshes) imported from ZIP"
            ImportResult(true, allIds, allThumbs, summary = label)
        } else {
            ImportResult(false, summary = "Could not import models from ZIP")
        }
    }

    private fun resolveExternalResource(uri: String, zipEntries: Map<String, ByteArray>): ByteArray? {
        if (uri.startsWith("data:", ignoreCase = true)) {
            val comma = uri.indexOf(',')
            if (comma > 0) {
                return try {
                    Base64.decode(uri.substring(comma + 1), Base64.DEFAULT)
                } catch (_: Throwable) {
                    null
                }
            }
            return null
        }
        val clean = uri.replace('\\', '/').trimStart('/').removePrefix("./")
        zipEntries[clean]?.let { return it }
        val lower = clean.lowercase()
        zipEntries.entries.firstOrNull { it.key.lowercase() == lower }?.let { return it.value }
        val fileOnly = lower.substringAfterLast('/')
        zipEntries.entries.firstOrNull { it.key.lowercase().endsWith("/$fileOnly") || it.key.lowercase() == fileOnly }?.let { return it.value }
        return null
    }

    // ==================== glTF 2.0 (.glb / .gltf) Full PBR + Multi-Node Importer ====================

    private fun importGlb(glbBytes: ByteArray, baseName: String, zipEntries: Map<String, ByteArray>): ImportResult {
        if (glbBytes.size < 20) return ImportResult(false, summary = "Invalid GLB header")
        val bb = ByteBuffer.wrap(glbBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        val version = bb.int
        val totalLen = bb.int
        if (magic != 0x46546C67 || version != 2 || totalLen > glbBytes.size) {
            return ImportResult(false, summary = "Unsupported GLB version")
        }
        var jsonStr: String? = null
        var binChunk: ByteArray? = null
        var offset = 12
        while (offset + 8 <= glbBytes.size) {
            val chunkLen = bb.getInt(offset)
            val chunkType = bb.getInt(offset + 4)
            val dataStart = offset + 8
            val dataEnd = (dataStart + chunkLen).coerceAtMost(glbBytes.size)
            if (chunkType == 0x4E4F534A) { // JSON
                jsonStr = String(glbBytes, dataStart, dataEnd - dataStart, Charsets.UTF_8)
            } else if (chunkType == 0x004E4942) { // BIN
                binChunk = glbBytes.copyOfRange(dataStart, dataEnd)
            }
            offset = dataEnd
        }
        if (jsonStr == null) return ImportResult(false, summary = "GLB missing JSON chunk")
        return importGltfJson(jsonStr, binChunk, baseName, zipEntries)
    }

    private fun importGltfJson(
        jsonText: String,
        glbBin: ByteArray?,
        baseName: String,
        zipEntries: Map<String, ByteArray>
    ): ImportResult {
        val root = try {
            JSONObject(jsonText)
        } catch (_: Throwable) {
            return ImportResult(false, summary = "Invalid glTF JSON")
        }

        // 1. Load all buffers
        val buffersArr = root.optJSONArray("buffers") ?: JSONArray()
        val buffers = ArrayList<ByteArray>(buffersArr.length())
        for (i in 0 until buffersArr.length()) {
            val bObj = buffersArr.getJSONObject(i)
            val uri = bObj.optString("uri", "")
            val data = when {
                uri.isEmpty() && i == 0 && glbBin != null -> glbBin
                uri.isNotEmpty() -> resolveExternalResource(uri, zipEntries) ?: ByteArray(0)
                else -> ByteArray(0)
            }
            buffers.add(data)
        }

        val bufferViews = root.optJSONArray("bufferViews") ?: JSONArray()
        val accessors = root.optJSONArray("accessors") ?: JSONArray()
        val imagesArr = root.optJSONArray("images") ?: JSONArray()
        val texturesArr = root.optJSONArray("textures") ?: JSONArray()
        val materialsArr = root.optJSONArray("materials") ?: JSONArray()
        val meshesArr = root.optJSONArray("meshes") ?: JSONArray()
        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()

        fun readBufferViewBytes(bvIndex: Int): ByteArray? {
            if (bvIndex < 0 || bvIndex >= bufferViews.length()) return null
            val bv = bufferViews.getJSONObject(bvIndex)
            val bIdx = bv.optInt("buffer", 0)
            if (bIdx < 0 || bIdx >= buffers.size) return null
            val buf = buffers[bIdx]
            val byteOff = bv.optInt("byteOffset", 0)
            val byteLen = bv.optInt("byteLength", 0)
            if (byteOff < 0 || byteOff + byteLen > buf.size) return null
            return buf.copyOfRange(byteOff, byteOff + byteLen)
        }

        // 2. Decode images lazily & cache
        val imageCache = HashMap<Int, DecodedImage>()
        fun getDecodedImage(texIndex: Int): DecodedImage? {
            if (texIndex < 0 || texIndex >= texturesArr.length()) return null
            val imgIdx = texturesArr.getJSONObject(texIndex).optInt("source", -1)
            if (imgIdx < 0 || imgIdx >= imagesArr.length()) return null
            imageCache[imgIdx]?.let { return it }
            val imgObj = imagesArr.getJSONObject(imgIdx)
            val rawBytes = when {
                imgObj.has("bufferView") -> readBufferViewBytes(imgObj.getInt("bufferView"))
                imgObj.has("uri") -> resolveExternalResource(imgObj.getString("uri"), zipEntries)
                else -> null
            } ?: return null
            val decoded = decodeRgbaBitmap(rawBytes, 1024) ?: return null
            imageCache[imgIdx] = decoded
            return decoded
        }

        // 3. Parse all glTF materials
        val parsedMats = ArrayList<Pair<ParsedMat, Map<Int, DecodedImage>>>()
        for (m in 0 until materialsArr.length()) {
            val mo = materialsArr.getJSONObject(m)
            val name = mo.optString("name", "Material ${m + 1}")
            val pbr = mo.optJSONObject("pbrMetallicRoughness")
            var r = 1.0f; var g = 1.0f; var b = 1.0f; var a = 1.0f
            var metallic = 0.0f; var roughness = 0.85f
            val matImages = HashMap<Int, DecodedImage>()

            if (pbr != null) {
                val bcf = pbr.optJSONArray("baseColorFactor")
                if (bcf != null && bcf.length() >= 3) {
                    r = bcf.optDouble(0, 1.0).toFloat()
                    g = bcf.optDouble(1, 1.0).toFloat()
                    b = bcf.optDouble(2, 1.0).toFloat()
                    a = if (bcf.length() >= 4) bcf.optDouble(3, 1.0).toFloat() else 1.0f
                }
                metallic = pbr.optDouble("metallicFactor", 0.0).toFloat()
                roughness = pbr.optDouble("roughnessFactor", 0.85).toFloat()
                pbr.optJSONObject("baseColorTexture")?.let { t ->
                    getDecodedImage(t.optInt("index", -1))?.let { matImages[0] = it }
                }
                pbr.optJSONObject("metallicRoughnessTexture")?.let { t ->
                    getDecodedImage(t.optInt("index", -1))?.let { img ->
                        matImages[2] = img // G = Roughness
                        matImages[3] = img // B = Metallic
                    }
                }
            }
            var normalScale = 1.0f
            mo.optJSONObject("normalTexture")?.let { t ->
                normalScale = t.optDouble("scale", 1.0).toFloat()
                getDecodedImage(t.optInt("index", -1))?.let { matImages[1] = it }
            }
            mo.optJSONObject("occlusionTexture")?.let { t ->
                getDecodedImage(t.optInt("index", -1))?.let { matImages[4] = it }
            }
            var emission = 0.0f
            val ef = mo.optJSONArray("emissiveFactor")
            if (ef != null && ef.length() >= 3) {
                val er = ef.optDouble(0, 0.0).toFloat()
                val eg = ef.optDouble(1, 0.0).toFloat()
                val eb = ef.optDouble(2, 0.0).toFloat()
                emission = maxOf(er, eg, eb)
            }
            mo.optJSONObject("emissiveTexture")?.let { t ->
                getDecodedImage(t.optInt("index", -1))?.let { matImages[5] = it }
                if (emission < 0.01f) emission = 1.0f
            }
            val alphaModeStr = mo.optString("alphaMode", "OPAQUE").uppercase()
            val alphaMode = when (alphaModeStr) {
                "MASK" -> 1
                "BLEND" -> 2
                else -> if (a < 0.99f) 2 else 0
            }
            val doubleSided = mo.optBoolean("doubleSided", false)
            parsedMats.add(
                Pair(
                    ParsedMat(name, r, g, b, metallic, roughness, emission, a, alphaMode, doubleSided, normalScale),
                    matImages
                )
            )
        }

        // Accessor readers
        fun readFloatAccessor(accIdx: Int, expectedComps: Int): FloatArray? {
            if (accIdx < 0 || accIdx >= accessors.length()) return null
            val acc = accessors.getJSONObject(accIdx)
            val bvIdx = acc.optInt("bufferView", -1)
            if (bvIdx < 0 || bvIdx >= bufferViews.length()) return null
            val bv = bufferViews.getJSONObject(bvIdx)
            val bIdx = bv.optInt("buffer", 0)
            if (bIdx < 0 || bIdx >= buffers.size) return null
            val buf = buffers[bIdx]
            val count = acc.optInt("count", 0)
            val compType = acc.optInt("componentType", 5126)
            val byteOffset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val elemSize = when (compType) {
                5126 -> 4
                5123, 5122 -> 2
                else -> 1
            }
            val stride = bv.optInt("byteStride", 0).let { if (it > 0) it else elemSize * expectedComps }
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            val out = FloatArray(count * expectedComps)
            for (i in 0 until count) {
                val base = byteOffset + i * stride
                if (base + elemSize * expectedComps > buf.size) break
                for (c in 0 until expectedComps) {
                    val off = base + c * elemSize
                    out[i * expectedComps + c] = when (compType) {
                        5126 -> bb.getFloat(off)
                        5123 -> (bb.getShort(off).toInt() and 0xFFFF) / 65535.0f
                        5121 -> (buf[off].toInt() and 0xFF) / 255.0f
                        5122 -> bb.getShort(off).toFloat() / 32767.0f
                        else -> buf[off].toFloat() / 127.0f
                    }
                }
            }
            return out
        }

        fun readIndexAccessor(accIdx: Int): IntArray? {
            if (accIdx < 0 || accIdx >= accessors.length()) return null
            val acc = accessors.getJSONObject(accIdx)
            val bvIdx = acc.optInt("bufferView", -1)
            if (bvIdx < 0 || bvIdx >= bufferViews.length()) return null
            val bv = bufferViews.getJSONObject(bvIdx)
            val bIdx = bv.optInt("buffer", 0)
            if (bIdx < 0 || bIdx >= buffers.size) return null
            val buf = buffers[bIdx]
            val count = acc.optInt("count", 0)
            val compType = acc.optInt("componentType", 5123)
            val byteOffset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val elemSize = when (compType) {
                5125 -> 4
                5123 -> 2
                else -> 1
            }
            val stride = bv.optInt("byteStride", 0).let { if (it > 0) it else elemSize }
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            val out = IntArray(count)
            for (i in 0 until count) {
                val off = byteOffset + i * stride
                if (off + elemSize > buf.size) break
                out[i] = when (compType) {
                    5125 -> bb.getInt(off)
                    5123 -> bb.getShort(off).toInt() and 0xFFFF
                    else -> buf[off].toInt() and 0xFF
                }
            }
            return out
        }

        // 4. Walk Scene Graph Nodes (computing full 4x4 world matrix in glTF Y-Up, then converting Y-Up -> Z-Up!)
        val importedIds = ArrayList<Int>()
        val thumbs = HashMap<String, Bitmap>()

        fun identity4(): FloatArray = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        fun mul4(a: FloatArray, b: FloatArray): FloatArray {
            val r = FloatArray(16)
            for (col in 0..3) {
                for (row in 0..3) {
                    var sum = 0f
                    for (k in 0..3) sum += a[k * 4 + row] * b[col * 4 + k]
                    r[col * 4 + row] = sum
                }
            }
            return r
        }

        fun nodeLocalMatrix(n: JSONObject): FloatArray {
            val matArr = n.optJSONArray("matrix")
            if (matArr != null && matArr.length() == 16) {
                return FloatArray(16) { matArr.optDouble(it, 0.0).toFloat() }
            }
            val t = n.optJSONArray("translation")
            val tx = if (t != null && t.length() >= 3) t.optDouble(0, 0.0).toFloat() else 0f
            val ty = if (t != null && t.length() >= 3) t.optDouble(1, 0.0).toFloat() else 0f
            val tz = if (t != null && t.length() >= 3) t.optDouble(2, 0.0).toFloat() else 0f

            val q = n.optJSONArray("rotation")
            val qx = if (q != null && q.length() >= 4) q.optDouble(0, 0.0).toFloat() else 0f
            val qy = if (q != null && q.length() >= 4) q.optDouble(1, 0.0).toFloat() else 0f
            val qz = if (q != null && q.length() >= 4) q.optDouble(2, 0.0).toFloat() else 0f
            val qw = if (q != null && q.length() >= 4) q.optDouble(3, 1.0).toFloat() else 1f

            val s = n.optJSONArray("scale")
            val sx = if (s != null && s.length() >= 3) s.optDouble(0, 1.0).toFloat() else 1f
            val sy = if (s != null && s.length() >= 3) s.optDouble(1, 1.0).toFloat() else 1f
            val sz = if (s != null && s.length() >= 3) s.optDouble(2, 1.0).toFloat() else 1f

            val x2 = qx + qx; val y2 = qy + qy; val z2 = qz + qz
            val xx = qx * x2; val xy = qx * y2; val xz = qx * z2
            val yy = qy * y2; val yz = qy * z2; val zz = qz * z2
            val wx = qw * x2; val wy = qw * y2; val wz = qw * z2

            return floatArrayOf(
                (1f - (yy + zz)) * sx, (xy + wz) * sx, (xz - wy) * sx, 0f,
                (xy - wz) * sy, (1f - (xx + zz)) * sy, (yz + wx) * sy, 0f,
                (xz + wy) * sz, (yz - wx) * sz, (1f - (xx + yy)) * sz, 0f,
                tx, ty, tz, 1f
            )
        }

        fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
            val rx = m[0] * x + m[4] * y + m[8] * z + m[12]
            val ry = m[1] * x + m[5] * y + m[9] * z + m[13]
            val rz = m[2] * x + m[6] * y + m[10] * z + m[14]
            return Triple(rx, ry, rz)
        }

        fun transformNormal(m: FloatArray, x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
            val rx = m[0] * x + m[4] * y + m[8] * z
            val ry = m[1] * x + m[5] * y + m[9] * z
            val rz = m[2] * x + m[6] * y + m[10] * z
            val len = sqrt(rx * rx + ry * ry + rz * rz)
            return if (len > 1e-6f) Triple(rx / len, ry / len, rz / len) else Triple(0f, 1f, 0f)
        }

        class PendingMeshNode(
            val name: String,
            val worldVerts: FloatArray, // interleaved [wx, wy, wz, nx, ny, nz, u, v] in Forge3D Z-Up
            val indices: IntArray,
            val subMeshes: IntArray,
            val localMatMap: LinkedHashMap<Int, Int>
        )
        val pendingNodes = ArrayList<PendingMeshNode>()
        var gMinX = Float.POSITIVE_INFINITY; var gMaxX = Float.NEGATIVE_INFINITY
        var gMinY = Float.POSITIVE_INFINITY; var gMaxY = Float.NEGATIVE_INFINITY
        var gMinZ = Float.POSITIVE_INFINITY; var gMaxZ = Float.NEGATIVE_INFINITY

        fun collectMeshNode(nodeName: String, meshIdx: Int, worldMatYUp: FloatArray) {
            if (meshIdx < 0 || meshIdx >= meshesArr.length()) return
            val meshObj = meshesArr.getJSONObject(meshIdx)
            val prims = meshObj.optJSONArray("primitives") ?: return
            if (prims.length() == 0) return

            val vertsList = ArrayList<Float>()
            val idxList = ArrayList<Int>()
            val subList = ArrayList<Int>()
            val localMatMap = LinkedHashMap<Int, Int>() // glTF matIdx -> local slotIdx

            for (p in 0 until prims.length()) {
                val prim = prims.getJSONObject(p)
                val mode = prim.optInt("mode", 4)
                if (mode != 4) continue // TRIANGLES
                val attrs = prim.optJSONObject("attributes") ?: continue
                val posAcc = attrs.optInt("POSITION", -1)
                val pos = readFloatAccessor(posAcc, 3) ?: continue
                val vCount = pos.size / 3
                if (vCount <= 0) continue
                val nrm = readFloatAccessor(attrs.optInt("NORMAL", -1), 3)
                val uvs = readFloatAccessor(attrs.optInt("TEXCOORD_0", -1), 2)
                val rawIdx = if (prim.has("indices")) readIndexAccessor(prim.getInt("indices")) else IntArray(vCount) { it }
                if (rawIdx == null || rawIdx.size < 3) continue

                val baseVert = vertsList.size / 8
                for (i in 0 until vCount) {
                    val (wx, wy, wz) = transformPoint(worldMatYUp, pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2])
                    // Convert glTF Y-Up (wx, wy, wz) -> Forge3D Z-Up (zx, zy, zz)
                    val zx = wx
                    val zy = -wz
                    val zz = wy
                    if (zx.isFinite() && zy.isFinite() && zz.isFinite()) {
                        if (zx < gMinX) gMinX = zx; if (zx > gMaxX) gMaxX = zx
                        if (zy < gMinY) gMinY = zy; if (zy > gMaxY) gMaxY = zy
                        if (zz < gMinZ) gMinZ = zz; if (zz > gMaxZ) gMaxZ = zz
                    }

                    var nx = 0f; var ny = 0f; var nz = 0f
                    if (nrm != null && i * 3 + 2 < nrm.size) {
                        val (tnx, tny, tnz) = transformNormal(worldMatYUp, nrm[i * 3], nrm[i * 3 + 1], nrm[i * 3 + 2])
                        nx = tnx; ny = -tnz; nz = tny
                    }
                    val u = if (uvs != null && i * 2 + 1 < uvs.size) uvs[i * 2] else 0f
                    val v = if (uvs != null && i * 2 + 1 < uvs.size) uvs[i * 2 + 1] else 0f
                    vertsList.add(zx); vertsList.add(zy); vertsList.add(zz)
                    vertsList.add(nx); vertsList.add(ny); vertsList.add(nz)
                    vertsList.add(u); vertsList.add(v)
                }

                val gltfMatIdx = prim.optInt("material", -1)
                val localSlot = localMatMap.getOrPut(gltfMatIdx) { localMatMap.size }
                val startIdx = idxList.size
                for (idx in rawIdx) {
                    idxList.add(baseVert + idx.coerceIn(0, vCount - 1))
                }
                subList.add(startIdx)
                subList.add(rawIdx.size)
                subList.add(localSlot)
            }

            if (vertsList.isEmpty() || idxList.isEmpty()) return
            val finalName = nodeName.ifBlank { meshObj.optString("name", baseName) }
            pendingNodes.add(PendingMeshNode(finalName, vertsList.toFloatArray(), idxList.toIntArray(), subList.toIntArray(), localMatMap))
        }

        val visitedNodes = HashSet<Int>()
        fun walkNode(nodeIdx: Int, parentMat: FloatArray) {
            if (nodeIdx < 0 || nodeIdx >= nodesArr.length() || !visitedNodes.add(nodeIdx)) return
            val nObj = nodesArr.getJSONObject(nodeIdx)
            val worldMat = mul4(parentMat, nodeLocalMatrix(nObj))
            if (nObj.has("mesh")) {
                collectMeshNode(nObj.optString("name", ""), nObj.getInt("mesh"), worldMat)
            }
            val children = nObj.optJSONArray("children")
            if (children != null) {
                for (c in 0 until children.length()) {
                    walkNode(children.getInt(c), worldMat)
                }
            }
        }

        val scenesArr = root.optJSONArray("scenes")
        val defSceneIdx = root.optInt("scene", 0)
        if (scenesArr != null && defSceneIdx in 0 until scenesArr.length()) {
            val rootNodes = scenesArr.getJSONObject(defSceneIdx).optJSONArray("nodes")
            if (rootNodes != null) {
                for (i in 0 until rootNodes.length()) {
                    walkNode(rootNodes.getInt(i), identity4())
                }
            }
        } else if (nodesArr.length() > 0) {
            for (i in 0 until nodesArr.length()) {
                if (!visitedNodes.contains(i)) walkNode(i, identity4())
            }
        } else {
            for (m in 0 until meshesArr.length()) {
                collectMeshNode(baseName, m, identity4())
            }
        }

        // Global Bounding-Box Auto-Center (X,Y -> 0), Ground Snap (Z -> 0), and Smart Auto-Scale
        if (pendingNodes.isNotEmpty() && gMinX.isFinite() && gMaxX.isFinite()) {
            val gCx = (gMinX + gMaxX) * 0.5f
            val gCy = (gMinY + gMaxY) * 0.5f
            val gGroundZ = gMinZ
            val spanX = gMaxX - gMinX
            val spanY = gMaxY - gMinY
            val spanZ = gMaxZ - gMinZ
            val maxDim = maxOf(spanX, spanY, spanZ)
            val autoScale = if (maxDim > 12.0f || (maxDim > 1e-5f && maxDim < 0.08f)) {
                3.5f / maxDim
            } else {
                1.0f
            }

            for (pn in pendingNodes) {
                val v = pn.worldVerts
                val vCount = v.size / 8
                // 1. Shift & scale all vertices into centered studio space + compute this node's own bounds
                var nMinX = Float.POSITIVE_INFINITY; var nMaxX = Float.NEGATIVE_INFINITY
                var nMinY = Float.POSITIVE_INFINITY; var nMaxY = Float.NEGATIVE_INFINITY
                var nMinZ = Float.POSITIVE_INFINITY; var nMaxZ = Float.NEGATIVE_INFINITY
                for (i in 0 until vCount) {
                    val o = i * 8
                    val sx = (v[o] - gCx) * autoScale
                    val sy = (v[o + 1] - gCy) * autoScale
                    val sz = (v[o + 2] - gGroundZ) * autoScale
                    v[o] = sx; v[o + 1] = sy; v[o + 2] = sz
                    if (sx < nMinX) nMinX = sx; if (sx > nMaxX) nMaxX = sx
                    if (sy < nMinY) nMinY = sy; if (sy > nMaxY) nMaxY = sy
                    if (sz < nMinZ) nMinZ = sz; if (sz > nMaxZ) nMaxZ = sz
                }
                // 2. Place node's pivot cleanly at its own mesh center (X,Y) & bottom (Z) so Gizmo sits ON the object!
                val pivX = if (nMinX.isFinite()) (nMinX + nMaxX) * 0.5f else 0f
                val pivY = if (nMinY.isFinite()) (nMinY + nMaxY) * 0.5f else 0f
                val pivZ = if (nMinZ.isFinite()) nMinZ else 0f
                for (i in 0 until vCount) {
                    val o = i * 8
                    v[o] -= pivX
                    v[o + 1] -= pivY
                    v[o + 2] -= pivZ
                }

                val objId = NativeEngine.beginImportedMesh(
                    pn.name,
                    pivX, pivY, pivZ,
                    0f, 0f, 0f,
                    1f, 1f, 1f,
                    v,
                    pn.indices,
                    pn.subMeshes
                )
                if (objId < 0) continue
                importedIds.add(objId)

                for ((gltfMatIdx, localSlot) in pn.localMatMap) {
                    val entry = parsedMats.getOrNull(gltfMatIdx)
                    val pm = entry?.first ?: ParsedMat(name = "Material ${localSlot + 1}")
                    NativeEngine.setImportedMaterialSlot(
                        objId, localSlot, pm.name,
                        pm.r, pm.g, pm.b,
                        pm.metallic, pm.roughness, pm.emission, pm.opacity,
                        pm.alphaMode, pm.doubleSided, pm.normalStrength
                    )
                    entry?.second?.forEach { (mapType, decImg) ->
                        NativeEngine.setImportedMaterialTexture(objId, localSlot, mapType, decImg.width, decImg.height, decImg.rgba)
                        thumbs["${objId}_${localSlot}_${mapType}"] = decImg.thumb
                    }
                }
            }
        }

        return if (importedIds.isNotEmpty()) {
            ImportResult(true, importedIds, thumbs, "Imported ${importedIds.size} node(s) from $baseName")
        } else {
            ImportResult(false, summary = "No valid mesh geometry found in glTF/GLB")
        }
    }

    // ==================== OBJ + MTL Multi-Material Importer ====================

    private fun importObjWithMtl(objText: String, baseName: String, zipEntries: Map<String, ByteArray>): ImportResult {
        val pos = ArrayList<Float>()
        val nrm = ArrayList<Float>()
        val uvs = ArrayList<Float>()
        val mtlDefs = LinkedHashMap<String, ParsedMat>()
        var currentMat = "Material 1"

        // First pass: check for mtllib
        if (zipEntries.isNotEmpty()) {
            objText.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.startsWith("mtllib ")) {
                    val mtlName = line.removePrefix("mtllib ").trim()
                    resolveExternalResource(mtlName, zipEntries)?.let { mtlBytes ->
                        parseMtl(mtlBytes.toString(Charsets.UTF_8), zipEntries, mtlDefs)
                    }
                }
            }
        }

        val verts = ArrayList<Float>()
        val indices = ArrayList<Int>()
        val matSlotMap = LinkedHashMap<String, Int>()
        val subRanges = ArrayList<Int>()
        var curRangeStart = 0
        var curRangeSlot = 0

        fun flushRange() {
            val cnt = indices.size - curRangeStart
            if (cnt > 0) {
                subRanges.add(curRangeStart)
                subRanges.add(cnt)
                subRanges.add(curRangeSlot)
            }
            curRangeStart = indices.size
        }

        objText.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    pos.add(parts[1].toFloatOrNull() ?: 0f)
                    pos.add(parts[2].toFloatOrNull() ?: 0f)
                    pos.add(parts[3].toFloatOrNull() ?: 0f)
                }
                "vn" -> if (parts.size >= 4) {
                    nrm.add(parts[1].toFloatOrNull() ?: 0f)
                    nrm.add(parts[2].toFloatOrNull() ?: 0f)
                    nrm.add(parts[3].toFloatOrNull() ?: 1f)
                }
                "vt" -> if (parts.size >= 3) {
                    uvs.add(parts[1].toFloatOrNull() ?: 0f)
                    uvs.add(1.0f - (parts[2].toFloatOrNull() ?: 0f))
                }
                "usemtl" -> if (parts.size >= 2) {
                    flushRange()
                    currentMat = line.removePrefix("usemtl ").trim()
                    curRangeSlot = matSlotMap.getOrPut(currentMat) { matSlotMap.size }
                }
                "f" -> if (parts.size >= 4) {
                    if (matSlotMap.isEmpty()) curRangeSlot = matSlotMap.getOrPut(currentMat) { 0 }
                    val faceVerts = ArrayList<Int>(parts.size - 1)
                    val pCount = pos.size / 3
                    val tCount = uvs.size / 2
                    val nCount = nrm.size / 3
                    for (k in 1 until parts.size) {
                        val toks = parts[k].split('/')
                        var vi = toks[0].toIntOrNull() ?: continue
                        vi = if (vi < 0) pCount + vi else vi - 1
                        if (vi !in 0 until pCount) continue
                        var ti = if (toks.size >= 2 && toks[1].isNotEmpty()) toks[1].toIntOrNull() ?: 0 else 0
                        ti = if (ti < 0) tCount + ti else ti - 1
                        var ni = if (toks.size >= 3 && toks[2].isNotEmpty()) toks[2].toIntOrNull() ?: 0 else 0
                        ni = if (ni < 0) nCount + ni else ni - 1

                        val idxOut = verts.size / 8
                        verts.add(pos[vi * 3]); verts.add(pos[vi * 3 + 1]); verts.add(pos[vi * 3 + 2])
                        if (ni in 0 until nCount) {
                            verts.add(nrm[ni * 3]); verts.add(nrm[ni * 3 + 1]); verts.add(nrm[ni * 3 + 2])
                        } else {
                            verts.add(0f); verts.add(0f); verts.add(0f)
                        }
                        if (ti in 0 until tCount) {
                            verts.add(uvs[ti * 2]); verts.add(uvs[ti * 2 + 1])
                        } else {
                            verts.add(0f); verts.add(0f)
                        }
                        faceVerts.add(idxOut)
                    }
                    for (t in 1 until faceVerts.size - 1) {
                        indices.add(faceVerts[0]); indices.add(faceVerts[t]); indices.add(faceVerts[t + 1])
                    }
                }
            }
        }
        flushRange()
        if (verts.isEmpty() || indices.isEmpty()) {
            val fallbackId = NativeEngine.importOBJ(objText, baseName)
            return ImportResult(fallbackId >= 0, if (fallbackId >= 0) listOf(fallbackId) else emptyList(), summary = "OBJ imported")
        }

        val objId = NativeEngine.beginImportedMesh(
            baseName, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f,
            verts.toFloatArray(), indices.toIntArray(), subRanges.toIntArray()
        )
        if (objId < 0) return ImportResult(false, summary = "OBJ import failed")

        val thumbs = HashMap<String, Bitmap>()
        for ((mName, slotIdx) in matSlotMap) {
            val pm = mtlDefs[mName] ?: ParsedMat(name = mName)
            NativeEngine.setImportedMaterialSlot(
                objId, slotIdx, pm.name,
                pm.r, pm.g, pm.b, pm.metallic, pm.roughness, pm.emission, pm.opacity,
                pm.alphaMode, pm.doubleSided, pm.normalStrength
            )
            pm.mapBytes.forEach { (mapType, rawImg) ->
                decodeRgbaBitmap(rawImg, 1024)?.let { dec ->
                    NativeEngine.setImportedMaterialTexture(objId, slotIdx, mapType, dec.width, dec.height, dec.rgba)
                    thumbs["${objId}_${slotIdx}_${mapType}"] = dec.thumb
                }
            }
        }
        return ImportResult(true, listOf(objId), thumbs, "Imported OBJ (${matSlotMap.size} material(s))")
    }

    private fun parseMtl(mtlText: String, zipEntries: Map<String, ByteArray>, out: MutableMap<String, ParsedMat>) {
        var curName: String? = null
        var r = 0.72f; var g = 0.74f; var b = 0.78f
        var op = 1.0f; var rough = 0.55f; var metal = 0.05f; var emit = 0.0f
        var maps = mutableMapOf<Int, ByteArray>()

        fun commit() {
            val n = curName ?: return
            out[n] = ParsedMat(n, r, g, b, metal, rough, emit, op, if (op < 0.99f) 2 else 0, false, 1.0f, maps)
        }

        mtlText.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "newmtl" -> {
                    commit()
                    curName = line.removePrefix("newmtl ").trim()
                    r = 0.72f; g = 0.74f; b = 0.78f; op = 1.0f; rough = 0.55f; metal = 0.05f; emit = 0.0f
                    maps = mutableMapOf()
                }
                "Kd" -> if (parts.size >= 4) {
                    r = parts[1].toFloatOrNull() ?: r
                    g = parts[2].toFloatOrNull() ?: g
                    b = parts[3].toFloatOrNull() ?: b
                }
                "d" -> if (parts.size >= 2) op = parts[1].toFloatOrNull() ?: 1.0f
                "Tr" -> if (parts.size >= 2) op = 1.0f - (parts[1].toFloatOrNull() ?: 0.0f)
                "Pr" -> if (parts.size >= 2) rough = parts[1].toFloatOrNull() ?: rough
                "Pm" -> if (parts.size >= 2) metal = parts[1].toFloatOrNull() ?: metal
                "Ke" -> if (parts.size >= 4) {
                    emit = maxOf(parts[1].toFloatOrNull() ?: 0f, parts[2].toFloatOrNull() ?: 0f, parts[3].toFloatOrNull() ?: 0f)
                }
                "map_Kd" -> resolveExternalResource(parts.last(), zipEntries)?.let { maps[0] = it }
                "map_Bump", "bump", "norm" -> resolveExternalResource(parts.last(), zipEntries)?.let { maps[1] = it }
                "map_Pr" -> resolveExternalResource(parts.last(), zipEntries)?.let { maps[2] = it }
                "map_Pm" -> resolveExternalResource(parts.last(), zipEntries)?.let { maps[3] = it }
                "map_Ke" -> resolveExternalResource(parts.last(), zipEntries)?.let { maps[5] = it }
            }
        }
        commit()
    }

    // ==================== PLY (ASCII & Binary Little-Endian) Importer ====================

    private fun importPly(bytes: ByteArray, baseName: String): ImportResult {
        val headerLimit = minOf(bytes.size, 8192)
        val headerStr = String(bytes, 0, headerLimit, Charsets.ISO_8859_1)
        val endIdx = headerStr.indexOf("end_header")
        if (endIdx < 0) return ImportResult(false, summary = "Invalid PLY header")
        var bodyStart = endIdx + "end_header".length
        if (bodyStart < bytes.size && bytes[bodyStart] == '\r'.code.toByte()) bodyStart++
        if (bodyStart < bytes.size && bytes[bodyStart] == '\n'.code.toByte()) bodyStart++

        var isAscii = true
        var vCount = 0
        var fCount = 0
        var inVertex = false
        val vProps = ArrayList<Pair<String, String>>() // (type, name)

        headerStr.substring(0, endIdx).lineSequence().forEach { raw ->
            val p = raw.trim().split(Regex("\\s+"))
            when {
                p.size >= 2 && p[0] == "format" -> isAscii = p[1].lowercase().contains("ascii")
                p.size >= 3 && p[0] == "element" && p[1] == "vertex" -> {
                    vCount = p[2].toIntOrNull() ?: 0
                    inVertex = true
                }
                p.size >= 3 && p[0] == "element" && p[1] == "face" -> {
                    fCount = p[2].toIntOrNull() ?: 0
                    inVertex = false
                }
                p.size >= 3 && p[0] == "element" -> inVertex = false
                inVertex && p.size >= 3 && p[0] == "property" && p[1] != "list" -> {
                    vProps.add(Pair(p[1].lowercase(), p[2].lowercase()))
                }
            }
        }
        if (vCount <= 0 || fCount <= 0) return ImportResult(false, summary = "PLY has no faces")

        val verts = FloatArray(vCount * 8)
        val idxList = ArrayList<Int>(fCount * 3)

        if (isAscii) {
            val lines = String(bytes, bodyStart, bytes.size - bodyStart, Charsets.UTF_8)
                .lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.iterator()
            for (i in 0 until vCount) {
                if (!lines.hasNext()) break
                val t = lines.next().split(Regex("\\s+"))
                verts[i * 8 + 0] = t.getOrNull(0)?.toFloatOrNull() ?: 0f
                verts[i * 8 + 1] = t.getOrNull(1)?.toFloatOrNull() ?: 0f
                verts[i * 8 + 2] = t.getOrNull(2)?.toFloatOrNull() ?: 0f
            }
            for (f in 0 until fCount) {
                if (!lines.hasNext()) break
                val t = lines.next().split(Regex("\\s+"))
                val n = t.getOrNull(0)?.toIntOrNull() ?: 0
                if (n >= 3 && t.size > n) {
                    val v0 = t[1].toIntOrNull() ?: continue
                    for (k in 2 until n) {
                        val v1 = t[k].toIntOrNull() ?: continue
                        val v2 = t[k + 1].toIntOrNull() ?: continue
                        idxList.add(v0); idxList.add(v1); idxList.add(v2)
                    }
                }
            }
        } else {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var pos = bodyStart
            fun typeSize(t: String) = when (t) {
                "float", "float32", "int", "int32", "uint", "uint32" -> 4
                "double", "float64" -> 8
                "short", "int16", "ushort", "uint16" -> 2
                else -> 1
            }
            for (i in 0 until vCount) {
                for ((ptype, pname) in vProps) {
                    val sz = typeSize(ptype)
                    if (pos + sz > bytes.size) break
                    val fv = when (ptype) {
                        "float", "float32" -> bb.getFloat(pos)
                        "double", "float64" -> bb.getDouble(pos).toFloat()
                        else -> 0f
                    }
                    when (pname) {
                        "x" -> verts[i * 8 + 0] = fv
                        "y" -> verts[i * 8 + 1] = fv
                        "z" -> verts[i * 8 + 2] = fv
                        "nx" -> verts[i * 8 + 3] = fv
                        "ny" -> verts[i * 8 + 4] = fv
                        "nz" -> verts[i * 8 + 5] = fv
                    }
                    pos += sz
                }
            }
            for (f in 0 until fCount) {
                if (pos >= bytes.size) break
                val n = bytes[pos++].toInt() and 0xFF
                if (pos + n * 4 > bytes.size) break
                val poly = IntArray(n) { k -> bb.getInt(pos + k * 4) }
                pos += n * 4
                for (k in 1 until n - 1) {
                    idxList.add(poly[0]); idxList.add(poly[k]); idxList.add(poly[k + 1])
                }
            }
        }

        if (idxList.isEmpty()) return ImportResult(false, summary = "PLY geometry empty")
        val id = NativeEngine.beginImportedMesh(
            baseName, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f,
            verts, idxList.toIntArray(), intArrayOf(0, idxList.size, 0)
        )
        return ImportResult(id >= 0, if (id >= 0) listOf(id) else emptyList(), summary = "PLY imported")
    }

    private fun decodeRgbaBitmap(rawBytes: ByteArray, maxDim: Int): DecodedImage? {
        return try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val rawBmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null
            val srcW = rawBmp.width.coerceAtLeast(1)
            val srcH = rawBmp.height.coerceAtLeast(1)
            val scale = minOf(1f, maxDim.toFloat() / max(srcW, srcH).toFloat())
            val dstW = (srcW * scale).roundToInt().coerceAtLeast(2)
            val dstH = (srcH * scale).roundToInt().coerceAtLeast(2)
            val scaled = if (dstW != srcW || dstH != srcH) Bitmap.createScaledBitmap(rawBmp, dstW, dstH, true) else rawBmp
            val argb = IntArray(dstW * dstH)
            scaled.getPixels(argb, 0, dstW, 0, 0, dstW, dstH)
            val rgba = ByteArray(dstW * dstH * 4)
            var j = 0
            for (i in argb.indices) {
                val p = argb[i]
                rgba[j++] = ((p ushr 16) and 0xFF).toByte()
                rgba[j++] = ((p ushr 8) and 0xFF).toByte()
                rgba[j++] = (p and 0xFF).toByte()
                rgba[j++] = ((p ushr 24) and 0xFF).toByte()
            }
            val thumb = Bitmap.createScaledBitmap(scaled, 96, 96, true)
            if (scaled !== rawBmp) scaled.recycle()
            rawBmp.recycle()
            DecodedImage(dstW, dstH, rgba, thumb)
        } catch (_: Throwable) {
            null
        }
    }
}
