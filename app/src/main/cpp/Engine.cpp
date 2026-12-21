#include "Engine.h"
#include <android/log.h>
#include <sstream>
#include <iomanip>
#include <cmath>
#include <map>
#include <tuple>
#include <algorithm>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Forge3D", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Forge3D", __VA_ARGS__)

namespace forge {

static const char* kMeshVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
uniform mat4 uMVP;
uniform mat4 uModel;
uniform float uOutlineExpand;
out vec3 vNormal;
out vec3 vWorldPos;
void main() {
    vec3 pos = aPos + aNormal * uOutlineExpand;
    vec4 wp = uModel * vec4(pos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    gl_Position = uMVP * vec4(pos, 1.0);
    gl_PointSize = 11.0;
}
)";

static const char* kMeshFrag = R"(#version 300 es
precision mediump float;
in vec3 vNormal;
in vec3 vWorldPos;
uniform vec3 uColor;
uniform vec3 uCamPos;
uniform vec3 uLightDir;
uniform int uShadingMode;
uniform int uLightPreset; // 0=Studio, 1=Warm Sun, 2=Cool Rim, 3=Soft Ambient
uniform int uPassType;    // 0=normal mesh, 1=solid orange outline, 2=orange vertex dots
out vec4 FragColor;
void main() {
    if (uPassType == 1) {
        FragColor = vec4(0.98, 0.52, 0.06, 1.0); // Single razor-sharp solid Blender Orange outline (zero shadow!)
        return;
    }
    if (uPassType == 2) {
        vec2 c = gl_PointCoord - vec2(0.5);
        if (dot(c, c) > 0.25) discard;
        FragColor = vec4(1.0, 0.58, 0.10, 1.0);
        return;
    }
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    if (uShadingMode == 0) {
        FragColor = vec4(uColor * 0.92, 1.0);
        return;
    }
    if (uShadingMode == 1) {
        float hemi = 0.58 + 0.42 * clamp(dot(N, normalize(vec3(0.4, 0.9, 0.5))), -0.3, 1.0);
        FragColor = vec4(uColor * hemi, 1.0);
        return;
    }

    vec3 L1 = normalize(uLightDir);
    vec3 L2 = normalize(vec3(-4.0, 2.0, -3.0));
    vec3 tint = vec3(1.0, 1.0, 1.0);
    float ambient = 0.26;
    float keyStrength = 0.70;
    float rimStrength = (uShadingMode == 3) ? 0.35 : 0.12;

    if (uLightPreset == 1) { // Warm Sun
        tint = vec3(1.06, 0.96, 0.84);
        ambient = 0.24;
        keyStrength = 0.82;
    } else if (uLightPreset == 2) { // Cool Rim
        tint = vec3(0.88, 0.96, 1.08);
        ambient = 0.18;
        rimStrength = 0.48;
    } else if (uLightPreset == 3) { // Soft Ambient
        ambient = 0.52;
        keyStrength = 0.46;
    }

    float diff1 = max(dot(N, L1), 0.0);
    float diff2 = max(dot(N, L2), 0.0) * 0.32;
    vec3 H = normalize(L1 + V);
    float specPower = (uShadingMode == 3) ? 64.0 : 24.0;
    float specStr = (uShadingMode == 3) ? 0.55 : 0.22;
    float spec = pow(max(dot(N, H), 0.0), specPower) * specStr;
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * rimStrength;
    vec3 col = uColor * tint * (ambient + diff1 * keyStrength + diff2) + vec3(spec + rim);
    FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
)";

static const char* kGridVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aCol;
uniform mat4 uVP;
out vec3 vCol;
out vec3 vWorldPos;
void main() {
    vCol = aCol;
    vWorldPos = aPos;
    gl_Position = uVP * vec4(aPos, 1.0);
}
)";

static const char* kGridFrag = R"(#version 300 es
precision mediump float;
in vec3 vCol;
in vec3 vWorldPos;
out vec4 FragColor;
void main() {
    float dist = length(vWorldPos.xz);
    float alpha = clamp(1.0 - smoothstep(4.5, 11.5, dist), 0.0, 1.0);
    if (alpha < 0.02) discard;
    FragColor = vec4(vCol, alpha);
}
)";

static const char* kGizmoVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uVP;
void main() {
    gl_Position = uVP * vec4(aPos, 1.0);
}
)";

static const char* kGizmoFrag = R"(#version 300 es
precision mediump float;
uniform vec3 uColor;
uniform float uAlpha;
out vec4 FragColor;
void main() {
    FragColor = vec4(uColor, uAlpha);
}
)";

static GLuint compileShader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[512];
        glGetShaderInfoLog(s, 512, nullptr, log);
        LOGE("Shader compile error: %s", log);
    }
    return s;
}

static GLuint linkProgram(const char* vs, const char* fs) {
    GLuint v = compileShader(GL_VERTEX_SHADER, vs);
    GLuint f = compileShader(GL_FRAGMENT_SHADER, fs);
    GLuint p = glCreateProgram();
    glAttachShader(p, v);
    glAttachShader(p, f);
    glLinkProgram(p);
    glDeleteShader(v);
    glDeleteShader(f);
    return p;
}

static void pushTri(std::vector<float>& out, Vec3 a, Vec3 b, Vec3 c) {
    out.insert(out.end(), {a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z});
}

static void pushQuad3D(std::vector<float>& out, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
    pushTri(out, a, b, c);
    pushTri(out, a, c, d);
}

static void buildCylinder(std::vector<float>& out, Vec3 p0, Vec3 p1, float r, int segs = 10) {
    Vec3 axis = (p1 - p0).normalized();
    Vec3 ref = (std::abs(axis.y) < 0.9f) ? Vec3(0, 1, 0) : Vec3(1, 0, 0);
    Vec3 u = cross(axis, ref).normalized();
    Vec3 v = cross(axis, u).normalized();
    for (int i = 0; i < segs; ++i) {
        float a0 = 2.0f * PI * i / segs;
        float a1 = 2.0f * PI * (i + 1) / segs;
        Vec3 off0 = (u * std::cos(a0) + v * std::sin(a0)) * r;
        Vec3 off1 = (u * std::cos(a1) + v * std::sin(a1)) * r;
        pushQuad3D(out, p0 + off0, p0 + off1, p1 + off1, p1 + off0);
    }
}

static void buildCone(std::vector<float>& out, Vec3 baseCenter, Vec3 tip, float r, int segs = 12) {
    Vec3 axis = (tip - baseCenter).normalized();
    Vec3 ref = (std::abs(axis.y) < 0.9f) ? Vec3(0, 1, 0) : Vec3(1, 0, 0);
    Vec3 u = cross(axis, ref).normalized();
    Vec3 v = cross(axis, u).normalized();
    for (int i = 0; i < segs; ++i) {
        float a0 = 2.0f * PI * i / segs;
        float a1 = 2.0f * PI * (i + 1) / segs;
        Vec3 b0 = baseCenter + (u * std::cos(a0) + v * std::sin(a0)) * r;
        Vec3 b1 = baseCenter + (u * std::cos(a1) + v * std::sin(a1)) * r;
        pushTri(out, b0, b1, tip);
        pushTri(out, baseCenter, b1, b0);
    }
}

static void buildSmallCube(std::vector<float>& out, Vec3 c, float h) {
    Vec3 p000{c.x-h,c.y-h,c.z-h}, p100{c.x+h,c.y-h,c.z-h}, p110{c.x+h,c.y+h,c.z-h}, p010{c.x-h,c.y+h,c.z-h};
    Vec3 p001{c.x-h,c.y-h,c.z+h}, p101{c.x+h,c.y-h,c.z+h}, p111{c.x+h,c.y+h,c.z+h}, p011{c.x-h,c.y+h,c.z+h};
    pushQuad3D(out, p001, p101, p111, p011);
    pushQuad3D(out, p100, p000, p010, p110);
    pushQuad3D(out, p011, p111, p110, p010);
    pushQuad3D(out, p000, p100, p101, p001);
    pushQuad3D(out, p101, p100, p110, p111);
    pushQuad3D(out, p000, p001, p011, p010);
}

static void buildCurvedRotateArc(std::vector<float>& out, Vec3 center, Vec3 u, Vec3 v, float radius, float tubeR) {
    const int steps = 16;
    const float startDeg = 18.0f;
    const float endDeg = 72.0f;
    auto arcPt = [&](float deg) -> Vec3 {
        float rad = deg2rad(deg);
        return center + (u * std::cos(rad) + v * std::sin(rad)) * radius;
    };
    for (int i = 0; i < steps; ++i) {
        float d0 = startDeg + (endDeg - startDeg) * float(i) / steps;
        float d1 = startDeg + (endDeg - startDeg) * float(i + 1) / steps;
        buildCylinder(out, arcPt(d0), arcPt(d1), tubeR, 8);
    }
    const float coneLen = tubeR * 6.0f;
    const float coneR = tubeR * 2.8f;

    Vec3 pStart = arcPt(startDeg);
    Vec3 tStart = (arcPt(startDeg) - arcPt(startDeg + 6.0f)).normalized();
    buildCone(out, pStart, pStart + tStart * coneLen, coneR, 12);

    Vec3 pEnd = arcPt(endDeg);
    Vec3 tEnd = (arcPt(endDeg) - arcPt(endDeg - 6.0f)).normalized();
    buildCone(out, pEnd, pEnd + tEnd * coneLen, coneR, 12);
}

static std::vector<Vertex> buildSmoothNormalVertices(const std::vector<Vertex>& verts) {
    using Key = std::tuple<long long, long long, long long>;
    std::map<Key, Vec3> accum;
    for (const auto& v : verts) {
        Key k{std::llround(v.x * 1000.0), std::llround(v.y * 1000.0), std::llround(v.z * 1000.0)};
        accum[k] += Vec3(v.nx, v.ny, v.nz);
    }
    std::vector<Vertex> out = verts;
    for (auto& v : out) {
        Key k{std::llround(v.x * 1000.0), std::llround(v.y * 1000.0), std::llround(v.z * 1000.0)};
        Vec3 n = accum[k].normalized();
        v.nx = n.x; v.ny = n.y; v.nz = n.z;
    }
    return out;
}

static std::vector<uint32_t> buildSharpWireframeIndices(const SceneObject& obj) {
    using PosKey = std::tuple<long long, long long, long long>;
    using EdgeKey = std::pair<PosKey, PosKey>;
    struct EdgeRec {
        uint32_t a, b;
        Vec3 n1;
        int count;
        bool sharp;
    };
    auto makePos = [&](uint32_t idx) -> PosKey {
        const auto& v = obj.vertices[idx];
        return {std::llround(v.x * 1000.0), std::llround(v.y * 1000.0), std::llround(v.z * 1000.0)};
    };

    std::map<EdgeKey, EdgeRec> edges;
    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        uint32_t tri[3] = {obj.indices[i], obj.indices[i + 1], obj.indices[i + 2]};
        if (tri[0] >= obj.vertices.size() || tri[1] >= obj.vertices.size() || tri[2] >= obj.vertices.size()) continue;
        Vec3 p0{obj.vertices[tri[0]].x, obj.vertices[tri[0]].y, obj.vertices[tri[0]].z};
        Vec3 p1{obj.vertices[tri[1]].x, obj.vertices[tri[1]].y, obj.vertices[tri[1]].z};
        Vec3 p2{obj.vertices[tri[2]].x, obj.vertices[tri[2]].y, obj.vertices[tri[2]].z};
        Vec3 fn = cross(p1 - p0, p2 - p0).normalized();

        for (int e = 0; e < 3; ++e) {
            uint32_t u = tri[e];
            uint32_t v = tri[(e + 1) % 3];
            PosKey ku = makePos(u);
            PosKey kv = makePos(v);
            EdgeKey ek = (ku < kv) ? EdgeKey{ku, kv} : EdgeKey{kv, ku};
            auto it = edges.find(ek);
            if (it == edges.end()) {
                edges[ek] = {u, v, fn, 1, false};
            } else {
                it->second.count++;
                if (dot(it->second.n1, fn) < 0.995f) {
                    it->second.sharp = true;
                }
            }
        }
    }

    std::vector<uint32_t> lineIdx;
    lineIdx.reserve(edges.size() * 2);
    for (const auto& kv : edges) {
        if (kv.second.count == 1 || kv.second.sharp) {
            lineIdx.push_back(kv.second.a);
            lineIdx.push_back(kv.second.b);
        }
    }
    return lineIdx;
}

static std::string escapeJson(const std::string& s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        if (c == '"' || c == '\\') out.push_back('\\');
        if (c >= 0x20) out.push_back(c);
    }
    return out;
}

ForgeEngine::ForgeEngine() {
    SceneObject cube = createPrimitive(PrimitiveType::Cube, nextId_++, "Cube");
    cube.color = {0.72f, 0.75f, 0.80f};
    objects_.push_back(cube);
    selectedId_ = cube.id;
}

void ForgeEngine::onSurfaceCreated() {
    std::lock_guard<std::mutex> lock(mutex_);
    glClearColor(0.118f, 0.118f, 0.125f, 1.0f);
    glEnable(GL_DEPTH_TEST);
    glDepthFunc(GL_LEQUAL);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    initShaders();
    initGrid();
    LOGI("Forge3D Phase 1.8 OpenGL ES 3.0 initialized");
}

void ForgeEngine::onSurfaceChanged(int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);
    width_ = std::max(1, width);
    height_ = std::max(1, height);
    glViewport(0, 0, width_, height_);
}

void ForgeEngine::initShaders() {
    meshProgram_ = linkProgram(kMeshVert, kMeshFrag);
    gridProgram_ = linkProgram(kGridVert, kGridFrag);
    gizmoProgram_ = linkProgram(kGizmoVert, kGizmoFrag);
}

void ForgeEngine::initGrid() {
    std::vector<float> verts;
    const int half = 24;
    const float step = 0.5f;
    auto pushLine = [&](Vec3 a, Vec3 b, Vec3 col) {
        verts.insert(verts.end(), {a.x, a.y, a.z, col.x, col.y, col.z,
                                   b.x, b.y, b.z, col.x, col.y, col.z});
    };
    for (int i = -half; i <= half; ++i) {
        float p = i * step;
        float lim = half * step;
        if (i == 0) {
            pushLine({-lim, 0, 0}, {lim, 0, 0}, {0.82f, 0.25f, 0.27f});
            pushLine({0, 0, -lim}, {0, 0, lim}, {0.28f, 0.68f, 0.36f});
        } else {
            Vec3 c = (i % 2 == 0) ? Vec3(0.26f, 0.26f, 0.29f) : Vec3(0.19f, 0.19f, 0.21f);
            pushLine({-lim, 0, p}, {lim, 0, p}, c);
            pushLine({p, 0, -lim}, {p, 0, lim}, c);
        }
    }
    gridVertexCount_ = static_cast<int>(verts.size() / 6);
    glGenVertexArrays(1, &gridVao_);
    glGenBuffers(1, &gridVbo_);
    glBindVertexArray(gridVao_);
    glBindBuffer(GL_ARRAY_BUFFER, gridVbo_);
    glBufferData(GL_ARRAY_BUFFER, verts.size() * sizeof(float), verts.data(), GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)(3 * sizeof(float)));
    glBindVertexArray(0);
}

const SceneObject* ForgeEngine::findObjectByIdConst(int id) const {
    for (const auto& o : objects_) {
        if (o.id == id) return &o;
    }
    return nullptr;
}

Vec3 ForgeEngine::getCameraPosition() const {
    if (activeCameraId_ != -1) {
        if (const auto* camObj = findObjectByIdConst(activeCameraId_)) {
            return camObj->position;
        }
    }
    float ry = deg2rad(yaw_);
    float rp = deg2rad(pitch_);
    float cx = distance_ * std::cos(rp) * std::sin(ry);
    float cy = distance_ * std::sin(rp);
    float cz = distance_ * std::cos(rp) * std::cos(ry);
    return target_ + Vec3(cx, cy, cz);
}

Mat4 ForgeEngine::getViewProj() const {
    float aspect = float(width_) / float(height_);
    Mat4 proj;
    if (activeCameraId_ != -1) {
        if (const auto* camObj = findObjectByIdConst(activeCameraId_)) {
            proj = Mat4::perspective(48.0f, aspect, 0.05f, 150.0f);
            Mat4 rotMat = Mat4::modelMatrix({0, 0, 0}, camObj->rotation, {1, 1, 1});
            Vec3 forward = rotMat.transformPoint({0.0f, 0.0f, -1.0f}).normalized();
            Vec3 up = rotMat.transformPoint({0.0f, 1.0f, 0.0f}).normalized();
            Mat4 view = Mat4::lookAt(camObj->position, camObj->position + forward, up);
            return proj * view;
        }
    }
    if (isOrtho_) {
        float halfH = distance_ * std::tan(deg2rad(22.5f));
        float halfW = halfH * aspect;
        proj = Mat4::ortho(-halfW, halfW, -halfH, halfH, -100.0f, 150.0f);
    } else {
        proj = Mat4::perspective(45.0f, aspect, 0.05f, 150.0f);
    }
    Mat4 view = Mat4::lookAt(getCameraPosition(), target_, {0.0f, 1.0f, 0.0f});
    return proj * view;
}

Vec3 ForgeEngine::getEffectiveLightDir() const {
    // If user placed a visible Light object in the scene, use its real 3D position!
    for (const auto& o : objects_) {
        if (o.visible && o.objectType == 2) {
            Vec3 d = o.position;
            if (d.length() > 0.05f) return d.normalized();
        }
    }
    if (lightPreset_ == 1) return Vec3(5.0f, 4.2f, 2.5f).normalized();
    if (lightPreset_ == 2) return Vec3(-3.5f, 4.5f, -3.0f).normalized();
    if (lightPreset_ == 3) return Vec3(1.0f, 6.0f, 1.5f).normalized();
    return Vec3(3.0f, 5.5f, 4.0f).normalized();
}

float ForgeEngine::gizmoScaleForOrigin(const Vec3& origin) const {
    float d = isOrtho_ ? distance_ : (getCameraPosition() - origin).length();
    return std::clamp(d * 0.22f, 0.55f, 4.5f);
}

Vec3 ForgeEngine::projectToScreen(const Vec3& worldPt, const Mat4& vp) const {
    Vec3 ndc = vp.transformPoint(worldPt);
    return {(ndc.x + 1.0f) * 0.5f, (1.0f - ndc.y) * 0.5f, ndc.z};
}

void ForgeEngine::computeCameraSigns(const Vec3& origin, float& sx, float& sy, float& sz, Vec3& camDir) const {
    camDir = (getCameraPosition() - origin).normalized();
    sx = (camDir.x >= 0.0f) ? 1.0f : -1.0f;
    sy = (camDir.y >= -0.25f) ? 1.0f : -1.0f;
    sz = (camDir.z >= 0.0f) ? 1.0f : -1.0f;
}

SceneObject* ForgeEngine::findSelected() {
    for (auto& o : objects_) {
        if (o.id == selectedId_) return &o;
    }
    return nullptr;
}

void ForgeEngine::onDrawFrame() {
    std::lock_guard<std::mutex> lock(mutex_);
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    if (!meshProgram_ || !gridProgram_ || !gizmoProgram_) return;

    Vec3 camPos = getCameraPosition();
    Mat4 vp = getViewProj();
    Vec3 lightDir = getEffectiveLightDir();

    drawGridAndAxes(vp);

    for (const auto& obj : objects_) {
        if (!obj.visible) continue;
        // Don't draw the active Camera mesh while looking through it!
        if (activeCameraId_ != -1 && obj.id == activeCameraId_) continue;
        drawObject(obj, vp, camPos, lightDir, obj.id == selectedId_);
    }

    if (auto* sel = findSelected(); sel && sel->visible && activeTool_ >= 1 && activeTool_ <= 3) {
        if (activeCameraId_ == -1 || sel->id != activeCameraId_) {
            drawGizmo(sel->position, vp);
        }
    }
}

void ForgeEngine::drawGridAndAxes(const Mat4& vp) {
    glUseProgram(gridProgram_);
    glUniformMatrix4fv(glGetUniformLocation(gridProgram_, "uVP"), 1, GL_FALSE, vp.m);
    glBindVertexArray(gridVao_);
    glLineWidth(1.5f);
    glDrawArrays(GL_LINES, 0, gridVertexCount_);
    glBindVertexArray(0);
}

void ForgeEngine::drawObject(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, const Vec3& lightDir, bool isSelected) {
    if (obj.vertices.empty() || obj.indices.empty()) return;

    GLuint vao, vbo, ebo;
    glGenVertexArrays(1, &vao);
    glGenBuffers(1, &vbo);
    glGenBuffers(1, &ebo);
    glBindVertexArray(vao);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
    glBufferData(GL_ELEMENT_ARRAY_BUFFER, obj.indices.size() * sizeof(uint32_t), obj.indices.data(), GL_STREAM_DRAW);

    Mat4 model = obj.getModelMatrix();
    Mat4 mvp = vp * model;

    glUseProgram(meshProgram_);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uModel"), 1, GL_FALSE, model.m);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uMVP"), 1, GL_FALSE, mvp.m);
    glUniform3f(glGetUniformLocation(meshProgram_, "uColor"), obj.color.x, obj.color.y, obj.color.z);
    glUniform3f(glGetUniformLocation(meshProgram_, "uCamPos"), camPos.x, camPos.y, camPos.z);
    glUniform3f(glGetUniformLocation(meshProgram_, "uLightDir"), lightDir.x, lightDir.y, lightDir.z);
    glUniform1i(glGetUniformLocation(meshProgram_, "uShadingMode"), shadingMode_);
    glUniform1i(glGetUniformLocation(meshProgram_, "uLightPreset"), lightPreset_);

    // Pass 1: Single Razor-Sharp Solid Blender-Orange Outline (NO translucent outer brown shadow!)
    if (isSelected && shadingMode_ != 0) {
        std::vector<Vertex> smoothVerts = buildSmoothNormalVertices(obj.vertices);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, smoothVerts.size() * sizeof(Vertex), smoothVerts.data(), GL_STREAM_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(3 * sizeof(float)));

        glEnable(GL_CULL_FACE);
        glCullFace(GL_FRONT);
        glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 1);
        glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.020f);
        glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
        glDisable(GL_CULL_FACE);
    }

    // Pass 2: Main 3D Object Mesh (or Sharp-Edge Wireframe)
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, obj.vertices.size() * sizeof(Vertex), obj.vertices.data(), GL_STREAM_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(3 * sizeof(float)));

    glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 0);
    glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.0f);

    if (shadingMode_ == 0) {
        std::vector<uint32_t> wireIdx = buildSharpWireframeIndices(obj);
        if (!wireIdx.empty()) {
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, wireIdx.size() * sizeof(uint32_t), wireIdx.data(), GL_STREAM_DRAW);
            if (isSelected) {
                glUniform3f(glGetUniformLocation(meshProgram_, "uColor"), 0.96f, 0.56f, 0.14f);
            }
            glLineWidth(1.8f);
            glDrawElements(GL_LINES, static_cast<GLsizei>(wireIdx.size()), GL_UNSIGNED_INT, 0);
        }
    } else {
        glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
    }

    // Pass 3: Orange Vertex Dots in Edit -> Vertex mode (for Mesh objects)
    if (isSelected && obj.objectType == 0 && appMode_ == 1 && editSubMode_ == 0) {
        glDisable(GL_DEPTH_TEST);
        glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 2);
        glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.005f);
        glDrawArrays(GL_POINTS, 0, static_cast<GLsizei>(obj.vertices.size()));
        glEnable(GL_DEPTH_TEST);
    }

    glBindVertexArray(0);
    glDeleteBuffers(1, &vbo);
    glDeleteBuffers(1, &ebo);
    glDeleteVertexArrays(1, &vao);
}

void ForgeEngine::drawGizmoMesh(const std::vector<float>& verts, const Vec3& color, float alpha, const Mat4& vp, GLenum mode) {
    if (verts.empty()) return;
    GLuint vao, vbo;
    glGenVertexArrays(1, &vao);
    glGenBuffers(1, &vbo);
    glBindVertexArray(vao);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, verts.size() * sizeof(float), verts.data(), GL_STREAM_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 3 * sizeof(float), (void*)0);

    glUseProgram(gizmoProgram_);
    glUniformMatrix4fv(glGetUniformLocation(gizmoProgram_, "uVP"), 1, GL_FALSE, vp.m);
    glUniform3f(glGetUniformLocation(gizmoProgram_, "uColor"), color.x, color.y, color.z);
    glUniform1f(glGetUniformLocation(gizmoProgram_, "uAlpha"), alpha);
    glDrawArrays(mode, 0, static_cast<GLsizei>(verts.size() / 3));

    glBindVertexArray(0);
    glDeleteBuffers(1, &vbo);
    glDeleteVertexArrays(1, &vao);
}

void ForgeEngine::drawGizmo(const Vec3& o, const Mat4& vp) {
    glDisable(GL_DEPTH_TEST);
    float s = gizmoScaleForOrigin(o);
    float sx, sy, sz;
    Vec3 camDir;
    computeCameraSigns(o, sx, sy, sz, camDir);

    // Camera-Facing Billboard Center Orientation Ring
    if (activeAxis_ == -1) {
        Vec3 worldUp = (std::abs(camDir.y) < 0.96f) ? Vec3(0.0f, 1.0f, 0.0f) : Vec3(1.0f, 0.0f, 0.0f);
        Vec3 camRight = cross(worldUp, camDir).normalized();
        Vec3 camUp = cross(camDir, camRight).normalized();
        std::vector<float> ringVerts;
        const int segs = 40;
        float r = s * 0.42f;
        for (int i = 0; i < segs; ++i) {
            float a = 2.0f * PI * i / segs;
            Vec3 pt = o + (camRight * std::cos(a) + camUp * std::sin(a)) * r;
            ringVerts.insert(ringVerts.end(), {pt.x, pt.y, pt.z});
        }
        glLineWidth(1.5f);
        drawGizmoMesh(ringVerts, {0.88f, 0.90f, 0.94f}, 0.28f, vp, GL_LINE_LOOP);
    }

    float shaftR = s * 0.015f;
    float headR = s * 0.072f;
    float headLen = s * 0.24f;
    float startOff = s * 0.18f;
    float shaftEnd = s * 0.88f;

    Vec3 colX = (activeAxis_ == 0) ? Vec3(1.0f, 0.45f, 0.45f) : Vec3(0.94f, 0.24f, 0.26f);
    Vec3 colY = (activeAxis_ == 1) ? Vec3(0.42f, 1.0f, 0.52f) : Vec3(0.22f, 0.80f, 0.36f);
    Vec3 colZ = (activeAxis_ == 2) ? Vec3(0.45f, 0.74f, 1.0f) : Vec3(0.20f, 0.54f, 0.98f);

    bool hideX = (activeAxis_ == -1 && std::abs(camDir.x) > 0.90f);
    bool hideY = (activeAxis_ == -1 && std::abs(camDir.y) > 0.90f);
    bool hideZ = (activeAxis_ == -1 && std::abs(camDir.z) > 0.90f);

    bool showX = (activeAxis_ == 0) || (activeAxis_ == -1 && !hideX);
    bool showY = (activeAxis_ == 1) || (activeAxis_ == -1 && !hideY);
    bool showZ = (activeAxis_ == 2) || (activeAxis_ == -1 && !hideZ);

    std::vector<float> vx, vy, vz;
    if (activeTool_ == 1) {
        if (showX) {
            Vec3 d{sx, 0, 0};
            buildCylinder(vx, o + d * startOff, o + d * shaftEnd, shaftR);
            buildCone(vx, o + d * shaftEnd, o + d * (shaftEnd + headLen), headR);
        }
        if (showY) {
            Vec3 d{0, sy, 0};
            buildCylinder(vy, o + d * startOff, o + d * shaftEnd, shaftR);
            buildCone(vy, o + d * shaftEnd, o + d * (shaftEnd + headLen), headR);
        }
        if (showZ) {
            Vec3 d{0, 0, sz};
            buildCylinder(vz, o + d * startOff, o + d * shaftEnd, shaftR);
            buildCone(vz, o + d * shaftEnd, o + d * (shaftEnd + headLen), headR);
        }
    } else if (activeTool_ == 2) {
        float rad = s * 0.78f;
        float tubeR = s * 0.019f;
        bool rShowX = (activeAxis_ == 0) || (activeAxis_ == -1 && std::abs(camDir.x) >= 0.16f);
        bool rShowY = (activeAxis_ == 1) || (activeAxis_ == -1 && std::abs(camDir.y) >= 0.16f);
        bool rShowZ = (activeAxis_ == 2) || (activeAxis_ == -1 && std::abs(camDir.z) >= 0.16f);
        if (rShowX) buildCurvedRotateArc(vx, o, {0, sy, 0}, {0, 0, sz}, rad, tubeR);
        if (rShowY) buildCurvedRotateArc(vy, o, {sx, 0, 0}, {0, 0, sz}, rad, tubeR);
        if (rShowZ) buildCurvedRotateArc(vz, o, {sx, 0, 0}, {0, sy, 0}, rad, tubeR);
    } else if (activeTool_ == 3) {
        float cubeH = s * 0.072f;
        if (showX) {
            Vec3 d{sx, 0, 0};
            buildCylinder(vx, o + d * startOff, o + d * shaftEnd, shaftR);
            buildSmallCube(vx, o + d * (shaftEnd + cubeH), cubeH);
        }
        if (showY) {
            Vec3 d{0, sy, 0};
            buildCylinder(vy, o + d * startOff, o + d * shaftEnd, shaftR);
            buildSmallCube(vy, o + d * (shaftEnd + cubeH), cubeH);
        }
        if (showZ) {
            Vec3 d{0, 0, sz};
            buildCylinder(vz, o + d * startOff, o + d * shaftEnd, shaftR);
            buildSmallCube(vz, o + d * (shaftEnd + cubeH), cubeH);
        }
    }

    drawGizmoMesh(vx, colX, 1.0f, vp);
    drawGizmoMesh(vy, colY, 1.0f, vp);
    drawGizmoMesh(vz, colZ, 1.0f, vp);
    glEnable(GL_DEPTH_TEST);
}

static float distPointToSegment(float px, float py, float ax, float ay, float bx, float by) {
    float vx = bx - ax, vy = by - ay;
    float wx = px - ax, wy = py - ay;
    float len2 = vx * vx + vy * vy;
    float t = (len2 > 1e-6f) ? std::clamp((wx * vx + wy * vy) / len2, 0.0f, 1.0f) : 0.0f;
    float cx = ax + t * vx, cy = ay + t * vy;
    return std::hypot(px - cx, py - cy);
}

int ForgeEngine::onTouchDown(float normX, float normY) {
    std::lock_guard<std::mutex> lock(mutex_);
    activeAxis_ = -1;
    undoPushedForDrag_ = false;
    dragAccum_ = 0.0f;
    auto* sel = findSelected();
    if (!sel || !sel->visible || activeTool_ < 1 || activeTool_ > 3) return -1;
    if (activeCameraId_ != -1 && sel->id == activeCameraId_) return -1;

    Mat4 vp = getViewProj();
    Vec3 o = sel->position;
    float s = gizmoScaleForOrigin(o);
    float sx, sy, sz;
    Vec3 camDir;
    computeCameraSigns(o, sx, sy, sz, camDir);

    float bestDist = 0.085f;
    int hit = -1;
    float signs[3] = {sx, sy, sz};

    if (activeTool_ == 1 || activeTool_ == 3) {
        bool hidden[3] = {
            std::abs(camDir.x) > 0.90f,
            std::abs(camDir.y) > 0.90f,
            std::abs(camDir.z) > 0.90f
        };
        Vec3 dirs[3] = {{sx, 0, 0}, {0, sy, 0}, {0, 0, sz}};
        for (int i = 0; i < 3; ++i) {
            if (hidden[i]) continue;
            Vec3 spStart = projectToScreen(o + dirs[i] * (s * 0.18f), vp);
            Vec3 spTip = projectToScreen(o + dirs[i] * (s * 1.12f), vp);
            float d = distPointToSegment(normX, normY, spStart.x, spStart.y, spTip.x, spTip.y);
            if (d < bestDist) { bestDist = d; hit = i; }
        }
    } else if (activeTool_ == 2) {
        float rad = s * 0.78f;
        bool arcHidden[3] = {
            std::abs(camDir.x) < 0.16f,
            std::abs(camDir.y) < 0.16f,
            std::abs(camDir.z) < 0.16f
        };
        Vec3 us[3] = {{0, sy, 0}, {sx, 0, 0}, {sx, 0, 0}};
        Vec3 vs[3] = {{0, 0, sz}, {0, 0, sz}, {0, sy, 0}};
        for (int axis = 0; axis < 3; ++axis) {
            if (arcHidden[axis]) continue;
            for (int k = 0; k < 6; ++k) {
                float d0 = deg2rad(18.0f + 54.0f * k / 6.0f);
                float d1 = deg2rad(18.0f + 54.0f * (k + 1) / 6.0f);
                Vec3 a = projectToScreen(o + (us[axis] * std::cos(d0) + vs[axis] * std::sin(d0)) * rad, vp);
                Vec3 b = projectToScreen(o + (us[axis] * std::cos(d1) + vs[axis] * std::sin(d1)) * rad, vp);
                float dist = distPointToSegment(normX, normY, a.x, a.y, b.x, b.y);
                if (dist < bestDist) { bestDist = dist; hit = axis; }
            }
        }
    }

    activeAxis_ = hit;
    if (hit != -1) {
        dragStartPos_ = sel->position;
        dragStartRot_ = sel->rotation;
        dragStartScl_ = sel->scale;
        dragAxisSign_ = signs[hit];
    }
    return activeAxis_;
}

void ForgeEngine::onTouchDrag(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (activeAxis_ == -1) {
        if (activeCameraId_ != -1) {
            // Look-around directly adjusts active scene camera's rotation!
            for (auto& o : objects_) {
                if (o.id == activeCameraId_) {
                    o.rotation.y -= dx * 0.25f;
                    o.rotation.x = std::clamp(o.rotation.x - dy * 0.22f, -85.0f, 85.0f);
                    break;
                }
            }
            return;
        }
        yaw_ -= dx * 0.35f;
        pitch_ = std::clamp(pitch_ + dy * 0.30f, -85.0f, 85.0f);
        return;
    }

    auto* sel = findSelected();
    if (!sel) return;
    if (!undoPushedForDrag_) {
        pushUndoSnapshot();
        undoPushedForDrag_ = true;
    }

    Mat4 vp = getViewProj();
    Vec3 axisVec = (activeAxis_ == 0) ? Vec3(1, 0, 0) : (activeAxis_ == 1 ? Vec3(0, 1, 0) : Vec3(0, 0, 1));
    Vec3 spO = projectToScreen(sel->position, vp);
    Vec3 spA = projectToScreen(sel->position + axisVec, vp);
    float screenX = (spA.x - spO.x) * width_;
    float screenY = (spA.y - spO.y) * height_;
    float slen = std::hypot(screenX, screenY);
    float proj = (slen > 1e-3f) ? ((dx * screenX + dy * screenY) / slen) : (dx - dy);

    if (activeTool_ == 1) {
        float speed = distance_ * 0.0024f;
        dragAccum_ += proj * speed;
        float applied = snapEnabled_ ? (std::round(dragAccum_ / 0.5f) * 0.5f) : dragAccum_;
        sel->position = dragStartPos_ + axisVec * applied;
    } else if (activeTool_ == 2) {
        dragAccum_ += (dx - dy) * 0.55f;
        float applied = snapEnabled_ ? (std::round(dragAccum_ / 15.0f) * 15.0f) : dragAccum_;
        sel->rotation = dragStartRot_;
        if (activeAxis_ == 0) sel->rotation.x += applied;
        else if (activeAxis_ == 1) sel->rotation.y += applied;
        else sel->rotation.z += applied;
    } else if (activeTool_ == 3) {
        dragAccum_ += (proj * dragAxisSign_) * 0.0055f;
        float applied = snapEnabled_ ? (std::round(dragAccum_ / 0.25f) * 0.25f) : dragAccum_;
        sel->scale = dragStartScl_;
        if (activeAxis_ == 0) sel->scale.x = std::clamp(dragStartScl_.x + applied, 0.05f, 25.0f);
        else if (activeAxis_ == 1) sel->scale.y = std::clamp(dragStartScl_.y + applied, 0.05f, 25.0f);
        else sel->scale.z = std::clamp(dragStartScl_.z + applied, 0.05f, 25.0f);
    }
}

void ForgeEngine::onTouchUp() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeAxis_ = -1;
    undoPushedForDrag_ = false;
    dragAccum_ = 0.0f;
}

void ForgeEngine::orbit(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (activeCameraId_ != -1) {
        for (auto& o : objects_) {
            if (o.id == activeCameraId_) {
                o.rotation.y -= dx * 0.25f;
                o.rotation.x = std::clamp(o.rotation.x - dy * 0.22f, -85.0f, 85.0f);
                break;
            }
        }
        return;
    }
    yaw_ -= dx * 0.35f;
    pitch_ = std::clamp(pitch_ + dy * 0.30f, -85.0f, 85.0f);
}

void ForgeEngine::pan(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (activeCameraId_ != -1) {
        for (auto& o : objects_) {
            if (o.id == activeCameraId_) {
                Mat4 rotMat = Mat4::modelMatrix({0, 0, 0}, o.rotation, {1, 1, 1});
                Vec3 right = rotMat.transformPoint({1.0f, 0.0f, 0.0f}).normalized();
                Vec3 up = rotMat.transformPoint({0.0f, 1.0f, 0.0f}).normalized();
                o.position = o.position - right * (dx * 0.008f) + up * (dy * 0.008f);
                break;
            }
        }
        return;
    }
    float ry = deg2rad(yaw_);
    Vec3 right{std::cos(ry), 0.0f, -std::sin(ry)};
    Vec3 up{0.0f, 1.0f, 0.0f};
    float speed = distance_ * 0.0018f;
    target_ = target_ - right * (dx * speed) + up * (dy * speed);
}

void ForgeEngine::zoom(float scaleFactor) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (scaleFactor > 0.01f) {
        if (activeCameraId_ != -1) {
            for (auto& o : objects_) {
                if (o.id == activeCameraId_) {
                    Mat4 rotMat = Mat4::modelMatrix({0, 0, 0}, o.rotation, {1, 1, 1});
                    Vec3 forward = rotMat.transformPoint({0.0f, 0.0f, -1.0f}).normalized();
                    o.position = o.position + forward * ((scaleFactor - 1.0f) * 2.5f);
                    break;
                }
            }
            return;
        }
        distance_ = std::clamp(distance_ / scaleFactor, 1.2f, 45.0f);
    }
}

void ForgeEngine::resetCamera() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    yaw_ = 42.0f; pitch_ = 28.0f; distance_ = 5.0f;
    if (auto* sel = findSelected()) target_ = sel->position;
    else target_ = {0.0f, 0.5f, 0.0f};
}

void ForgeEngine::setCameraPreset(int preset) {
    if (preset == 0) { resetCamera(); return; }
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    if (preset == 1) { yaw_ = 0.0f; pitch_ = 0.0f; }
    else if (preset == 2) { yaw_ = 90.0f; pitch_ = 0.0f; }
    else if (preset == 3) { yaw_ = 0.0f; pitch_ = 85.0f; }
}

void ForgeEngine::setOrtho(bool ortho) {
    std::lock_guard<std::mutex> lock(mutex_);
    isOrtho_ = ortho;
}

void ForgeEngine::setSnapEnabled(bool enabled) {
    std::lock_guard<std::mutex> lock(mutex_);
    snapEnabled_ = enabled;
}

void ForgeEngine::setActiveCameraView(int cameraId) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (cameraId <= 0) {
        activeCameraId_ = -1;
        return;
    }
    if (const auto* cam = findObjectByIdConst(cameraId); cam && cam->objectType == 1) {
        activeCameraId_ = cameraId;
    } else {
        activeCameraId_ = -1;
    }
}

void ForgeEngine::tapSelect(float normX, float normY) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (objects_.empty()) return;
    Mat4 vp = getViewProj();
    float bestDist = 0.18f;
    int bestId = -1;
    for (const auto& o : objects_) {
        if (!o.visible) continue;
        if (activeCameraId_ != -1 && o.id == activeCameraId_) continue;
        Vec3 sp = projectToScreen(o.position, vp);
        float d = std::hypot(sp.x - normX, sp.y - normY);
        if (d < bestDist) { bestDist = d; bestId = o.id; }
    }
    if (bestId != -1) selectedId_ = bestId;
}

void ForgeEngine::pushUndoSnapshot() {
    undoStack_.push_back(objects_);
    if (undoStack_.size() > 30) undoStack_.erase(undoStack_.begin());
    redoStack_.clear();
}

bool ForgeEngine::undo() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (undoStack_.empty()) return false;
    redoStack_.push_back(objects_);
    objects_ = undoStack_.back();
    undoStack_.pop_back();
    if (!findSelected() && !objects_.empty()) selectedId_ = objects_.back().id;
    if (activeCameraId_ != -1 && !findObjectByIdConst(activeCameraId_)) activeCameraId_ = -1;
    return true;
}

bool ForgeEngine::redo() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (redoStack_.empty()) return false;
    undoStack_.push_back(objects_);
    objects_ = redoStack_.back();
    redoStack_.pop_back();
    if (!findSelected() && !objects_.empty()) selectedId_ = objects_.back().id;
    return true;
}

static const char* kPrimitiveNames[22] = {
    "Cube", "Sphere", "Cylinder", "Cone", "Plane", "Torus", "Pyramid", "Capsule",
    "Circle2D", "Triangle2D", "Ring2D", "Star2D", "Arch2D", "Hexagon2D",
    "ToyCar", "PineTree", "CozyHouse", "Rocket", "Chair", "Human",
    "Camera", "Light"
};

void ForgeEngine::resetScene(int starterPrimitiveType) {
    std::lock_guard<std::mutex> lock(mutex_);
    objects_.clear();
    undoStack_.clear();
    redoStack_.clear();
    nextId_ = 1;
    nextCameraNum_ = 1;
    nextLightNum_ = 1;
    selectedId_ = -1;
    activeCameraId_ = -1;
    activeAxis_ = -1;
    yaw_ = 42.0f;
    pitch_ = 28.0f;
    distance_ = 5.0f;
    target_ = {0.0f, 0.5f, 0.0f};

    if (starterPrimitiveType >= 0 && starterPrimitiveType < 22) {
        int id = nextId_++;
        std::string nm = kPrimitiveNames[starterPrimitiveType];
        if (starterPrimitiveType == 20) nm = std::to_string(nextCameraNum_++);
        else if (starterPrimitiveType == 21) nm = "Light " + std::to_string(nextLightNum_++);
        SceneObject obj = createPrimitive(
            static_cast<PrimitiveType>(starterPrimitiveType),
            id,
            nm
        );
        objects_.push_back(obj);
        selectedId_ = id;
        target_ = obj.position;
    }
}

int ForgeEngine::addPrimitive(int primitiveType) {
    std::lock_guard<std::mutex> lock(mutex_);
    pushUndoSnapshot();
    int idx = std::clamp(primitiveType, 0, 21);
    int id = nextId_++;
    std::string nm;
    if (idx == 20) {
        // Numbered camera default ("1", "2", "3"...) as requested, manually renameable anytime!
        nm = "Cam " + std::to_string(nextCameraNum_++);
    } else if (idx == 21) {
        nm = "Light " + std::to_string(nextLightNum_++);
    } else {
        nm = std::string(kPrimitiveNames[idx]) + "." + std::to_string(id);
    }
    SceneObject obj = createPrimitive(static_cast<PrimitiveType>(idx), id, nm);
    if (idx < 20 && !objects_.empty()) {
        obj.position.x = ((id - 1) % 3) * 0.85f - 0.85f;
    } else if (idx == 20) {
        // Offset multiple cameras slightly so they don't stack directly on top of each other
        obj.position.x = (nextCameraNum_ - 2) * 1.4f;
    }
    objects_.push_back(obj);
    selectedId_ = id;
    return id;
}

int ForgeEngine::importOBJ(const std::string& objText, const std::string& name) {
    std::lock_guard<std::mutex> lock(mutex_);
    SceneObject obj;
    int id = nextId_;
    std::string cleanName = name.empty() ? ("ImportedOBJ." + std::to_string(id)) : name;
    if (!importOBJMesh(objText, id, cleanName, obj)) return -1;
    pushUndoSnapshot();
    nextId_++;
    objects_.push_back(std::move(obj));
    selectedId_ = id;
    target_ = objects_.back().position;
    return id;
}

int ForgeEngine::importSTL(const uint8_t* data, size_t size, const std::string& name) {
    std::lock_guard<std::mutex> lock(mutex_);
    SceneObject obj;
    int id = nextId_;
    std::string cleanName = name.empty() ? ("ImportedSTL." + std::to_string(id)) : name;
    if (!importSTLMesh(data, size, id, cleanName, obj)) return -1;
    pushUndoSnapshot();
    nextId_++;
    objects_.push_back(std::move(obj));
    selectedId_ = id;
    target_ = objects_.back().position;
    return id;
}

bool ForgeEngine::loadF3D(const std::string& jsonText) {
    std::lock_guard<std::mutex> lock(mutex_);
    std::vector<SceneObject> loaded;
    int newNextId = 1;
    if (!importSceneFromF3D(jsonText, loaded, newNextId)) return false;
    objects_ = std::move(loaded);
    nextId_ = std::max(newNextId, 1);
    int camCount = 0, lightCount = 0;
    for (const auto& o : objects_) {
        if (o.objectType == 1) camCount++;
        if (o.objectType == 2) lightCount++;
    }
    nextCameraNum_ = camCount + 1;
    nextLightNum_ = lightCount + 1;
    undoStack_.clear();
    redoStack_.clear();
    activeAxis_ = -1;
    activeCameraId_ = -1;
    selectedId_ = objects_.empty() ? -1 : objects_.front().id;
    yaw_ = 42.0f;
    pitch_ = 28.0f;
    distance_ = 5.0f;
    target_ = objects_.empty() ? Vec3{0.0f, 0.5f, 0.0f} : objects_.front().position;
    return true;
}

void ForgeEngine::renameObject(int id, const std::string& newName) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (newName.empty()) return;
    for (auto& o : objects_) {
        if (o.id == id) {
            o.name = newName;
            break;
        }
    }
}

void ForgeEngine::duplicateSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    auto* sel = findSelected();
    if (!sel) return;
    pushUndoSnapshot();
    SceneObject copy = *sel;
    copy.id = nextId_++;
    copy.name = sel->name + "_copy";
    copy.position.x += 0.9f;
    objects_.push_back(copy);
    selectedId_ = copy.id;
}

void ForgeEngine::deleteSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (objects_.empty()) return;
    pushUndoSnapshot();
    if (selectedId_ == activeCameraId_) activeCameraId_ = -1;
    objects_.erase(std::remove_if(objects_.begin(), objects_.end(),
        [&](const SceneObject& o) { return o.id == selectedId_; }), objects_.end());
    selectedId_ = objects_.empty() ? -1 : objects_.back().id;
}

void ForgeEngine::selectObjectById(int id) { std::lock_guard<std::mutex> l(mutex_); selectedId_ = id; }

void ForgeEngine::toggleObjectVisibility(int id) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id) { o.visible = !o.visible; break; }
    }
}

void ForgeEngine::resetSelectedOrigin() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->position = {0.0f, 0.5f, 0.0f};
        sel->rotation = {0.0f, 0.0f, 0.0f};
    }
}

void ForgeEngine::setTransform(float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->position = {px, py, pz};
        sel->rotation = {rx, ry, rz};
        sel->scale = {std::max(0.05f, sx), std::max(0.05f, sy), std::max(0.05f, sz)};
    }
}

void ForgeEngine::setSelectedColor(float r, float g, float b) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->color = {r, g, b};
    }
}

void ForgeEngine::applyExtrude(float distance) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) { pushUndoSnapshot(); extrudeTopFace(*sel, distance); }
}

void ForgeEngine::applyInset(float factor) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) { pushUndoSnapshot(); insetTopFace(*sel, factor); }
}

void ForgeEngine::applySubdivide() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) { pushUndoSnapshot(); subdivideMesh(*sel); }
}

void ForgeEngine::setAppMode(int mode) { std::lock_guard<std::mutex> l(mutex_); appMode_ = mode; }
void ForgeEngine::setEditSubMode(int subMode) { std::lock_guard<std::mutex> l(mutex_); editSubMode_ = subMode; }
void ForgeEngine::setActiveTool(int tool) { std::lock_guard<std::mutex> l(mutex_); activeTool_ = tool; activeAxis_ = -1; }
void ForgeEngine::setShadingMode(int mode) { std::lock_guard<std::mutex> l(mutex_); shadingMode_ = mode; }
void ForgeEngine::setLightPreset(int preset) { std::lock_guard<std::mutex> l(mutex_); lightPreset_ = std::clamp(preset, 0, 3); }

std::string ForgeEngine::getSceneStateJson() {
    std::lock_guard<std::mutex> lock(mutex_);
    int totalTris = 0;
    for (const auto& o : objects_) if (o.visible && o.objectType == 0) totalTris += o.triangleCount();
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(2);
    ss << "{\"selectedId\":" << selectedId_
       << ",\"activeAxis\":" << activeAxis_
       << ",\"activeCameraId\":" << activeCameraId_
       << ",\"lightPreset\":" << lightPreset_
       << ",\"totalTris\":" << totalTris
       << ",\"isOrtho\":" << (isOrtho_ ? "true" : "false")
       << ",\"snapEnabled\":" << (snapEnabled_ ? "true" : "false")
       << ",\"canUndo\":" << (undoStack_.empty() ? "false" : "true")
       << ",\"canRedo\":" << (redoStack_.empty() ? "false" : "true")
       << ",\"objects\":[";
    for (size_t i = 0; i < objects_.size(); ++i) {
        const auto& o = objects_[i];
        ss << "{\"id\":" << o.id
           << ",\"type\":" << o.objectType
           << ",\"name\":\"" << escapeJson(o.name) << "\""
           << ",\"visible\":" << (o.visible ? "true" : "false")
           << ",\"px\":" << o.position.x << ",\"py\":" << o.position.y << ",\"pz\":" << o.position.z
           << ",\"rx\":" << o.rotation.x << ",\"ry\":" << o.rotation.y << ",\"rz\":" << o.rotation.z
           << ",\"sx\":" << o.scale.x << ",\"sy\":" << o.scale.y << ",\"sz\":" << o.scale.z
           << ",\"cr\":" << o.color.x << ",\"cg\":" << o.color.y << ",\"cb\":" << o.color.z
           << ",\"tris\":" << o.triangleCount() << "}"
           << (i + 1 < objects_.size() ? "," : "");
    }
    ss << "]}";
    return ss.str();
}

std::string ForgeEngine::exportOBJ() {
    std::lock_guard<std::mutex> lock(mutex_);
    return exportSceneToOBJ(objects_);
}

std::string ForgeEngine::exportF3D() {
    std::lock_guard<std::mutex> lock(mutex_);
    return exportSceneToF3D(objects_);
}

} // namespace forge
