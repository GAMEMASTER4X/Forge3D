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

// Clip-space / Screen-space uniform outline shader: NEVER explodes at 100x scale!
static const char* kMeshVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat4 uVP;
uniform mat3 uNormalMat;
uniform float uOutlineExpand;
uniform float uAspect;
out vec3 vNormal;
out vec3 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vec3 worldN = normalize(uNormalMat * aNormal);
    vNormal = worldN;
    vec4 clipPos = uMVP * vec4(aPos, 1.0);
    if (uOutlineExpand > 0.0) {
        vec4 clipN = uVP * vec4(worldN, 0.0);
        vec2 dir2 = clipN.xy;
        float len2 = length(dir2);
        vec2 screenN = (len2 > 1e-5) ? (dir2 / len2) : vec2(0.0, 1.0);
        clipPos.xy += vec2(screenN.x / max(uAspect, 0.2), screenN.y) * (uOutlineExpand * clipPos.w);
        if (uOutlineExpand > 0.003) {
            clipPos.z += 0.0025 * clipPos.w;
        }
    } else if (uOutlineExpand < 0.0) {
        clipPos.z += uOutlineExpand * clipPos.w;
    }
    gl_Position = clipPos;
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
uniform int uLightPreset;
uniform int uPassType;    // 0=mesh, 1=solid orange outline, 2=vertex dots, 3=wireframe overlay
uniform float uRoughness;
uniform float uMetallic;
uniform float uEmission;
uniform float uAlpha;
uniform int uSceneLightCount;
uniform vec3 uSceneLightPos[4];
uniform vec3 uSceneLightCol[4];
uniform float uSceneLightInt[4];
uniform int uSceneLightType[4];
out vec4 FragColor;

void main() {
    if (uPassType == 1) {
        FragColor = vec4(0.98, 0.52, 0.06, 1.0);
        return;
    }
    if (uPassType == 2) {
        vec2 c = gl_PointCoord - vec2(0.5);
        if (dot(c, c) > 0.25) discard;
        FragColor = vec4(1.0, 0.58, 0.10, 1.0);
        return;
    }
    if (uPassType == 3) {
        FragColor = vec4(0.08, 0.09, 0.11, 0.88);
        return;
    }

    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    if (uShadingMode == 0) {
        FragColor = vec4(uColor * 0.92, 1.0);
        return;
    }
    if (uShadingMode == 1 || uShadingMode == 4 || uShadingMode == 5) {
        float hemi = 0.56 + 0.44 * clamp(dot(N, normalize(vec3(0.4, -0.5, 0.85))), -0.3, 1.0);
        FragColor = vec4(uColor * hemi + uColor * uEmission * 0.4, uAlpha);
        return;
    }

    float rough = clamp(uRoughness, 0.05, 1.0);
    float metal = clamp(uMetallic, 0.0, 1.0);
    float specPower = mix(96.0, 6.0, rough * rough);
    float specBoost = mix(0.85, 0.08, rough);
    if (uShadingMode == 3) {
        specPower = max(specPower, 48.0);
        specBoost = max(specBoost, 0.55);
    }

    vec3 diffuseTint = uColor * (1.0 - metal * 0.72);
    vec3 specTint = mix(vec3(1.0), uColor, metal);

    float ambient = 0.24;
    vec3 envTint = vec3(1.0);
    float rimStrength = (uShadingMode == 3) ? 0.36 : 0.14;
    if (uLightPreset == 1) {
        envTint = vec3(1.06, 0.96, 0.84);
        ambient = 0.22;
    } else if (uLightPreset == 2) {
        envTint = vec3(0.88, 0.96, 1.08);
        ambient = 0.18;
        rimStrength = 0.44;
    } else if (uLightPreset == 3) {
        ambient = 0.48;
    }

    vec3 accumDiff = vec3(0.0);
    vec3 accumSpec = vec3(0.0);

    if (uSceneLightCount > 0) {
        for (int i = 0; i < 4; ++i) {
            if (i >= uSceneLightCount) break;
            vec3 L;
            float atten = 1.0;
            if (uSceneLightType[i] == 1) {
                // Sun light (directional)
                L = normalize(uSceneLightPos[i]);
            } else {
                vec3 toL = uSceneLightPos[i] - vWorldPos;
                float dist = length(toL);
                L = (dist > 1e-4) ? (toL / dist) : vec3(0.0, 0.0, 1.0);
                atten = 1.0 / (1.0 + 0.045 * dist * dist);
            }
            float ndl = max(dot(N, L), 0.0);
            vec3 H = normalize(L + V);
            float sp = pow(max(dot(N, H), 0.0), specPower) * specBoost;
            vec3 lCol = uSceneLightCol[i] * uSceneLightInt[i] * atten;
            accumDiff += lCol * ndl * 0.78;
            accumSpec += lCol * sp;
        }
        // Subtle fill bounce so shadows aren't pitch black
        float fill = max(dot(N, normalize(vec3(-0.4, 0.6, 0.5))), 0.0) * 0.18;
        accumDiff += vec3(fill);
    } else {
        vec3 L1 = normalize(uLightDir);
        vec3 L2 = normalize(vec3(-4.0, 3.0, 2.5));
        float keyStrength = (uLightPreset == 1) ? 0.82 : ((uLightPreset == 3) ? 0.48 : 0.72);
        float d1 = max(dot(N, L1), 0.0) * keyStrength;
        float d2 = max(dot(N, L2), 0.0) * 0.28;
        vec3 H = normalize(L1 + V);
        float sp = pow(max(dot(N, H), 0.0), specPower) * specBoost;
        accumDiff = envTint * (d1 + d2);
        accumSpec = envTint * sp;
    }

    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * rimStrength;
    vec3 col = diffuseTint * (envTint * ambient + accumDiff)
             + specTint * accumSpec
             + vec3(rim)
             + uColor * uEmission;
    FragColor = vec4(clamp(col, 0.0, 1.0), uAlpha);
}
)";

// Blender Z-Up XY Ground Grid (fades smoothly along XY radius)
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
    float dist = length(vWorldPos.xy);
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

// Fullscreen gradient studio backdrop shader (0 VBOs needed)
static const char* kBackdropVert = R"(#version 300 es
out float vT;
void main() {
    vec2 pos = (gl_VertexID == 0) ? vec2(-1.0, -1.0)
             : (gl_VertexID == 1) ? vec2( 3.0, -1.0)
                                  : vec2(-1.0,  3.0);
    vT = clamp(pos.y * 0.5 + 0.5, 0.0, 1.0);
    gl_Position = vec4(pos, 0.9999, 1.0);
}
)";

static const char* kBackdropFrag = R"(#version 300 es
precision mediump float;
in float vT;
uniform vec3 uTopCol;
uniform vec3 uBotCol;
out vec4 FragColor;
void main() {
    FragColor = vec4(mix(uBotCol, uTopCol, smoothstep(0.0, 1.0, vT)), 1.0);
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

static void pushLineSeg(std::vector<float>& out, Vec3 a, Vec3 b) {
    out.insert(out.end(), {a.x, a.y, a.z, b.x, b.y, b.z});
}

static void buildCylinder(std::vector<float>& out, Vec3 p0, Vec3 p1, float r, int segs = 10) {
    Vec3 axis = (p1 - p0).normalized();
    Vec3 ref = (std::abs(axis.z) < 0.9f) ? Vec3(0, 0, 1) : Vec3(1, 0, 0);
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
    Vec3 ref = (std::abs(axis.z) < 0.9f) ? Vec3(0, 0, 1) : Vec3(1, 0, 0);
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
        PosKey ka, kb;
        Vec3 n1;
        int count;
        bool sharp;
    };
    auto makePos = [&](uint32_t idx) -> PosKey {
        const auto& v = obj.vertices[idx];
        return {std::llround(v.x * 1000.0), std::llround(v.y * 1000.0), std::llround(v.z * 1000.0)};
    };

    std::map<EdgeKey, EdgeRec> edges;
    std::map<PosKey, int> vertexTriDegree;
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
            vertexTriDegree[ku]++;
            EdgeKey ek = (ku < kv) ? EdgeKey{ku, kv} : EdgeKey{kv, ku};
            auto it = edges.find(ek);
            if (it == edges.end()) {
                edges[ek] = {u, v, ku, kv, fn, 1, false};
            } else {
                it->second.count++;
                if (dot(it->second.n1, fn) < 0.995f) {
                    it->second.sharp = true;
                }
            }
        }
    }

    // Smart Topology: show boundary edges, crease/quad edges, AND radial fan spokes (e.g. cylinder caps with degree >= 7)
    // while hiding interior diagonals of flat quads!
    std::vector<uint32_t> lineIdx;
    lineIdx.reserve(edges.size() * 2);
    for (const auto& kv : edges) {
        const auto& rec = kv.second;
        bool isFanSpoke = (vertexTriDegree[rec.ka] >= 7 || vertexTriDegree[rec.kb] >= 7);
        if (rec.count == 1 || rec.sharp || isFanSpoke) {
            lineIdx.push_back(rec.a);
            lineIdx.push_back(rec.b);
        }
    }
    return lineIdx;
}

static std::vector<uint32_t> buildAllTriangleWireframeIndices(const SceneObject& obj) {
    using PosKey = std::tuple<long long, long long, long long>;
    using EdgeKey = std::pair<PosKey, PosKey>;
    auto makePos = [&](uint32_t idx) -> PosKey {
        const auto& v = obj.vertices[idx];
        return {std::llround(v.x * 1000.0), std::llround(v.y * 1000.0), std::llround(v.z * 1000.0)};
    };
    std::map<EdgeKey, std::pair<uint32_t, uint32_t>> edges;
    for (size_t i = 0; i + 2 < obj.indices.size(); i += 3) {
        uint32_t tri[3] = {obj.indices[i], obj.indices[i + 1], obj.indices[i + 2]};
        if (tri[0] >= obj.vertices.size() || tri[1] >= obj.vertices.size() || tri[2] >= obj.vertices.size()) continue;
        for (int e = 0; e < 3; ++e) {
            uint32_t u = tri[e];
            uint32_t v = tri[(e + 1) % 3];
            PosKey ku = makePos(u);
            PosKey kv = makePos(v);
            EdgeKey ek = (ku < kv) ? EdgeKey{ku, kv} : EdgeKey{kv, ku};
            if (edges.find(ek) == edges.end()) {
                edges[ek] = {u, v};
            }
        }
    }
    std::vector<uint32_t> lineIdx;
    lineIdx.reserve(edges.size() * 2);
    for (const auto& kv : edges) {
        lineIdx.push_back(kv.second.first);
        lineIdx.push_back(kv.second.second);
    }
    return lineIdx;
}

ForgeEngine::ForgeEngine() {
    resetScene(0);
}

void ForgeEngine::onSurfaceCreated() {
    std::lock_guard<std::mutex> lock(mutex_);
    glClearColor(0.118f, 0.118f, 0.125f, 1.0f);
    glEnable(GL_DEPTH_TEST);
    glDepthFunc(GL_LEQUAL);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    objectTextures_.clear();
    initShaders();
    initGrid();
    LOGI("Forge3D Phase 1.11 (Blender Z-Up) OpenGL ES 3.0 initialized");
}

void ForgeEngine::onSurfaceChanged(int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);
    width_ = std::max(1, width);
    height_ = std::max(1, height);
    glViewport(0, 0, width_, height_);
}


static const char* kImagePlaneVS = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec2 aUv;
uniform mat4 uMVP;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
)";

static const char* kImagePlaneFS = R"(#version 300 es
precision mediump float;
in vec2 vUv;
uniform sampler2D uTex;
uniform float uAlpha;
out vec4 fragColor;
void main() {
    vec4 tex = texture(uTex, vUv);
    fragColor = vec4(tex.rgb, tex.a * uAlpha);
}
)";

void ForgeEngine::initShaders() {
    meshProgram_ = linkProgram(kMeshVert, kMeshFrag);
    gridProgram_ = linkProgram(kGridVert, kGridFrag);
    gizmoProgram_ = linkProgram(kGizmoVert, kGizmoFrag);
    backdropProgram_ = linkProgram(kBackdropVert, kBackdropFrag);
}

// True Blender Z-Up Ground Grid on XY plane (Z=0): X=Red, Y=Green, Z=Blue UP!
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
            // Red X axis & Green Y axis on XY ground plane (Z = 0)
            pushLine({-lim, 0, 0}, {lim, 0, 0}, {0.86f, 0.26f, 0.28f});
            pushLine({0, -lim, 0}, {0, lim, 0}, {0.26f, 0.74f, 0.36f});
        } else {
            Vec3 c = (i % 2 == 0) ? Vec3(0.28f, 0.28f, 0.32f) : Vec3(0.20f, 0.20f, 0.23f);
            pushLine({-lim, p, 0}, {lim, p, 0}, c);
            pushLine({p, -lim, 0}, {p, lim, 0}, c);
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

// Blender Z-Up Orbit Camera: yaw around +Z, pitch from XY plane toward +Z
Vec3 ForgeEngine::getCameraPosition() const {
    if (activeCameraId_ != -1) {
        if (const auto* camObj = findObjectByIdConst(activeCameraId_)) {
            return camObj->position;
        }
    }
    float ry = deg2rad(yaw_);
    float rp = deg2rad(pitch_);
    float cx = distance_ * std::cos(rp) * std::cos(ry);
    float cy = distance_ * std::cos(rp) * std::sin(ry);
    float cz = distance_ * std::sin(rp);
    return target_ + Vec3(cx, cy, cz);
}

Mat4 ForgeEngine::getViewProj() const {
    float aspect = float(width_) / float(height_);
    Mat4 proj;
    if (activeCameraId_ != -1) {
        if (const auto* camObj = findObjectByIdConst(activeCameraId_)) {
            proj = Mat4::perspective(std::clamp(camObj->cameraFov, 20.0f, 100.0f), aspect, 0.05f, 150.0f);
            Mat4 rotMat = Mat4::modelMatrix({0, 0, 0}, camObj->rotation, {1, 1, 1});
            // In Z-Up, Scene Camera looks along local +Y with local +Z up
            Vec3 forward = rotMat.transformPoint({0.0f, 1.0f, 0.0f}).normalized();
            Vec3 up = rotMat.transformPoint({0.0f, 0.0f, 1.0f}).normalized();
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
    Vec3 eye = getCameraPosition();
    Vec3 upVec = (std::abs(pitch_) > 87.5f)
        ? Vec3(-std::cos(deg2rad(yaw_)), -std::sin(deg2rad(yaw_)), 0.0f)
        : Vec3(0.0f, 0.0f, 1.0f);
    Mat4 view = Mat4::lookAt(eye, target_, upVec);
    return proj * view;
}

Vec3 ForgeEngine::getEffectiveLightDir() const {
    for (const auto& o : objects_) {
        if (o.visible && o.objectType == 2) {
            Vec3 d = o.position;
            if (d.length() > 0.05f) return d.normalized();
        }
    }
    if (lightPreset_ == 1) return Vec3(5.0f, -2.5f, 4.2f).normalized();
    if (lightPreset_ == 2) return Vec3(-3.5f, 3.0f, 4.5f).normalized();
    if (lightPreset_ == 3) return Vec3(1.0f, -1.5f, 6.0f).normalized();
    return Vec3(3.2f, -3.8f, 5.5f).normalized();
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
    sy = (camDir.y >= 0.0f) ? 1.0f : -1.0f;
    sz = (camDir.z >= -0.25f) ? 1.0f : -1.0f; // Z is Vertical UP!
}

SceneObject* ForgeEngine::findSelected() {
    for (auto& o : objects_) {
        if (o.id == selectedId_) return &o;
    }
    return nullptr;
}

void ForgeEngine::drawBackdrop() {
    if (!backdropProgram_) return;
    Vec3 topCol{0.118f, 0.118f, 0.125f};
    Vec3 botCol{0.095f, 0.096f, 0.104f};
    if (backdropPreset_ == 1) { // Twilight Sky
        topCol = {0.09f, 0.11f, 0.22f};
        botCol = {0.24f, 0.17f, 0.26f};
    } else if (backdropPreset_ == 2) { // Daylight Sky
        topCol = {0.32f, 0.54f, 0.80f};
        botCol = {0.72f, 0.82f, 0.90f};
    } else if (backdropPreset_ == 3) { // Blueprint Studio
        topCol = {0.06f, 0.12f, 0.22f};
        botCol = {0.09f, 0.18f, 0.30f};
    }
    glDisable(GL_DEPTH_TEST);
    glDepthMask(GL_FALSE);
    glUseProgram(backdropProgram_);
    glUniform3f(glGetUniformLocation(backdropProgram_, "uTopCol"), topCol.x, topCol.y, topCol.z);
    glUniform3f(glGetUniformLocation(backdropProgram_, "uBotCol"), botCol.x, botCol.y, botCol.z);
    glDrawArrays(GL_TRIANGLES, 0, 3);
    glDepthMask(GL_TRUE);
    glEnable(GL_DEPTH_TEST);
}

void ForgeEngine::onDrawFrame() {
    std::lock_guard<std::mutex> lock(mutex_);
    // Garbage-collect GPU textures for deleted 3D Image Planes on the active GL thread
    for (auto it = objectTextures_.begin(); it != objectTextures_.end(); ) {
        bool alive = false;
        for (const auto& o : objects_) {
            if (o.id == it->first && o.objectType == 3) { alive = true; break; }
        }
        if (!alive) {
            if (it->second != 0) glDeleteTextures(1, &it->second);
            it = objectTextures_.erase(it);
        } else {
            ++it;
        }
    }
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    if (!meshProgram_ || !gridProgram_ || !gizmoProgram_) return;

    drawBackdrop();

    Vec3 camPos = getCameraPosition();
    Mat4 vp = getViewProj();
    Vec3 lightDir = getEffectiveLightDir();

    if (!cleanRenderMode_) {
        drawGridAndAxes(vp);
    }

    bool showSelection = !cleanRenderMode_ && (activeCameraId_ == -1);

    // Pass A: Draw all visible Mesh objects & 3D Ground Reference Image Planes
    for (const auto& obj : objects_) {
        if (!obj.visible) continue;
        if (obj.objectType == 0) {
            drawObject(obj, vp, camPos, lightDir, showSelection && obj.id == selectedId_);
        } else if (obj.objectType == 3) {
            drawImagePlane(obj, vp, showSelection && obj.id == selectedId_);
        }
    }

    // Pass B: Draw Blender-exact Wireframe Cameras & Wireframe Lights + Light Beams (skipped in cleanRenderMode!)
    if (!cleanRenderMode_) {
        for (const auto& obj : objects_) {
            if (!obj.visible) continue;
            if (activeCameraId_ != -1 && obj.id == activeCameraId_) continue;
            if (obj.objectType == 1) {
                drawCameraWireframe(obj, vp, showSelection && obj.id == selectedId_);
            } else if (obj.objectType == 2) {
                drawLightWireframe(obj, vp, camPos, showSelection && obj.id == selectedId_);
            } else if (obj.objectType == 4) {
                drawGraphSheet(obj, vp, showSelection && obj.id == selectedId_);
            }
        }

        // Phase 1.13: Strictly hide gizmo inside Camera View so objects cannot be accidentally moved
        if (activeCameraId_ == -1) {
            if (auto* sel = findSelected(); sel && sel->visible && activeTool_ >= 1 && activeTool_ <= 3) {
                drawGizmo(sel->position, vp);
            }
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

// Exact Blender Wireframe 3D Camera (Pyramid Frustum + Solid Upward Triangle Marker)
void ForgeEngine::drawCameraWireframe(const SceneObject& obj, const Mat4& vp, bool isSelected) {
    Mat4 model = obj.getModelMatrix();
    float fovRad = deg2rad(std::clamp(obj.cameraFov, 20.0f, 100.0f));
    float dist = 0.72f;
    float halfH = std::tan(fovRad * 0.5f) * dist * 0.72f;
    float halfW = halfH * 1.48f;

    Vec3 o = model.transformPoint({0, 0, 0});
    Vec3 fl = model.transformPoint({-halfW, dist, -halfH});
    Vec3 fr = model.transformPoint({ halfW, dist, -halfH});
    Vec3 tr = model.transformPoint({ halfW, dist,  halfH});
    Vec3 tl = model.transformPoint({-halfW, dist,  halfH});

    std::vector<float> lines;
    // 4 pyramid edges from origin to frustum corners
    pushLineSeg(lines, o, fl);
    pushLineSeg(lines, o, fr);
    pushLineSeg(lines, o, tr);
    pushLineSeg(lines, o, tl);
    // Front rectangular frame
    pushLineSeg(lines, fl, fr);
    pushLineSeg(lines, fr, tr);
    pushLineSeg(lines, tr, tl);
    pushLineSeg(lines, tl, fl);

    Vec3 wireCol = isSelected ? Vec3(0.98f, 0.54f, 0.08f) : Vec3(0.76f, 0.79f, 0.85f);
    glLineWidth(isSelected ? 2.4f : 1.6f);
    drawGizmoMesh(lines, wireCol, 0.95f, vp, GL_LINES);

    // Solid Upward Triangle Marker above the camera lens (+Z)
    float gap = 0.06f;
    Vec3 a = model.transformPoint({-halfW * 0.45f, dist, halfH + gap});
    Vec3 b = model.transformPoint({ halfW * 0.45f, dist, halfH + gap});
    Vec3 c = model.transformPoint({ 0.0f,          dist, halfH + gap + halfH * 0.78f});
    std::vector<float> tri;
    pushTri(tri, a, b, c);
    drawGizmoMesh(tri, wireCol, 0.92f, vp, GL_TRIANGLES);
}

// Exact Blender Wireframe 3D Light (Glowing Dot + Concentric Rings + Ground Drop-Line + Directional Light Beam Cone)
void ForgeEngine::drawLightWireframe(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, bool isSelected) {
    Vec3 pos = obj.position;
    Vec3 camDir = (camPos - pos).normalized();
    Vec3 worldUp = (std::abs(camDir.z) < 0.96f) ? Vec3(0, 0, 1) : Vec3(1, 0, 0);
    Vec3 camRight = cross(worldUp, camDir).normalized();
    Vec3 camUp = cross(camDir, camRight).normalized();

    Vec3 ringCol = isSelected ? Vec3(0.98f, 0.54f, 0.08f) : Vec3(0.92f, 0.84f, 0.46f);
    Vec3 glowCol = obj.color;

    // 1. Center Glowing Dot (camera-facing disc)
    std::vector<float> dotTris;
    const int discSegs = 16;
    float dotR = 0.075f;
    for (int i = 0; i < discSegs; ++i) {
        float a0 = 2.0f * PI * i / discSegs;
        float a1 = 2.0f * PI * (i + 1) / discSegs;
        Vec3 p0 = pos + (camRight * std::cos(a0) + camUp * std::sin(a0)) * dotR;
        Vec3 p1 = pos + (camRight * std::cos(a1) + camUp * std::sin(a1)) * dotR;
        pushTri(dotTris, pos, p0, p1);
    }
    drawGizmoMesh(dotTris, glowCol, 0.98f, vp, GL_TRIANGLES);

    // 2. Two Concentric Wireframe Rings (Inner solid + Outer dashed Blender style)
    std::vector<float> innerRing, outerRing;
    const int ringSegs = 32;
    float rIn = 0.17f, rOut = 0.28f;
    for (int i = 0; i < ringSegs; ++i) {
        float a0 = 2.0f * PI * i / ringSegs;
        float a1 = 2.0f * PI * (i + 1) / ringSegs;
        Vec3 p0 = pos + (camRight * std::cos(a0) + camUp * std::sin(a0)) * rIn;
        Vec3 p1 = pos + (camRight * std::cos(a1) + camUp * std::sin(a1)) * rIn;
        pushLineSeg(innerRing, p0, p1);
        if (i % 2 == 0) {
            Vec3 q0 = pos + (camRight * std::cos(a0) + camUp * std::sin(a0)) * rOut;
            Vec3 q1 = pos + (camRight * std::cos(a1) + camUp * std::sin(a1)) * rOut;
            pushLineSeg(outerRing, q0, q1);
        }
    }
    glLineWidth(isSelected ? 2.2f : 1.5f);
    drawGizmoMesh(innerRing, ringCol, 0.95f, vp, GL_LINES);
    glLineWidth(1.4f);
    drawGizmoMesh(outerRing, ringCol, 0.65f, vp, GL_LINES);

    // 3. Vertical Ground Drop-Line to XY Plane (Z = 0) + Ground Target Cross
    std::vector<float> dropLines;
    Vec3 gnd{pos.x, pos.y, 0.0f};
    pushLineSeg(dropLines, pos, gnd);
    pushLineSeg(dropLines, gnd - Vec3(0.10f, 0, 0), gnd + Vec3(0.10f, 0, 0));
    pushLineSeg(dropLines, gnd - Vec3(0, 0.10f, 0), gnd + Vec3(0, 0.10f, 0));
    glLineWidth(1.2f);
    drawGizmoMesh(dropLines, ringCol, 0.45f, vp, GL_LINES);

    // 4. Directional Light Beam / Translucent Cone (aimed by obj.rotation along local -Z!)
    Mat4 rotMat = Mat4::modelMatrix({0, 0, 0}, obj.rotation, {1, 1, 1});
    Vec3 aimDir = rotMat.transformPoint({0.0f, 0.0f, -1.0f}).normalized();
    Vec3 ref = (std::abs(aimDir.z) < 0.9f) ? Vec3(0, 0, 1) : Vec3(1, 0, 0);
    Vec3 bu = cross(aimDir, ref).normalized();
    Vec3 bv = cross(aimDir, bu).normalized();

    float beamAlpha = std::clamp(0.08f + obj.lightIntensity * 0.06f, 0.04f, 0.24f);
    if (obj.lightType == 1) {
        // Sun Light: clean parallel directional rays (no cone)
        std::vector<float> sunRays;
        float len = 1.9f;
        pushLineSeg(sunRays, pos, pos + aimDir * len);
        for (int k = 0; k < 4; ++k) {
            float a = k * PI * 0.5f;
            Vec3 off = (bu * std::cos(a) + bv * std::sin(a)) * 0.20f;
            pushLineSeg(sunRays, pos + off, pos + off + aimDir * (len * 0.70f));
        }
        glLineWidth(1.5f);
        drawGizmoMesh(sunRays, glowCol, 0.60f, vp, GL_LINES);
    } else if (obj.lightType == 2) {
        // Spot Light ONLY: clean subtle downward wireframe cone (-Z)
        float beamLen = 2.4f;
        float coneR = 0.85f;
        Vec3 baseCenter = pos + aimDir * beamLen;
        std::vector<float> coneTris, coneWire;
        const int segs = 24;
        for (int i = 0; i < segs; ++i) {
            float a0 = 2.0f * PI * i / segs;
            float a1 = 2.0f * PI * (i + 1) / segs;
            Vec3 p0 = baseCenter + (bu * std::cos(a0) + bv * std::sin(a0)) * coneR;
            Vec3 p1 = baseCenter + (bu * std::cos(a1) + bv * std::sin(a1)) * coneR;
            pushTri(coneTris, pos, p0, p1);
            pushLineSeg(coneWire, p0, p1);
            if (i % 6 == 0) pushLineSeg(coneWire, pos, p0);
        }
        glDepthMask(GL_FALSE);
        drawGizmoMesh(coneTris, glowCol, std::min(beamAlpha, 0.08f), vp, GL_TRIANGLES);
        glLineWidth(1.2f);
        drawGizmoMesh(coneWire, glowCol, 0.38f, vp, GL_LINES);
        glDepthMask(GL_TRUE);
    }
}

void ForgeEngine::drawImagePlane(const SceneObject& obj, const Mat4& vp, bool isSelected) {
    if (!imagePlaneProgram_ || obj.textureWidth <= 0 || obj.textureHeight <= 0 || obj.textureRgba.empty()) return;

    GLuint texId = 0;
    auto it = objectTextures_.find(obj.id);
    if (it == objectTextures_.end() || it->second == 0) {
        glGenTextures(1, &texId);
        glBindTexture(GL_TEXTURE_2D, texId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, obj.textureWidth, obj.textureHeight, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, obj.textureRgba.data());
        glBindTexture(GL_TEXTURE_2D, 0);
        objectTextures_[obj.id] = texId;
    } else {
        texId = it->second;
    }

    float hw = obj.planeHalfW;
    float hh = obj.planeHalfH;
    float verts[6 * 5] = {
        -hw, -hh, 0.0f,  0.0f, 1.0f,
         hw, -hh, 0.0f,  1.0f, 1.0f,
         hw,  hh, 0.0f,  1.0f, 0.0f,
        -hw, -hh, 0.0f,  0.0f, 1.0f,
         hw,  hh, 0.0f,  1.0f, 0.0f,
        -hw,  hh, 0.0f,  0.0f, 0.0f
    };

    Mat4 model = obj.getModelMatrix();
    Mat4 mvp = vp * model;

    GLuint vao, vbo;
    glGenVertexArrays(1, &vao);
    glGenBuffers(1, &vbo);
    glBindVertexArray(vao);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(verts), verts, GL_STREAM_DRAW);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void*)(3 * sizeof(float)));
    glEnableVertexAttribArray(1);

    glDisable(GL_CULL_FACE);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glUseProgram(imagePlaneProgram_);
    glUniformMatrix4fv(glGetUniformLocation(imagePlaneProgram_, "uMVP"), 1, GL_FALSE, mvp.m);
    glUniform1f(glGetUniformLocation(imagePlaneProgram_, "uAlpha"), obj.alpha);
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D, texId);
    glUniform1i(glGetUniformLocation(imagePlaneProgram_, "uTex"), 0);
    glDrawArrays(GL_TRIANGLES, 0, 6);

    glBindTexture(GL_TEXTURE_2D, 0);
    glBindVertexArray(0);
    glDeleteBuffers(1, &vbo);
    glDeleteVertexArrays(1, &vao);
    glEnable(GL_CULL_FACE);

    if (isSelected) {
        Vec3 c0 = model.transformPoint({-hw, -hh, 0.004f});
        Vec3 c1 = model.transformPoint({ hw, -hh, 0.004f});
        Vec3 c2 = model.transformPoint({ hw,  hh, 0.004f});
        Vec3 c3 = model.transformPoint({-hw,  hh, 0.004f});
        std::vector<float> border;
        pushLineSeg(border, c0, c1);
        pushLineSeg(border, c1, c2);
        pushLineSeg(border, c2, c3);
        pushLineSeg(border, c3, c0);
        glLineWidth(2.6f);
        drawGizmoMesh(border, {0.98f, 0.54f, 0.08f}, 1.0f, vp, GL_LINES);
    }
}

void ForgeEngine::screenRayWorld(float normX, float normY, Vec3& outOrigin, Vec3& outDir) const {
    float ndcX = normX * 2.0f - 1.0f;
    float ndcY = 1.0f - normY * 2.0f;
    Mat4 invVP = getViewProj().inverse();
    Vec3 pNear = invVP.transformPoint({ndcX, ndcY, -1.0f});
    Vec3 pFar  = invVP.transformPoint({ndcX, ndcY,  1.0f});
    outOrigin = pNear;
    outDir = (pFar - pNear).normalized();
}

void ForgeEngine::drawGraphSheet(const SceneObject& obj, const Mat4& vp, bool isSelected) {
    Mat4 model = obj.getModelMatrix();
    float hw = obj.planeHalfW;
    float hh = obj.planeHalfH;

    Vec3 c0 = model.transformPoint({-hw, -hh, 0.0f});
    Vec3 c1 = model.transformPoint({ hw, -hh, 0.0f});
    Vec3 c2 = model.transformPoint({ hw,  hh, 0.0f});
    Vec3 c3 = model.transformPoint({-hw,  hh, 0.0f});
    std::vector<float> quadTris;
    pushTri(quadTris, c0, c1, c2);
    pushTri(quadTris, c0, c2, c3);
    glDepthMask(GL_FALSE);
    drawGizmoMesh(quadTris, {0.10f, 0.24f, 0.36f}, 0.22f, vp, GL_TRIANGLES);

    float maxScale = std::max(std::abs(obj.scale.x), std::abs(obj.scale.y));
    float minorStep = (maxScale >= 1.6f) ? 0.10f : 0.125f;
    float majorStep = 0.50f;
    std::vector<float> minorLines, majorLines, axisLines;

    for (float x = -hw; x <= hw + 1e-4f; x += minorStep) {
        bool isCenter = std::abs(x) < 0.02f;
        bool isMajor = std::abs(std::fmod(std::abs(x) + 1e-4f, majorStep)) < 0.02f;
        Vec3 a = model.transformPoint({x, -hh, 0.004f});
        Vec3 b = model.transformPoint({x,  hh, 0.004f});
        if (isCenter) pushLineSeg(axisLines, a, b);
        else if (isMajor) pushLineSeg(majorLines, a, b);
        else pushLineSeg(minorLines, a, b);
    }
    for (float y = -hh; y <= hh + 1e-4f; y += minorStep) {
        bool isCenter = std::abs(y) < 0.02f;
        bool isMajor = std::abs(std::fmod(std::abs(y) + 1e-4f, majorStep)) < 0.02f;
        Vec3 a = model.transformPoint({-hw, y, 0.004f});
        Vec3 b = model.transformPoint({ hw, y, 0.004f});
        if (isCenter) pushLineSeg(axisLines, a, b);
        else if (isMajor) pushLineSeg(majorLines, a, b);
        else pushLineSeg(minorLines, a, b);
    }

    float lineBoost = std::clamp(0.45f + maxScale * 0.22f, 0.55f, 0.95f);
    glLineWidth(1.0f);
    drawGizmoMesh(minorLines, {0.32f, 0.72f, 0.98f}, 0.35f * lineBoost, vp, GL_LINES);
    glLineWidth(1.6f);
    drawGizmoMesh(majorLines, {0.42f, 0.84f, 1.00f}, 0.78f * lineBoost, vp, GL_LINES);
    glLineWidth(2.2f);
    drawGizmoMesh(axisLines,  {0.98f, 0.62f, 0.16f}, 0.92f, vp, GL_LINES);

    std::vector<float> border;
    Vec3 b0 = model.transformPoint({-hw, -hh, 0.006f});
    Vec3 b1 = model.transformPoint({ hw, -hh, 0.006f});
    Vec3 b2 = model.transformPoint({ hw,  hh, 0.006f});
    Vec3 b3 = model.transformPoint({-hw,  hh, 0.006f});
    pushLineSeg(border, b0, b1); pushLineSeg(border, b1, b2);
    pushLineSeg(border, b2, b3); pushLineSeg(border, b3, b0);
    glLineWidth(isSelected ? 2.6f : 1.5f);
    drawGizmoMesh(border, isSelected ? Vec3{0.98f, 0.54f, 0.08f} : Vec3{0.42f, 0.82f, 1.0f}, 0.95f, vp, GL_LINES);

    if (!obj.tracePoints.empty()) {
        std::vector<float> polyLines;
        for (size_t i = 0; i + 1 < obj.tracePoints.size(); ++i) {
            Vec3 p0 = model.transformPoint({obj.tracePoints[i].x, obj.tracePoints[i].y, 0.012f});
            Vec3 p1 = model.transformPoint({obj.tracePoints[i + 1].x, obj.tracePoints[i + 1].y, 0.012f});
            pushLineSeg(polyLines, p0, p1);
        }
        if (obj.traceClosed && obj.tracePoints.size() >= 3) {
            Vec3 pLast = model.transformPoint({obj.tracePoints.back().x, obj.tracePoints.back().y, 0.012f});
            Vec3 pFirst = model.transformPoint({obj.tracePoints.front().x, obj.tracePoints.front().y, 0.012f});
            pushLineSeg(polyLines, pLast, pFirst);
        }
        if (!polyLines.empty()) {
            glLineWidth(3.0f);
            drawGizmoMesh(polyLines, obj.traceClosed ? Vec3{0.22f, 0.95f, 0.55f} : Vec3{1.0f, 0.58f, 0.10f}, 1.0f, vp, GL_LINES);
        }

        std::vector<float> ptQuads;
        float r = 0.032f;
        for (const auto& tp : obj.tracePoints) {
            Vec3 q0 = model.transformPoint({tp.x - r, tp.y - r, 0.015f});
            Vec3 q1 = model.transformPoint({tp.x + r, tp.y - r, 0.015f});
            Vec3 q2 = model.transformPoint({tp.x + r, tp.y + r, 0.015f});
            Vec3 q3 = model.transformPoint({tp.x - r, tp.y + r, 0.015f});
            pushTri(ptQuads, q0, q1, q2);
            pushTri(ptQuads, q0, q2, q3);
        }
        drawGizmoMesh(ptQuads, {1.0f, 0.92f, 0.24f}, 1.0f, vp, GL_TRIANGLES);
    }
    glDepthMask(GL_TRUE);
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
    Mat3 normalMat = obj.getNormalMatrix();
    float aspect = float(width_) / float(height_);

    // Collect up to 4 visible 3D Lights in the scene
    int lightCount = 0;
    float lPos[12] = {0}, lCol[12] = {0}, lInt[4] = {0};
    int lType[4] = {0};
    for (const auto& lo : objects_) {
        if (lo.visible && lo.objectType == 2 && lightCount < 4) {
            lPos[lightCount * 3 + 0] = lo.position.x;
            lPos[lightCount * 3 + 1] = lo.position.y;
            lPos[lightCount * 3 + 2] = lo.position.z;
            lCol[lightCount * 3 + 0] = lo.color.x;
            lCol[lightCount * 3 + 1] = lo.color.y;
            lCol[lightCount * 3 + 2] = lo.color.z;
            lInt[lightCount] = lo.lightIntensity;
            lType[lightCount] = lo.lightType;
            lightCount++;
        }
    }

    glUseProgram(meshProgram_);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uModel"), 1, GL_FALSE, model.m);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uMVP"), 1, GL_FALSE, mvp.m);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uVP"), 1, GL_FALSE, vp.m);
    glUniformMatrix3fv(glGetUniformLocation(meshProgram_, "uNormalMat"), 1, GL_FALSE, normalMat.m);
    glUniform1f(glGetUniformLocation(meshProgram_, "uAspect"), aspect);
    glUniform3f(glGetUniformLocation(meshProgram_, "uColor"), obj.color.x, obj.color.y, obj.color.z);
    glUniform3f(glGetUniformLocation(meshProgram_, "uCamPos"), camPos.x, camPos.y, camPos.z);
    glUniform3f(glGetUniformLocation(meshProgram_, "uLightDir"), lightDir.x, lightDir.y, lightDir.z);
    glUniform1i(glGetUniformLocation(meshProgram_, "uShadingMode"), shadingMode_);
    glUniform1i(glGetUniformLocation(meshProgram_, "uLightPreset"), lightPreset_);
    glUniform1f(glGetUniformLocation(meshProgram_, "uRoughness"), obj.roughness);
    glUniform1f(glGetUniformLocation(meshProgram_, "uMetallic"), obj.metallic);
    glUniform1f(glGetUniformLocation(meshProgram_, "uEmission"), obj.emission);
    glUniform1f(glGetUniformLocation(meshProgram_, "uAlpha"), obj.alpha);
    glUniform1i(glGetUniformLocation(meshProgram_, "uSceneLightCount"), lightCount);
    if (lightCount > 0) {
        glUniform3fv(glGetUniformLocation(meshProgram_, "uSceneLightPos"), 4, lPos);
        glUniform3fv(glGetUniformLocation(meshProgram_, "uSceneLightCol"), 4, lCol);
        glUniform1fv(glGetUniformLocation(meshProgram_, "uSceneLightInt"), 4, lInt);
        glUniform1iv(glGetUniformLocation(meshProgram_, "uSceneLightType"), 4, lType);
    }

    // Pass 1: Main 3D Object Mesh FIRST (writes exact depth so outline NEVER bleeds onto flattened front faces!)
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
        bool wantsWire = !cleanRenderMode_ && (shadingMode_ == 4 || shadingMode_ == 5 || wireframeOverlay_ || (isSelected && appMode_ == 1));
        if (wantsWire) {
            glEnable(GL_POLYGON_OFFSET_FILL);
            glPolygonOffset(1.25f, 1.5f);
        }
        glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
        if (wantsWire) {
            glDisable(GL_POLYGON_OFFSET_FILL);
        }

        // Pass 2: Blender-Orange Silhouette Outline SECOND (depth-tested behind solid mesh, smooth corners!)
        if (isSelected) {
            std::vector<Vertex> smoothVerts = buildSmoothNormalVertices(obj.vertices);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, smoothVerts.size() * sizeof(Vertex), smoothVerts.data(), GL_STREAM_DRAW);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(3 * sizeof(float)));

            glEnable(GL_CULL_FACE);
            glCullFace(GL_FRONT);
            glDepthMask(GL_FALSE);
            glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 1);
            glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.0085f);
            glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
            glDepthMask(GL_TRUE);
            glDisable(GL_CULL_FACE);

            // Restore original vertices for Edit overlays
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, obj.vertices.size() * sizeof(Vertex), obj.vertices.data(), GL_STREAM_DRAW);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(3 * sizeof(float)));
        }

        // Phase 1.13: Zero-Tearing Solid+Wireframe Overlay (Mode 4 = Smart Quads/Tris, Mode 5 = Full Triangles)
        if (wantsWire) {
            std::vector<uint32_t> wireIdx = (shadingMode_ == 5)
                ? buildAllTriangleWireframeIndices(obj)
                : buildSharpWireframeIndices(obj);
            if (!wireIdx.empty()) {
                glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
                glBufferData(GL_ELEMENT_ARRAY_BUFFER, wireIdx.size() * sizeof(uint32_t), wireIdx.data(), GL_STREAM_DRAW);
                glDepthFunc(GL_LEQUAL);
                glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 3);
                glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.0f);
                glLineWidth((shadingMode_ == 4 || shadingMode_ == 5 || (isSelected && appMode_ == 1)) ? 1.7f : 1.3f);
                glDrawElements(GL_LINES, static_cast<GLsizei>(wireIdx.size()), GL_UNSIGNED_INT, 0);
                glDepthFunc(GL_LESS);
            }
        }
    }

    // Pass 3: Orange Vertex Dots in Edit -> Vertex mode
    if (isSelected && obj.objectType == 0 && appMode_ == 1 && editSubMode_ == 0) {
        glDisable(GL_DEPTH_TEST);
        glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 2);
        glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.0f);
        glDrawArrays(GL_POINTS, 0, static_cast<GLsizei>(obj.vertices.size()));
        glEnable(GL_DEPTH_TEST);
    }

    // Phase 1.13: Zero Z-Fighting Connected Quad/Coplanar Face Highlight (PolygonOffset + Camera-Side Nudge!)
    if (isSelected && appMode_ == 1 && editSubMode_ == 2 && !cleanRenderMode_) {
        std::vector<size_t> selTris = collectSelectedFaceTriangles(obj);
        if (!selTris.empty()) {
            std::vector<float> hlVerts;
            hlVerts.reserve(selTris.size() * 9);
            for (size_t t : selTris) {
                const auto& va = obj.vertices[obj.indices[t]];
                const auto& vb = obj.vertices[obj.indices[t + 1]];
                const auto& vc = obj.vertices[obj.indices[t + 2]];
                Vec3 a = model.transformPoint({va.x, va.y, va.z});
                Vec3 b = model.transformPoint({vb.x, vb.y, vb.z});
                Vec3 c = model.transformPoint({vc.x, vc.y, vc.z});
                Vec3 ctr = (a + b + c) * (1.0f / 3.0f);
                Vec3 towardCam = (camPos - ctr).normalized() * 0.008f;
                pushTri(hlVerts, a + towardCam, b + towardCam, c + towardCam);
            }
            glEnable(GL_POLYGON_OFFSET_FILL);
            glPolygonOffset(-2.5f, -2.5f);
            glDepthMask(GL_FALSE);
            drawGizmoMesh(hlVerts, {1.0f, 0.56f, 0.08f}, 0.50f, vp, GL_TRIANGLES);
            glDepthMask(GL_TRUE);
            glDisable(GL_POLYGON_OFFSET_FILL);
        }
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

    // Phase 1.13.1: Blender-style sleek, slim, sharp shafts & tips
    float shaftR   = s * 0.0115f;
    float headR    = s * 0.052f;
    float headLen  = s * 0.22f;
    float startOff = s * 0.16f;
    float shaftEnd = s * 0.90f;

    Vec3 colX = (activeAxis_ == 0) ? Vec3(1.0f, 0.45f, 0.45f) : Vec3(0.95f, 0.23f, 0.26f);
    Vec3 colY = (activeAxis_ == 1) ? Vec3(0.42f, 1.0f, 0.52f) : Vec3(0.24f, 0.82f, 0.36f);
    Vec3 colZ = (activeAxis_ == 2) ? Vec3(0.45f, 0.76f, 1.0f) : Vec3(0.22f, 0.56f, 0.99f);

    // Phase 1.13.1: Infinite Colored Axis Constraint Guide Line while dragging X/Y/Z in Move or Scale
    if ((activeTool_ == 1 || activeTool_ == 3) && activeAxis_ >= 0 && activeAxis_ <= 2) {
        Vec3 axisDir = (activeAxis_ == 0) ? Vec3(1, 0, 0) : (activeAxis_ == 1 ? Vec3(0, 1, 0) : Vec3(0, 0, 1));
        Vec3 guideCol = (activeAxis_ == 0) ? colX : (activeAxis_ == 1 ? colY : colZ);
        Vec3 pA = dragStartPos_ - axisDir * 85.0f;
        Vec3 pB = dragStartPos_ + axisDir * 85.0f;
        std::vector<float> infLine = {pA.x, pA.y, pA.z, pB.x, pB.y, pB.z};
        glLineWidth(1.8f);
        drawGizmoMesh(infLine, guideCol, 0.82f, vp, GL_LINES);
    }

    // Phase 1.13.1: Previous Position Ghost Start Marker + Dashed Reference Line while dragging Move/Scale
    if ((activeTool_ == 1 || activeTool_ == 3) && activeAxis_ != -1) {
        // Ghost marker at dragStartPos_
        std::vector<float> ghostCross;
        float gm = s * 0.085f;
        ghostCross.insert(ghostCross.end(), {
            dragStartPos_.x - gm, dragStartPos_.y, dragStartPos_.z, dragStartPos_.x + gm, dragStartPos_.y, dragStartPos_.z,
            dragStartPos_.x, dragStartPos_.y - gm, dragStartPos_.z, dragStartPos_.x, dragStartPos_.y + gm, dragStartPos_.z,
            dragStartPos_.x, dragStartPos_.y, dragStartPos_.z - gm, dragStartPos_.x, dragStartPos_.y, dragStartPos_.z + gm
        });
        glLineWidth(2.0f);
        drawGizmoMesh(ghostCross, Vec3(1.0f, 1.0f, 1.0f), 0.55f, vp, GL_LINES);

        // Dashed line from dragStartPos_ to current o (in Move mode)
        Vec3 diff = o - dragStartPos_;
        float distMoved = diff.length();
        if (activeTool_ == 1 && distMoved > 0.01f) {
            std::vector<float> dashLine;
            int dashes = std::clamp(static_cast<int>(distMoved / (s * 0.12f)), 4, 28);
            for (int i = 0; i < dashes; i += 2) {
                float t0 = float(i) / float(dashes);
                float t1 = std::min(1.0f, float(i + 1) / float(dashes));
                Vec3 a = dragStartPos_ + diff * t0;
                Vec3 b = dragStartPos_ + diff * t1;
                dashLine.insert(dashLine.end(), {a.x, a.y, a.z, b.x, b.y, b.z});
            }
            glLineWidth(1.6f);
            drawGizmoMesh(dashLine, Vec3(1.0f, 1.0f, 1.0f), 0.72f, vp, GL_LINES);

            // Faded ghost arrow tip at start position along active axis
            if (activeAxis_ >= 0 && activeAxis_ <= 2) {
                Vec3 axisDir = (activeAxis_ == 0) ? Vec3(sx, 0, 0) : (activeAxis_ == 1 ? Vec3(0, sy, 0) : Vec3(0, 0, sz));
                Vec3 ghostCol = (activeAxis_ == 0) ? colX : (activeAxis_ == 1 ? colY : colZ);
                std::vector<float> ghostArrow;
                buildCone(ghostArrow, dragStartPos_ + axisDir * (shaftEnd * 0.65f), dragStartPos_ + axisDir * (shaftEnd * 0.65f + headLen * 0.85f), headR * 0.82f);
                drawGizmoMesh(ghostArrow, ghostCol, 0.35f, vp);
            }
        }
    }

    // Move & Scale: hide an axis arrow when it points almost straight into the camera
    bool hideLinearX = (activeAxis_ == -1 && std::abs(camDir.x) > 0.90f);
    bool hideLinearY = (activeAxis_ == -1 && std::abs(camDir.y) > 0.90f);
    bool hideLinearZ = (activeAxis_ == -1 && std::abs(camDir.z) > 0.90f);

    bool showX = (activeAxis_ == 0) || ((activeAxis_ == -1 || activeAxis_ == 3) && !hideLinearX);
    bool showY = (activeAxis_ == 1) || ((activeAxis_ == -1 || activeAxis_ == 3) && !hideLinearY);
    bool showZ = (activeAxis_ == 2) || ((activeAxis_ == -1 || activeAxis_ == 3) && !hideLinearZ);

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

        // Phase 1.13.1: Blender-style Center White Free-Move Ring (always faces camera!)
        Vec3 camPos = getCameraPosition();
        Vec3 fwd = (camPos - o).normalized();
        Vec3 worldUp = (std::abs(fwd.z) > 0.95f) ? Vec3(0, 1, 0) : Vec3(0, 0, 1);
        Vec3 camRight = cross(worldUp, fwd).normalized();
        Vec3 camUp    = cross(fwd, camRight).normalized();
        float ringR = s * 0.155f;
        const int rSegs = 36;
        std::vector<float> centerRing;
        centerRing.reserve(rSegs * 3);
        for (int k = 0; k < rSegs; ++k) {
            float a = 2.0f * PI * float(k) / float(rSegs);
            Vec3 pt = o + (camRight * std::cos(a) + camUp * std::sin(a)) * ringR;
            centerRing.insert(centerRing.end(), {pt.x, pt.y, pt.z});
        }
        Vec3 ringCol = (activeAxis_ == 3) ? Vec3(1.0f, 0.68f, 0.18f) : Vec3(0.95f, 0.96f, 0.98f);
        glLineWidth(activeAxis_ == 3 ? 2.6f : 1.8f);
        drawGizmoMesh(centerRing, ringCol, activeAxis_ == 3 ? 0.98f : 0.82f, vp, GL_LINE_LOOP);
    } else if (activeTool_ == 2) {
        // Phase 1.13.1: Refined Sleek 3D Round-Tube Curved Double-Headed Arrows (matches thin Blender Move/Scale!)
        // + Prisma3D-style auto-hide when an arc plane is viewed edge-on (|dot(camDir, axis)| < 0.22)
        float rad = s * 0.92f;
        float tubeR = s * 0.015f;
        float coneR = s * 0.052f;
        float coneL = s * 0.15f;
        const int arcSegs = 20;
        const float aStart = 0.28f;
        const float aEnd   = 1.29f;

        auto build3DArcArrow = [&](std::vector<float>& out, const Vec3& u, const Vec3& v, bool isActive) {
            float mul = isActive ? 1.25f : 1.0f;
            float tr = tubeR * mul;
            float cr = coneR * mul;
            for (int i = 0; i < arcSegs; ++i) {
                float t0 = aStart + (aEnd - aStart) * (float(i) / arcSegs);
                float t1 = aStart + (aEnd - aStart) * (float(i + 1) / arcSegs);
                Vec3 p0 = o + (u * std::cos(t0) + v * std::sin(t0)) * rad;
                Vec3 p1 = o + (u * std::cos(t1) + v * std::sin(t1)) * rad;
                buildCylinder(out, p0, p1, tr);
            }
            Vec3 pS = o + (u * std::cos(aStart) + v * std::sin(aStart)) * rad;
            Vec3 tanS = (u * (-std::sin(aStart)) + v * std::cos(aStart)).normalized() * (-1.0f);
            buildCone(out, pS, pS + tanS * coneL, cr);
            Vec3 pE = o + (u * std::cos(aEnd) + v * std::sin(aEnd)) * rad;
            Vec3 tanE = (u * (-std::sin(aEnd)) + v * std::cos(aEnd)).normalized();
            buildCone(out, pE, pE + tanE * coneL, cr);

            // Show crisp 3D 360-deg Guide Ring ONLY while actively dragging this axis!
            if (isActive) {
                std::vector<float> guideRing;
                const int rSegs = 48;
                guideRing.reserve(rSegs * 3);
                for (int k = 0; k < rSegs; ++k) {
                    float a = 2.0f * PI * float(k) / float(rSegs);
                    Vec3 pt = o + (u * std::cos(a) + v * std::sin(a)) * rad;
                    guideRing.insert(guideRing.end(), {pt.x, pt.y, pt.z});
                }
                glLineWidth(1.9f);
                drawGizmoMesh(guideRing, Vec3(1.0f, 1.0f, 1.0f), 0.55f, vp, GL_LINE_LOOP);
            }
        };

        bool showRotX = (activeAxis_ == 0) || (activeAxis_ == -1 && std::abs(camDir.x) >= 0.22f);
        bool showRotY = (activeAxis_ == 1) || (activeAxis_ == -1 && std::abs(camDir.y) >= 0.22f);
        bool showRotZ = (activeAxis_ == 2) || (activeAxis_ == -1 && std::abs(camDir.z) >= 0.22f);

        if (showRotX) build3DArcArrow(vx, {0, sy, 0}, {0, 0, sz}, activeAxis_ == 0);
        if (showRotY) build3DArcArrow(vy, {sx, 0, 0}, {0, 0, sz}, activeAxis_ == 1);
        if (showRotZ) build3DArcArrow(vz, {sx, 0, 0}, {0, sy, 0}, activeAxis_ == 2);
    } else if (activeTool_ == 3) {
        // Phase 1.13.1: Blender-style slim shaft + neat small cube tip
        float cubeH = s * 0.048f;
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
    liveTransformText_.clear();
    auto* sel = findSelected();
    if (!sel || !sel->visible || activeTool_ < 1 || activeTool_ > 3) return -1;
    if (activeCameraId_ != -1) return -1; // Lock objects completely inside Camera View

    Mat4 vp = getViewProj();
    Vec3 o = sel->position;
    float s = gizmoScaleForOrigin(o);
    float sx, sy, sz;
    Vec3 camDir;
    computeCameraSigns(o, sx, sy, sz, camDir);

    float bestDist = 0.082f;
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
            Vec3 spStart = projectToScreen(o + dirs[i] * (s * 0.16f), vp);
            Vec3 spTip = projectToScreen(o + dirs[i] * (s * 1.12f), vp);
            float d = distPointToSegment(normX, normY, spStart.x, spStart.y, spTip.x, spTip.y);
            if (d < bestDist) { bestDist = d; hit = i; }
        }
        // Phase 1.13.1: Center White Free-Move Ring OR tapping/dragging selected object body -> Free Move (axis = 3)!
        if (hit == -1 && activeTool_ == 1) {
            Vec3 spCenter = projectToScreen(o, vp);
            float centerDist = std::hypot(normX - spCenter.x, normY - spCenter.y);
            if (centerDist < 0.075f) {
                hit = 3;
            } else if (sel->objectType == 0 && !sel->indices.empty()) {
                // Raycast against selected mesh so side-dragging on the object moves it freely!
                Vec3 rOrig, rDir;
                screenRayWorld(normX, normY, rOrig, rDir);
                Mat4 invM = sel->getModelMatrix().inverse();
                Vec3 lOrig = invM.transformPoint(rOrig);
                Vec3 lDir  = (invM.transformPoint(rOrig + rDir) - lOrig).normalized();
                for (size_t i = 0; i + 2 < sel->indices.size(); i += 3) {
                    const auto& va = sel->vertices[sel->indices[i]];
                    const auto& vb = sel->vertices[sel->indices[i + 1]];
                    const auto& vc = sel->vertices[sel->indices[i + 2]];
                    Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
                    Vec3 e1 = b - a, e2 = c - a;
                    Vec3 pvec = cross(lDir, e2);
                    float det = dot(e1, pvec);
                    if (std::abs(det) < 1e-6f) continue;
                    float invDet = 1.0f / det;
                    Vec3 tvec = lOrig - a;
                    float u = dot(tvec, pvec) * invDet;
                    if (u < 0.0f || u > 1.0f) continue;
                    Vec3 qvec = cross(tvec, e1);
                    float v = dot(lDir, qvec) * invDet;
                    if (v < 0.0f || u + v > 1.0f) continue;
                    float t = dot(e2, qvec) * invDet;
                    if (t > 1e-4f) { hit = 3; break; }
                }
            }
        }
    } else if (activeTool_ == 2) {
        float rad = s * 0.92f;
        Vec3 us[3] = {{0, sy, 0}, {sx, 0, 0}, {sx, 0, 0}};
        Vec3 vs[3] = {{0, 0, sz}, {0, 0, sz}, {0, sy, 0}};
        bool rotHidden[3] = {
            std::abs(camDir.x) < 0.22f,
            std::abs(camDir.y) < 0.22f,
            std::abs(camDir.z) < 0.22f
        };
        const int segs = 18;
        const float aStart = 0.20f;
        const float aEnd   = 1.37f;
        for (int axis = 0; axis < 3; ++axis) {
            if (rotHidden[axis]) continue;
            for (int k = 0; k < segs; ++k) {
                float a0 = aStart + (aEnd - aStart) * (float(k) / segs);
                float a1 = aStart + (aEnd - aStart) * (float(k + 1) / segs);
                Vec3 p0 = projectToScreen(o + (us[axis] * std::cos(a0) + vs[axis] * std::sin(a0)) * rad, vp);
                Vec3 p1 = projectToScreen(o + (us[axis] * std::cos(a1) + vs[axis] * std::sin(a1)) * rad, vp);
                float dist = distPointToSegment(normX, normY, p0.x, p0.y, p1.x, p1.y);
                if (dist < bestDist) { bestDist = dist; hit = axis; }
            }
        }
    }

    activeAxis_ = hit;
    if (hit != -1) {
        dragStartPos_ = sel->position;
        dragStartRot_ = sel->rotation;
        dragStartScl_ = sel->scale;
        dragAxisSign_ = (hit >= 0 && hit <= 2) ? signs[hit] : 1.0f;
    }
    return activeAxis_;
}

void ForgeEngine::onTouchDrag(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (activeAxis_ == -1) {
        if (activeCameraId_ != -1) {
            for (auto& o : objects_) {
                if (o.id == activeCameraId_) {
                    o.rotation.z = wrapAngle360(o.rotation.z - dx * 0.25f);
                    o.rotation.x = wrapAngle360(o.rotation.x - dy * 0.22f);
                    break;
                }
            }
            return;
        }
        yaw_ -= dx * 0.35f;
        pitch_ = std::clamp(pitch_ + dy * 0.30f, -88.0f, 88.0f);
        return;
    }

    auto* sel = findSelected();
    if (!sel) return;
    if (!undoPushedForDrag_) {
        pushUndoSnapshot();
        undoPushedForDrag_ = true;
    }

    // Phase 1.13.1: Screen-Space Free Move (activeAxis_ == 3)
    if (activeTool_ == 1 && activeAxis_ == 3) {
        Vec3 eye = getCameraPosition();
        Vec3 forward = (target_ - eye).normalized();
        Vec3 worldUp = (std::abs(forward.z) > 0.95f) ? Vec3(0, 1, 0) : Vec3(0, 0, 1);
        Vec3 right = cross(forward, worldUp).normalized();
        Vec3 up    = cross(right, forward).normalized();
        float speed = distance_ * 0.0022f;
        sel->position = sel->position + right * (dx * speed) - up * (dy * speed);
        if (snapEnabled_) {
            sel->position.x = std::round(sel->position.x * 4.0f) * 0.25f;
            sel->position.y = std::round(sel->position.y * 4.0f) * 0.25f;
            sel->position.z = std::round(sel->position.z * 4.0f) * 0.25f;
        }
        float moved = (sel->position - dragStartPos_).length();
        char buf[64];
        std::snprintf(buf, sizeof(buf), "Free Move: %.2f m", moved);
        liveTransformText_ = buf;
        return;
    }

    Mat4 vp = getViewProj();
    Vec3 axisVec = (activeAxis_ == 0) ? Vec3(1, 0, 0) : (activeAxis_ == 1 ? Vec3(0, 1, 0) : Vec3(0, 0, 1));
    const char* axisName = (activeAxis_ == 0) ? "X" : (activeAxis_ == 1 ? "Y" : "Z");
    Vec3 spO = projectToScreen(sel->position, vp);
    Vec3 spA = projectToScreen(sel->position + axisVec, vp);
    float screenX = (spA.x - spO.x) * width_;
    float screenY = (spA.y - spO.y) * height_;
    float slen = std::hypot(screenX, screenY);
    float proj = (slen > 1e-3f) ? ((dx * screenX + dy * screenY) / slen) : (dx - dy);

    char buf[64];
    if (activeTool_ == 1) {
        float speed = distance_ * 0.0024f;
        dragAccum_ += proj * speed;
        float applied = snapEnabled_ ? (std::round(dragAccum_ / 0.5f) * 0.5f) : dragAccum_;
        sel->position = dragStartPos_ + axisVec * applied;
        std::snprintf(buf, sizeof(buf), "Move %s: %+.2f m", axisName, applied);
        liveTransformText_ = buf;
    } else if (activeTool_ == 2) {
        dragAccum_ += (dx - dy) * 0.55f;
        float applied = snapEnabled_ ? (std::round(dragAccum_ / 15.0f) * 15.0f) : dragAccum_;
        sel->rotation = dragStartRot_;
        if (activeAxis_ == 0) sel->rotation.x = wrapAngle360(dragStartRot_.x + applied);
        else if (activeAxis_ == 1) sel->rotation.y = wrapAngle360(dragStartRot_.y + applied);
        else sel->rotation.z = wrapAngle360(dragStartRot_.z + applied);
        std::snprintf(buf, sizeof(buf), "Rotate %s: %+.1f deg", axisName, applied);
        liveTransformText_ = buf;
    } else if (activeTool_ == 3) {
        dragAccum_ += (proj * dragAxisSign_) * 0.0055f;
        float applied = snapEnabled_ ? (std::round(dragAccum_ / 0.25f) * 0.25f) : dragAccum_;
        sel->scale = dragStartScl_;
        float newS = 1.0f;
        if (activeAxis_ == 0) { sel->scale.x = std::clamp(dragStartScl_.x + applied, 0.05f, 100.0f); newS = sel->scale.x; }
        else if (activeAxis_ == 1) { sel->scale.y = std::clamp(dragStartScl_.y + applied, 0.05f, 100.0f); newS = sel->scale.y; }
        else { sel->scale.z = std::clamp(dragStartScl_.z + applied, 0.05f, 100.0f); newS = sel->scale.z; }
        std::snprintf(buf, sizeof(buf), "Scale %s: %.2fx", axisName, newS);
        liveTransformText_ = buf;
    }
}

void ForgeEngine::onTouchUp() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeAxis_ = -1;
    undoPushedForDrag_ = false;
    dragAccum_ = 0.0f;
    liveTransformText_.clear();
}

void ForgeEngine::orbit(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (activeCameraId_ != -1) {
        for (auto& o : objects_) {
            if (o.id == activeCameraId_) {
                o.rotation.z = wrapAngle360(o.rotation.z - dx * 0.25f);
                o.rotation.x = wrapAngle360(o.rotation.x - dy * 0.22f);
                break;
            }
        }
        return;
    }
    yaw_ -= dx * 0.35f;
    pitch_ = std::clamp(pitch_ + dy * 0.30f, -88.0f, 88.0f);
}

void ForgeEngine::pan(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (activeCameraId_ != -1) {
        for (auto& o : objects_) {
            if (o.id == activeCameraId_) {
                Mat4 rotMat = Mat4::modelMatrix({0, 0, 0}, o.rotation, {1, 1, 1});
                Vec3 right = rotMat.transformPoint({1.0f, 0.0f, 0.0f}).normalized();
                Vec3 up = rotMat.transformPoint({0.0f, 0.0f, 1.0f}).normalized();
                o.position = o.position - right * (dx * 0.008f) + up * (dy * 0.008f);
                break;
            }
        }
        return;
    }
    Vec3 eye = getCameraPosition();
    Vec3 forward = (target_ - eye).normalized();
    Vec3 right = cross(forward, Vec3(0.0f, 0.0f, 1.0f)).normalized();
    Vec3 up = cross(right, forward).normalized();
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
                    Vec3 forward = rotMat.transformPoint({0.0f, 1.0f, 0.0f}).normalized();
                    o.position = o.position + forward * ((scaleFactor - 1.0f) * 2.5f);
                    break;
                }
            }
            return;
        }
        distance_ = std::clamp(distance_ / scaleFactor, 1.2f, 55.0f);
    }
}

void ForgeEngine::resetCamera() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    yaw_ = -52.0f; pitch_ = 28.0f; distance_ = 5.0f;
    if (auto* sel = findSelected()) target_ = sel->position;
    else target_ = {0.0f, 0.0f, 0.5f};
}

void ForgeEngine::focusSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    if (auto* sel = findSelected()) {
        target_ = sel->position;
        float maxS = std::max({sel->scale.x, sel->scale.y, sel->scale.z, 1.0f});
        distance_ = std::clamp(3.6f * std::sqrt(maxS), 2.5f, 30.0f);
    }
}

// Blender Z-Up Presets: 0=Reset, 1=Top(Z), 2=Right(X), 3=Front(Y)
void ForgeEngine::setCameraPreset(int preset) {
    if (preset == 0) { resetCamera(); return; }
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    if (preset == 1) { yaw_ = -90.0f; pitch_ = 88.0f; }  // Top (+Z down)
    else if (preset == 2) { yaw_ = 0.0f; pitch_ = 0.0f; } // Right (+X)
    else if (preset == 3) { yaw_ = -90.0f; pitch_ = 0.0f; } // Front (-Y)
}

void ForgeEngine::setOrtho(bool ortho) { std::lock_guard<std::mutex> l(mutex_); isOrtho_ = ortho; }
void ForgeEngine::setSnapEnabled(bool enabled) { std::lock_guard<std::mutex> l(mutex_); snapEnabled_ = enabled; }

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
    if (objects_.empty() || activeCameraId_ != -1) return; // Phase 1.13: Lock object selection inside Camera View

    if (traceDrawMode_) {
        if (auto* sel = findSelected(); sel && sel->visible && sel->objectType == 4) {
            Vec3 rOrig, rDir;
            screenRayWorld(normX, normY, rOrig, rDir);
            Mat4 invM = sel->getModelMatrix().inverse();
            Vec3 lOrig = invM.transformPoint(rOrig);
            Vec3 lEnd  = invM.transformPoint(rOrig + rDir);
            Vec3 lDir  = lEnd - lOrig;
            if (std::abs(lDir.z) > 1e-5f) {
                float t = -lOrig.z / lDir.z;
                if (t > 0.0f) {
                    Vec3 hit = lOrig + lDir * t;
                    if (std::abs(hit.x) <= sel->planeHalfW && std::abs(hit.y) <= sel->planeHalfH) {
                        if (snapEnabled_) {
                            hit.x = std::round(hit.x * 10.0f) * 0.1f;
                            hit.y = std::round(hit.y * 10.0f) * 0.1f;
                        }
                        if (sel->tracePoints.size() >= 3) {
                            Vec3 first = sel->tracePoints.front();
                            if (std::hypot(hit.x - first.x, hit.y - first.y) < 0.09f) {
                                sel->traceClosed = true;
                                return;
                            }
                        }
                        if (sel->tracePoints.size() < 96) {
                            sel->tracePoints.push_back({hit.x, hit.y, 0.0f});
                            sel->traceClosed = false;
                        }
                        return;
                    }
                }
            }
        }
    }

    if (appMode_ == 1) {
        if (auto* sel = findSelected(); sel && sel->visible && sel->objectType == 0 && !sel->indices.empty()) {
            Vec3 rOrig, rDir;
            screenRayWorld(normX, normY, rOrig, rDir);
            Mat4 invM = sel->getModelMatrix().inverse();
            Vec3 lOrig = invM.transformPoint(rOrig);
            Vec3 lDir  = (invM.transformPoint(rOrig + rDir) - lOrig).normalized();
            float bestT = 1e9f;
            int bestTri = -1;
            for (size_t i = 0; i + 2 < sel->indices.size(); i += 3) {
                const auto& va = sel->vertices[sel->indices[i]];
                const auto& vb = sel->vertices[sel->indices[i + 1]];
                const auto& vc = sel->vertices[sel->indices[i + 2]];
                Vec3 a{va.x, va.y, va.z}, b{vb.x, vb.y, vb.z}, c{vc.x, vc.y, vc.z};
                Vec3 e1 = b - a, e2 = c - a;
                Vec3 pvec = cross(lDir, e2);
                float det = dot(e1, pvec);
                if (std::abs(det) < 1e-6f) continue;
                float invDet = 1.0f / det;
                Vec3 tvec = lOrig - a;
                float u = dot(tvec, pvec) * invDet;
                if (u < 0.0f || u > 1.0f) continue;
                Vec3 qvec = cross(tvec, e1);
                float v = dot(lDir, qvec) * invDet;
                if (v < 0.0f || u + v > 1.0f) continue;
                float t = dot(e2, qvec) * invDet;
                if (t > 1e-4f && t < bestT) {
                    bestT = t;
                    bestTri = static_cast<int>(i / 3);
                }
            }
            if (bestTri != -1) {
                sel->selectedFace = bestTri;
                return;
            }
        }
    }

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
    // Phase 1.13.1: Blender-style Tap-to-Deselect (empty space always deselects; re-tapping selected object in Select tool toggles off)
    if (bestId == -1) {
        selectedId_ = -1;
    } else if (bestId == selectedId_ && activeTool_ == 0) {
        selectedId_ = -1;
    } else {
        selectedId_ = bestId;
    }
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

static const char* kPrimitiveNames[23] = {
    "Cube", "Sphere", "Cylinder", "Cone", "Plane", "Torus", "Pyramid", "Capsule",
    "Circle2D", "Triangle2D", "Ring2D", "Star2D", "Arch2D", "Hexagon2D",
    "ToyCar", "PineTree", "CozyHouse", "Rocket", "Chair", "Humanoid Robot",
    "Camera", "Light", "GraphSheet"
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
    yaw_ = -52.0f;
    pitch_ = 28.0f;
    distance_ = 5.0f;
    target_ = {0.0f, 0.0f, 0.5f};

    if (starterPrimitiveType >= 0 && starterPrimitiveType < 23) {
        int id = nextId_++;
        std::string nm = kPrimitiveNames[starterPrimitiveType];
        if (starterPrimitiveType == 20) nm = "Cam " + std::to_string(nextCameraNum_++);
        else if (starterPrimitiveType == 21) nm = "Light " + std::to_string(nextLightNum_++);
        SceneObject obj = createPrimitive(static_cast<PrimitiveType>(starterPrimitiveType), id, nm);
        objects_.push_back(obj);
        selectedId_ = id;
        target_ = obj.position;
    }
}

int ForgeEngine::addPrimitive(int primitiveType) {
    std::lock_guard<std::mutex> lock(mutex_);
    pushUndoSnapshot();
    int idx = std::clamp(primitiveType, 0, 22);
    int id = nextId_++;
    std::string nm;
    if (idx == 20) nm = "Cam " + std::to_string(nextCameraNum_++);
    else if (idx == 21) nm = "Light " + std::to_string(nextLightNum_++);
    else nm = std::string(kPrimitiveNames[idx]) + "." + std::to_string(id);

    SceneObject obj = createPrimitive(static_cast<PrimitiveType>(idx), id, nm);
    if (idx < 20 && !objects_.empty()) {
        obj.position.x = ((id - 1) % 3) * 0.9f - 0.9f;
    } else if (idx == 20) {
        obj.position.x = (nextCameraNum_ - 2) * 1.4f;
    } else if (idx == 21) {
        obj.position.x = 2.2f - (nextLightNum_ - 2) * 2.2f;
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
    yaw_ = -52.0f;
    pitch_ = 28.0f;
    distance_ = 5.0f;
    target_ = objects_.empty() ? Vec3{0.0f, 0.0f, 0.5f} : objects_.front().position;
    return true;
}

void ForgeEngine::renameObject(int id, const std::string& newName) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (newName.empty()) return;
    for (auto& o : objects_) {
        if (o.id == id) { o.name = newName; break; }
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
        sel->position = {0.0f, 0.0f, 0.5f};
        sel->rotation = {0.0f, 0.0f, 0.0f};
    }
}

void ForgeEngine::setTransform(float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->position = {px, py, pz};
        sel->rotation = {wrapAngle360(rx), wrapAngle360(ry), wrapAngle360(rz)};
        sel->scale = {std::clamp(sx, 0.05f, 100.0f), std::clamp(sy, 0.05f, 100.0f), std::clamp(sz, 0.05f, 100.0f)};
    }
}

void ForgeEngine::setSelectedColor(float r, float g, float b) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->color = {r, g, b};
    }
}

void ForgeEngine::setSelectedMaterial(float roughness, float metallic, float emission, float alpha) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        sel->roughness = std::clamp(roughness, 0.05f, 1.0f);
        sel->metallic = std::clamp(metallic, 0.0f, 1.0f);
        sel->emission = std::clamp(emission, 0.0f, 2.0f);
        sel->alpha = std::clamp(alpha, 0.1f, 1.0f);
    }
}

void ForgeEngine::setObjectLightProps(int id, int lightType, float intensity, float r, float g, float b) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id && o.objectType == 2) {
            o.lightType = std::clamp(lightType, 0, 2);
            o.lightIntensity = std::clamp(intensity, 0.0f, 4.0f);
            o.color = {std::clamp(r, 0.0f, 1.0f), std::clamp(g, 0.0f, 1.0f), std::clamp(b, 0.0f, 1.0f)};
            break;
        }
    }
}

void ForgeEngine::setCameraFov(int id, float fov) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id && o.objectType == 1) {
            o.cameraFov = std::clamp(fov, 20.0f, 100.0f);
            break;
        }
    }
}

int ForgeEngine::addImagePlane(const uint8_t* rgba, int imgW, int imgH, const std::string& name) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!rgba || imgW <= 0 || imgH <= 0) return -1;
    pushUndoSnapshot();
    std::vector<uint8_t> data(rgba, rgba + (static_cast<size_t>(imgW) * imgH * 4));
    SceneObject obj = createImagePlane(nextId_++, name.empty() ? "Ref Image" : name, imgW, imgH, data);
    selectedId_ = obj.id;
    target_ = obj.position;
    objects_.push_back(std::move(obj));
    return selectedId_;
}

void ForgeEngine::setSmoothShading(bool smooth) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) {
        pushUndoSnapshot();
        sel->smoothShading = smooth;
        if (smooth) recomputeSmoothNormals(*sel);
        else recomputeFlatNormals(*sel);
    }
}

bool ForgeEngine::joinObjects(const std::vector<int>& ids) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (ids.size() < 2) return false;
    std::vector<const SceneObject*> srcs;
    for (int id : ids) {
        const auto* o = findObjectByIdConst(id);
        if (o && o->objectType == 0) srcs.push_back(o);
    }
    if (srcs.size() < 2) return false;
    pushUndoSnapshot();
    int newId = nextId_++;
    SceneObject joined;
    if (!forge::joinMeshes(srcs, newId, "Joined." + std::to_string(newId), joined, 250000)) return false;
    objects_.erase(std::remove_if(objects_.begin(), objects_.end(),
        [&ids](const SceneObject& o) {
            return o.objectType == 0 && std::find(ids.begin(), ids.end(), o.id) != ids.end();
        }), objects_.end());
    objects_.push_back(std::move(joined));
    selectedId_ = newId;
    return true;
}

void ForgeEngine::setTraceDrawMode(bool enabled) {
    std::lock_guard<std::mutex> lock(mutex_);
    traceDrawMode_ = enabled;
}

void ForgeEngine::undoTracePoint() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 4 && !sel->tracePoints.empty()) {
        sel->tracePoints.pop_back();
        sel->traceClosed = false;
    }
}

void ForgeEngine::clearTracePoints() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 4) {
        sel->tracePoints.clear();
        sel->traceClosed = false;
    }
}

bool ForgeEngine::closeTraceShape() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 4 && sel->tracePoints.size() >= 3) {
        sel->traceClosed = true;
        return true;
    }
    return false;
}

int ForgeEngine::convertTraceTo3D(float depth, float roundness, int smoothSteps) {
    std::lock_guard<std::mutex> lock(mutex_);
    auto* sel = findSelected();
    if (!sel || sel->objectType != 4 || sel->tracePoints.size() < 3) return -1;
    pushUndoSnapshot();
    int newId = nextId_++;
    SceneObject built;
    if (!forge::buildMeshFromTrace2D(*sel, newId, "Traced3D." + std::to_string(newId), depth, roundness, smoothSteps, built)) {
        return -1;
    }
    objects_.push_back(std::move(built));
    selectedId_ = newId;
    traceDrawMode_ = false;
    return newId;
}

bool ForgeEngine::applyMirrorModifier(int axis) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) {
        pushUndoSnapshot();
        return forge::applyMirrorModifier(*sel, axis);
    }
    return false;
}

bool ForgeEngine::applyArrayModifier(int axis, int count, float offset) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) {
        pushUndoSnapshot();
        return forge::applyArrayModifier(*sel, axis, count, offset);
    }
    return false;
}

bool ForgeEngine::applySolidifyModifier(float thickness) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) {
        pushUndoSnapshot();
        return forge::applySolidifyModifier(*sel, thickness);
    }
    return false;
}

void ForgeEngine::applyDecimateModifier() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) {
        pushUndoSnapshot();
        forge::applyDecimateModifier(*sel);
    }
}

void ForgeEngine::setAppMode(int mode) { std::lock_guard<std::mutex> l(mutex_); appMode_ = mode; }
void ForgeEngine::setEditSubMode(int subMode) { std::lock_guard<std::mutex> l(mutex_); editSubMode_ = subMode; }
void ForgeEngine::setActiveTool(int tool) { std::lock_guard<std::mutex> l(mutex_); activeTool_ = tool; activeAxis_ = -1; }
void ForgeEngine::setShadingMode(int mode) { std::lock_guard<std::mutex> l(mutex_); shadingMode_ = mode; }
void ForgeEngine::setLightPreset(int preset) { std::lock_guard<std::mutex> l(mutex_); lightPreset_ = std::clamp(preset, 0, 3); }
void ForgeEngine::setWireframeOverlay(bool on) { std::lock_guard<std::mutex> l(mutex_); wireframeOverlay_ = on; }
void ForgeEngine::setBackdropPreset(int preset) { std::lock_guard<std::mutex> l(mutex_); backdropPreset_ = std::clamp(preset, 0, 3); }
void ForgeEngine::setCleanRenderMode(bool clean) { std::lock_guard<std::mutex> l(mutex_); cleanRenderMode_ = clean; }

static std::string escapeJson(const std::string& s) {
    std::string out;
    out.reserve(s.size() + 4);
    for (char c : s) {
        if (c == '"' || c == '\\') out.push_back('\\');
        if (static_cast<unsigned char>(c) >= 0x20) out.push_back(c);
    }
    return out;
}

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
       << ",\"backdropPreset\":" << backdropPreset_
       << ",\"wireframeOverlay\":" << (wireframeOverlay_ ? "true" : "false")
       << ",\"totalTris\":" << totalTris
       << ",\"isOrtho\":" << (isOrtho_ ? "true" : "false")
       << ",\"snapEnabled\":" << (snapEnabled_ ? "true" : "false")
       << ",\"canUndo\":" << (undoStack_.empty() ? "false" : "true")
       << ",\"canRedo\":" << (redoStack_.empty() ? "false" : "true")
       << ",\"traceDrawMode\":" << (traceDrawMode_ ? "true" : "false")
       << ",\"dragLabel\":\"" << escapeJson(liveTransformText_) << "\""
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
           << ",\"rough\":" << o.roughness
           << ",\"metal\":" << o.metallic
           << ",\"emit\":" << o.emission
           << ",\"alpha\":" << o.alpha << ",\"smooth\":" << (o.smoothShading ? "true" : "false")
           << ",\"ltype\":" << o.lightType
           << ",\"lint\":" << o.lightIntensity
           << ",\"fov\":" << o.cameraFov
           << ",\"tris\":" << o.triangleCount() << ",\"selFace\":" << o.selectedFace << ",\"tPts\":" << o.tracePoints.size() << ",\"tClosed\":" << (o.traceClosed ? "true" : "false") << "}"
           << (i + 1 < objects_.size() ? "," : "");
    }
    ss << "]}";
    return ss.str();
}

std::string ForgeEngine::exportOBJ(int upAxis) {
    std::lock_guard<std::mutex> lock(mutex_);
    return exportSceneToOBJ(objects_, upAxis);
}

std::string ForgeEngine::exportF3D() {
    std::lock_guard<std::mutex> lock(mutex_);
    return exportSceneToF3D(objects_);
}

} // namespace forge
