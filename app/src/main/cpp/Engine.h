#pragma once
#include "Mesh.h"
#include <GLES3/gl3.h>
#include <vector>
#include <string>
#include <mutex>
#include <cstdint>
#include <unordered_map>

namespace forge {

class ForgeEngine {
public:
    ForgeEngine();
    ~ForgeEngine() = default;

    // Lifecycle (GL thread)
    void onSurfaceCreated();
    void onSurfaceChanged(int width, int height);
    void onDrawFrame();

    // Camera controls (True Blender Z-Up)
    void orbit(float dx, float dy);
    void pan(float dx, float dy);
    void zoom(float scaleFactor);
    void resetCamera();
    void focusSelected();
    void setCameraPreset(int preset); // 0=Reset, 1=Top(Z), 2=Right(X), 3=Front(Y)
    void setOrtho(bool ortho);
    void setSnapEnabled(bool enabled);
    void setActiveCameraView(int cameraId); // -1 = Free Viewport, >0 = Look through Camera object

    // Interactive 3D Gizmo + Touch handling
    int onTouchDown(float normX, float normY);
    void onTouchDrag(float dx, float dy);
    void onTouchUp();
    void tapSelect(float normX, float normY);

    // Scene operations
    void resetScene(int starterPrimitiveType); // -1 = empty scene, 0..21 = spawn starter asset
    int addPrimitive(int primitiveType);       // 0..21 (3D, 2D, Low-Poly Pro, Camera, Light)
    int addImagePlane(const uint8_t* rgba, int imgW, int imgH, const std::string& name);
    int importOBJ(const std::string& objText, const std::string& name);
    int importSTL(const uint8_t* data, size_t size, const std::string& name);
    // Phase 1.13.5-part2: Universal Multi-Node / Multi-Material PBR Mesh Importer (GLB/GLTF/ZIP/OBJ+MTL/PLY)
    int beginImportedMesh(const std::string& name,
                          float px, float py, float pz,
                          float rx, float ry, float rz,
                          float sx, float sy, float sz,
                          const float* interleavedVerts, int vertexCount,
                          const uint32_t* indices, int indexCount,
                          const int* subMeshTriples, int subMeshCount);
    void setImportedMaterialSlot(int objId, int slotIndex, const std::string& name,
                                 float r, float g, float b,
                                 float metallic, float roughness, float emission, float opacity,
                                 int alphaMode, bool doubleSided, float normalStrength);
    void setImportedMaterialTexture(int objId, int slotIndex, int mapType,
                                    int width, int height, const uint8_t* rgba);
    bool loadF3D(const std::string& jsonText);
    void renameObject(int id, const std::string& newName);
    void duplicateSelected();
    void deleteSelected();
    void selectObjectById(int id);
    void toggleObjectVisibility(int id);
    void setObjectLocked(int id, bool locked);
    void setObjectGroup(int id, const std::string& groupName);
    void resetSelectedOrigin();

    // Transform, PBR Material, Multi-Light & Camera Properties
    void setTransform(float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz);
    void setSelectedColor(float r, float g, float b);
    void setSelectedMaterial(float roughness, float metallic, float emission, float alpha);
    void setSelectedProcTexture(int texType);
    // Phase 1.13.5: Full Multi-Material PBR Slot & Texture Map Controls
    void selectMaterialSlot(int slotIndex);
    int addMaterialSlot(const std::string& name);
    void setMaterialSlotParams(int slotIndex, float r, float g, float b,
                               float metallic, float roughness, float emission, float opacity,
                               int alphaMode, bool doubleSided, float normalStrength,
                               float uvScaleX, float uvScaleY, float uvOffX, float uvOffY);
    void setMaterialSlotAdvanced(int slotIndex, float clearcoat, float sheen, float ior);
    void setMaterialSlotTexture(int slotIndex, int mapType, int width, int height, const uint8_t* rgba);
    void clearMaterialSlotTexture(int slotIndex, int mapType);
    void setSmoothShading(bool smooth);
    void setObjectLightProps(int id, int lightType, float intensity, float r, float g, float b);
    void setCameraFov(int id, float fov);
    void setCameraZoom(int id, float zoom);

    // Object Mode Join (Edit Mode tools cleanly cleared for Phase 1.14 redesign)
    bool joinObjects(const std::vector<int>& ids);

    // Phase 1.12: 2D Graph Sheet Trace-to-3D Controls
    void setTraceDrawMode(bool enabled);
    void undoTracePoint();
    void clearTracePoints();
    bool closeTraceShape();
    int convertTraceTo3D(float depth, float roundness, int smoothSteps);

    // Parametric Object Modifiers (Distinct from Edit Mode)
    bool applyMirrorModifier(int axis);
    bool applyArrayModifier(int axis, int count, float offset);
    bool applySolidifyModifier(float thickness);
    void applyDecimateModifier();
    void setMirrorPreview(bool enabled, int signedAxis, float pivotOffset, bool weldSeam, bool selectionOnly);
    bool applySmartMirror(int signedAxis, float pivotOffset, bool weldSeam, bool bisect);
    bool applySubdivideMesh();
    bool applyInsetFaces(float amount);
    bool applyMergeByDistance(float threshold);
    bool applyExtrudeMesh(float amount);
    bool applyBevelMesh(float amount);
    bool applyLoopCutMesh(int axis, float offset);
    bool applySpinMesh(int axis, int steps);
    bool applyBridgeMesh();

    // Modes, Overlays & Studio Backdrop
    void setAppMode(int mode);            // 0=Object, 1=Edit
    void setEditSubMode(int subMode);     // 0=Vertex, 1=Edge, 2=Face
    void setActiveTool(int tool);         // 0=Select, 1=Move, 2=Rotate, 3=Scale
    void setShadingMode(int mode);        // 0=XRayWire, 1=Solid, 2=Shaded, 3=MatCap, 4=Solid+Quads, 5=Solid+Tris
    void setLightPreset(int preset);      // 0=Studio, 1=Warm Sun, 2=Cool Rim, 3=Soft Ambient
    void setWireframeOverlay(bool on);    // Blender Wireframe Overlay on shaded meshes
    void setBackdropPreset(int preset);   // 0=Dark Studio, 1=Twilight Sky, 2=Daylight Sky, 3=Blueprint
    void setCleanRenderMode(bool clean);  // Hides grid/gizmos/outlines/helpers for Render PNG

    // Undo / Redo
    void pushUndoSnapshot();
    bool undo();
    bool redo();

    // Serialization / State Queries
    std::string getSceneStateJson();
    std::string exportOBJ(int upAxis = 2);
    std::string exportF3D();

private:
    std::mutex mutex_;
    int width_ = 1280;
    int height_ = 720;

    // Camera (Blender Z-Up Orbit around target_)
    float yaw_ = -52.0f;
    float pitch_ = 28.0f;
    float distance_ = 5.0f;
    Vec3 target_{0.0f, 0.0f, 0.5f};
    bool isOrtho_ = false;
    bool snapEnabled_ = false;
    int activeCameraId_ = -1;

    // Modes & Interactive Gizmo State
    int appMode_ = 0;
    int editSubMode_ = 0;
    int activeTool_ = 1;
    int shadingMode_ = 2;
    int lightPreset_ = 0;
    bool wireframeOverlay_ = false;
    int backdropPreset_ = 0;
    bool cleanRenderMode_ = false;
    bool traceDrawMode_ = false;

    int activeAxis_ = -1;
    bool undoPushedForDrag_ = false;
    float dragAccum_ = 0.0f;
    Vec3 dragStartPos_{0.0f, 0.0f, 0.0f};
    Vec3 dragStartRot_{0.0f, 0.0f, 0.0f};
    Vec3 dragStartScl_{1.0f, 1.0f, 1.0f};
    float dragAxisSign_ = 1.0f;
    std::string liveTransformText_;
    float dragCurNormX_ = 0.0f;
    float dragCurNormY_ = 0.0f;
    float dragPrevAngle_ = 0.0f;
    float rotStartAngle_ = 0.0f;
    float rotSign_ = 1.0f;
    float rotAppliedDeg_ = 0.0f;

    // Scene data
    std::vector<SceneObject> objects_;
    int selectedId_ = 1;
    int nextId_ = 1;
    int nextCameraNum_ = 1;
    int nextLightNum_ = 1;

    // Smart Hologram Mirror Live Preview state (Phase 1.13.6 Part 4)
    bool mirrorPreviewEnabled_ = false;
    int mirrorSignedAxis_ = 0;
    float mirrorPivotOffset_ = 0.0f;
    bool mirrorWeldSeam_ = true;
    bool mirrorSelectionOnly_ = false;

    // Undo/Redo stacks
    std::vector<std::vector<SceneObject>> undoStack_;
    std::vector<std::vector<SceneObject>> redoStack_;

    // GL Resources
    GLuint meshProgram_ = 0;
    GLuint gridProgram_ = 0;
    GLuint gizmoProgram_ = 0;
    GLuint backdropProgram_ = 0;
    GLuint imagePlaneProgram_ = 0;
    GLuint gridVao_ = 0;
    GLuint gridVbo_ = 0;
    int gridVertexCount_ = 0;
    std::unordered_map<int, GLuint> objectTextures_;
    struct GpuPbrTex { GLuint texId = 0; uint64_t version = 0; };
    std::unordered_map<uint64_t, GpuPbrTex> pbrTextures_;
    uint64_t nextTexVersion_ = 1;
    GLuint syncPbrTexture(int objId, int slotIdx, int mapType, const PbrTextureData& data);

    void initShaders();
    void initGrid();
    Vec3 getCameraPosition() const;
    Mat4 getViewProj() const;
    Vec3 getEffectiveLightDir() const;
    SceneObject* findSelected();
    const SceneObject* findObjectByIdConst(int id) const;
    float gizmoScaleForOrigin(const Vec3& origin) const;
    Vec3 projectToScreen(const Vec3& worldPt, const Mat4& vp) const;
    void computeCameraSigns(const Vec3& origin, float& sx, float& sy, float& sz, Vec3& camDir) const;

    void drawBackdrop();
    void drawGridAndAxes(const Mat4& vp);
    void drawObject(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, const Vec3& lightDir, bool isSelected);
    void drawImagePlane(const SceneObject& obj, const Mat4& vp, bool isSelected);
    void drawGraphSheet(const SceneObject& obj, const Mat4& vp, bool isSelected);
    void screenRayWorld(float normX, float normY, Vec3& outOrigin, Vec3& outDir) const;
    void drawCameraWireframe(const SceneObject& obj, const Mat4& vp, bool isSelected);
    void drawLightWireframe(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, bool isSelected);
    void drawMirrorHologram(const SceneObject& obj, const Mat4& vp);
    void drawGizmo(const Vec3& origin, const Mat4& vp);
    void drawGizmoMesh(const std::vector<float>& verts, const Vec3& color, float alpha, const Mat4& vp, GLenum mode = GL_TRIANGLES);
};

} // namespace forge
