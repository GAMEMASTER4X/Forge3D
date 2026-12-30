package com.gamemaster4x.forge3d

import org.json.JSONObject

data class MaterialSlotInfo(
    val name: String = "Material 1",
    val r: Float = 0.72f,
    val g: Float = 0.74f,
    val b: Float = 0.78f,
    val metallic: Float = 0.05f,
    val roughness: Float = 0.45f,
    val emission: Float = 0.0f,
    val opacity: Float = 1.0f,
    val alphaMode: Int = 0, // 0=Opaque, 1=Mask, 2=Blend
    val doubleSided: Boolean = false,
    val normalStrength: Float = 1.0f,
    val clearcoat: Float = 0.0f,
    val sheen: Float = 0.0f,
    val ior: Float = 1.5f,
    val uvScaleX: Float = 1.0f,
    val uvScaleY: Float = 1.0f,
    val uvOffsetX: Float = 0.0f,
    val uvOffsetY: Float = 0.0f,
    val mapBitmask: Int = 0
) {
    fun hasMap(mapType: Int): Boolean = (mapBitmask and (1 shl mapType)) != 0
}

data class SceneObjectInfo(
    val id: Int,
    val name: String,
    val type: Int = 0, // 0=Mesh, 1=Camera, 2=Light, 3=ImagePlane, 4=GraphSheet
    val visible: Boolean,
    val locked: Boolean = false,
    val groupName: String = "",
    val px: Float, val py: Float, val pz: Float,
    val rx: Float, val ry: Float, val rz: Float,
    val sx: Float, val sy: Float, val sz: Float,
    val cr: Float, val cg: Float, val cb: Float,
    val roughness: Float = 0.45f,
    val metallic: Float = 0.05f,
    val emission: Float = 0.0f,
    val alpha: Float = 1.0f,
    val procTexture: Int = 0,
    val smoothShading: Boolean = false,
    val lightType: Int = 0,
    val lightIntensity: Float = 1.4f,
    val cameraFov: Float = 48.0f,
    val cameraZoom: Float = 0.0f,
    val tris: Int,
    val selectedFace: Int = -1,
    val tracePoints: Int = 0,
    val traceClosed: Boolean = false,
    val activeMaterialSlot: Int = 0,
    val materials: List<MaterialSlotInfo> = emptyList()
) {
    val activeMaterial: MaterialSlotInfo
        get() = materials.getOrNull(activeMaterialSlot) ?: materials.firstOrNull() ?: MaterialSlotInfo(
            r = cr, g = cg, b = cb,
            metallic = metallic, roughness = roughness, emission = emission, opacity = alpha,
            alphaMode = if (alpha < 0.99f) 2 else 0
        )
}

data class SceneSnapshot(
    val selectedId: Int = -1,
    val activeAxis: Int = -1,
    val activeCameraId: Int = -1,
    val lightPreset: Int = 0,
    val backdropPreset: Int = 0,
    val wireframeOverlay: Boolean = false,
    val totalTris: Int = 0,
    val isOrtho: Boolean = false,
    val snapEnabled: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val traceDrawMode: Boolean = false,
    val dragLabel: String = "",
    val camYaw: Float = -52f,
    val camPitch: Float = 28f,
    val objects: List<SceneObjectInfo> = emptyList()
) {
    val selectedObject: SceneObjectInfo? get() = objects.firstOrNull { it.id == selectedId }
    val cameras: List<SceneObjectInfo> get() = objects.filter { it.type == 1 }
    val lights: List<SceneObjectInfo> get() = objects.filter { it.type == 2 }
    val activeCamera: SceneObjectInfo? get() = objects.firstOrNull { it.id == activeCameraId && it.type == 1 }
}

object NativeEngine {
    init {
        System.loadLibrary("forge3d_native")
    }

    external fun onSurfaceCreated()
    external fun onSurfaceChanged(width: Int, height: Int)
    external fun onDrawFrame()

    external fun orbit(dx: Float, dy: Float)
    external fun pan(dx: Float, dy: Float)
    external fun zoom(factor: Float)
    external fun focusSelected()
    external fun setCameraPreset(preset: Int)
    external fun setOrtho(ortho: Boolean)
    external fun setSnapEnabled(enabled: Boolean)
    external fun setActiveCameraView(cameraId: Int)

    external fun onTouchDown(normX: Float, normY: Float): Int
    external fun onTouchDrag(dx: Float, dy: Float)
    external fun onTouchUp()
    external fun tapSelect(normX: Float, normY: Float)

    external fun resetScene(starterType: Int)
    external fun addPrimitive(type: Int): Int
    external fun addImagePlane(rgba: ByteArray, width: Int, height: Int, name: String): Int
    external fun importOBJ(objText: String, name: String): Int
    external fun importSTL(data: ByteArray, name: String): Int
    external fun beginImportedMesh(
        name: String,
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
        interleavedVerts: FloatArray,
        indices: IntArray,
        subMeshTriples: IntArray
    ): Int
    external fun setImportedMaterialSlot(
        objId: Int, slotIndex: Int, name: String,
        r: Float, g: Float, b: Float,
        metallic: Float, roughness: Float, emission: Float, opacity: Float,
        alphaMode: Int, doubleSided: Boolean, normalStrength: Float
    )
    external fun setImportedMaterialTexture(
        objId: Int, slotIndex: Int, mapType: Int,
        width: Int, height: Int, rgba: ByteArray
    )
    external fun loadF3D(jsonText: String): Boolean
    external fun renameObject(id: Int, newName: String)

    external fun duplicateSelected()
    external fun deleteSelected()
    external fun selectObjectById(id: Int)
    external fun toggleObjectVisibility(id: Int)
    external fun setObjectLocked(id: Int, locked: Boolean)
    external fun setObjectGroup(id: Int, groupName: String)
    external fun resetSelectedOrigin()

    external fun setTransform(
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float
    )
    external fun setSelectedColor(r: Float, g: Float, b: Float)
    external fun setSelectedMaterial(roughness: Float, metallic: Float, emission: Float, alpha: Float)
    external fun setSelectedProcTexture(texType: Int)
    external fun selectMaterialSlot(slotIndex: Int)
    external fun addMaterialSlot(name: String): Int
    external fun setMaterialSlotParams(
        slotIndex: Int,
        r: Float, g: Float, b: Float,
        metallic: Float, roughness: Float, emission: Float, opacity: Float,
        alphaMode: Int, doubleSided: Boolean, normalStrength: Float,
        uvScaleX: Float, uvScaleY: Float, uvOffX: Float, uvOffY: Float
    )
    external fun setMaterialSlotAdvanced(slotIndex: Int, clearcoat: Float, sheen: Float, ior: Float)
    external fun setMaterialSlotTexture(slotIndex: Int, mapType: Int, width: Int, height: Int, rgba: ByteArray)
    external fun clearMaterialSlotTexture(slotIndex: Int, mapType: Int)
    external fun setSmoothShading(smooth: Boolean)
    external fun setObjectLightProps(id: Int, lightType: Int, intensity: Float, r: Float, g: Float, b: Float)
    external fun setCameraFov(id: Int, fov: Float)
    external fun setCameraZoom(id: Int, zoom: Float)

    // Object Mode Join (Old Edit Mode tools cleanly cleared for Phase 1.14 redesign)
    external fun joinObjects(ids: IntArray): Boolean

    // Phase 1.12: 2D Graph Sheet Trace-to-3D Controls
    external fun setTraceDrawMode(enabled: Boolean)
    external fun undoTracePoint()
    external fun clearTracePoints()
    external fun closeTraceShape(): Boolean
    external fun convertTraceTo3D(depth: Float, roundness: Float, smoothSteps: Int): Int

    // Parametric Object Modifiers (Distinct from Edit Mode)
    external fun applyMirrorModifier(axis: Int): Boolean
    external fun applyArrayModifier(axis: Int, count: Int, offset: Float): Boolean
    external fun applySolidifyModifier(thickness: Float): Boolean
    external fun applyDecimateModifier()
    external fun setMirrorPreview(enabled: Boolean, signedAxis: Int, pivotOffset: Float, weldSeam: Boolean, selectionOnly: Boolean)
    external fun applySmartMirror(signedAxis: Int, pivotOffset: Float, weldSeam: Boolean, bisect: Boolean): Boolean
    external fun applySubdivideMesh(): Boolean
    external fun applyInsetFaces(amount: Float): Boolean
    external fun applyMergeByDistance(threshold: Float): Boolean
    external fun applyExtrudeMesh(amount: Float): Boolean
    external fun applyBevelMesh(amount: Float): Boolean
    external fun applyLoopCutMesh(axis: Int, offset: Float): Boolean
    external fun applySpinMesh(axis: Int, steps: Int): Boolean
    external fun applyBridgeMesh(): Boolean

    external fun setAppMode(mode: Int)
    external fun setEditSubMode(subMode: Int)
    external fun setActiveTool(tool: Int)
    external fun setShadingMode(mode: Int)
    external fun setLightPreset(preset: Int)
    external fun setWireframeOverlay(on: Boolean)
    external fun setBackdropPreset(preset: Int)
    external fun setCleanRenderMode(clean: Boolean)

    external fun undo(): Boolean
    external fun redo(): Boolean

    external fun getSceneStateJson(): String
    external fun exportOBJ(upAxis: Int): String
    external fun exportF3D(): String

    fun fetchSnapshot(): SceneSnapshot {
        return try {
            val root = JSONObject(getSceneStateJson())
            val arr = root.getJSONArray("objects")
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SceneObjectInfo(
                            id = o.getInt("id"),
                            name = o.getString("name"),
                            type = o.optInt("type", 0),
                            visible = o.getBoolean("visible"),
                            locked = o.optBoolean("locked", false),
                            groupName = o.optString("groupName", ""),
                            px = o.getDouble("px").toFloat(),
                            py = o.getDouble("py").toFloat(),
                            pz = o.getDouble("pz").toFloat(),
                            rx = o.getDouble("rx").toFloat(),
                            ry = o.getDouble("ry").toFloat(),
                            rz = o.getDouble("rz").toFloat(),
                            sx = o.getDouble("sx").toFloat(),
                            sy = o.getDouble("sy").toFloat(),
                            sz = o.getDouble("sz").toFloat(),
                            cr = o.getDouble("cr").toFloat(),
                            cg = o.getDouble("cg").toFloat(),
                            cb = o.getDouble("cb").toFloat(),
                            roughness = o.optDouble("rough", 0.45).toFloat(),
                            metallic = o.optDouble("metal", 0.05).toFloat(),
                            emission = o.optDouble("emit", 0.0).toFloat(),
                            alpha = o.optDouble("alpha", 1.0).toFloat(),
                            procTexture = o.optInt("ptex", 0),
                            smoothShading = o.optBoolean("smooth", false),
                            lightType = o.optInt("ltype", 0),
                            lightIntensity = o.optDouble("lint", 1.4).toFloat(),
                            cameraFov = o.optDouble("fov", 48.0).toFloat(),
                            cameraZoom = o.optDouble("camZoom", 0.0).toFloat(),
                            tris = o.getInt("tris"),
                            selectedFace = o.optInt("selFace", -1),
                            tracePoints = o.optInt("tPts", 0),
                            traceClosed = o.optBoolean("tClosed", false),
                            activeMaterialSlot = o.optInt("activeMat", 0),
                            materials = buildList {
                                val mArr = o.optJSONArray("materials")
                                if (mArr != null) {
                                    for (mIdx in 0 until mArr.length()) {
                                        val mo = mArr.getJSONObject(mIdx)
                                        add(
                                            MaterialSlotInfo(
                                                name = mo.optString("name", "Material ${mIdx + 1}"),
                                                r = mo.optDouble("r", 0.72).toFloat(),
                                                g = mo.optDouble("g", 0.74).toFloat(),
                                                b = mo.optDouble("b", 0.78).toFloat(),
                                                metallic = mo.optDouble("metal", 0.05).toFloat(),
                                                roughness = mo.optDouble("rough", 0.45).toFloat(),
                                                emission = mo.optDouble("emit", 0.0).toFloat(),
                                                opacity = mo.optDouble("alpha", 1.0).toFloat(),
                                                alphaMode = mo.optInt("alphaMode", 0),
                                                doubleSided = mo.optBoolean("ds", false),
                                                normalStrength = mo.optDouble("nStr", 1.0).toFloat(),
                                                clearcoat = mo.optDouble("cc", 0.0).toFloat(),
                                                sheen = mo.optDouble("sh", 0.0).toFloat(),
                                                ior = mo.optDouble("ior", 1.5).toFloat(),
                                                uvScaleX = mo.optDouble("uvSX", 1.0).toFloat(),
                                                uvScaleY = mo.optDouble("uvSY", 1.0).toFloat(),
                                                uvOffsetX = mo.optDouble("uvOX", 0.0).toFloat(),
                                                uvOffsetY = mo.optDouble("uvOY", 0.0).toFloat(),
                                                mapBitmask = mo.optInt("maps", 0)
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    )
                }
            }
            SceneSnapshot(
                selectedId = root.getInt("selectedId"),
                activeAxis = root.optInt("activeAxis", -1),
                activeCameraId = root.optInt("activeCameraId", -1),
                lightPreset = root.optInt("lightPreset", 0),
                backdropPreset = root.optInt("backdropPreset", 0),
                wireframeOverlay = root.optBoolean("wireframeOverlay", false),
                totalTris = root.getInt("totalTris"),
                isOrtho = root.optBoolean("isOrtho", false),
                snapEnabled = root.optBoolean("snapEnabled", false),
                canUndo = root.getBoolean("canUndo"),
                canRedo = root.getBoolean("canRedo"),
                traceDrawMode = root.optBoolean("traceDrawMode", false),
                dragLabel = root.optString("dragLabel", ""),
                camYaw = root.optDouble("camYaw", -52.0).toFloat(),
                camPitch = root.optDouble("camPitch", 28.0).toFloat(),
                objects = list
            )
        } catch (_: Throwable) {
            SceneSnapshot()
        }
    }
}
