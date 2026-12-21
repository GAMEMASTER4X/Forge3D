#pragma once
#include "Math3D.h"
#include <vector>
#include <string>
#include <cstdint>

namespace forge {

struct Vertex {
    float x, y, z;
    float nx, ny, nz;
};

enum class PrimitiveType {
    // 3D Shapes (0-7)
    Cube = 0,
    Sphere = 1,
    Cylinder = 2,
    Cone = 3,
    Plane = 4,
    Torus = 5,
    Pyramid = 6,
    Capsule = 7,
    // 2D Shapes (8-13) — Thin 0.02m Slabs in XY plane (Z-Up)
    Circle2D = 8,
    Triangle2D = 9,
    Ring2D = 10,
    Star2D = 11,
    Arch2D = 12,
    Hexagon2D = 13,
    // Low-Poly Pro Models (14-19)
    ToyCar = 14,
    PineTree = 15,
    CozyHouse = 16,
    Rocket = 17,
    Chair = 18,
    LowPolyHuman = 19, // Phase 1.10: Articulated Humanoid Robot with 5-finger hands!
    // Scene Essentials (20-22)
    CameraObj = 20,
    LightObj = 21,
    GraphSheet = 22    // Phase 1.12: Placeable/Scalable 2D Math Graph Sheet for Trace-to-3D
};

struct SceneObject {
    int id = 0;
    int objectType = 0; // 0=Mesh, 1=Camera, 2=Light, 3=ImagePlane, 4=GraphSheet
    std::string name;
    std::vector<Vertex> vertices;
    std::vector<uint32_t> indices;
    Vec3 position{0.0f, 0.0f, 0.5f}; // Blender Z-Up default
    Vec3 rotation{0.0f, 0.0f, 0.0f};
    Vec3 scale{1.0f, 1.0f, 1.0f};
    Vec3 color{0.72f, 0.74f, 0.78f};
    bool visible = true;
    int selectedFace = -1; // Phase 1.12: -1 = auto Top-Cap fallback, >=0 = tapped triangle/coplanar face

    // PBR Material, Multi-Light & Camera Properties
    float roughness = 0.45f;     // 0.05..1.0
    float metallic = 0.05f;      // 0.0..1.0
    float emission = 0.0f;       // 0.0..2.0
    float alpha = 1.0f;          // 0.1..1.0
    bool smoothShading = false;  // Flat vs Smooth vertex normals
    int lightType = 0;           // 0=Point (default, no cone), 1=Sun, 2=Spot
    float lightIntensity = 1.2f; // 0.0..4.0
    float cameraFov = 48.0f;     // 20.0..100.0 deg

    // Phase 1.10: 3D Ground Reference Image Plane RGBA Texture Data
    int textureWidth = 0;
    int textureHeight = 0;
    float planeHalfW = 1.0f;
    float planeHalfH = 1.0f;
    std::vector<uint8_t> textureRgba;

    // Phase 1.12: 2D Graph Sheet Trace Polyline Data (local XY space on GraphSheet)
    std::vector<Vec3> tracePoints;
    bool traceClosed = false;

    Mat4 getModelMatrix() const {
        return Mat4::modelMatrix(position, rotation, scale);
    }

    Mat3 getNormalMatrix() const {
        return Mat4::normalMatrix(rotation, scale);
    }

    int triangleCount() const {
        return static_cast<int>(indices.size() / 3);
    }
};

SceneObject createPrimitive(PrimitiveType type, int id, const std::string& name);
SceneObject createImagePlane(int id, const std::string& name, int imgW, int imgH, const std::vector<uint8_t>& rgba);

void recomputeFlatNormals(SceneObject& obj);
void recomputeSmoothNormals(SceneObject& obj);

// Phase 1.12: Selected Face Helper (coplanar region around obj.selectedFace, or Top-Cap fallback)
std::vector<size_t> collectSelectedFaceTriangles(const SceneObject& obj);

// Edit Mode Mesh Tools (Distinct from Modifiers, with anti-lag safety caps)
void extrudeTopFace(SceneObject& obj, float distance);
void insetTopFace(SceneObject& obj, float factor);
bool deleteSelectedFace(SceneObject& obj);
bool subdivideMesh(SceneObject& obj, int maxTris = 12000);
bool triangulateMesh(SceneObject& obj, int maxTris = 12000);
void bevelMesh(SceneObject& obj, float amount);
void loopCutMesh(SceneObject& obj);
void smoothMesh(SceneObject& obj, float factor);
void mergeWeldMesh(SceneObject& obj, float threshold);

// Phase 1.12: Join, Slab Slice/Split, Shape Mold & Graph Trace 2D-to-3D
bool joinMeshes(const std::vector<const SceneObject*>& sources, int newId, const std::string& name, SceneObject& outObj, int maxTris = 12000);
bool slabSliceMesh(SceneObject& obj, int axis, int slabCount, bool splitParts, std::vector<SceneObject>& outSplitParts, int& nextId, int maxTris = 12000);
bool applyShapeMold(SceneObject& obj, int moldType, float amount); // 0=Taper, 1=Bend, 2=Twist, 3=Round
bool buildMeshFromTrace2D(const SceneObject& graphSheet, int newId, const std::string& name, float depth, float roundness, int smoothSteps, SceneObject& outObj);

// Parametric Object Modifiers (Distinct from Edit Mode!)
bool applyMirrorModifier(SceneObject& obj, int axis); // 0=X, 1=Y, 2=Z
bool applyArrayModifier(SceneObject& obj, int axis, int count, float offset);
bool applySolidifyModifier(SceneObject& obj, float thickness);
void applyDecimateModifier(SceneObject& obj);

// Exporters & Importers
std::string exportSceneToOBJ(const std::vector<SceneObject>& objects);
std::string exportSceneToF3D(const std::vector<SceneObject>& objects);
bool importOBJMesh(const std::string& text, int id, const std::string& name, SceneObject& outObj);
bool importSTLMesh(const uint8_t* data, size_t size, int id, const std::string& name, SceneObject& outObj);
bool importSceneFromF3D(const std::string& jsonText, std::vector<SceneObject>& outObjects, int& outNextId);

} // namespace forge
