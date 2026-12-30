#pragma once
#include "Math3D.h"
#include <vector>
#include <string>
#include <cstdint>

namespace forge {

struct Vertex {
    float x, y, z;
    float nx, ny, nz;
    float u = 0.0f, v = 0.0f;
};

struct PbrTextureData {
    int width = 0;
    int height = 0;
    std::vector<uint8_t> rgba;
    uint64_t version = 0;
};

struct MaterialSlot {
    std::string name = "Material";
    Vec3 baseColor{0.72f, 0.74f, 0.78f};
    float metallic = 0.05f;
    float roughness = 0.45f;
    float emission = 0.0f;
    float opacity = 1.0f;
    int alphaMode = 0;          // 0=Opaque, 1=Mask, 2=Blend
    bool doubleSided = false;
    float normalStrength = 1.0f;
    float clearcoat = 0.0f;     // Phase 1.13.6 Part 3: Car-paint / varnish secondary glossy coat
    float sheen = 0.0f;         // Phase 1.13.6 Part 3: Velvet / fabric grazing rim sheen
    float ior = 1.5f;           // Phase 1.13.6 Part 3: Index of Refraction (1.0..2.5)
    float uvScaleX = 1.0f;
    float uvScaleY = 1.0f;
    float uvOffsetX = 0.0f;
    float uvOffsetY = 0.0f;
    // 0=Albedo, 1=Normal, 2=Roughness, 3=Metallic, 4=AO, 5=Emission
    PbrTextureData maps[6];

    int mapBitmask() const {
        int mask = 0;
        for (int i = 0; i < 6; ++i) {
            if (maps[i].width > 0 && maps[i].height > 0 && !maps[i].rgba.empty()) mask |= (1 << i);
        }
        return mask;
    }
};

struct SubMesh {
    uint32_t startIndex = 0;
    uint32_t indexCount = 0;
    int materialIndex = 0;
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
    bool locked = false;
    std::string groupName;
    int selectedFace = -1; // Phase 1.12: -1 = auto Top-Cap fallback, >=0 = tapped triangle/coplanar face

    // PBR Material, Multi-Light & Camera Properties
    float roughness = 0.45f;     // 0.05..1.0
    float metallic = 0.05f;      // 0.0..1.0
    float emission = 0.0f;       // 0.0..2.0
    float alpha = 1.0f;          // 0.1..1.0
    int procTexture = 0;         // 0=None, 1=Checker, 2=Grid, 3=Noise
    bool smoothShading = false;  // Flat vs Smooth vertex normals
    int lightType = 0;           // 0=Point (default, no cone), 1=Sun, 2=Spot
    float lightIntensity = 1.2f; // 0.0..4.0
    float cameraFov = 48.0f;     // 0.0..100.0 %
    float cameraZoom = 0.0f;     // -100.0..+100.0 (0 = neutral)

    // Phase 1.10: 3D Ground Reference Image Plane RGBA Texture Data
    int textureWidth = 0;
    int textureHeight = 0;
    float planeHalfW = 1.0f;
    float planeHalfH = 1.0f;
    std::vector<uint8_t> textureRgba;

    // Phase 1.12: 2D Graph Sheet Trace Polyline Data (local XY space on GraphSheet)
    std::vector<Vec3> tracePoints;
    bool traceClosed = false;

    // Phase 1.13.5: Multi-Material PBR Slots & Sub-Meshes
    std::vector<MaterialSlot> materials;
    std::vector<SubMesh> subMeshes;
    int activeMaterialSlot = 0;

    void ensureDefaultMaterial() {
        if (materials.empty()) {
            MaterialSlot slot;
            slot.name = "Material 1";
            slot.baseColor = color;
            slot.metallic = metallic;
            slot.roughness = roughness;
            slot.emission = emission;
            slot.opacity = alpha;
            slot.alphaMode = (alpha < 0.99f) ? 2 : 0;
            materials.push_back(std::move(slot));
        }
        if (activeMaterialSlot < 0 || activeMaterialSlot >= static_cast<int>(materials.size())) {
            activeMaterialSlot = 0;
        }
    }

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
void ensureAutoUVs(SceneObject& obj);

// Phase 1.13: Connected Coplanar Quad/Face Selector (never half-triangle!)
std::vector<size_t> collectSelectedFaceTriangles(const SceneObject& obj);

// Object Mode Join & 2D Graph Trace-to-3D
bool joinMeshes(const std::vector<const SceneObject*>& sources, int newId, const std::string& name, SceneObject& outObj, int maxTris = 250000);
bool buildMeshFromTrace2D(const SceneObject& graphSheet, int newId, const std::string& name, float depth, float roundness, int smoothSteps, SceneObject& outObj);

// Parametric Object Modifiers (6-Direction: 0=+X, 1=+Y, 2=+Z, 3=-X, 4=-Y, 5=-Z; no low hard cap)
bool applyMirrorModifier(SceneObject& obj, int axis);
bool applyArrayModifier(SceneObject& obj, int axis, int count, float offset);
bool applySolidifyModifier(SceneObject& obj, float thickness);
void applyDecimateModifier(SceneObject& obj);
// Phase 1.13.6 Part 4: Smart Hologram Mirror & Real C++17 Mesh Operations
bool applySmartMirror(SceneObject& obj, int signedAxis, float pivotOffset, bool weldSeam, bool bisect);
bool applySubdivideMesh(SceneObject& obj);
bool applyInsetFaces(SceneObject& obj, float amount);
bool applyMergeByDistance(SceneObject& obj, float threshold);
bool applyExtrudeMesh(SceneObject& obj, float amount);
bool applyBevelMesh(SceneObject& obj, float amount);
bool applyLoopCutMesh(SceneObject& obj, int axis, float offset);
bool applySpinMesh(SceneObject& obj, int axis, int steps);
bool applyBridgeMesh(SceneObject& obj);

// Exporters & Importers (upAxis: 0=X-Up, 1=Y-Up Godot/Unity, 2=Z-Up Blender/Forge3D default)
std::string exportSceneToOBJ(const std::vector<SceneObject>& objects, int upAxis = 2);
std::string exportSceneToF3D(const std::vector<SceneObject>& objects);
bool importOBJMesh(const std::string& text, int id, const std::string& name, SceneObject& outObj);
bool importSTLMesh(const uint8_t* data, size_t size, int id, const std::string& name, SceneObject& outObj);
bool importSceneFromF3D(const std::string& jsonText, std::vector<SceneObject>& outObjects, int& outNextId);

} // namespace forge
