#include "Mesh.h"
#include <sstream>
#include <iomanip>
#include <cmath>

namespace forge {

static void addQuad(std::vector<Vertex>& v, std::vector<uint32_t>& idx,
                    Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
    Vec3 n = cross(b - a, c - a).normalized();
    uint32_t base = static_cast<uint32_t>(v.size());
    v.push_back({a.x, a.y, a.z, n.x, n.y, n.z});
    v.push_back({b.x, b.y, b.z, n.x, n.y, n.z});
    v.push_back({c.x, c.y, c.z, n.x, n.y, n.z});
    v.push_back({d.x, d.y, d.z, n.x, n.y, n.z});
    idx.push_back(base); idx.push_back(base + 1); idx.push_back(base + 2);
    idx.push_back(base); idx.push_back(base + 2); idx.push_back(base + 3);
}

static void addTri(std::vector<Vertex>& v, std::vector<uint32_t>& idx,
                   Vec3 a, Vec3 b, Vec3 c) {
    Vec3 n = cross(b - a, c - a).normalized();
    uint32_t base = static_cast<uint32_t>(v.size());
    v.push_back({a.x, a.y, a.z, n.x, n.y, n.z});
    v.push_back({b.x, b.y, b.z, n.x, n.y, n.z});
    v.push_back({c.x, c.y, c.z, n.x, n.y, n.z});
    idx.push_back(base); idx.push_back(base + 1); idx.push_back(base + 2);
}

SceneObject createPrimitive(PrimitiveType type, int id, const std::string& name) {
    SceneObject obj;
    obj.id = id;
    obj.name = name;
    obj.position = {0.0f, 0.5f, 0.0f};

    if (type == PrimitiveType::Cube) {
        float h = 0.5f;
        // Top (+Y) first so face 0 is the top face for quick Extrude/Inset
        addQuad(obj.vertices, obj.indices, {-h, h, h}, {h, h, h}, {h, h, -h}, {-h, h, -h});
        // Bottom (-Y)
        addQuad(obj.vertices, obj.indices, {-h, -h, -h}, {h, -h, -h}, {h, -h, h}, {-h, -h, h});
        // Front (+Z)
        addQuad(obj.vertices, obj.indices, {-h, -h, h}, {h, -h, h}, {h, h, h}, {-h, h, h});
        // Back (-Z)
        addQuad(obj.vertices, obj.indices, {h, -h, -h}, {-h, -h, -h}, {-h, h, -h}, {h, h, -h});
        // Right (+X)
        addQuad(obj.vertices, obj.indices, {h, -h, h}, {h, -h, -h}, {h, h, -h}, {h, h, h});
        // Left (-X)
        addQuad(obj.vertices, obj.indices, {-h, -h, -h}, {-h, -h, h}, {-h, h, h}, {-h, h, -h});
    } else if (type == PrimitiveType::Plane) {
        obj.position = {0.0f, 0.01f, 0.0f};
        float h = 1.0f;
        addQuad(obj.vertices, obj.indices, {-h, 0, h}, {h, 0, h}, {h, 0, -h}, {-h, 0, -h});
    } else if (type == PrimitiveType::Sphere) {
        int stacks = 14, slices = 20;
        float r = 0.55f;
        for (int i = 0; i < stacks; ++i) {
            float phi0 = PI * float(i) / stacks;
            float phi1 = PI * float(i + 1) / stacks;
            for (int j = 0; j < slices; ++j) {
                float th0 = 2.0f * PI * float(j) / slices;
                float th1 = 2.0f * PI * float(j + 1) / slices;
                auto pt = [&](float phi, float th) -> Vec3 {
                    return {r * std::sin(phi) * std::cos(th), r * std::cos(phi), r * std::sin(phi) * std::sin(th)};
                };
                Vec3 a = pt(phi0, th0), b = pt(phi1, th0), c = pt(phi1, th1), d = pt(phi0, th1);
                if (i == 0) addTri(obj.vertices, obj.indices, a, b, c);
                else if (i == stacks - 1) addTri(obj.vertices, obj.indices, a, b, d);
                else addQuad(obj.vertices, obj.indices, a, b, c, d);
            }
        }
    } else if (type == PrimitiveType::Cylinder) {
        int segs = 20;
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segs; ++i) {
            float a0 = 2.0f * PI * i / segs;
            float a1 = 2.0f * PI * (i + 1) / segs;
            Vec3 b0{r * std::cos(a0), -h, r * std::sin(a0)};
            Vec3 b1{r * std::cos(a1), -h, r * std::sin(a1)};
            Vec3 t0{r * std::cos(a0),  h, r * std::sin(a0)};
            Vec3 t1{r * std::cos(a1),  h, r * std::sin(a1)};
            addQuad(obj.vertices, obj.indices, b0, b1, t1, t0);
            addTri(obj.vertices, obj.indices, {0, h, 0}, t0, t1);
            addTri(obj.vertices, obj.indices, {0, -h, 0}, b1, b0);
        }
    } else if (type == PrimitiveType::Cone) {
        int segs = 20;
        float r = 0.55f, h = 0.55f;
        Vec3 apex{0, h, 0};
        for (int i = 0; i < segs; ++i) {
            float a0 = 2.0f * PI * i / segs;
            float a1 = 2.0f * PI * (i + 1) / segs;
            Vec3 b0{r * std::cos(a0), -h, r * std::sin(a0)};
            Vec3 b1{r * std::cos(a1), -h, r * std::sin(a1)};
            addTri(obj.vertices, obj.indices, b0, b1, apex);
            addTri(obj.vertices, obj.indices, {0, -h, 0}, b1, b0);
        }
    } else if (type == PrimitiveType::Torus) {
        int maj = 20, minSeg = 12;
        float R = 0.5f, r = 0.18f;
        auto pt = [&](float u, float v) -> Vec3 {
            return {(R + r * std::cos(v)) * std::cos(u), r * std::sin(v), (R + r * std::cos(v)) * std::sin(u)};
        };
        for (int i = 0; i < maj; ++i) {
            float u0 = 2.0f * PI * i / maj, u1 = 2.0f * PI * (i + 1) / maj;
            for (int j = 0; j < minSeg; ++j) {
                float v0 = 2.0f * PI * j / minSeg, v1 = 2.0f * PI * (j + 1) / minSeg;
                addQuad(obj.vertices, obj.indices, pt(u0, v0), pt(u1, v0), pt(u1, v1), pt(u0, v1));
            }
        }
    }
    return obj;
}

void recomputeFlatNormals(SceneObject& obj) {
    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        auto& va = obj.vertices[obj.indices[i]];
        auto& vb = obj.vertices[obj.indices[i + 1]];
        auto& vc = obj.vertices[obj.indices[i + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        Vec3 n = cross(b - a, c - a).normalized();
        va.nx = vb.nx = vc.nx = n.x;
        va.ny = vb.ny = vc.ny = n.y;
        va.nz = vb.nz = vc.nz = n.z;
    }
}

void extrudeTopFace(SceneObject& obj, float distance) {
    if (obj.indices.size() < 6 || std::abs(distance) < 1e-4f) return;
    // Extrude the first quad (indices 0..5 -> vertices 0,1,2,3) along its face normal
    uint32_t i0 = obj.indices[0], i1 = obj.indices[1], i2 = obj.indices[2], i3 = obj.indices[5];
    if (i0 >= obj.vertices.size() || i1 >= obj.vertices.size() ||
        i2 >= obj.vertices.size() || i3 >= obj.vertices.size()) return;

    Vec3 a{obj.vertices[i0].x, obj.vertices[i0].y, obj.vertices[i0].z};
    Vec3 b{obj.vertices[i1].x, obj.vertices[i1].y, obj.vertices[i1].z};
    Vec3 c{obj.vertices[i2].x, obj.vertices[i2].y, obj.vertices[i2].z};
    Vec3 d{obj.vertices[i3].x, obj.vertices[i3].y, obj.vertices[i3].z};
    Vec3 n = cross(b - a, c - a).normalized();
    Vec3 delta = n * distance;

    Vec3 a2 = a + delta, b2 = b + delta, c2 = c + delta, d2 = d + delta;
    // Move original top quad vertices up
    obj.vertices[i0] = {a2.x, a2.y, a2.z, n.x, n.y, n.z};
    obj.vertices[i1] = {b2.x, b2.y, b2.z, n.x, n.y, n.z};
    obj.vertices[i2] = {c2.x, c2.y, c2.z, n.x, n.y, n.z};
    obj.vertices[i3] = {d2.x, d2.y, d2.z, n.x, n.y, n.z};

    // Add 4 side wall quads
    addQuad(obj.vertices, obj.indices, a, b, b2, a2);
    addQuad(obj.vertices, obj.indices, b, c, c2, b2);
    addQuad(obj.vertices, obj.indices, c, d, d2, c2);
    addQuad(obj.vertices, obj.indices, d, a, a2, d2);
}

void insetTopFace(SceneObject& obj, float factor) {
    if (obj.indices.size() < 6) return;
    factor = std::clamp(factor, 0.05f, 0.85f);
    uint32_t i0 = obj.indices[0], i1 = obj.indices[1], i2 = obj.indices[2], i3 = obj.indices[5];
    if (i0 >= obj.vertices.size() || i1 >= obj.vertices.size() ||
        i2 >= obj.vertices.size() || i3 >= obj.vertices.size()) return;

    Vec3 a{obj.vertices[i0].x, obj.vertices[i0].y, obj.vertices[i0].z};
    Vec3 b{obj.vertices[i1].x, obj.vertices[i1].y, obj.vertices[i1].z};
    Vec3 c{obj.vertices[i2].x, obj.vertices[i2].y, obj.vertices[i2].z};
    Vec3 d{obj.vertices[i3].x, obj.vertices[i3].y, obj.vertices[i3].z};
    Vec3 center = (a + b + c + d) * 0.25f;
    Vec3 n = cross(b - a, c - a).normalized();

    auto lerpPt = [&](Vec3 p) { return p + (center - p) * factor; };
    Vec3 a2 = lerpPt(a), b2 = lerpPt(b), c2 = lerpPt(c), d2 = lerpPt(d);

    obj.vertices[i0] = {a2.x, a2.y, a2.z, n.x, n.y, n.z};
    obj.vertices[i1] = {b2.x, b2.y, b2.z, n.x, n.y, n.z};
    obj.vertices[i2] = {c2.x, c2.y, c2.z, n.x, n.y, n.z};
    obj.vertices[i3] = {d2.x, d2.y, d2.z, n.x, n.y, n.z};

    addQuad(obj.vertices, obj.indices, a, b, b2, a2);
    addQuad(obj.vertices, obj.indices, b, c, c2, b2);
    addQuad(obj.vertices, obj.indices, c, d, d2, c2);
    addQuad(obj.vertices, obj.indices, d, a, a2, d2);
}

void subdivideMesh(SceneObject& obj) {
    // Cap triangle count for mobile safety (~30,000 tris per object)
    if (obj.indices.size() / 3 > 12000) return;
    std::vector<Vertex> newV;
    std::vector<uint32_t> newI;
    newV.reserve(obj.indices.size() * 4);
    newI.reserve(obj.indices.size() * 4);

    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        const auto& va = obj.vertices[obj.indices[i]];
        const auto& vb = obj.vertices[obj.indices[i + 1]];
        const auto& vc = obj.vertices[obj.indices[i + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        Vec3 ab = (a + b) * 0.5f;
        Vec3 bc = (b + c) * 0.5f;
        Vec3 ca = (c + a) * 0.5f;
        addTri(newV, newI, a, ab, ca);
        addTri(newV, newI, ab, b, bc);
        addTri(newV, newI, ca, bc, c);
        addTri(newV, newI, ab, bc, ca);
    }
    obj.vertices = std::move(newV);
    obj.indices = std::move(newI);
}

std::string exportSceneToOBJ(const std::vector<SceneObject>& objects) {
    std::ostringstream ss;
    ss << "# Exported from Forge3D Mobile 3D Studio\n";
    ss << std::fixed << std::setprecision(5);
    uint32_t vOffset = 1;
    for (const auto& obj : objects) {
        if (!obj.visible) continue;
        ss << "\no " << obj.name << "\n";
        Mat4 model = obj.getModelMatrix();
        for (const auto& v : obj.vertices) {
            Vec3 wp = model.transformPoint({v.x, v.y, v.z});
            ss << "v " << wp.x << " " << wp.y << " " << wp.z << "\n";
        }
        for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
            ss << "f " << (obj.indices[i] + vOffset) << " "
               << (obj.indices[i + 1] + vOffset) << " "
               << (obj.indices[i + 2] + vOffset) << "\n";
        }
        vOffset += static_cast<uint32_t>(obj.vertices.size());
    }
    return ss.str();
}

std::string exportSceneToF3D(const std::vector<SceneObject>& objects) {
    std::ostringstream ss;
    ss << "{\n  \"format\": \"forge3d\",\n  \"version\": 1,\n  \"objects\": [\n";
    for (size_t i = 0; i < objects.size(); ++i) {
        const auto& o = objects[i];
        ss << "    {\"id\":" << o.id << ",\"name\":\"" << o.name << "\","
           << "\"pos\":[" << o.position.x << "," << o.position.y << "," << o.position.z << "],"
           << "\"rot\":[" << o.rotation.x << "," << o.rotation.y << "," << o.rotation.z << "],"
           << "\"scale\":[" << o.scale.x << "," << o.scale.y << "," << o.scale.z << "],"
           << "\"color\":[" << o.color.x << "," << o.color.y << "," << o.color.z << "],"
           << "\"tris\":" << o.triangleCount() << "}"
           << (i + 1 < objects.size() ? "," : "") << "\n";
    }
    ss << "  ]\n}\n";
    return ss.str();
}

} // namespace forge
