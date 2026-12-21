#pragma once
#include "Mesh.h"
#include <GLES3/gl3.h>
#include <vector>
#include <string>
#include <mutex>
#include <cstdint>

namespace forge {

class ForgeEngine {
public:
    ForgeEngine();
    ~ForgeEngine() = default;

    // Lifecycle (GL thread)
    void onSurfaceCreated();
    void onSurfaceChanged(int width, int height);
    void onDrawFrame();

    // Camera controls
    void orbit(float dx, float dy);
    void pan(float dx, float dy);
    void zoom(float scaleFactor);
    void resetCamera();
    void setCameraPreset(int preset); // 0=Home Reset, 1=Front(Z), 2=Right(X), 3=Top(Y)
    void setOrtho(bool ortho);
    void setSnapEnabled(bool enabled);

    // Interactive 3D Gizmo + Touch handling
    int onTouchDown(float normX, float normY); // returns locked axis: -1=none(orbit), 0=X, 1=Y, 2=Z
    void onTouchDrag(float dx, float dy);
    void onTouchUp();
    void tapSelect(float normX, float normY);

    // Scene operations
    void resetScene(int starterPrimitiveType); // -1 = empty scene, 0..19 = spawn starter asset
    int addPrimitive(int primitiveType);       // 0..19 (3D shapes, 2D shapes, Low-Poly models)
    int importOBJ(const std::string& objText, const std::string& name);
    int importSTL(const uint8_t* data, size_t size, const std::string& name);
    bool loadF3D(const std::string& jsonText);
    void duplicateSelected();
    void deleteSelected();
    void selectObjectById(int id);
    void toggleObjectVisibility(int id);
    void resetSelectedOrigin();

    // Transform & Color
    void setTransform(float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz);
    void setSelectedColor(float r, float g, float b);

    // Edit Mode operations
    void applyExtrude(float distance);
    void applyInset(float factor);
    void applySubdivide();

    // Modes & Tools
    void setAppMode(int mode);         // 0=Object, 1=Edit
    void setEditSubMode(int subMode);  // 0=Vertex, 1=Edge, 2=Face
    void setActiveTool(int tool);      // 0=Select, 1=Move, 2=Rotate, 3=Scale
    void setShadingMode(int mode);     // 0=Wireframe, 1=Solid, 2=Shaded, 3=MatCap

    // Undo / Redo
    void pushUndoSnapshot();
    bool undo();
    bool redo();

    // Serialization / State Queries
    std::string getSceneStateJson();
    std::string exportOBJ();
    std::string exportF3D();

private:
    std::mutex mutex_;
    int width_ = 1280;
    int height_ = 720;

    // Camera (Orbit around target_)
    float yaw_ = 42.0f;
    float pitch_ = 28.0f;
    float distance_ = 5.0f;
    Vec3 target_{0.0f, 0.5f, 0.0f};
    bool isOrtho_ = false;
    bool snapEnabled_ = false;

    // Modes & Interactive Gizmo State
    int appMode_ = 0;       // 0=Object, 1=Edit
    int editSubMode_ = 0;   // 0=Vertex, 1=Edge, 2=Face
    int activeTool_ = 1;    // 0=Select, 1=Move, 2=Rotate, 3=Scale
    int shadingMode_ = 2;   // 0=Wireframe, 1=Solid, 2=Shaded, 3=MatCap
    int activeAxis_ = -1;   // -1=none, 0=X, 1=Y, 2=Z (Active-Axis Isolation!)
    bool undoPushedForDrag_ = false;
    float dragAccum_ = 0.0f;
    Vec3 dragStartPos_{0.0f, 0.0f, 0.0f};
    Vec3 dragStartRot_{0.0f, 0.0f, 0.0f};
    Vec3 dragStartScl_{1.0f, 1.0f, 1.0f};
    float dragAxisSign_ = 1.0f;

    // Scene data
    std::vector<SceneObject> objects_;
    int selectedId_ = 1;
    int nextId_ = 1;

    // Undo/Redo stacks
    std::vector<std::vector<SceneObject>> undoStack_;
    std::vector<std::vector<SceneObject>> redoStack_;

    // GL Resources
    GLuint meshProgram_ = 0;
    GLuint gridProgram_ = 0;
    GLuint gizmoProgram_ = 0;
    GLuint gridVao_ = 0;
    GLuint gridVbo_ = 0;
    int gridVertexCount_ = 0;

    void initShaders();
    void initGrid();
    Vec3 getCameraPosition() const;
    Mat4 getViewProj() const;
    SceneObject* findSelected();
    float gizmoScaleForOrigin(const Vec3& origin) const;
    Vec3 projectToScreen(const Vec3& worldPt, const Mat4& vp) const;
    void computeCameraSigns(const Vec3& origin, float& sx, float& sy, float& sz, Vec3& camDir) const;

    void drawGridAndAxes(const Mat4& vp);
    void drawObject(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, bool isSelected);
    void drawGizmo(const Vec3& origin, const Mat4& vp);
    void drawGizmoMesh(const std::vector<float>& verts, const Vec3& color, float alpha, const Mat4& vp, GLenum mode = GL_TRIANGLES);
};

} // namespace forge
