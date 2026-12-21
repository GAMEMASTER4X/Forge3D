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
            obj.position = {0.0f, 0.0f, 0.0f};
            // Lower body + cabin + front/rear bumpers (length along Y, height along Z, width along X)
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.34f}, {0.52f, 0.92f, 0.18f});
            addBox(obj.vertices, obj.indices, {0.0f, -0.08f, 0.66f}, {0.44f, 0.46f, 0.17f});
            addBox(obj.vertices, obj.indices, {0.0f,  0.95f, 0.24f}, {0.48f, 0.06f, 0.07f});
            addBox(obj.vertices, obj.indices, {0.0f, -0.95f, 0.24f}, {0.48f, 0.06f, 0.07f});
            // 4 Wheels along X axis (axis = 0)
            addCyl(obj.vertices, obj.indices, {-0.54f,  0.55f, 0.22f}, 0.22f, 0.22f, 0.14f, 14, 0);
            addCyl(obj.vertices, obj.indices, { 0.54f,  0.55f, 0.22f}, 0.22f, 0.22f, 0.14f, 14, 0);
            addCyl(obj.vertices, obj.indices, {-0.54f, -0.55f, 0.22f}, 0.22f, 0.22f, 0.14f, 14, 0);
            addCyl(obj.vertices, obj.indices, { 0.54f, -0.55f, 0.22f}, 0.22f, 0.22f, 0.14f, 14, 0);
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
            obj.position = {0.0f, 0.0f, 0.0f};
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.45f}, {0.65f, 0.55f, 0.45f});
            addBox(obj.vertices, obj.indices, {0.0f, -0.57f, 0.26f}, {0.16f, 0.04f, 0.26f});
            addBox(obj.vertices, obj.indices, {0.36f, 0.18f, 1.24f}, {0.11f, 0.11f, 0.26f});
            // Pitched triangular gable roof (Z-Up)
            float rx = 0.76f, ry = 0.65f, z0 = 0.90f, zPeak = 1.48f;
            addQuad(obj.vertices, obj.indices, {-rx, -ry, z0}, { rx, -ry, z0}, { rx, 0, zPeak}, {-rx, 0, zPeak});
            addQuad(obj.vertices, obj.indices, { rx,  ry, z0}, {-rx,  ry, z0}, {-rx, 0, zPeak}, { rx, 0, zPeak});
            addTri(obj.vertices, obj.indices, {-rx,  ry, z0}, {-rx, -ry, z0}, {-rx, 0, zPeak});
            addTri(obj.vertices, obj.indices, { rx, -ry, z0}, { rx,  ry, z0}, { rx, 0, zPeak});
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
            obj.position = {0.0f, 0.0f, 0.0f};
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 1.56f}, {0.16f, 0.16f, 0.17f}); // Head
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 1.35f}, {0.07f, 0.07f, 0.06f}); // Neck
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 1.06f}, {0.23f, 0.13f, 0.24f}); // Torso
            addBox(obj.vertices, obj.indices, {0.0f, 0.0f, 0.76f}, {0.19f, 0.12f, 0.08f}); // Pelvis
            addBox(obj.vertices, obj.indices, {-0.33f, 0.0f, 1.02f}, {0.075f, 0.075f, 0.26f}); // L Arm
            addBox(obj.vertices, obj.indices, { 0.33f, 0.0f, 1.02f}, {0.075f, 0.075f, 0.26f}); // R Arm
            addBox(obj.vertices, obj.indices, {-0.11f, 0.0f, 0.38f}, {0.08f, 0.085f, 0.32f});  // L Leg
            addBox(obj.vertices, obj.indices, { 0.11f, 0.0f, 0.38f}, {0.08f, 0.085f, 0.32f});  // R Leg
            addBox(obj.vertices, obj.indices, {-0.11f, -0.04f, 0.045f}, {0.085f, 0.13f, 0.045f}); // L Foot
            addBox(obj.vertices, obj.indices, { 0.11f, -0.04f, 0.045f}, {0.085f, 0.13f, 0.045f}); // R Foot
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
            obj.rotation = {wrapAngle360(28.0f), wrapAngle360(-28.0f), 0.0f}; // Aim beam toward center
            obj.color = {1.0f, 0.90f, 0.52f};
            obj.lightType = 2; // Default Spot with crisp visible directional beam cone!
            obj.lightIntensity = 1.4f;
            // Minimal proxy box for bounds (actual viewport draw uses crisp Blender Wireframe Light + Beam!)
            addBox(obj.vertices, obj.indices, {0, 0, 0}, {0.16f, 0.16f, 0.16f});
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
