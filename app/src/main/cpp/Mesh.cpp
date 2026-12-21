#include "Mesh.h"
#include <sstream>
#include <iomanip>
#include <cmath>
#include <cstring>
#include <algorithm>
#include <cctype>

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

static void addBox(std::vector<Vertex>& v, std::vector<uint32_t>& idx, Vec3 c, Vec3 half) {
    float x0 = c.x - half.x, x1 = c.x + half.x;
    float y0 = c.y - half.y, y1 = c.y + half.y;
    float z0 = c.z - half.z, z1 = c.z + half.z;
    addQuad(v, idx, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}); // Top
    addQuad(v, idx, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}); // Bottom
    addQuad(v, idx, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}); // Front
    addQuad(v, idx, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}); // Back
    addQuad(v, idx, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}); // Right
    addQuad(v, idx, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}); // Left
}

static void addCyl(std::vector<Vertex>& v, std::vector<uint32_t>& idx, Vec3 center, float rBot, float rTop, float h, int segs, int axis = 1) {
    float hh = h * 0.5f;
    auto mkPt = [&](float a, float r, float t) -> Vec3 {
        float ca = std::cos(a) * r, sa = std::sin(a) * r;
        if (axis == 0) return center + Vec3(t, ca, sa);
        if (axis == 2) return center + Vec3(ca, sa, t);
        return center + Vec3(ca, t, sa);
    };
    Vec3 topC = (axis == 0) ? center + Vec3(hh, 0, 0) : (axis == 2 ? center + Vec3(0, 0, hh) : center + Vec3(0, hh, 0));
    Vec3 botC = (axis == 0) ? center - Vec3(hh, 0, 0) : (axis == 2 ? center - Vec3(0, 0, hh) : center - Vec3(0, hh, 0));
    for (int i = 0; i < segs; ++i) {
        float a0 = 2.0f * PI * i / segs;
        float a1 = 2.0f * PI * (i + 1) / segs;
        Vec3 b0 = mkPt(a0, rBot, -hh), b1 = mkPt(a1, rBot, -hh);
        Vec3 t0 = mkPt(a0, rTop,  hh), t1 = mkPt(a1, rTop,  hh);
        if (rTop > 1e-4f) {
            addQuad(v, idx, b0, b1, t1, t0);
            addTri(v, idx, topC, t0, t1);
        } else {
            addTri(v, idx, b0, b1, topC);
        }
        if (rBot > 1e-4f) addTri(v, idx, botC, b1, b0);
    }
}

static void normalizeImportedMesh(SceneObject& obj) {
    if (obj.vertices.empty()) return;
    Vec3 mn{1e9f, 1e9f, 1e9f}, mx{-1e9f, -1e9f, -1e9f};
    for (const auto& v : obj.vertices) {
        mn.x = std::min(mn.x, v.x); mn.y = std::min(mn.y, v.y); mn.z = std::min(mn.z, v.z);
        mx.x = std::max(mx.x, v.x); mx.y = std::max(mx.y, v.y); mx.z = std::max(mx.z, v.z);
    }
    Vec3 center = (mn + mx) * 0.5f;
    float maxDim = std::max({mx.x - mn.x, mx.y - mn.y, mx.z - mn.z, 1e-4f});
    float normScale = (maxDim > 3.0f || maxDim < 0.25f) ? (1.6f / maxDim) : 1.0f;
    for (auto& v : obj.vertices) {
        v.x = (v.x - center.x) * normScale;
        v.y = (v.y - mn.y) * normScale;
        v.z = (v.z - center.z) * normScale;
    }
    obj.position = {0.0f, 0.01f, 0.0f};
    recomputeFlatNormals(obj);
}

SceneObject createPrimitive(PrimitiveType type, int id, const std::string& name) {
    SceneObject obj;
    obj.id = id;
    obj.name = name;
    obj.position = {0.0f, 0.5f, 0.0f};

    switch (type) {
        case PrimitiveType::Cube: {
            addBox(obj.vertices, obj.indices, {0, 0, 0}, {0.5f, 0.5f, 0.5f});
            break;
        }
        case PrimitiveType::Plane: {
            obj.position = {0.0f, 0.01f, 0.0f};
            float h = 0.85f;
            addQuad(obj.vertices, obj.indices, {-h, 0, h}, {h, 0, h}, {h, 0, -h}, {-h, 0, -h});
            break;
        }
        case PrimitiveType::Sphere: {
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
            break;
        }
        case PrimitiveType::Cylinder: {
            addCyl(obj.vertices, obj.indices, {0, 0, 0}, 0.5f, 0.5f, 1.0f, 20);
            break;
        }
        case PrimitiveType::Cone: {
            addCyl(obj.vertices, obj.indices, {0, 0, 0}, 0.55f, 0.0f, 1.1f, 20);
            break;
        }
        case PrimitiveType::Torus: {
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
            break;
        }
        case PrimitiveType::Pyramid: {
            float h = 0.55f;
            Vec3 apex{0, h, 0};
            Vec3 p0{-h, -h, h}, p1{h, -h, h}, p2{h, -h, -h}, p3{-h, -h, -h};
            addQuad(obj.vertices, obj.indices, p3, p2, p1, p0);
            addTri(obj.vertices, obj.indices, p0, p1, apex);
            addTri(obj.vertices, obj.indices, p1, p2, apex);
            addTri(obj.vertices, obj.indices, p2, p3, apex);
            addTri(obj.vertices, obj.indices, p3, p0, apex);
            break;
        }
        case PrimitiveType::Capsule: {
            float r = 0.36f, hh = 0.34f;
            int segs = 16, rings = 6;
            for (int i = 0; i < segs; ++i) {
                float a0 = 2.0f * PI * i / segs, a1 = 2.0f * PI * (i + 1) / segs;
                addQuad(obj.vertices, obj.indices,
                        {r * std::cos(a0), -hh, r * std::sin(a0)},
                        {r * std::cos(a1), -hh, r * std::sin(a1)},
                        {r * std::cos(a1),  hh, r * std::sin(a1)},
                        {r * std::cos(a0),  hh, r * std::sin(a0)});
                for (int k = 0; k < rings; ++k) {
                    float p0 = (PI * 0.5f) * k / rings, p1 = (PI * 0.5f) * (k + 1) / rings;
                    auto topPt = [&](float p, float a) -> Vec3 {
                        return {r * std::cos(p) * std::cos(a), hh + r * std::sin(p), r * std::cos(p) * std::sin(a)};
                    };
                    auto botPt = [&](float p, float a) -> Vec3 {
                        return {r * std::cos(p) * std::cos(a), -hh - r * std::sin(p), r * std::cos(p) * std::sin(a)};
                    };
                    addQuad(obj.vertices, obj.indices, topPt(p0, a0), topPt(p0, a1), topPt(p1, a1), topPt(p1, a0));
                    addQuad(obj.vertices, obj.indices, botPt(p0, a1), botPt(p0, a0), botPt(p1, a0), botPt(p1, a1));
                }
            }
            break;
        }
        // --- 2D SHAPES (Flat on XZ plane, ready to Extrude!) ---
        case PrimitiveType::Circle2D: {
            obj.position = {0.0f, 0.01f, 0.0f};
            int segs = 24; float r = 0.75f;
            for (int i = 0; i < segs; ++i) {
                float a0 = 2.0f * PI * i / segs, a1 = 2.0f * PI * (i + 1) / segs;
                addTri(obj.vertices, obj.indices, {0, 0, 0}, {r * std::cos(a1), 0, r * std::sin(a1)}, {r * std::cos(a0), 0, r * std::sin(a0)});
            }
            break;
        }
        case PrimitiveType::Triangle2D: {
            obj.position = {0.0f, 0.01f, 0.0f};
            float r = 0.85f;
            Vec3 a{0, 0, -r}, b{-r * 0.866f, 0, r * 0.5f}, c{r * 0.866f, 0, r * 0.5f};
            addTri(obj.vertices, obj.indices, a, b, c);
            break;
        }
        case PrimitiveType::Ring2D: {
            obj.position = {0.0f, 0.01f, 0.0f};
            int segs = 24; float rIn = 0.42f, rOut = 0.80f;
            for (int i = 0; i < segs; ++i) {
                float a0 = 2.0f * PI * i / segs, a1 = 2.0f * PI * (i + 1) / segs;
                Vec3 i0{rIn * std::cos(a0), 0, rIn * std::sin(a0)}, i1{rIn * std::cos(a1), 0, rIn * std::sin(a1)};
                Vec3 o0{rOut * std::cos(a0), 0, rOut * std::sin(a0)}, o1{rOut * std::cos(a1), 0, rOut * std::sin(a1)};
                addQuad(obj.vertices, obj.indices, o0, i0, i1, o1);
            }
            break;
        }
        case PrimitiveType::Star2D: {
            obj.position = {0.0f, 0.01f, 0.0f};
            int pts = 10; float rOut = 0.85f, rIn = 0.36f;
            for (int i = 0; i < pts; ++i) {
                float a0 = 2.0f * PI * i / pts - PI * 0.5f;
                float a1 = 2.0f * PI * (i + 1) / pts - PI * 0.5f;
                float r0 = (i % 2 == 0) ? rOut : rIn;
                float r1 = (i % 2 == 0) ? rIn : rOut;
                addTri(obj.vertices, obj.indices, {0, 0, 0}, {r1 * std::cos(a1), 0, r1 * std::sin(a1)}, {r0 * std::cos(a0), 0, r0 * std::sin(a0)});
            }
            break;
        }
        case PrimitiveType::Arch2D: {
            obj.position = {0.0f, 0.01f, 0.0f};
            int segs = 12; float rIn = 0.42f, rOut = 0.72f;
            // Two vertical legs
            addQuad(obj.vertices, obj.indices, {-rOut, 0, 0.55f}, {-rIn, 0, 0.55f}, {-rIn, 0, 0}, {-rOut, 0, 0});
            addQuad(obj.vertices, obj.indices, {rIn, 0, 0.55f}, {rOut, 0, 0.55f}, {rOut, 0, 0}, {rIn, 0, 0});
            for (int i = 0; i < segs; ++i) {
                float a0 = PI + PI * i / segs, a1 = PI + PI * (i + 1) / segs;
                Vec3 i0{rIn * std::cos(a0), 0, rIn * std::sin(a0)}, i1{rIn * std::cos(a1), 0, rIn * std::sin(a1)};
                Vec3 o0{rOut * std::cos(a0), 0, rOut * std::sin(a0)}, o1{rOut * std::cos(a1), 0, rOut * std::sin(a1)};
                addQuad(obj.vertices, obj.indices, o0, i0, i1, o1);
            }
            break;
        }
        case PrimitiveType::Hexagon2D: {
            obj.position = {0.0f, 0.01f, 0.0f};
            int segs = 6; float r = 0.80f;
            for (int i = 0; i < segs; ++i) {
                float a0 = 2.0f * PI * i / segs, a1 = 2.0f * PI * (i + 1) / segs;
                addTri(obj.vertices, obj.indices, {0, 0, 0}, {r * std::cos(a1), 0, r * std::sin(a1)}, {r * std::cos(a0), 0, r * std::sin(a0)});
            }
            break;
        }
        // --- LOW-POLY PROCEDURAL MODELS (100% original MIT-safe C++ meshes!) ---
        case PrimitiveType::ToyCar: {
            obj.position = {0.0f, 0.01f, 0.0f};
            // Lower body + hood + cabin + bumpers + 4 wheels
            addBox(obj.vertices, obj.indices, {0.0f, 0.34f, 0.0f}, {0.52f, 0.18f, 0.92f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.66f, -0.08f}, {0.44f, 0.17f, 0.46f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.24f, 0.95f}, {0.48f, 0.07f, 0.06f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.24f, -0.95f}, {0.48f, 0.07f, 0.06f});
            // 4 Wheels along X axis
            addCyl(obj.vertices, obj.indices, {-0.54f, 0.22f,  0.55f}, 0.22f, 0.22f, 0.14f, 12, 0);
            addCyl(obj.vertices, obj.indices, { 0.54f, 0.22f,  0.55f}, 0.22f, 0.22f, 0.14f, 12, 0);
            addCyl(obj.vertices, obj.indices, {-0.54f, 0.22f, -0.55f}, 0.22f, 0.22f, 0.14f, 12, 0);
            addCyl(obj.vertices, obj.indices, { 0.54f, 0.22f, -0.55f}, 0.22f, 0.22f, 0.14f, 12, 0);
            break;
        }
        case PrimitiveType::PineTree: {
            obj.position = {0.0f, 0.01f, 0.0f};
            // Trunk + 3 stacked pine layers
            addCyl(obj.vertices, obj.indices, {0, 0.28f, 0}, 0.14f, 0.12f, 0.56f, 8);
            addCyl(obj.vertices, obj.indices, {0, 0.72f, 0}, 0.66f, 0.08f, 0.62f, 8);
            addCyl(obj.vertices, obj.indices, {0, 1.12f, 0}, 0.52f, 0.06f, 0.56f, 8);
            addCyl(obj.vertices, obj.indices, {0, 1.50f, 0}, 0.36f, 0.0f,  0.52f, 8);
            break;
        }
        case PrimitiveType::CozyHouse: {
            obj.position = {0.0f, 0.01f, 0.0f};
            // Main walls + door + chimney
            addBox(obj.vertices, obj.indices, {0.0f, 0.45f, 0.0f}, {0.65f, 0.45f, 0.55f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.26f, 0.57f}, {0.16f, 0.26f, 0.04f});
            addBox(obj.vertices, obj.indices, {0.36f, 1.24f, -0.18f}, {0.11f, 0.26f, 0.11f});
            // Pitched triangular gable roof
            float rx = 0.76f, rz = 0.65f, y0 = 0.90f, yPeak = 1.48f;
            addQuad(obj.vertices, obj.indices, {-rx, y0, rz}, {rx, y0, rz}, {rx, yPeak, 0}, {-rx, yPeak, 0});
            addQuad(obj.vertices, obj.indices, {rx, y0, -rz}, {-rx, y0, -rz}, {-rx, yPeak, 0}, {rx, yPeak, 0});
            addTri(obj.vertices, obj.indices, {-rx, y0, -rz}, {-rx, y0, rz}, {-rx, yPeak, 0});
            addTri(obj.vertices, obj.indices, { rx, y0,  rz}, { rx, y0, -rz}, { rx, yPeak, 0});
            break;
        }
        case PrimitiveType::Rocket: {
            obj.position = {0.0f, 0.01f, 0.0f};
            // Nozzle + Fuselage + Nose Cone + 3 Tail Fins
            addCyl(obj.vertices, obj.indices, {0, 0.14f, 0}, 0.24f, 0.16f, 0.28f, 12);
            addCyl(obj.vertices, obj.indices, {0, 0.78f, 0}, 0.30f, 0.28f, 1.00f, 14);
            addCyl(obj.vertices, obj.indices, {0, 1.54f, 0}, 0.28f, 0.0f,  0.54f, 14);
            for (int f = 0; f < 3; ++f) {
                float a = 2.0f * PI * f / 3.0f;
                float c = std::cos(a), s = std::sin(a);
                Vec3 p0{c * 0.26f, 0.22f, s * 0.26f};
                Vec3 p1{c * 0.58f, 0.04f, s * 0.58f};
                Vec3 p2{c * 0.26f, 0.62f, s * 0.26f};
                Vec3 perp{-s * 0.035f, 0.0f, c * 0.035f};
                addTri(obj.vertices, obj.indices, p0 + perp, p1 + perp, p2 + perp);
                addTri(obj.vertices, obj.indices, p1 - perp, p0 - perp, p2 - perp);
                addQuad(obj.vertices, obj.indices, p0 - perp, p0 + perp, p1 + perp, p1 - perp);
                addQuad(obj.vertices, obj.indices, p1 - perp, p1 + perp, p2 + perp, p2 - perp);
            }
            break;
        }
        case PrimitiveType::Chair: {
            obj.position = {0.0f, 0.01f, 0.0f};
            // Seat + 4 legs + backrest + 2 armrests
            addBox(obj.vertices, obj.indices, {0.0f, 0.52f, 0.0f}, {0.42f, 0.055f, 0.42f});
            addBox(obj.vertices, obj.indices, {-0.35f, 0.25f,  0.35f}, {0.05f, 0.25f, 0.05f});
            addBox(obj.vertices, obj.indices, { 0.35f, 0.25f,  0.35f}, {0.05f, 0.25f, 0.05f});
            addBox(obj.vertices, obj.indices, {-0.35f, 0.25f, -0.35f}, {0.05f, 0.25f, 0.05f});
            addBox(obj.vertices, obj.indices, { 0.35f, 0.25f, -0.35f}, {0.05f, 0.25f, 0.05f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.96f, -0.37f}, {0.42f, 0.40f, 0.05f});
            addBox(obj.vertices, obj.indices, {-0.39f, 0.72f, 0.0f}, {0.045f, 0.045f, 0.38f});
            addBox(obj.vertices, obj.indices, { 0.39f, 0.72f, 0.0f}, {0.045f, 0.045f, 0.38f});
            break;
        }
        case PrimitiveType::LowPolyHuman: {
            obj.position = {0.0f, 0.01f, 0.0f};
            // Head + Neck + Torso + Pelvis + 2 Arms + 2 Legs + 2 Feet
            addBox(obj.vertices, obj.indices, {0.0f, 1.56f, 0.0f}, {0.16f, 0.17f, 0.16f}); // Head
            addBox(obj.vertices, obj.indices, {0.0f, 1.35f, 0.0f}, {0.07f, 0.06f, 0.07f}); // Neck
            addBox(obj.vertices, obj.indices, {0.0f, 1.06f, 0.0f}, {0.23f, 0.24f, 0.13f}); // Torso
            addBox(obj.vertices, obj.indices, {0.0f, 0.76f, 0.0f}, {0.19f, 0.08f, 0.12f}); // Pelvis
            // Left & Right Arms
            addBox(obj.vertices, obj.indices, {-0.33f, 1.02f, 0.0f}, {0.075f, 0.26f, 0.075f});
            addBox(obj.vertices, obj.indices, { 0.33f, 1.02f, 0.0f}, {0.075f, 0.26f, 0.075f});
            // Left & Right Legs + Feet
            addBox(obj.vertices, obj.indices, {-0.11f, 0.38f, 0.0f}, {0.08f, 0.32f, 0.085f});
            addBox(obj.vertices, obj.indices, { 0.11f, 0.38f, 0.0f}, {0.08f, 0.32f, 0.085f});
            addBox(obj.vertices, obj.indices, {-0.11f, 0.045f, 0.04f}, {0.085f, 0.045f, 0.13f});
            addBox(obj.vertices, obj.indices, { 0.11f, 0.045f, 0.04f}, {0.085f, 0.045f, 0.13f});
            break;
        }
        case PrimitiveType::CameraObj: {
            obj.objectType = 1;
            obj.position = {0.0f, 1.35f, 3.6f};
            obj.rotation = {-14.0f, 0.0f, 0.0f};
            obj.color = {0.36f, 0.42f, 0.52f};
            // Blender-style 3D Camera body + flared lens hood facing -Z + top orientation triangle
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.18f}, {0.26f, 0.18f, 0.22f});
            // Lens pyramid facing -Z
            Vec3 b0{-0.14f,-0.10f,-0.04f}, b1{0.14f,-0.10f,-0.04f}, b2{0.14f,0.10f,-0.04f}, b3{-0.14f,0.10f,-0.04f};
            Vec3 f0{-0.30f,-0.22f,-0.46f}, f1{0.30f,-0.22f,-0.46f}, f2{0.30f,0.22f,-0.46f}, f3{-0.30f,0.22f,-0.46f};
            addQuad(obj.vertices, obj.indices, b0, b1, f1, f0);
            addQuad(obj.vertices, obj.indices, b1, b2, f2, f1);
            addQuad(obj.vertices, obj.indices, b2, b3, f3, f2);
            addQuad(obj.vertices, obj.indices, b3, b0, f0, f3);
            addQuad(obj.vertices, obj.indices, f0, f1, f2, f3);
            // Top UP arrow triangle (Blender camera marker)
            Vec3 t0{-0.18f, 0.26f, -0.44f}, t1{0.18f, 0.26f, -0.44f}, t2{0.0f, 0.48f, -0.44f};
            Vec3 t0b{-0.18f, 0.26f, -0.38f}, t1b{0.18f, 0.26f, -0.38f}, t2b{0.0f, 0.48f, -0.38f};
            addTri(obj.vertices, obj.indices, t0, t1, t2);
            addTri(obj.vertices, obj.indices, t1b, t0b, t2b);
            addQuad(obj.vertices, obj.indices, t0, t0b, t2b, t2);
            addQuad(obj.vertices, obj.indices, t1, t2, t2b, t1b);
            addQuad(obj.vertices, obj.indices, t0b, t0, t1, t1b);
            break;
        }
        case PrimitiveType::LightObj: {
            obj.objectType = 2;
            obj.position = {2.4f, 3.2f, 2.6f};
            obj.color = {1.0f, 0.86f, 0.34f};
            // Glowing 3D octahedron + small base stem
            Vec3 top{0, 0.32f, 0}, bot{0, -0.32f, 0};
            Vec3 p0{0.26f, 0, 0}, p1{0, 0, 0.26f}, p2{-0.26f, 0, 0}, p3{0, 0, -0.26f};
            addTri(obj.vertices, obj.indices, p0, p1, top);
            addTri(obj.vertices, obj.indices, p1, p2, top);
            addTri(obj.vertices, obj.indices, p2, p3, top);
            addTri(obj.vertices, obj.indices, p3, p0, top);
            addTri(obj.vertices, obj.indices, p1, p0, bot);
            addTri(obj.vertices, obj.indices, p2, p1, bot);
            addTri(obj.vertices, obj.indices, p3, p2, bot);
            addTri(obj.vertices, obj.indices, p0, p3, bot);
            break;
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
    obj.vertices[i0] = {a2.x, a2.y, a2.z, n.x, n.y, n.z};
    obj.vertices[i1] = {b2.x, b2.y, b2.z, n.x, n.y, n.z};
    obj.vertices[i2] = {c2.x, c2.y, c2.z, n.x, n.y, n.z};
    obj.vertices[i3] = {d2.x, d2.y, d2.z, n.x, n.y, n.z};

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
        if (!obj.visible || obj.objectType != 0) continue;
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

// Full-fidelity Forge3D v2 project serializer (preserves every mesh, vertex, index, transform & color!)
std::string exportSceneToF3D(const std::vector<SceneObject>& objects) {
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(4);
    ss << "{\"format\":\"forge3d\",\"version\":2,\"objects\":[";
    for (size_t i = 0; i < objects.size(); ++i) {
        const auto& o = objects[i];
        ss << "{\"id\":" << o.id
           << ",\"type\":" << o.objectType
           << ",\"name\":\"" << o.name << "\""
           << ",\"visible\":" << (o.visible ? "true" : "false")
           << ",\"pos\":[" << o.position.x << "," << o.position.y << "," << o.position.z << "]"
           << ",\"rot\":[" << o.rotation.x << "," << o.rotation.y << "," << o.rotation.z << "]"
           << ",\"scale\":[" << o.scale.x << "," << o.scale.y << "," << o.scale.z << "]"
           << ",\"color\":[" << o.color.x << "," << o.color.y << "," << o.color.z << "]"
           << ",\"verts\":[";
        for (size_t vi = 0; vi < o.vertices.size(); ++vi) {
            const auto& v = o.vertices[vi];
            ss << v.x << "," << v.y << "," << v.z << (vi + 1 < o.vertices.size() ? "," : "");
        }
        ss << "],\"indices\":[";
        for (size_t ii = 0; ii < o.indices.size(); ++ii) {
            ss << o.indices[ii] << (ii + 1 < o.indices.size() ? "," : "");
        }
        ss << "]}" << (i + 1 < objects.size() ? "," : "");
    }
    ss << "]}";
    return ss.str();
}

// --- Wavefront .OBJ Importer (handles v, f v/vt/vn, quads/n-gons, negative indices) ---
bool importOBJMesh(const std::string& text, int id, const std::string& name, SceneObject& outObj) {
    std::vector<Vec3> positions;
    outObj = SceneObject();
    outObj.id = id;
    outObj.name = name.empty() ? "Imported_OBJ" : name;
    outObj.color = {0.74f, 0.77f, 0.82f};

    std::istringstream iss(text);
    std::string line;
    while (std::getline(iss, line)) {
        if (line.size() < 2) continue;
        if (line[0] == 'v' && std::isspace(static_cast<unsigned char>(line[1]))) {
            std::istringstream ls(line.substr(2));
            float x = 0, y = 0, z = 0;
            if (ls >> x >> y >> z) positions.push_back({x, y, z});
        } else if (line[0] == 'f' && std::isspace(static_cast<unsigned char>(line[1]))) {
            std::istringstream ls(line.substr(2));
            std::string tok;
            std::vector<int> faceIdx;
            while (ls >> tok) {
                size_t slash = tok.find('/');
                std::string numStr = (slash == std::string::npos) ? tok : tok.substr(0, slash);
                if (numStr.empty()) continue;
                int vi = std::atoi(numStr.c_str());
                if (vi < 0) vi = static_cast<int>(positions.size()) + vi;
                else vi -= 1;
                if (vi >= 0 && vi < static_cast<int>(positions.size())) faceIdx.push_back(vi);
            }
            if (faceIdx.size() >= 3) {
                for (size_t k = 1; k + 1 < faceIdx.size(); ++k) {
                    addTri(outObj.vertices, outObj.indices,
                           positions[faceIdx[0]], positions[faceIdx[k]], positions[faceIdx[k + 1]]);
                    if (outObj.indices.size() / 3 >= 45000) break;
                }
            }
        }
        if (outObj.indices.size() / 3 >= 45000) break;
    }

    if (outObj.indices.empty()) return false;
    normalizeImportedMesh(outObj);
    return true;
}

// --- .STL Importer (supports BOTH Binary STL and ASCII STL!) ---
bool importSTLMesh(const uint8_t* data, size_t size, int id, const std::string& name, SceneObject& outObj) {
    if (!data || size < 15) return false;
    outObj = SceneObject();
    outObj.id = id;
    outObj.name = name.empty() ? "Imported_STL" : name;
    outObj.color = {0.74f, 0.77f, 0.82f};

    bool isBinary = false;
    if (size >= 84) {
        uint32_t triCount = 0;
        std::memcpy(&triCount, data + 80, sizeof(uint32_t));
        if (84ULL + static_cast<uint64_t>(triCount) * 50ULL == static_cast<uint64_t>(size)) {
            isBinary = true;
        }
    }

    if (isBinary) {
        uint32_t triCount = 0;
        std::memcpy(&triCount, data + 80, sizeof(uint32_t));
        uint32_t maxTris = std::min<uint32_t>(triCount, 45000u);
        for (uint32_t i = 0; i < maxTris; ++i) {
            const uint8_t* ptr = data + 84 + static_cast<size_t>(i) * 50;
            float f[12];
            std::memcpy(f, ptr, 48);
            Vec3 a{f[3], f[4], f[5]}, b{f[6], f[7], f[8]}, c{f[9], f[10], f[11]};
            addTri(outObj.vertices, outObj.indices, a, b, c);
        }
    } else {
        std::string txt(reinterpret_cast<const char*>(data), size);
        std::istringstream iss(txt);
        std::string word;
        std::vector<Vec3> tri;
        while (iss >> word) {
            if (word == "vertex") {
                float x = 0, y = 0, z = 0;
                if (iss >> x >> y >> z) {
                    tri.push_back({x, y, z});
                    if (tri.size() == 3) {
                        addTri(outObj.vertices, outObj.indices, tri[0], tri[1], tri[2]);
                        tri.clear();
                        if (outObj.indices.size() / 3 >= 45000) break;
                    }
                }
            }
        }
    }

    if (outObj.indices.empty()) return false;
    normalizeImportedMesh(outObj);
    return true;
}

// --- Lightweight .F3D Native Project Loader ---
static bool parseFloatArray(const std::string& src, size_t startPos, std::vector<float>& out) {
    size_t lb = src.find('[', startPos);
    if (lb == std::string::npos) return false;
    size_t rb = src.find(']', lb + 1);
    if (rb == std::string::npos) return false;
    std::istringstream iss(src.substr(lb + 1, rb - lb - 1));
    std::string tok;
    while (std::getline(iss, tok, ',')) {
        if (!tok.empty()) out.push_back(std::strtof(tok.c_str(), nullptr));
    }
    return true;
}

static bool parseUintArray(const std::string& src, size_t startPos, std::vector<uint32_t>& out) {
    size_t lb = src.find('[', startPos);
    if (lb == std::string::npos) return false;
    size_t rb = src.find(']', lb + 1);
    if (rb == std::string::npos) return false;
    std::istringstream iss(src.substr(lb + 1, rb - lb - 1));
    std::string tok;
    while (std::getline(iss, tok, ',')) {
        if (!tok.empty()) out.push_back(static_cast<uint32_t>(std::strtoul(tok.c_str(), nullptr, 10)));
    }
    return true;
}

bool importSceneFromF3D(const std::string& jsonText, std::vector<SceneObject>& outObjects, int& outNextId) {
    size_t objsKey = jsonText.find("\"objects\"");
    if (objsKey == std::string::npos) return false;
    size_t pos = jsonText.find('[', objsKey);
    if (pos == std::string::npos) return false;

    outObjects.clear();
    int maxId = 0;

    while (true) {
        size_t objStart = jsonText.find('{', pos);
        if (objStart == std::string::npos) break;
        size_t objEnd = jsonText.find('}', objStart);
        if (objEnd == std::string::npos) break;
        std::string chunk = jsonText.substr(objStart, objEnd - objStart + 1);
        pos = objEnd + 1;

        SceneObject obj;
        // Parse id
        size_t pType = chunk.find("\"type\":");
        if (pType != std::string::npos) obj.objectType = std::atoi(chunk.c_str() + pType + 7);
        size_t pId = chunk.find("\"id\":");
        obj.id = (pId != std::string::npos) ? std::atoi(chunk.c_str() + pId + 5) : (maxId + 1);
        maxId = std::max(maxId, obj.id);

        // Parse name
        size_t pName = chunk.find("\"name\":\"");
        if (pName != std::string::npos) {
            size_t ns = pName + 8;
            size_t ne = chunk.find('"', ns);
            if (ne != std::string::npos) obj.name = chunk.substr(ns, ne - ns);
        }
        if (obj.name.empty()) obj.name = "Object." + std::to_string(obj.id);

        // Parse visible
        size_t pVis = chunk.find("\"visible\":");
        if (pVis != std::string::npos) obj.visible = (chunk.find("false", pVis) != pVis + 10);

        std::vector<float> tmp;
        size_t pPos = chunk.find("\"pos\":");
        if (pPos != std::string::npos && parseFloatArray(chunk, pPos, tmp) && tmp.size() >= 3) {
            obj.position = {tmp[0], tmp[1], tmp[2]};
        }
        tmp.clear();
        size_t pRot = chunk.find("\"rot\":");
        if (pRot != std::string::npos && parseFloatArray(chunk, pRot, tmp) && tmp.size() >= 3) {
            obj.rotation = {tmp[0], tmp[1], tmp[2]};
        }
        tmp.clear();
        size_t pScl = chunk.find("\"scale\":");
        if (pScl != std::string::npos && parseFloatArray(chunk, pScl, tmp) && tmp.size() >= 3) {
            obj.scale = {tmp[0], tmp[1], tmp[2]};
        }
        tmp.clear();
        size_t pCol = chunk.find("\"color\":");
        if (pCol != std::string::npos && parseFloatArray(chunk, pCol, tmp) && tmp.size() >= 3) {
            obj.color = {tmp[0], tmp[1], tmp[2]};
        }

        // Parse verts & indices (v2) or fallback to Cube for legacy v1
        std::vector<float> rawVerts;
        std::vector<uint32_t> rawIdx;
        size_t pVerts = chunk.find("\"verts\":");
        size_t pIdx = chunk.find("\"indices\":");
        if (pVerts != std::string::npos && pIdx != std::string::npos) {
            parseFloatArray(chunk, pVerts, rawVerts);
            parseUintArray(chunk, pIdx, rawIdx);
            for (size_t k = 0; k + 2 < rawVerts.size(); k += 3) {
                obj.vertices.push_back({rawVerts[k], rawVerts[k + 1], rawVerts[k + 2], 0, 1, 0});
            }
            obj.indices = std::move(rawIdx);
            recomputeFlatNormals(obj);
        } else {
            SceneObject fallback = createPrimitive(PrimitiveType::Cube, obj.id, obj.name);
            obj.vertices = std::move(fallback.vertices);
            obj.indices = std::move(fallback.indices);
        }

        if (!obj.vertices.empty()) outObjects.push_back(std::move(obj));
    }

    outNextId = maxId + 1;
    return !outObjects.empty();
}

} // namespace forge
