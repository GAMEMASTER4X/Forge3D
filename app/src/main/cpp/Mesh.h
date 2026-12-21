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
    Cube = 0,
    Sphere = 1,
    Cylinder = 2,
    Cone = 3,
    Plane = 4,
    Torus = 5
};

struct SceneObject {
    int id = 0;
    std::string name;
    std::vector<Vertex> vertices;
    std::vector<uint32_t> indices;
    Vec3 position{0.0f, 0.5f, 0.0f};
    Vec3 rotation{0.0f, 0.0f, 0.0f};
    Vec3 scale{1.0f, 1.0f, 1.0f};
    Vec3 color{0.72f, 0.74f, 0.78f};
    bool visible = true;
    int selectedFace = 0; // Index of triangle pair / face in Edit Mode

    Mat4 getModelMatrix() const {
        return Mat4::modelMatrix(position, rotation, scale);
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

std::string exportSceneToOBJ(const std::vector<SceneObject>& objects);
std::string exportSceneToF3D(const std::vector<SceneObject>& objects);

} // namespace forge
