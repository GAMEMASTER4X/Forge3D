#pragma once
#include "Mesh.h"
#include <GLES3/gl3.h>
#include <vector>
#include <string>
#include <mutex>

namespace forge {

class ForgeEngine {
public:
    ForgeEngine();
    ~ForgeEngine() = default;

    // Lifecycle (called on GL thread)
    void onSurfaceCreated();
    void onSurfaceChanged(int width, int height);
    void onDrawFrame();

    // Camera controls
    void orbit(float dx, float dy);
    void pan(float dx, float dy);
    void zoom(float scaleFactor);
    void resetCamera();
    void setCameraPreset(int preset); // 0=Persp, 1=Front, 2=Right, 3=Top

    // Touch interaction
    void tapSelect(float normX, float normY);
    void dragActiveTool(float dx, float dy);

    // Scene operations
    int addPrimitive(int primitiveType);
    void duplicateSelected();
    void deleteSelected();
    void selectObjectById(int id);
    void toggleObjectVisibility(int id);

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
    void setActiveTool(int tool);      // 0=Select, 1=Move, 2=Rotate, 3=Scale, 4=Extrude, 5=Inset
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
    float distance_ = 5.2f;
    Vec3 target_{0.0f, 0.5f, 0.0f};

    // Modes
    int appMode_ = 0;       // 0=Object, 1=Edit
    int editSubMode_ = 2;   // 0=Vertex, 1=Edge, 2=Face
    int activeTool_ = 1;    // 1=Move default
    int shadingMode_ = 2;   // 2=Shaded default

    // Scene data
    std::vector<SceneObject> objects_;
    int selectedId_ = 1;
    int nextId_ = 1;

    // Undo/Redo stacks
    std::vector<std::vector<SceneObject>> undoStack_;
    std::vector<std::vector<SceneObject>> redoStack_;

    // GL Resources
    GLuint meshProgram_ = 0;
    GLuint lineProgram_ = 0;
    GLuint gridVao_ = 0;
    GLuint gridVbo_ = 0;
    int gridVertexCount_ = 0;

    void initShaders();
    void initGrid();
    Vec3 getCameraPosition() const;
    SceneObject* findSelected();
    void drawGridAndAxes(const Mat4& vp);
    void drawObject(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, bool isSelected);
    void drawGizmo(const Vec3& origin, const Mat4& vp);
};

} // namespace forge
