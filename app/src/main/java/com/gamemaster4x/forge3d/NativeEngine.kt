package com.gamemaster4x.forge3d

import org.json.JSONObject

data class SceneObjectInfo(
    val id: Int,
    val name: String,
    val type: Int = 0, // 0=Mesh, 1=Camera, 2=Light, 3=ImagePlane, 4=GraphSheet
    val visible: Boolean,
    val px: Float, val py: Float, val pz: Float,
    val rx: Float, val ry: Float, val rz: Float,
    val sx: Float, val sy: Float, val sz: Float,
    val cr: Float, val cg: Float, val cb: Float,
    val roughness: Float = 0.45f,
    val metallic: Float = 0.05f,
    val emission: Float = 0.0f,
    val alpha: Float = 1.0f,
    val smoothShading: Boolean = false,
    val lightType: Int = 0,
    val lightIntensity: Float = 1.4f,
    val cameraFov: Float = 48.0f,
    val tris: Int,
    val selectedFace: Int = -1,
    val tracePoints: Int = 0,
    val traceClosed: Boolean = false
)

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
    external fun loadF3D(jsonText: String): Boolean
    external fun renameObject(id: Int, newName: String)

    external fun duplicateSelected()
    external fun deleteSelected()
    external fun selectObjectById(id: Int)
    external fun toggleObjectVisibility(id: Int)
    external fun resetSelectedOrigin()

    external fun setTransform(
        px: Float, py: Float, pz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float
    )
    external fun setSelectedColor(r: Float, g: Float, b: Float)
    external fun setSelectedMaterial(roughness: Float, metallic: Float, emission: Float, alpha: Float)
    external fun setSmoothShading(smooth: Boolean)
    external fun setObjectLightProps(id: Int, lightType: Int, intensity: Float, r: Float, g: Float, b: Float)
    external fun setCameraFov(id: Int, fov: Float)

    // Edit Mode Mesh Tools (Distinct from Modifiers)
    external fun applyExtrude(distance: Float)
    external fun applyInset(factor: Float)
    external fun applySubdivide(): Boolean
    external fun applyBevel(amount: Float)
    external fun applyLoopCut()
    external fun applySmoothMesh(factor: Float)
    external fun applyMergeWeld(threshold: Float)
    external fun deleteSelectedFace(): Boolean
    external fun applyTriangulate(): Boolean
    external fun applySlabSlice(axis: Int, slabs: Int, splitParts: Boolean): Boolean
    external fun applyShapeMold(moldType: Int, amount: Float): Boolean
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
    external fun exportOBJ(): String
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
                            smoothShading = o.optBoolean("smooth", false),
                            lightType = o.optInt("ltype", 0),
                            lightIntensity = o.optDouble("lint", 1.4).toFloat(),
                            cameraFov = o.optDouble("fov", 48.0).toFloat(),
                            tris = o.getInt("tris"),
                            selectedFace = o.optInt("selFace", -1),
                            tracePoints = o.optInt("tPts", 0),
                            traceClosed = o.optBoolean("tClosed", false)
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
                objects = list
            )
        } catch (_: Throwable) {
            SceneSnapshot()
        }
    }
}
