#include "Mesh.h"
#include <sstream>
#include <iomanip>
#include <cmath>
#include <array>
#include <map>
#include <tuple>
#include <unordered_map>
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

// Blender Z-Up Box (strictly outward CCW winding on all 6 faces; Top face is +Z first!)
static void addBox(std::vector<Vertex>& v, std::vector<uint32_t>& idx, Vec3 c, Vec3 half) {
    float x0 = c.x - half.x, x1 = c.x + half.x;
    float y0 = c.y - half.y, y1 = c.y + half.y;
    float z0 = c.z - half.z, z1 = c.z + half.z;
    addQuad(v, idx, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}); // Top (+Z)
    addQuad(v, idx, {x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}); // Bottom (-Z)
    addQuad(v, idx, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}); // Front (-Y)
    addQuad(v, idx, {x1, y1, z0}, {x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}); // Back (+Y)
    addQuad(v, idx, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}); // Right (+X)
    addQuad(v, idx, {x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}); // Left (-X)
}

// Strictly outward CCW cylinder/cone along axis (0=X, 1=Y, 2=Z [default Z-Up!])
static void addCyl(std::vector<Vertex>& v, std::vector<uint32_t>& idx,
                   Vec3 center, float rBot, float rTop, float h, int segs, int axis = 2) {
    float hh = h * 0.5f;
    auto mkPt = [&](float a, float r, float t) -> Vec3 {
        float ca = std::cos(a) * r, sa = std::sin(a) * r;
        if (axis == 0) return center + Vec3(t, ca, sa);      // X-axis: (Y,Z) CCW around +X
        if (axis == 1) return center + Vec3(sa, t, ca);      // Y-axis: (Z,X) CCW around +Y
        return center + Vec3(ca, sa, t);                     // Z-axis: (X,Y) CCW around +Z
    };
    Vec3 topC = (axis == 0) ? center + Vec3(hh, 0, 0) : (axis == 1 ? center + Vec3(0, hh, 0) : center + Vec3(0, 0, hh));
    Vec3 botC = (axis == 0) ? center - Vec3(hh, 0, 0) : (axis == 1 ? center - Vec3(0, hh, 0) : center - Vec3(0, 0, hh));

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

// Extruded thin-slab star/polygon in XY plane (Z-Up) with 0.02m real thickness (halfT = 0.01f)
// Guarantees scaling along Z visibly thickens 2D shapes cleanly with outward CCW normals!
static void addSlabFanZ(std::vector<Vertex>& v, std::vector<uint32_t>& idx,
                        const std::vector<Vec3>& ringXY, float halfT = 0.01f) {
    size_t n = ringXY.size();
    if (n < 3) return;
    Vec3 topC{0, 0,  halfT};
    Vec3 botC{0, 0, -halfT};
    for (size_t i = 0; i < n; ++i) {
        size_t j = (i + 1) % n;
        Vec3 t0{ringXY[i].x, ringXY[i].y,  halfT};
        Vec3 t1{ringXY[j].x, ringXY[j].y,  halfT};
        Vec3 b0{ringXY[i].x, ringXY[i].y, -halfT};
        Vec3 b1{ringXY[j].x, ringXY[j].y, -halfT};
        addTri(v, idx, topC, t0, t1);      // Top (+Z)
        addTri(v, idx, botC, b1, b0);      // Bottom (-Z)
        addQuad(v, idx, b0, b1, t1, t0);   // Outer side wall
    }
}

// Extruded thin-slab quad strip in XY plane (for Ring2D, Arch2D) with outward side walls
static void addSlabQuadZ(std::vector<Vertex>& v, std::vector<uint32_t>& idx,
                         Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float halfT = 0.01f,
                         bool cap01 = true, bool cap12 = true, bool cap23 = true, bool cap30 = true) {
    Vec3 t0{p0.x, p0.y,  halfT}, t1{p1.x, p1.y,  halfT}, t2{p2.x, p2.y,  halfT}, t3{p3.x, p3.y,  halfT};
    Vec3 b0{p0.x, p0.y, -halfT}, b1{p1.x, p1.y, -halfT}, b2{p2.x, p2.y, -halfT}, b3{p3.x, p3.y, -halfT};
    addQuad(v, idx, t0, t1, t2, t3); // Top (+Z)
    addQuad(v, idx, b3, b2, b1, b0); // Bottom (-Z)
    if (cap01) addQuad(v, idx, b0, b1, t1, t0);
    if (cap12) addQuad(v, idx, b1, b2, t2, t1);
    if (cap23) addQuad(v, idx, b2, b3, t3, t2);
    if (cap30) addQuad(v, idx, b3, b0, t0, t3);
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
        v.y = (v.y - center.y) * normScale;
        v.z = (v.z - mn.z) * normScale; // Rest bottom flush on Z=0 ground!
    }
    obj.position = {0.0f, 0.0f, 0.01f};
    recomputeFlatNormals(obj);
}

SceneObject createPrimitive(PrimitiveType type, int id, const std::string& name) {
    SceneObject obj;
    obj.id = id;
    obj.name = name;
    obj.position = {0.0f, 0.0f, 0.5f}; // Blender Z-Up default

    switch (type) {
        case PrimitiveType::Cube: {
            addBox(obj.vertices, obj.indices, {0, 0, 0}, {0.5f, 0.5f, 0.5f});
            break;
        }
        case PrimitiveType::Plane: {
            // Thin 0.02m slab on XY plane so scaling along Z thickens cleanly!
            obj.position = {0.0f, 0.0f, 0.01f};
            addBox(obj.vertices, obj.indices, {0, 0, 0}, {0.85f, 0.85f, 0.01f});
            break;
        }
        case PrimitiveType::Sphere: {
            int stacks = 14, slices = 20;
            float r = 0.55f;
            obj.position = {0.0f, 0.0f, r};
            for (int i = 0; i < stacks; ++i) {
                float phi0 = PI * float(i) / stacks;
                float phi1 = PI * float(i + 1) / stacks;
                for (int j = 0; j < slices; ++j) {
                    float th0 = 2.0f * PI * float(j) / slices;
                    float th1 = 2.0f * PI * float(j + 1) / slices;
                    // Z-Up spherical coordinates (poles on +Z and -Z)
                    auto pt = [&](float phi, float th) -> Vec3 {
                        return {r * std::sin(phi) * std::cos(th),
                                r * std::sin(phi) * std::sin(th),
                                r * std::cos(phi)};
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
            addCyl(obj.vertices, obj.indices, {0, 0, 0}, 0.5f, 0.5f, 1.0f, 20, 2);
            break;
        }
        case PrimitiveType::Cone: {
            obj.position = {0.0f, 0.0f, 0.55f};
            addCyl(obj.vertices, obj.indices, {0, 0, 0}, 0.55f, 0.0f, 1.1f, 20, 2);
            break;
        }
        case PrimitiveType::Torus: {
            int maj = 20, minSeg = 12;
            float R = 0.5f, r = 0.18f;
            obj.position = {0.0f, 0.0f, r};
            auto pt = [&](float u, float v) -> Vec3 {
                return {(R + r * std::cos(v)) * std::cos(u),
                        (R + r * std::cos(v)) * std::sin(u),
                        r * std::sin(v)};
            };
            for (int i = 0; i < maj; ++i) {
                float u0 = 2.0f * PI * i / maj, u1 = 2.0f * PI * (i + 1) / maj;
                for (int j = 0; j < minSeg; ++j) {
                    float v0 = 2.0f * PI * j / minSeg, v1 = 2.0f * PI * (j + 1) / minSeg;
                    // Outward CCW winding on Z-Up torus
                    addQuad(obj.vertices, obj.indices, pt(u0, v0), pt(u1, v0), pt(u1, v1), pt(u0, v1));
                }
            }
            break;
        }
        case PrimitiveType::Pyramid: {
            float h = 0.55f;
            obj.position = {0.0f, 0.0f, h};
            Vec3 apex{0, 0, h};
            Vec3 p0{-h, -h, -h}, p1{h, -h, -h}, p2{h, h, -h}, p3{-h, h, -h};
            addQuad(obj.vertices, obj.indices, p0, p3, p2, p1); // Bottom (-Z)
            addTri(obj.vertices, obj.indices, p0, p1, apex);    // Front (-Y)
            addTri(obj.vertices, obj.indices, p1, p2, apex);    // Right (+X)
            addTri(obj.vertices, obj.indices, p2, p3, apex);    // Back (+Y)
            addTri(obj.vertices, obj.indices, p3, p0, apex);    // Left (-X)
            break;
        }
        case PrimitiveType::Capsule: {
            float r = 0.36f, hh = 0.34f;
            obj.position = {0.0f, 0.0f, hh + r};
            int segs = 16, rings = 6;
            for (int i = 0; i < segs; ++i) {
                float a0 = 2.0f * PI * i / segs, a1 = 2.0f * PI * (i + 1) / segs;
                addQuad(obj.vertices, obj.indices,
                        {r * std::cos(a0), r * std::sin(a0), -hh},
                        {r * std::cos(a1), r * std::sin(a1), -hh},
                        {r * std::cos(a1), r * std::sin(a1),  hh},
                        {r * std::cos(a0), r * std::sin(a0),  hh});
                for (int k = 0; k < rings; ++k) {
                    float p0 = (PI * 0.5f) * k / rings, p1 = (PI * 0.5f) * (k + 1) / rings;
                    auto topPt = [&](float p, float a) -> Vec3 {
                        return {r * std::cos(p) * std::cos(a), r * std::cos(p) * std::sin(a), hh + r * std::sin(p)};
                    };
                    auto botPt = [&](float p, float a) -> Vec3 {
                        return {r * std::cos(p) * std::cos(a), r * std::cos(p) * std::sin(a), -hh - r * std::sin(p)};
                    };
                    addQuad(obj.vertices, obj.indices, topPt(p0, a0), topPt(p0, a1), topPt(p1, a1), topPt(p1, a0));
                    addQuad(obj.vertices, obj.indices, botPt(p0, a1), botPt(p0, a0), botPt(p1, a0), botPt(p1, a1));
                }
            }
            break;
        }
        // --- 2D SHAPES (0.02m Thin Slabs on XY plane, Z-Up — Scale Z thickens cleanly!) ---
        case PrimitiveType::Circle2D: {
            obj.position = {0.0f, 0.0f, 0.01f};
            int segs = 24; float r = 0.75f;
            std::vector<Vec3> ring;
            for (int i = 0; i < segs; ++i) {
                float a = 2.0f * PI * i / segs;
                ring.push_back({r * std::cos(a), r * std::sin(a), 0});
            }
            addSlabFanZ(obj.vertices, obj.indices, ring, 0.01f);
            break;
        }
        case PrimitiveType::Triangle2D: {
            obj.position = {0.0f, 0.0f, 0.01f};
            float r = 0.85f;
            // CCW in XY plane
            std::vector<Vec3> ring = {
                {0.0f, r, 0.0f},
                {-r * 0.866f, -r * 0.5f, 0.0f},
                { r * 0.866f, -r * 0.5f, 0.0f}
            };
            addSlabFanZ(obj.vertices, obj.indices, ring, 0.01f);
            break;
        }
        case PrimitiveType::Ring2D: {
            obj.position = {0.0f, 0.0f, 0.01f};
            int segs = 24; float rIn = 0.42f, rOut = 0.80f;
            for (int i = 0; i < segs; ++i) {
                float a0 = 2.0f * PI * i / segs, a1 = 2.0f * PI * (i + 1) / segs;
                Vec3 i0{rIn * std::cos(a0), rIn * std::sin(a0), 0};
                Vec3 i1{rIn * std::cos(a1), rIn * std::sin(a1), 0};
                Vec3 o0{rOut * std::cos(a0), rOut * std::sin(a0), 0};
                Vec3 o1{rOut * std::cos(a1), rOut * std::sin(a1), 0};
                // CCW quad: o0 -> o1 -> i1 -> i0; only outer (o0->o1) and inner (i1->i0) are exposed
                addSlabQuadZ(obj.vertices, obj.indices, o0, o1, i1, i0, 0.01f, true, false, true, false);
            }
            break;
        }
        case PrimitiveType::Star2D: {
            obj.position = {0.0f, 0.0f, 0.01f};
            int pts = 10; float rOut = 0.85f, rIn = 0.36f;
            std::vector<Vec3> ring;
            for (int i = 0; i < pts; ++i) {
                float a = 2.0f * PI * i / pts + PI * 0.5f;
                float r = (i % 2 == 0) ? rOut : rIn;
                ring.push_back({r * std::cos(a), r * std::sin(a), 0});
            }
            addSlabFanZ(obj.vertices, obj.indices, ring, 0.01f);
            break;
        }
        case PrimitiveType::Arch2D: {
            obj.position = {0.0f, 0.0f, 0.01f};
            int segs = 12; float rIn = 0.42f, rOut = 0.72f;
            // Left & right legs in XY plane
            addSlabQuadZ(obj.vertices, obj.indices, {-rOut, -0.55f, 0}, {-rIn, -0.55f, 0}, {-rIn, 0, 0}, {-rOut, 0, 0}, 0.01f, true, true, false, true);
            addSlabQuadZ(obj.vertices, obj.indices, { rIn, -0.55f, 0}, { rOut, -0.55f, 0}, { rOut, 0, 0}, { rIn, 0, 0}, 0.01f, true, true, false, true);
            for (int i = 0; i < segs; ++i) {
                float a0 = PI * i / segs, a1 = PI * (i + 1) / segs;
                Vec3 i0{rIn * std::cos(a0), rIn * std::sin(a0), 0};
                Vec3 i1{rIn * std::cos(a1), rIn * std::sin(a1), 0};
                Vec3 o0{rOut * std::cos(a0), rOut * std::sin(a0), 0};
                Vec3 o1{rOut * std::cos(a1), rOut * std::sin(a1), 0};
                addSlabQuadZ(obj.vertices, obj.indices, o0, o1, i1, i0, 0.01f, true, false, true, false);
            }
            break;
        }
        case PrimitiveType::Hexagon2D: {
            obj.position = {0.0f, 0.0f, 0.01f};
            int segs = 6; float r = 0.80f;
            std::vector<Vec3> ring;
            for (int i = 0; i < segs; ++i) {
                float a = 2.0f * PI * i / segs;
                ring.push_back({r * std::cos(a), r * std::sin(a), 0});
            }
            addSlabFanZ(obj.vertices, obj.indices, ring, 0.01f);
            break;
        }
        // --- LOW-POLY PROCEDURAL MODELS (100% Blender Z-Up, Strictly Outward Normals!) ---
        case PrimitiveType::ToyCar: {
            // Phase 1.10: Sleek Aerodynamic Low-Poly Sports Car (Z-Up, forward = +Y)
            obj.position = {0.0f, 0.0f, 0.0f};
            obj.color = {0.82f, 0.28f, 0.24f};
            obj.roughness = 0.26f;
            obj.metallic = 0.35f;
            // Lower aerodynamic chassis + side skirts
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.28f}, {0.56f, 1.04f, 0.14f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.16f, 0.44f}, {0.52f, 0.86f, 0.08f});
            // Sculpted sloped hood (+Y front)
            addQuad(obj.vertices, obj.indices, {-0.50f, 0.34f, 0.52f}, { 0.50f, 0.34f, 0.52f}, { 0.46f, 1.02f, 0.40f}, {-0.46f, 1.02f, 0.40f});
            // Sloped windshield + roof cabin + fastback rear window
            addBox(obj.vertices, obj.indices, {0.0f, -0.14f, 0.68f}, {0.42f, 0.36f, 0.15f});
            addQuad(obj.vertices, obj.indices, {-0.46f, 0.36f, 0.52f}, { 0.46f, 0.36f, 0.52f}, { 0.42f, 0.22f, 0.83f}, {-0.42f, 0.22f, 0.83f});
            addQuad(obj.vertices, obj.indices, { 0.46f,-0.88f, 0.52f}, {-0.46f,-0.88f, 0.52f}, {-0.42f,-0.50f, 0.83f}, { 0.42f,-0.50f, 0.83f});
            // Front splitter, rear diffuser & twin headlights
            addBox(obj.vertices, obj.indices, {0.0f,  1.06f, 0.20f}, {0.54f, 0.06f, 0.06f});
            addBox(obj.vertices, obj.indices, {0.0f, -1.06f, 0.22f}, {0.54f, 0.06f, 0.08f});
            addBox(obj.vertices, obj.indices, {-0.34f, 1.04f, 0.36f}, {0.11f, 0.04f, 0.04f});
            addBox(obj.vertices, obj.indices, { 0.34f, 1.04f, 0.36f}, {0.11f, 0.04f, 0.04f});
            // Rear Sports Wing Spoiler + Struts
            addBox(obj.vertices, obj.indices, {-0.32f, -0.94f, 0.60f}, {0.03f, 0.05f, 0.12f});
            addBox(obj.vertices, obj.indices, { 0.32f, -0.94f, 0.60f}, {0.03f, 0.05f, 0.12f});
            addBox(obj.vertices, obj.indices, { 0.00f, -0.97f, 0.72f}, {0.52f, 0.10f, 0.025f});
            // 4 Detailed Wheels + Inner Rims along X axis
            const float wx[2] = {-0.58f, 0.58f};
            const float wy[2] = { 0.62f,-0.62f};
            for (int ix = 0; ix < 2; ++ix) {
                for (int iy = 0; iy < 2; ++iy) {
                    addCyl(obj.vertices, obj.indices, {wx[ix], wy[iy], 0.23f}, 0.23f, 0.23f, 0.16f, 16, 0);
                    addCyl(obj.vertices, obj.indices, {wx[ix] * 1.05f, wy[iy], 0.23f}, 0.13f, 0.13f, 0.06f, 12, 0);
                }
            }
            break;
        }
        case PrimitiveType::PineTree: {
            obj.position = {0.0f, 0.0f, 0.0f};
            addCyl(obj.vertices, obj.indices, {0, 0, 0.28f}, 0.14f, 0.12f, 0.56f, 10, 2);
            addCyl(obj.vertices, obj.indices, {0, 0, 0.72f}, 0.66f, 0.08f, 0.62f, 10, 2);
            addCyl(obj.vertices, obj.indices, {0, 0, 1.12f}, 0.52f, 0.06f, 0.56f, 10, 2);
            addCyl(obj.vertices, obj.indices, {0, 0, 1.50f}, 0.36f, 0.0f,  0.52f, 10, 2);
            break;
        }
        case PrimitiveType::CozyHouse: {
            // Phase 1.10: Modern Suburban Low-Poly House (Z-Up)
            obj.position = {0.0f, 0.0f, 0.0f};
            obj.color = {0.82f, 0.76f, 0.68f};
            // Stone foundation plinth + main body + side wing
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.07f}, {0.84f, 0.66f, 0.07f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.56f}, {0.78f, 0.60f, 0.44f});
            // Front porch overhang, pillars & entry steps
            addBox(obj.vertices, obj.indices, {0.0f, -0.74f, 0.04f}, {0.32f, 0.16f, 0.04f});
            addBox(obj.vertices, obj.indices, {0.0f, -0.74f, 0.62f}, {0.34f, 0.18f, 0.035f});
            addBox(obj.vertices, obj.indices, {-0.28f, -0.84f, 0.34f}, {0.035f, 0.035f, 0.28f});
            addBox(obj.vertices, obj.indices, { 0.28f, -0.84f, 0.34f}, {0.035f, 0.035f, 0.28f});
            // Recessed Front Door + Framed Front & Side Windows
            addBox(obj.vertices, obj.indices, { 0.00f, -0.61f, 0.36f}, {0.15f, 0.03f, 0.26f});
            addBox(obj.vertices, obj.indices, {-0.48f, -0.61f, 0.56f}, {0.14f, 0.03f, 0.14f});
            addBox(obj.vertices, obj.indices, { 0.48f, -0.61f, 0.56f}, {0.14f, 0.03f, 0.14f});
            addBox(obj.vertices, obj.indices, { 0.79f,  0.00f, 0.56f}, {0.03f, 0.18f, 0.14f});
            addBox(obj.vertices, obj.indices, {-0.79f,  0.00f, 0.56f}, {0.03f, 0.18f, 0.14f});
            // Brick Chimney with Cap
            addBox(obj.vertices, obj.indices, {0.42f, 0.20f, 1.36f}, {0.11f, 0.11f, 0.30f});
            addBox(obj.vertices, obj.indices, {0.42f, 0.20f, 1.67f}, {0.14f, 0.14f, 0.03f});
            // Thick Overhanging Pitched Gable Roof (Z-Up)
            float rx = 0.90f, ry = 0.74f, z0 = 0.98f, zPeak = 1.62f;
            addQuad(obj.vertices, obj.indices, {-rx, -ry, z0}, { rx, -ry, z0}, { rx, 0, zPeak}, {-rx, 0, zPeak});
            addQuad(obj.vertices, obj.indices, { rx,  ry, z0}, {-rx,  ry, z0}, {-rx, 0, zPeak}, { rx, 0, zPeak});
            addTri(obj.vertices, obj.indices, {-rx,  ry, z0}, {-rx, -ry, z0}, {-rx, 0, zPeak});
            addTri(obj.vertices, obj.indices, { rx, -ry, z0}, { rx,  ry, z0}, { rx, 0, zPeak});
            addQuad(obj.vertices, obj.indices, {-rx,  ry, z0}, { rx,  ry, z0}, { rx, -ry, z0}, {-rx, -ry, z0});
            break;
        }
        case PrimitiveType::Rocket: {
            obj.position = {0.0f, 0.0f, 0.0f};
            // Nozzle + Fuselage + Nose Cone (strictly outward CCW along +Z!)
            addCyl(obj.vertices, obj.indices, {0, 0, 0.14f}, 0.24f, 0.16f, 0.28f, 14, 2);
            addCyl(obj.vertices, obj.indices, {0, 0, 0.78f}, 0.30f, 0.28f, 1.00f, 16, 2);
            addCyl(obj.vertices, obj.indices, {0, 0, 1.54f}, 0.28f, 0.0f,  0.54f, 16, 2);
            // 3 Tail Fins with strictly outward normals
            for (int f = 0; f < 3; ++f) {
                float a = 2.0f * PI * f / 3.0f;
                float c = std::cos(a), s = std::sin(a);
                Vec3 p0{c * 0.26f, s * 0.26f, 0.22f};
                Vec3 p1{c * 0.58f, s * 0.58f, 0.04f};
                Vec3 p2{c * 0.26f, s * 0.26f, 0.62f};
                Vec3 perp{-s * 0.035f, c * 0.035f, 0.0f};
                // +perp face (outward normal = +perp)
                addTri(obj.vertices, obj.indices, p0 + perp, p2 + perp, p1 + perp);
                // -perp face (outward normal = -perp)
                addTri(obj.vertices, obj.indices, p0 - perp, p1 - perp, p2 - perp);
                // Outer & bottom edges
                addQuad(obj.vertices, obj.indices, p0 + perp, p1 + perp, p1 - perp, p0 - perp);
                addQuad(obj.vertices, obj.indices, p1 + perp, p2 + perp, p2 - perp, p1 - perp);
            }
            break;
        }
        case PrimitiveType::Chair: {
            obj.position = {0.0f, 0.0f, 0.0f};
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.52f}, {0.42f, 0.42f, 0.055f});
            addBox(obj.vertices, obj.indices, {-0.35f, -0.35f, 0.25f}, {0.05f, 0.05f, 0.25f});
            addBox(obj.vertices, obj.indices, { 0.35f, -0.35f, 0.25f}, {0.05f, 0.05f, 0.25f});
            addBox(obj.vertices, obj.indices, {-0.35f,  0.35f, 0.25f}, {0.05f, 0.05f, 0.25f});
            addBox(obj.vertices, obj.indices, { 0.35f,  0.35f, 0.25f}, {0.05f, 0.05f, 0.25f});
            addBox(obj.vertices, obj.indices, {0.0f, 0.37f, 0.96f}, {0.42f, 0.05f, 0.40f});
            addBox(obj.vertices, obj.indices, {-0.39f, 0.0f, 0.72f}, {0.045f, 0.38f, 0.045f});
            addBox(obj.vertices, obj.indices, { 0.39f, 0.0f, 0.72f}, {0.045f, 0.38f, 0.045f});
            break;
        }
        case PrimitiveType::LowPolyHuman: {
            // Phase 1.10: Articulated Sci-Fi Humanoid Robot (Full Body + Joints + 5 Individual Fingers!)
            obj.position = {0.0f, 0.0f, 0.0f};
            obj.color = {0.82f, 0.85f, 0.90f};
            obj.roughness = 0.28f;
            obj.metallic = 0.55f;

            // Sculpted Helmet Head + Visor + Side Ear Pods + Neck Piston
            addCyl(obj.vertices, obj.indices, {0.0f, 0.0f, 1.66f}, 0.115f, 0.105f, 0.20f, 12, 2);
            addCyl(obj.vertices, obj.indices, {0.0f, 0.0f, 1.78f}, 0.105f, 0.04f,  0.06f, 12, 2);
            addBox(obj.vertices, obj.indices, {0.0f, -0.095f, 1.67f}, {0.085f, 0.035f, 0.045f}); // Visor
            addCyl(obj.vertices, obj.indices, {-0.12f, 0.0f, 1.66f}, 0.032f, 0.032f, 0.03f, 8, 0);
            addCyl(obj.vertices, obj.indices, { 0.12f, 0.0f, 1.66f}, 0.032f, 0.032f, 0.03f, 8, 0);
            addCyl(obj.vertices, obj.indices, {0.0f, 0.0f, 1.50f}, 0.055f, 0.050f, 0.12f, 10, 2); // Neck

            // Armored Chest Plate + Core Emblem + Tapered Waist + Pelvis
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 1.28f}, {0.22f, 0.135f, 0.17f}); // Upper chest
            addCyl(obj.vertices, obj.indices, {0.0f, -0.135f, 1.30f}, 0.055f, 0.045f, 0.03f, 10, 1); // Chest Core
            addCyl(obj.vertices, obj.indices, {0.0f, 0.0f, 1.03f}, 0.13f, 0.16f, 0.18f, 10, 2); // Abs/Waist
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.87f}, {0.18f, 0.11f, 0.08f}); // Pelvis

            // Left & Right Articulated Arms + Shoulder/Elbow/Wrist Joints + Palms + 5 Individual Fingers!
            for (int side = -1; side <= 1; side += 2) {
                float s = static_cast<float>(side);
                // Shoulder Ball Joint + Pauldron Armor
                addCyl(obj.vertices, obj.indices, {s * 0.28f, 0.0f, 1.37f}, 0.075f, 0.075f, 0.09f, 10, 0);
                // Upper Arm (slightly angled outward in A-pose for clean rigging!)
                addCyl(obj.vertices, obj.indices, {s * 0.34f, 0.0f, 1.19f}, 0.055f, 0.062f, 0.26f, 10, 2);
                // Elbow Joint
                addCyl(obj.vertices, obj.indices, {s * 0.36f, 0.0f, 1.04f}, 0.050f, 0.050f, 0.07f, 10, 0);
                // Forearm Armor
                addCyl(obj.vertices, obj.indices, {s * 0.38f, 0.0f, 0.89f}, 0.044f, 0.054f, 0.24f, 10, 2);
                // Wrist Joint + Palm
                addBox(obj.vertices, obj.indices, {s * 0.39f, 0.0f, 0.72f}, {0.028f, 0.055f, 0.055f});
                // 4 Individual Articulated Fingers (Index, Middle, Ring, Pinky)
                const float fy[4] = {-0.038f, -0.013f, 0.013f, 0.038f};
                const float fl[4] = { 0.068f,  0.076f, 0.070f, 0.056f};
                for (int f = 0; f < 4; ++f) {
                    addBox(obj.vertices, obj.indices, {s * 0.39f, fy[f], 0.665f - fl[f] * 0.45f}, {0.011f, 0.010f, fl[f] * 0.5f});
                }
                // Opposable Thumb (angled slightly forward & inward)
                addBox(obj.vertices, obj.indices, {s * 0.37f, -0.065f, 0.705f}, {0.012f, 0.022f, 0.014f});
                addBox(obj.vertices, obj.indices, {s * 0.365f, -0.082f, 0.680f}, {0.011f, 0.012f, 0.022f});

                // Hip Joint + Thigh + Knee Joint + Calf + Ankle + Armored Boot
                addCyl(obj.vertices, obj.indices, {s * 0.115f, 0.0f, 0.80f}, 0.068f, 0.068f, 0.08f, 10, 0);
                addCyl(obj.vertices, obj.indices, {s * 0.120f, 0.0f, 0.60f}, 0.064f, 0.080f, 0.34f, 10, 2);
                addCyl(obj.vertices, obj.indices, {s * 0.120f, 0.0f, 0.42f}, 0.058f, 0.058f, 0.07f, 10, 0);
                addCyl(obj.vertices, obj.indices, {s * 0.120f, 0.0f, 0.24f}, 0.052f, 0.066f, 0.32f, 10, 2);
                addBox(obj.vertices, obj.indices, {s * 0.120f, -0.035f, 0.045f}, {0.068f, 0.130f, 0.045f});
            }
            break;
        }
        case PrimitiveType::CameraObj: {
            obj.objectType = 1;
            obj.position = {0.0f, -3.8f, 1.55f};
            obj.rotation = {wrapAngle360(-16.0f), 0.0f, 0.0f}; // Tilts +Y forward slightly down toward origin
            obj.color = {0.75f, 0.78f, 0.85f};
            obj.cameraFov = 48.0f;
            // Minimal proxy box for bounds (actual viewport draw uses crisp Blender Wireframe Pyramid Frustum!)
            addBox(obj.vertices, obj.indices, {0, 0, 0}, {0.2f, 0.2f, 0.2f});
            break;
        }
        case PrimitiveType::LightObj: {
            obj.objectType = 2;
            obj.position = {2.2f, -2.0f, 2.8f};
            obj.rotation = {0.0f, 0.0f, 0.0f};
            obj.color = {1.0f, 0.92f, 0.62f};
            obj.lightType = 0; // Phase 1.10: Default Point Light (clean Blender dot + rings, NO annoying cone!)
            obj.lightIntensity = 1.4f;
            addBox(obj.vertices, obj.indices, {0, 0, 0}, {0.16f, 0.16f, 0.16f});
            break;
        }
        case PrimitiveType::GraphSheet: {
            obj.objectType = 4;
            obj.position = {0.0f, 0.0f, 0.02f};
            obj.rotation = {0.0f, 0.0f, 0.0f};
            obj.scale = {1.0f, 1.0f, 1.0f};
            obj.color = {0.22f, 0.68f, 0.96f};
            obj.planeHalfW = 1.25f;
            obj.planeHalfH = 1.25f;
            obj.alpha = 0.25f;
            obj.tracePoints.clear();
            obj.traceClosed = false;
            break;
        }
    }
    return obj;
}

SceneObject createImagePlane(int id, const std::string& name, int imgW, int imgH, const std::vector<uint8_t>& rgba) {
    SceneObject obj;
    obj.id = id;
    obj.objectType = 3; // 3D Ground Reference Image Plane
    obj.name = name;
    obj.position = {0.0f, 0.0f, 0.015f}; // Lies cleanly on 3D XY Ground Grid
    obj.rotation = {0.0f, 0.0f, 0.0f};
    obj.scale = {1.0f, 1.0f, 1.0f};
    obj.color = {1.0f, 1.0f, 1.0f};
    obj.alpha = 0.96f;
    obj.textureWidth = imgW;
    obj.textureHeight = imgH;
    obj.textureRgba = rgba;

    float aspect = (imgH > 0) ? (static_cast<float>(imgW) / static_cast<float>(imgH)) : 1.0f;
    aspect = std::clamp(aspect, 0.35f, 3.0f);
    float halfH = 1.15f;
    float halfW = halfH * aspect;
    obj.planeHalfW = halfW;
    obj.planeHalfH = halfH;

    // Double-sided thin 0.01m slab in XY plane so rotation upright (Rx=90) is visible from both front & back!
    addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.0f}, {halfW, halfH, 0.005f});
    recomputeFlatNormals(obj);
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

void recomputeSmoothNormals(SceneObject& obj) {
    if (obj.vertices.empty() || obj.indices.size() < 3) return;
    std::map<std::tuple<int, int, int>, Vec3> accum;
    auto qkey = [](float x, float y, float z) -> std::tuple<int, int, int> {
        return {static_cast<int>(std::round(x * 1000.0f)),
                static_cast<int>(std::round(y * 1000.0f)),
                static_cast<int>(std::round(z * 1000.0f))};
    };
    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        const auto& va = obj.vertices[obj.indices[i]];
        const auto& vb = obj.vertices[obj.indices[i + 1]];
        const auto& vc = obj.vertices[obj.indices[i + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        Vec3 fn = cross(b - a, c - a);
        if (fn.length() < 1e-7f) continue;
        fn = fn.normalized();
        accum[qkey(va.x, va.y, va.z)] += fn;
        accum[qkey(vb.x, vb.y, vb.z)] += fn;
        accum[qkey(vc.x, vc.y, vc.z)] += fn;
    }
    for (auto& v : obj.vertices) {
        auto it = accum.find(qkey(v.x, v.y, v.z));
        Vec3 n = (it != accum.end() && it->second.length() > 1e-5f) ? it->second.normalized() : Vec3{0.0f, 0.0f, 1.0f};
        v.nx = n.x; v.ny = n.y; v.nz = n.z;
    }
}

std::vector<size_t> collectSelectedFaceTriangles(const SceneObject& obj) {
    std::vector<size_t> capTris;
    size_t numTris = obj.indices.size() / 3;
    if (numTris == 0) return capTris;

    if (obj.selectedFace >= 0 && static_cast<size_t>(obj.selectedFace) < numTris) {
        size_t seed = static_cast<size_t>(obj.selectedFace) * 3;
        const auto& sa = obj.vertices[obj.indices[seed]];
        const auto& sb = obj.vertices[obj.indices[seed + 1]];
        const auto& sc = obj.vertices[obj.indices[seed + 2]];
        Vec3 a0{sa.x, sa.y, sa.z}, b0{sb.x, sb.y, sb.z}, c0{sc.x, sc.y, sc.z};
        Vec3 seedN = cross(b0 - a0, c0 - a0).normalized();
        float seedD = dot(seedN, a0);
        for (size_t t = 0; t + 2 < obj.indices.size(); t += 3) {
            const auto& va = obj.vertices[obj.indices[t]];
            const auto& vb = obj.vertices[obj.indices[t + 1]];
            const auto& vc = obj.vertices[obj.indices[t + 2]];
            Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
            Vec3 n = cross(b - a, c - a).normalized();
            Vec3 ctr = (a + b + c) * (1.0f / 3.0f);
            if (dot(n, seedN) > 0.92f && std::abs(dot(seedN, ctr) - seedD) < 0.035f) {
                capTris.push_back(t);
            }
        }
        if (!capTris.empty()) return capTris;
    }

    float maxZ = -1e9f;
    for (const auto& v : obj.vertices) maxZ = std::max(maxZ, v.z);
    size_t bestTri = 0;
    float bestScore = -1e9f;
    for (size_t t = 0; t + 2 < obj.indices.size(); t += 3) {
        const auto& va = obj.vertices[obj.indices[t]];
        const auto& vb = obj.vertices[obj.indices[t + 1]];
        const auto& vc = obj.vertices[obj.indices[t + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        Vec3 n = cross(b - a, c - a).normalized();
        float cz = (a.z + b.z + c.z) / 3.0f;
        float score = cz + n.z * 0.5f;
        if (score > bestScore) { bestScore = score; bestTri = t; }
        if (n.z > 0.60f && cz >= maxZ - 0.08f) {
            capTris.push_back(t);
        }
    }
    if (capTris.empty()) capTris.push_back(bestTri);
    return capTris;
}

void extrudeTopFace(SceneObject& obj, float distance) {
    if (obj.indices.size() < 3 || std::abs(distance) < 1e-4f) return;
    if (obj.indices.size() / 3 > 11000) return;

    std::vector<size_t> capTris = collectSelectedFaceTriangles(obj);
    if (capTris.empty()) return;

    auto qkey = [](const Vec3& p) -> std::tuple<int,int,int> {
        return {static_cast<int>(std::round(p.x * 1000.0f)),
                static_cast<int>(std::round(p.y * 1000.0f)),
                static_cast<int>(std::round(p.z * 1000.0f))};
    };
    struct EdgeRec { Vec3 a, b; int count; };
    std::vector<EdgeRec> edges;
    auto addEdge = [&](const Vec3& p0, const Vec3& p1) {
        auto k0 = qkey(p0), k1 = qkey(p1);
        for (auto& e : edges) {
            if ((qkey(e.a) == k0 && qkey(e.b) == k1) || (qkey(e.a) == k1 && qkey(e.b) == k0)) {
                e.count++;
                return;
            }
        }
        edges.push_back({p0, p1, 1});
    };

    Vec3 avgN{0, 0, 0};
    for (size_t t : capTris) {
        const auto& va = obj.vertices[obj.indices[t]];
        const auto& vb = obj.vertices[obj.indices[t + 1]];
        const auto& vc = obj.vertices[obj.indices[t + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        avgN = avgN + cross(b - a, c - a).normalized();
        addEdge(a, b); addEdge(b, c); addEdge(c, a);
    }
    avgN = avgN.normalized();
    if (avgN.length() < 0.1f) avgN = {0, 0, 1};
    Vec3 delta = avgN * distance;

    for (size_t t : capTris) {
        for (int k = 0; k < 3; ++k) {
            uint32_t idx = obj.indices[t + k];
            Vertex v = obj.vertices[idx];
            v.x += delta.x; v.y += delta.y; v.z += delta.z;
            uint32_t newIdx = static_cast<uint32_t>(obj.vertices.size());
            obj.vertices.push_back(v);
            obj.indices[t + k] = newIdx;
        }
    }
    for (const auto& e : edges) {
        if (e.count == 1) {
            addQuad(obj.vertices, obj.indices, e.a, e.b, e.b + delta, e.a + delta);
        }
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
}

void insetTopFace(SceneObject& obj, float factor) {
    if (obj.indices.size() < 3) return;
    if (obj.indices.size() / 3 > 11000) return;
    factor = std::clamp(factor, 0.08f, 0.75f);

    std::vector<size_t> capTris = collectSelectedFaceTriangles(obj);
    if (capTris.empty()) return;

    Vec3 center{0, 0, 0};
    int cnt = 0;
    auto qkey = [](const Vec3& p) -> std::tuple<int,int,int> {
        return {static_cast<int>(std::round(p.x * 1000.0f)),
                static_cast<int>(std::round(p.y * 1000.0f)),
                static_cast<int>(std::round(p.z * 1000.0f))};
    };
    struct EdgeRec { Vec3 a, b; int count; };
    std::vector<EdgeRec> edges;
    auto addEdge = [&](const Vec3& p0, const Vec3& p1) {
        auto k0 = qkey(p0), k1 = qkey(p1);
        for (auto& e : edges) {
            if ((qkey(e.a) == k0 && qkey(e.b) == k1) || (qkey(e.a) == k1 && qkey(e.b) == k0)) {
                e.count++;
                return;
            }
        }
        edges.push_back({p0, p1, 1});
    };

    for (size_t t : capTris) {
        const auto& va = obj.vertices[obj.indices[t]];
        const auto& vb = obj.vertices[obj.indices[t + 1]];
        const auto& vc = obj.vertices[obj.indices[t + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        center = center + a + b + c;
        cnt += 3;
        addEdge(a, b); addEdge(b, c); addEdge(c, a);
    }
    if (cnt == 0) return;
    center = center * (1.0f / float(cnt));
    auto lerpPt = [&](const Vec3& p) { return p + (center - p) * factor; };

    for (size_t t : capTris) {
        for (int k = 0; k < 3; ++k) {
            uint32_t idx = obj.indices[t + k];
            Vertex v = obj.vertices[idx];
            Vec3 np = lerpPt({v.x, v.y, v.z});
            v.x = np.x; v.y = np.y; v.z = np.z;
            uint32_t newIdx = static_cast<uint32_t>(obj.vertices.size());
            obj.vertices.push_back(v);
            obj.indices[t + k] = newIdx;
        }
    }
    for (const auto& e : edges) {
        if (e.count == 1) {
            addQuad(obj.vertices, obj.indices, e.a, e.b, lerpPt(e.b), lerpPt(e.a));
        }
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
}

bool deleteSelectedFace(SceneObject& obj) {
    size_t totalTris = obj.indices.size() / 3;
    if (totalTris <= 4) return false;
    std::vector<size_t> capTris = collectSelectedFaceTriangles(obj);
    if (capTris.empty() || totalTris - capTris.size() < 4) return false;

    std::vector<bool> removeMask(totalTris, false);
    for (size_t t : capTris) removeMask[t / 3] = true;

    std::vector<uint32_t> nextI;
    nextI.reserve(obj.indices.size());
    for (size_t tri = 0; tri < totalTris; ++tri) {
        if (!removeMask[tri]) {
            nextI.push_back(obj.indices[tri * 3]);
            nextI.push_back(obj.indices[tri * 3 + 1]);
            nextI.push_back(obj.indices[tri * 3 + 2]);
        }
    }
    if (nextI.size() < 12) return false;
    obj.indices = std::move(nextI);
    obj.selectedFace = -1;
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

bool triangulateMesh(SceneObject& obj, int maxTris) {
    size_t curTris = obj.indices.size() / 3;
    if (curTris == 0 || static_cast<int>(curTris * 3) > maxTris) return false;
    std::vector<Vertex> newV;
    std::vector<uint32_t> newI;
    newV.reserve(curTris * 9);
    newI.reserve(curTris * 9);
    for (size_t t = 0; t + 2 < obj.indices.size(); t += 3) {
        const auto& va = obj.vertices[obj.indices[t]];
        const auto& vb = obj.vertices[obj.indices[t + 1]];
        const auto& vc = obj.vertices[obj.indices[t + 2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        Vec3 ctr = (a + b + c) * (1.0f / 3.0f);
        addTri(newV, newI, a, b, ctr);
        addTri(newV, newI, b, c, ctr);
        addTri(newV, newI, c, a, ctr);
    }
    obj.vertices = std::move(newV);
    obj.indices = std::move(newI);
    obj.selectedFace = -1;
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

bool joinMeshes(const std::vector<const SceneObject*>& sources, int newId, const std::string& name, SceneObject& outObj, int maxTris) {
    if (sources.size() < 2) return false;
    size_t totalTris = 0;
    for (const auto* s : sources) {
        if (!s || s->objectType != 0 || s->indices.empty()) continue;
        totalTris += s->indices.size() / 3;
    }
    if (totalTris < 4 || static_cast<int>(totalTris) > maxTris) return false;

    std::vector<Vertex> worldV;
    std::vector<uint32_t> worldI;
    Vec3 minP{1e9f, 1e9f, 1e9f}, maxP{-1e9f, -1e9f, -1e9f};
    const SceneObject* primary = nullptr;

    for (const auto* s : sources) {
        if (!s || s->objectType != 0 || s->indices.empty()) continue;
        if (!primary) primary = s;
        Mat4 model = s->getModelMatrix();
        Mat3 nMat = s->getNormalMatrix();
        uint32_t base = static_cast<uint32_t>(worldV.size());
        for (const auto& v : s->vertices) {
            Vec3 wp = model.transformPoint({v.x, v.y, v.z});
            Vec3 wn = nMat.transformDir({v.nx, v.ny, v.nz}).normalized();
            worldV.push_back({wp.x, wp.y, wp.z, wn.x, wn.y, wn.z});
            minP.x = std::min(minP.x, wp.x); maxP.x = std::max(maxP.x, wp.x);
            minP.y = std::min(minP.y, wp.y); maxP.y = std::max(maxP.y, wp.y);
            minP.z = std::min(minP.z, wp.z); maxP.z = std::max(maxP.z, wp.z);
        }
        for (uint32_t idx : s->indices) worldI.push_back(idx + base);
    }
    if (!primary || worldI.size() < 12) return false;

    Vec3 center = (minP + maxP) * 0.5f;
    for (auto& v : worldV) {
        v.x -= center.x; v.y -= center.y; v.z -= center.z;
    }

    outObj = SceneObject();
    outObj.id = newId;
    outObj.objectType = 0;
    outObj.name = name.empty() ? "Joined_Mesh" : name;
    outObj.position = center;
    outObj.rotation = {0, 0, 0};
    outObj.scale = {1, 1, 1};
    outObj.color = primary->color;
    outObj.roughness = primary->roughness;
    outObj.metallic = primary->metallic;
    outObj.emission = primary->emission;
    outObj.alpha = primary->alpha;
    outObj.smoothShading = primary->smoothShading;
    outObj.vertices = std::move(worldV);
    outObj.indices = std::move(worldI);
    if (outObj.smoothShading) recomputeSmoothNormals(outObj); else recomputeFlatNormals(outObj);
    return true;
}

static void clipTriAgainstPlane(const Vec3& a, const Vec3& b, const Vec3& c, int axis, float cutCoord,
                                std::vector<std::array<Vec3, 3>>& negOut, std::vector<std::array<Vec3, 3>>& posOut) {
    auto getC = [axis](const Vec3& p) { return axis == 0 ? p.x : (axis == 1 ? p.y : p.z); };
    float da = getC(a) - cutCoord;
    float db = getC(b) - cutCoord;
    float dc = getC(c) - cutCoord;
    const float eps = 1e-5f;
    if (da <= eps && db <= eps && dc <= eps) { negOut.push_back({a, b, c}); return; }
    if (da >= -eps && db >= -eps && dc >= -eps) { posOut.push_back({a, b, c}); return; }

    auto clipSide = [&](bool keepPos, std::vector<std::array<Vec3, 3>>& out) {
        Vec3 inPts[3] = {a, b, c};
        float dVals[3] = {da, db, dc};
        std::vector<Vec3> poly;
        for (int i = 0; i < 3; ++i) {
            int j = (i + 1) % 3;
            bool inI = keepPos ? (dVals[i] >= -eps) : (dVals[i] <= eps);
            bool inJ = keepPos ? (dVals[j] >= -eps) : (dVals[j] <= eps);
            if (inI) poly.push_back(inPts[i]);
            if (inI != inJ) {
                float denom = dVals[i] - dVals[j];
                float t = (std::abs(denom) > 1e-7f) ? std::clamp(dVals[i] / denom, 0.0f, 1.0f) : 0.5f;
                poly.push_back(inPts[i] + (inPts[j] - inPts[i]) * t);
            }
        }
        for (size_t k = 1; k + 1 < poly.size(); ++k) {
            Vec3 e1 = poly[k] - poly[0], e2 = poly[k + 1] - poly[0];
            if (cross(e1, e2).length() > 1e-7f) {
                out.push_back({poly[0], poly[k], poly[k + 1]});
            }
        }
    };
    clipSide(false, negOut);
    clipSide(true, posOut);
}

bool slabSliceMesh(SceneObject& obj, int axis, int slabCount, bool splitParts, std::vector<SceneObject>& outSplitParts, int& nextId, int maxTris) {
    if (obj.objectType != 0 || obj.indices.size() < 12) return false;
    axis = std::clamp(axis, 0, 2);
    slabCount = std::clamp(slabCount, 2, 4);
    outSplitParts.clear();

    auto getC = [axis](const Vertex& v) { return axis == 0 ? v.x : (axis == 1 ? v.y : v.z); };
    float minC = 1e9f, maxC = -1e9f;
    for (const auto& v : obj.vertices) {
        float c = getC(v);
        minC = std::min(minC, c);
        maxC = std::max(maxC, c);
    }
    if (maxC - minC < 1e-3f) return false;

    std::vector<std::array<Vec3, 3>> currentTris;
    currentTris.reserve(obj.indices.size() / 3);
    for (size_t t = 0; t + 2 < obj.indices.size(); t += 3) {
        const auto& va = obj.vertices[obj.indices[t]];
        const auto& vb = obj.vertices[obj.indices[t + 1]];
        const auto& vc = obj.vertices[obj.indices[t + 2]];
        currentTris.push_back({Vec3{va.x, va.y, va.z}, Vec3{vb.x, vb.y, vb.z}, Vec3{vc.x, vc.y, vc.z}});
    }

    std::vector<std::vector<std::array<Vec3, 3>>> buckets(slabCount);
    std::vector<std::array<Vec3, 3>> remainder = std::move(currentTris);
    for (int s = 0; s < slabCount - 1; ++s) {
        float cut = minC + (maxC - minC) * (static_cast<float>(s + 1) / static_cast<float>(slabCount));
        std::vector<std::array<Vec3, 3>> negPart, posPart;
        for (const auto& tri : remainder) {
            clipTriAgainstPlane(tri[0], tri[1], tri[2], axis, cut, negPart, posPart);
        }
        buckets[s] = std::move(negPart);
        remainder = std::move(posPart);
    }
    buckets[slabCount - 1] = std::move(remainder);

    size_t totalOutTris = 0;
    for (const auto& b : buckets) totalOutTris += b.size();
    if (totalOutTris < 4 || static_cast<int>(totalOutTris) > maxTris) return false;

    if (!splitParts) {
        std::vector<Vertex> newV;
        std::vector<uint32_t> newI;
        newV.reserve(totalOutTris * 3);
        newI.reserve(totalOutTris * 3);
        for (const auto& b : buckets) {
            for (const auto& tri : b) addTri(newV, newI, tri[0], tri[1], tri[2]);
        }
        if (newI.size() < 12) return false;
        obj.vertices = std::move(newV);
        obj.indices = std::move(newI);
        obj.selectedFace = -1;
        if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
        return true;
    }

    float gap = 0.08f;
    float midIdx = (slabCount - 1) * 0.5f;
    for (int s = 0; s < slabCount; ++s) {
        if (buckets[s].size() < 4) continue;
        SceneObject part = obj;
        part.id = nextId++;
        part.name = obj.name + "_Slab" + std::to_string(s + 1);
        part.vertices.clear();
        part.indices.clear();
        part.selectedFace = -1;
        for (const auto& tri : buckets[s]) addTri(part.vertices, part.indices, tri[0], tri[1], tri[2]);
        float shift = (static_cast<float>(s) - midIdx) * gap;
        if (axis == 0) part.position.x += shift;
        else if (axis == 1) part.position.y += shift;
        else part.position.z += shift;
        if (part.smoothShading) recomputeSmoothNormals(part); else recomputeFlatNormals(part);
        outSplitParts.push_back(std::move(part));
    }
    return !outSplitParts.empty();
}

bool applyShapeMold(SceneObject& obj, int moldType, float amount) {
    if (obj.objectType != 0 || obj.vertices.empty() || obj.indices.size() < 12) return false;
    amount = std::clamp(amount, -1.0f, 1.0f);
    if (std::abs(amount) < 1e-4f) return false;

    Vec3 minP{1e9f, 1e9f, 1e9f}, maxP{-1e9f, -1e9f, -1e9f};
    for (const auto& v : obj.vertices) {
        minP.x = std::min(minP.x, v.x); maxP.x = std::max(maxP.x, v.x);
        minP.y = std::min(minP.y, v.y); maxP.y = std::max(maxP.y, v.y);
        minP.z = std::min(minP.z, v.z); maxP.z = std::max(maxP.z, v.z);
    }
    Vec3 center = (minP + maxP) * 0.5f;
    float spanZ = std::max(maxP.z - minP.z, 0.05f);
    float maxR = std::max((maxP - minP).length() * 0.5f, 0.1f);

    for (auto& v : obj.vertices) {
        float t = std::clamp((v.z - minP.z) / spanZ, 0.0f, 1.0f);
        if (moldType == 0) {
            float f = std::max(0.08f, 1.0f - amount * 0.78f * t);
            v.x = center.x + (v.x - center.x) * f;
            v.y = center.y + (v.y - center.y) * f;
        } else if (moldType == 1) {
            float ang = amount * 1.15f * (t - 0.5f);
            float dx = v.x - center.x;
            float dz = v.z - center.z;
            float c = std::cos(ang), s = std::sin(ang);
            v.x = center.x + dx * c + dz * s + amount * 0.28f * t * t;
            v.z = center.z - dx * s + dz * c;
        } else if (moldType == 2) {
            float ang = amount * PI * 0.85f * t;
            float dx = v.x - center.x;
            float dy = v.y - center.y;
            float c = std::cos(ang), s = std::sin(ang);
            v.x = center.x + dx * c - dy * s;
            v.y = center.y + dx * s + dy * c;
        } else {
            Vec3 d{v.x - center.x, v.y - center.y, v.z - center.z};
            float len = d.length();
            if (len > 1e-5f) {
                Vec3 spherePt = center + d * (maxR / len);
                float blend = std::clamp(std::abs(amount) * 0.65f, 0.0f, 0.85f);
                v.x = v.x + (spherePt.x - v.x) * blend;
                v.y = v.y + (spherePt.y - v.y) * blend;
                v.z = v.z + (spherePt.z - v.z) * blend;
            }
        }
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

static float cross2D(const Vec3& o, const Vec3& a, const Vec3& b) {
    return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x);
}

static bool pointInTri2D(const Vec3& p, const Vec3& a, const Vec3& b, const Vec3& c) {
    float c1 = cross2D(a, b, p);
    float c2 = cross2D(b, c, p);
    float c3 = cross2D(c, a, p);
    return (c1 >= -1e-5f && c2 >= -1e-5f && c3 >= -1e-5f);
}

bool buildMeshFromTrace2D(const SceneObject& graphSheet, int newId, const std::string& name,
                          float depth, float roundness, int smoothSteps, SceneObject& outObj) {
    if (graphSheet.tracePoints.size() < 3) return false;
    depth = std::clamp(depth, 0.04f, 2.0f);
    roundness = std::clamp(roundness, 0.0f, 1.0f);
    smoothSteps = std::clamp(smoothSteps, 0, 3);

    std::vector<Vec3> poly;
    for (const auto& pt : graphSheet.tracePoints) {
        if (poly.empty() || std::hypot(pt.x - poly.back().x, pt.y - poly.back().y) > 0.015f) {
            poly.push_back({pt.x, pt.y, 0.0f});
        }
    }
    if (poly.size() >= 2 && std::hypot(poly.front().x - poly.back().x, poly.front().y - poly.back().y) < 0.015f) {
        poly.pop_back();
    }
    if (poly.size() < 3) return false;

    float signedArea = 0.0f;
    for (size_t i = 0; i < poly.size(); ++i) {
        const auto& p0 = poly[i];
        const auto& p1 = poly[(i + 1) % poly.size()];
        signedArea += (p0.x * p1.y - p1.x * p0.y);
    }
    if (std::abs(signedArea) < 1e-5f) return false;
    if (signedArea < 0.0f) std::reverse(poly.begin(), poly.end());

    std::vector<int> idxList(poly.size());
    for (size_t i = 0; i < poly.size(); ++i) idxList[i] = static_cast<int>(i);
    std::vector<std::array<int, 3>> capTris;
    int guard = static_cast<int>(poly.size() * poly.size()) + 16;
    while (idxList.size() > 3 && guard-- > 0) {
        bool clipped = false;
        size_t n = idxList.size();
        for (size_t i = 0; i < n; ++i) {
            int iPrev = idxList[(i + n - 1) % n];
            int iCurr = idxList[i];
            int iNext = idxList[(i + 1) % n];
            if (cross2D(poly[iPrev], poly[iCurr], poly[iNext]) <= 1e-6f) continue;
            bool anyInside = false;
            for (size_t j = 0; j < n; ++j) {
                int ij = idxList[j];
                if (ij == iPrev || ij == iCurr || ij == iNext) continue;
                if (pointInTri2D(poly[ij], poly[iPrev], poly[iCurr], poly[iNext])) {
                    anyInside = true;
                    break;
                }
            }
            if (!anyInside) {
                capTris.push_back({iPrev, iCurr, iNext});
                idxList.erase(idxList.begin() + static_cast<long>(i));
                clipped = true;
                break;
            }
        }
        if (!clipped) break;
    }
    if (idxList.size() == 3) {
        capTris.push_back({idxList[0], idxList[1], idxList[2]});
    }
    if (capTris.empty()) return false;

    float halfD = depth * 0.5f;
    Vec3 center2D{0, 0, 0};
    for (const auto& p : poly) center2D += p;
    center2D = center2D * (1.0f / static_cast<float>(poly.size()));

    outObj = SceneObject();
    outObj.id = newId;
    outObj.objectType = 0;
    outObj.name = name.empty() ? "Traced_3D" : name;
    outObj.position = graphSheet.position;
    outObj.rotation = graphSheet.rotation;
    outObj.scale = graphSheet.scale;
    outObj.color = {0.78f, 0.80f, 0.85f};
    outObj.smoothShading = (roundness > 0.25f || smoothSteps > 0);

    float insetF = roundness * 0.14f;
    auto insetPt = [&](const Vec3& p) { return p + (center2D - p) * insetF; };
    float midZ = halfD * (1.0f - roundness * 0.35f);

    for (const auto& t : capTris) {
        Vec3 a = insetPt(poly[t[0]]), b = insetPt(poly[t[1]]), c = insetPt(poly[t[2]]);
        addTri(outObj.vertices, outObj.indices, {a.x, a.y, halfD}, {b.x, b.y, halfD}, {c.x, c.y, halfD});
        addTri(outObj.vertices, outObj.indices, {a.x, a.y, -halfD}, {c.x, c.y, -halfD}, {b.x, b.y, -halfD});
    }
    for (size_t i = 0; i < poly.size(); ++i) {
        const Vec3& p0 = poly[i];
        const Vec3& p1 = poly[(i + 1) % poly.size()];
        if (roundness > 0.05f) {
            Vec3 q0 = insetPt(p0), q1 = insetPt(p1);
            addQuad(outObj.vertices, outObj.indices, {p0.x, p0.y, -midZ}, {p1.x, p1.y, -midZ}, {p1.x, p1.y, midZ}, {p0.x, p0.y, midZ});
            addQuad(outObj.vertices, outObj.indices, {p0.x, p0.y, midZ}, {p1.x, p1.y, midZ}, {q1.x, q1.y, halfD}, {q0.x, q0.y, halfD});
            addQuad(outObj.vertices, outObj.indices, {q0.x, q0.y, -halfD}, {q1.x, q1.y, -halfD}, {p1.x, p1.y, -midZ}, {p0.x, p0.y, -midZ});
        } else {
            addQuad(outObj.vertices, outObj.indices, {p0.x, p0.y, -halfD}, {p1.x, p1.y, -halfD}, {p1.x, p1.y, halfD}, {p0.x, p0.y, halfD});
        }
    }

    for (int s = 0; s < smoothSteps; ++s) {
        smoothMesh(outObj, 0.28f);
    }
    if (outObj.smoothShading) recomputeSmoothNormals(outObj); else recomputeFlatNormals(outObj);
    return outObj.indices.size() >= 12;
}

bool subdivideMesh(SceneObject& obj, int maxTris) {
    size_t curTris = obj.indices.size() / 3;
    if (curTris == 0 || curTris * 4 > static_cast<size_t>(maxTris)) return false;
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
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

void bevelMesh(SceneObject& obj, float amount) {
    if (obj.vertices.empty()) return;
    amount = std::clamp(amount, 0.02f, 0.35f);
    // Compute mesh centroid & gently chamfer/round sharp outer corners toward centroid
    Vec3 center{0, 0, 0};
    for (const auto& v : obj.vertices) center = center + Vec3{v.x, v.y, v.z};
    center = center * (1.0f / static_cast<float>(obj.vertices.size()));

    // Subdivide once if low-poly enough so bevel produces real chamfered edges
    if (obj.indices.size() / 3 <= 2400) {
        subdivideMesh(obj, 12000);
    }
    float maxDist = 0.001f;
    for (const auto& v : obj.vertices) {
        maxDist = std::max(maxDist, (Vec3{v.x, v.y, v.z} - center).length());
    }
    for (auto& v : obj.vertices) {
        Vec3 d = Vec3{v.x, v.y, v.z} - center;
        float ratio = d.length() / maxDist;
        if (ratio > 0.78f) {
            float pull = (ratio - 0.78f) * amount * 1.4f;
            Vec3 np = center + d * (1.0f - pull);
            v.x = np.x; v.y = np.y; v.z = np.z;
        }
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
}

void loopCutMesh(SceneObject& obj) {
    // Splits triangles straddling the object's mid-Z plane (true horizontal loop cut!)
    if (obj.indices.size() / 3 > 10000 || obj.vertices.empty()) return;
    float minZ = obj.vertices[0].z, maxZ = obj.vertices[0].z;
    for (const auto& v : obj.vertices) {
        minZ = std::min(minZ, v.z);
        maxZ = std::max(maxZ, v.z);
    }
    float cutZ = (minZ + maxZ) * 0.5f;
    std::vector<Vertex> newV;
    std::vector<uint32_t> newI;
    newV.reserve(obj.vertices.size() * 2);
    newI.reserve(obj.indices.size() * 2);

    auto interp = [&](const Vec3& p0, const Vec3& p1) -> Vec3 {
        float denom = p1.z - p0.z;
        float t = (std::abs(denom) > 1e-5f) ? std::clamp((cutZ - p0.z) / denom, 0.0f, 1.0f) : 0.5f;
        return p0 + (p1 - p0) * t;
    };

    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        Vec3 pts[3] = {
            {obj.vertices[obj.indices[i]].x, obj.vertices[obj.indices[i]].y, obj.vertices[obj.indices[i]].z},
            {obj.vertices[obj.indices[i+1]].x, obj.vertices[obj.indices[i+1]].y, obj.vertices[obj.indices[i+1]].z},
            {obj.vertices[obj.indices[i+2]].x, obj.vertices[obj.indices[i+2]].y, obj.vertices[obj.indices[i+2]].z}
        };
        int above[3], below[3], nA = 0, nB = 0;
        for (int k = 0; k < 3; ++k) {
            if (pts[k].z >= cutZ) above[nA++] = k; else below[nB++] = k;
        }
        if (nA == 3 || nB == 3) {
            addTri(newV, newI, pts[0], pts[1], pts[2]);
        } else if (nA == 1) {
            int a = above[0], b = (a + 1) % 3, c = (a + 2) % 3;
            Vec3 ab = interp(pts[a], pts[b]);
            Vec3 ac = interp(pts[a], pts[c]);
            addTri(newV, newI, pts[a], ab, ac);
            addTri(newV, newI, ab, pts[b], pts[c]);
            addTri(newV, newI, ab, pts[c], ac);
        } else {
            int b = below[0], c = (b + 1) % 3, a = (b + 2) % 3;
            Vec3 bc = interp(pts[b], pts[c]);
            Vec3 ba = interp(pts[b], pts[a]);
            addTri(newV, newI, pts[b], bc, ba);
            addTri(newV, newI, bc, pts[c], pts[a]);
            addTri(newV, newI, bc, pts[a], ba);
        }
    }
    obj.vertices = std::move(newV);
    obj.indices = std::move(newI);
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
}

void smoothMesh(SceneObject& obj, float factor) {
    if (obj.vertices.empty()) return;
    factor = std::clamp(factor, 0.05f, 0.65f);
    struct KeyHash {
        size_t operator()(const std::tuple<int,int,int>& k) const noexcept {
            return std::hash<int>{}(std::get<0>(k)) ^ (std::hash<int>{}(std::get<1>(k)) << 1) ^ (std::hash<int>{}(std::get<2>(k)) << 2);
        }
    };
    auto quant = [](float v) { return static_cast<int>(std::round(v * 2000.0f)); };
    std::unordered_map<std::tuple<int,int,int>, Vec3, KeyHash> sumPos;
    std::unordered_map<std::tuple<int,int,int>, int, KeyHash> cnt;

    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        Vec3 p[3] = {
            {obj.vertices[obj.indices[i]].x, obj.vertices[obj.indices[i]].y, obj.vertices[obj.indices[i]].z},
            {obj.vertices[obj.indices[i+1]].x, obj.vertices[obj.indices[i+1]].y, obj.vertices[obj.indices[i+1]].z},
            {obj.vertices[obj.indices[i+2]].x, obj.vertices[obj.indices[i+2]].y, obj.vertices[obj.indices[i+2]].z}
        };
        for (int k = 0; k < 3; ++k) {
            auto key = std::make_tuple(quant(p[k].x), quant(p[k].y), quant(p[k].z));
            sumPos[key] = sumPos[key] + p[(k + 1) % 3] + p[(k + 2) % 3];
            cnt[key] += 2;
        }
    }
    for (auto& v : obj.vertices) {
        auto key = std::make_tuple(quant(v.x), quant(v.y), quant(v.z));
        int c = cnt[key];
        if (c > 0) {
            Vec3 avg = sumPos[key] * (1.0f / static_cast<float>(c));
            Vec3 cur{v.x, v.y, v.z};
            Vec3 np = cur + (avg - cur) * factor;
            v.x = np.x; v.y = np.y; v.z = np.z;
        }
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
}

void mergeWeldMesh(SceneObject& obj, float threshold) {
    if (obj.vertices.empty() || obj.indices.size() < 12) return;
    std::vector<Vertex> backupV = obj.vertices;
    float invT = 1.0f / std::max(threshold, 0.005f);
    for (auto& v : obj.vertices) {
        v.x = std::round(v.x * invT) / invT;
        v.y = std::round(v.y * invT) / invT;
        v.z = std::round(v.z * invT) / invT;
    }
    std::vector<uint32_t> cleanI;
    cleanI.reserve(obj.indices.size());
    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        const auto& va = obj.vertices[obj.indices[i]];
        const auto& vb = obj.vertices[obj.indices[i+1]];
        const auto& vc = obj.vertices[obj.indices[i+2]];
        Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
        if (cross(b - a, c - a).length() > 1e-6f) {
            cleanI.push_back(obj.indices[i]);
            cleanI.push_back(obj.indices[i+1]);
            cleanI.push_back(obj.indices[i+2]);
        }
    }
    // Safety guard: NEVER allow Weld/Decimate to destroy an object below 4 triangles!
    if (cleanI.size() >= 12) {
        obj.indices = std::move(cleanI);
    } else {
        obj.vertices = std::move(backupV);
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
}

// --- PARAMETRIC OBJECT MODIFIERS (Distinct from Edit Mode!) ---

bool applyMirrorModifier(SceneObject& obj, int axis) {
    size_t curTris = obj.indices.size() / 3;
    if (curTris == 0 || curTris * 2 > 14000) return false;
    // Compute offset so mirrored half sits cleanly next to or across origin
    size_t origIdxCount = obj.indices.size();
    for (size_t i = 0; i + 2 < origIdxCount; i += 3) {
        const auto& va = obj.vertices[obj.indices[i]];
        const auto& vb = obj.vertices[obj.indices[i+1]];
        const auto& vc = obj.vertices[obj.indices[i+2]];
        auto mir = [&](const Vertex& v) -> Vec3 {
            if (axis == 0) return {-v.x, v.y, v.z};
            if (axis == 1) return {v.x, -v.y, v.z};
            return {v.x, v.y, -v.z};
        };
        // Reverse winding (a, c, b) to keep strictly outward CCW normals after reflection!
        addTri(obj.vertices, obj.indices, mir(va), mir(vc), mir(vb));
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

bool applyArrayModifier(SceneObject& obj, int axis, int count, float offset) {
    count = std::clamp(count, 2, 5);
    size_t curTris = obj.indices.size() / 3;
    if (curTris == 0 || curTris * static_cast<size_t>(count) > 14000) return false;
    std::vector<Vertex> baseV = obj.vertices;
    std::vector<uint32_t> baseI = obj.indices;
    for (int k = 1; k < count; ++k) {
        Vec3 shift{0, 0, 0};
        if (axis == 0) shift.x = offset * static_cast<float>(k);
        else if (axis == 1) shift.y = offset * static_cast<float>(k);
        else shift.z = offset * static_cast<float>(k);
        uint32_t vOff = static_cast<uint32_t>(obj.vertices.size());
        for (auto v : baseV) {
            v.x += shift.x; v.y += shift.y; v.z += shift.z;
            obj.vertices.push_back(v);
        }
        for (uint32_t idx : baseI) obj.indices.push_back(idx + vOff);
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

bool applySolidifyModifier(SceneObject& obj, float thickness) {
    if (obj.vertices.empty()) return false;
    thickness = std::clamp(thickness, 0.02f, 0.5f);
    // Outward shell inflation along smoothed vertex normals
    recomputeSmoothNormals(obj);
    for (auto& v : obj.vertices) {
        v.x += v.nx * thickness;
        v.y += v.ny * thickness;
        v.z += v.nz * thickness;
    }
    if (obj.smoothShading) recomputeSmoothNormals(obj); else recomputeFlatNormals(obj);
    return true;
}

void applyDecimateModifier(SceneObject& obj) {
    // Vertex-grid clustering decimation: reduces heavy meshes cleanly by snapping vertices to coarse grid
    if (obj.indices.size() / 3 <= 24) return;
    float minX = obj.vertices[0].x, maxX = minX;
    float minY = obj.vertices[0].y, maxY = minY;
    float minZ = obj.vertices[0].z, maxZ = minZ;
    for (const auto& v : obj.vertices) {
        minX = std::min(minX, v.x); maxX = std::max(maxX, v.x);
        minY = std::min(minY, v.y); maxY = std::max(maxY, v.y);
        minZ = std::min(minZ, v.z); maxZ = std::max(maxZ, v.z);
    }
    float span = std::max({maxX - minX, maxY - minY, maxZ - minZ, 0.2f});
    mergeWeldMesh(obj, span * 0.085f);
}

std::string exportSceneToOBJ(const std::vector<SceneObject>& objects) {
    std::ostringstream ss;
    ss << "# Exported from Forge3D Mobile 3D Studio (Blender Z-Up)\n";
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

// Full-fidelity Forge3D v3 project serializer (backward compatible with v1/v2!)
std::string exportSceneToF3D(const std::vector<SceneObject>& objects) {
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(4);
    ss << "{\"format\":\"forge3d\",\"version\":3,\"up\":\"Z\",\"objects\":[";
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
           << ",\"rough\":" << o.roughness
           << ",\"metal\":" << o.metallic
           << ",\"emit\":" << o.emission
           << ",\"alpha\":" << o.alpha
           << ",\"ltype\":" << o.lightType
           << ",\"lint\":" << o.lightIntensity
           << ",\"fov\":" << o.cameraFov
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

static float parseOptFloat(const std::string& chunk, const char* key, float defVal) {
    size_t p = chunk.find(key);
    if (p == std::string::npos) return defVal;
    return std::strtof(chunk.c_str() + p + std::strlen(key), nullptr);
}

static int parseOptInt(const std::string& chunk, const char* key, int defVal) {
    size_t p = chunk.find(key);
    if (p == std::string::npos) return defVal;
    return std::atoi(chunk.c_str() + p + std::strlen(key));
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
        obj.objectType = parseOptInt(chunk, "\"type\":", 0);
        obj.id = parseOptInt(chunk, "\"id\":", maxId + 1);
        maxId = std::max(maxId, obj.id);

        size_t pName = chunk.find("\"name\":\"");
        if (pName != std::string::npos) {
            size_t ns = pName + 8;
            size_t ne = chunk.find('"', ns);
            if (ne != std::string::npos) obj.name = chunk.substr(ns, ne - ns);
        }
        if (obj.name.empty()) obj.name = "Object." + std::to_string(obj.id);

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
            obj.rotation = {wrapAngle360(tmp[0]), wrapAngle360(tmp[1]), wrapAngle360(tmp[2])};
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

        // Phase 1.9 PBR / Light / Camera fields (backward-compatible defaults for v1/v2 files)
        obj.roughness = std::clamp(parseOptFloat(chunk, "\"rough\":", 0.45f), 0.05f, 1.0f);
        obj.metallic = std::clamp(parseOptFloat(chunk, "\"metal\":", 0.05f), 0.0f, 1.0f);
        obj.emission = std::clamp(parseOptFloat(chunk, "\"emit\":", 0.0f), 0.0f, 2.0f);
        obj.alpha = std::clamp(parseOptFloat(chunk, "\"alpha\":", 1.0f), 0.1f, 1.0f);
        obj.lightType = std::clamp(parseOptInt(chunk, "\"ltype\":", 2), 0, 2);
        obj.lightIntensity = std::clamp(parseOptFloat(chunk, "\"lint\":", 1.4f), 0.0f, 4.0f);
        obj.cameraFov = std::clamp(parseOptFloat(chunk, "\"fov\":", 48.0f), 20.0f, 100.0f);

        std::vector<float> rawVerts;
        std::vector<uint32_t> rawIdx;
        size_t pVerts = chunk.find("\"verts\":");
        size_t pIdx = chunk.find("\"indices\":");
        if (pVerts != std::string::npos && pIdx != std::string::npos) {
            parseFloatArray(chunk, pVerts, rawVerts);
            parseUintArray(chunk, pIdx, rawIdx);
            for (size_t k = 0; k + 2 < rawVerts.size(); k += 3) {
                obj.vertices.push_back({rawVerts[k], rawVerts[k + 1], rawVerts[k + 2], 0, 0, 1});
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
