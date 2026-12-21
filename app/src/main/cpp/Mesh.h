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
    // Low-Poly Procedural Models (14-19)
    ToyCar = 14,
    PineTree = 15,
    CozyHouse = 16,
    Rocket = 17,
    Chair = 18,
    LowPolyHuman = 19,
    // Scene Essentials (20-21)
    CameraObj = 20,
    LightObj = 21
};

struct SceneObject {
    int id = 0;
    int objectType = 0; // 0=Mesh, 1=Camera, 2=Light
    std::string name;
    std::vector<Vertex> vertices;
    std::vector<uint32_t> indices;
    Vec3 position{0.0f, 0.0f, 0.5f}; // Blender Z-Up default
    Vec3 rotation{0.0f, 0.0f, 0.0f};
    Vec3 scale{1.0f, 1.0f, 1.0f};
    Vec3 color{0.72f, 0.74f, 0.78f};
    bool visible = true;
    int selectedFace = 0;

    // Phase 1.9 PBR Material, Multi-Light & Camera Properties
    float roughness = 0.45f;     // 0.05..1.0
    float metallic = 0.05f;      // 0.0..1.0
    float emission = 0.0f;       // 0.0..2.0
    float alpha = 1.0f;          // 0.1..1.0
    int lightType = 0;           // 0=Point, 1=Sun, 2=Spot
    float lightIntensity = 1.2f; // 0.0..4.0
    float cameraFov = 48.0f;     // 20.0..100.0 deg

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
void recomputeFlatNormals(SceneObject& obj);
void extrudeTopFace(SceneObject& obj, float distance);
void insetTopFace(SceneObject& obj, float factor);
void subdivideMesh(SceneObject& obj);

// Exporters & Importers
std::string exportSceneToOBJ(const std::vector<SceneObject>& objects);
std::string exportSceneToF3D(const std::vector<SceneObject>& objects);
bool importOBJMesh(const std::string& text, int id, const std::string& name, SceneObject& outObj);
bool importSTLMesh(const uint8_t* data, size_t size, int id, const std::string& name, SceneObject& outObj);
bool importSceneFromF3D(const std::string& jsonText, std::vector<SceneObject>& outObjects, int& outNextId);

} // namespace forge
