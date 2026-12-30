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
layout(location = 2) in vec2 aUV;
uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat4 uVP;
uniform mat3 uNormalMat;
uniform float uOutlineExpand;
uniform float uAspect;
out vec3 vNormal;
out vec3 vWorldPos;
out vec2 vUV;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vec3 worldN = normalize(uNormalMat * aNormal);
    vNormal = worldN;
    vUV = aUV;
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
precision highp float;
in vec3 vNormal;
in vec3 vWorldPos;
in vec2 vUV;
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
uniform int uProcTex;
uniform int uAlphaMode;       // 0=Opaque, 1=Mask, 2=Blend
uniform float uNormalStrength;
uniform float uClearcoat;
uniform float uSheen;
uniform float uIor;
uniform vec4 uUvTransform;    // xy=scale, zw=offset
uniform int uMapFlags;        // bit 0=Albedo, 1=Normal, 2=Rough, 3=Metal, 4=AO, 5=Emission
uniform sampler2D uAlbedoMap;
uniform sampler2D uNormalMap;
uniform sampler2D uRoughnessMap;
uniform sampler2D uMetallicMap;
uniform sampler2D uAoMap;
uniform sampler2D uEmissionMap;
uniform int uSceneLightCount;
uniform vec3 uSceneLightPos[4];
uniform vec3 uSceneLightCol[4];
uniform float uSceneLightInt[4];
uniform int uSceneLightType[4];
out vec4 FragColor;

vec3 perturbNormal(vec3 N, vec3 pos, vec2 uv, vec3 mapN, float strength) {
    vec3 dp1 = dFdx(pos);
    vec3 dp2 = dFdy(pos);
    vec2 duv1 = dFdx(uv);
    vec2 duv2 = dFdy(uv);
    vec3 dp2perp = cross(dp2, N);
    vec3 dp1perp = cross(N, dp1);
    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
    float maxLen = max(dot(T, T), dot(B, B));
    if (maxLen < 1e-8) return N;
    float invMax = inversesqrt(maxLen);
    mat3 TBN = mat3(T * invMax, B * invMax, N);
    vec3 nTs = mapN * 2.0 - 1.0;
    nTs.xy *= strength;
    return normalize(TBN * nTs);
}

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

    vec2 uv = vUV * uUvTransform.xy + uUvTransform.zw;
    vec3 N = normalize(vNormal);
    if (!gl_FrontFacing) N = -N;
    vec3 V = normalize(uCamPos - vWorldPos);

    vec3 baseCol = uColor;
    float outAlpha = uAlpha;
    if ((uMapFlags & 1) != 0) {
        vec4 texAlb = texture(uAlbedoMap, uv);
        baseCol *= texAlb.rgb;
        outAlpha *= texAlb.a;
    }
    if (uAlphaMode == 1) {
        if (outAlpha < 0.5) discard;
        outAlpha = 1.0;
    } else if (uAlphaMode == 0) {
        outAlpha = 1.0;
    } else {
        outAlpha = clamp(outAlpha, 0.02, 1.0);
    }

    if (uProcTex == 1) {
        vec3 p = floor(vWorldPos * 3.0 + 0.001);
        float chk = mod(p.x + p.y + p.z, 2.0);
        baseCol = mix(baseCol * 0.42, min(baseCol * 1.18 + vec3(0.08), vec3(1.0)), chk);
    } else if (uProcTex == 2) {
        vec3 g = abs(fract(vWorldPos * 2.5 - 0.5) - 0.5);
        float line = min(min(g.x, g.y), g.z);
        float mask = smoothstep(0.03, 0.06, line);
        baseCol = mix(baseCol * 0.28, baseCol, mask);
    } else if (uProcTex == 3) {
        vec3 p = floor(vWorldPos * 14.0);
        float h = fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
        baseCol = baseCol * (0.78 + 0.34 * h);
    }

    if ((uMapFlags & 2) != 0 && uNormalStrength > 0.001) {
        vec3 mapN = texture(uNormalMap, uv).rgb;
        N = perturbNormal(N, vWorldPos, uv, mapN, uNormalStrength);
    }

    if (uShadingMode == 0) {
        FragColor = vec4(baseCol * 0.92, 1.0);
        return;
    }
    if (uShadingMode == 1 || uShadingMode == 4 || uShadingMode == 5) {
        float hemi = 0.56 + 0.44 * clamp(dot(N, normalize(vec3(0.4, -0.5, 0.85))), -0.3, 1.0);
        FragColor = vec4(baseCol * hemi + baseCol * uEmission * 0.4, outAlpha);
        return;
    }

    float rough = clamp(uRoughness, 0.05, 1.0);
    if ((uMapFlags & 4) != 0) {
        rough = clamp(rough * texture(uRoughnessMap, uv).g, 0.05, 1.0);
    }
    float metal = clamp(uMetallic, 0.0, 1.0);
    if ((uMapFlags & 8) != 0) {
        metal = clamp(metal * texture(uMetallicMap, uv).b, 0.0, 1.0);
    }
    float ao = 1.0;
    if ((uMapFlags & 16) != 0) {
        ao = clamp(texture(uAoMap, uv).r, 0.15, 1.0);
    }
    vec3 emitCol = baseCol * uEmission;
    if ((uMapFlags & 32) != 0) {
        emitCol = texture(uEmissionMap, uv).rgb * max(uEmission, 1.0);
    }

    float specPower = mix(96.0, 6.0, rough * rough);
    float specBoost = mix(0.85, 0.08, rough);
    if (uShadingMode == 3) {
        specPower = max(specPower, 48.0);
        specBoost = max(specBoost, 0.55);
    }

    float iorClamped = clamp(uIor, 1.0, 2.5);
    float f0Dielectric = pow((iorClamped - 1.0) / (iorClamped + 1.0), 2.0);
    float iorBoost = clamp(0.65 + f0Dielectric * 7.5, 0.55, 2.1);
    float ccAmount = clamp(uClearcoat, 0.0, 1.0);
    float sheenAmount = clamp(uSheen, 0.0, 1.0);
    vec3 diffuseTint = baseCol * (1.0 - metal * 0.72);
    vec3 specTint = mix(vec3(iorBoost), baseCol, metal);

    float ambient = 0.24 * ao;
    vec3 envTint = vec3(1.0);
    float rimStrength = (uShadingMode == 3) ? 0.36 : 0.14;
    if (uLightPreset == 1) {
        envTint = vec3(1.06, 0.96, 0.84);
        ambient = 0.22 * ao;
    } else if (uLightPreset == 2) {
        envTint = vec3(0.88, 0.96, 1.08);
        ambient = 0.18 * ao;
        rimStrength = 0.44;
    } else if (uLightPreset == 3) {
        ambient = 0.48 * ao;
    }

    vec3 accumDiff = vec3(0.0);
    vec3 accumSpec = vec3(0.0);

    if (uSceneLightCount > 0) {
        for (int i = 0; i < 4; ++i) {
            if (i >= uSceneLightCount) break;
            vec3 L;
            float atten = 1.0;
            if (uSceneLightType[i] == 1) {
                L = normalize(uSceneLightPos[i]);
            } else {
                vec3 toL = uSceneLightPos[i] - vWorldPos;
                float dist = length(toL);
                L = (dist > 1e-4) ? (toL / dist) : vec3(0.0, 0.0, 1.0);
                atten = 1.0 / (1.0 + 0.045 * dist * dist);
            }
            float ndl = max(dot(N, L), 0.0);
            vec3 H = normalize(L + V);
            float ndh = max(dot(N, H), 0.0);
            float sp = pow(ndh, specPower) * specBoost;
            float ccSpec = pow(ndh, 140.0) * ccAmount * 0.92;
            vec3 lCol = uSceneLightCol[i] * uSceneLightInt[i] * atten;
            accumDiff += lCol * ndl * 0.78;
            accumSpec += lCol * (sp + ccSpec);
        }
        float fill = max(dot(N, normalize(vec3(-0.4, 0.6, 0.5))), 0.0) * 0.18 * ao;
        accumDiff += vec3(fill);
    } else {
        vec3 L1 = normalize(uLightDir);
        vec3 L2 = normalize(vec3(-4.0, 3.0, 2.5));
        float keyStrength = (uLightPreset == 1) ? 0.82 : ((uLightPreset == 3) ? 0.48 : 0.72);
        float d1 = max(dot(N, L1), 0.0) * keyStrength;
        float d2 = max(dot(N, L2), 0.0) * 0.28;
        vec3 H = normalize(L1 + V);
        float ndh = max(dot(N, H), 0.0);
        float sp = pow(ndh, specPower) * specBoost;
        float ccSpec = pow(ndh, 140.0) * ccAmount * 0.92;
        accumDiff = envTint * (d1 + d2);
        accumSpec = envTint * (sp + ccSpec);
    }

    float oneMinusNdv = 1.0 - max(dot(N, V), 0.0);
    float rim = pow(oneMinusNdv, 3.0) * rimStrength;
    vec3 sheenTerm = mix(vec3(1.0), baseCol, 0.45) * pow(oneMinusNdv, 2.2) * sheenAmount * 0.55;
    vec3 col = diffuseTint * (envTint * ambient + accumDiff)
             + specTint * accumSpec
             + vec3(rim)
             + sheenTerm
             + emitCol;
    FragColor = vec4(clamp(col, 0.0, 1.0), outAlpha);
}
)";

// Phase 1.13.2: Blender-Style Infinite Adaptive 10x LOD Procedural XY Ground Grid
static const char* kGridVert = R"(#version 300 es
layout(location = 0) in vec2 aUnit;
uniform mat4 uVP;
uniform vec3 uCamPos;
uniform float uGridExtent;
out vec3 vWorldPos;
void main() {
    vec2 center = floor(uCamPos.xy);
    vec3 wp = vec3(center + aUnit * uGridExtent, 0.0);
    vWorldPos = wp;
    gl_Position = uVP * vec4(wp, 1.0);
}
)";

static const char* kGridFrag = R"(#version 300 es
precision highp float;
in vec3 vWorldPos;
uniform vec3 uCamPos;
uniform float uCamDist;
out vec4 FragColor;

float gridLine(vec2 p, float stepSize) {
    vec2 coord = p / stepSize;
    vec2 g = abs(fract(coord - 0.5) - 0.5) / max(fwidth(coord), vec2(1e-4));
    float line = min(g.x, g.y);
    return 1.0 - min(line, 1.0);
}

void main() {
    vec2 p = vWorldPos.xy;
    float dCam = max(uCamDist, 0.25);
    // Phase 1.13.3: Fine dense Blender-style 10x10 sub-squares inside major squares
    float logD = log(max(dCam * 0.06, 0.01)) / log(10.0);
    float lodFloor = floor(logD);
    float lodFrac  = fract(logD);
    float step0 = pow(10.0, lodFloor);
    float step1 = step0 * 10.0;

    float g0 = gridLine(p, step0) * (1.0 - lodFrac * 0.85) * 0.36;
    float g1 = gridLine(p, step1) * 0.56;
    float gridAlpha = max(g0, g1);

    // Crisp Infinite Red X-axis (y == 0) and Green Y-axis (x == 0)
    vec2 fw = max(fwidth(p), vec2(1e-4));
    float xAxis = 1.0 - smoothstep(0.5, 1.6, abs(p.y) / fw.y);
    float yAxis = 1.0 - smoothstep(0.5, 1.6, abs(p.x) / fw.x);

    vec3 col = vec3(0.32, 0.34, 0.38);
    float alpha = gridAlpha;
    if (xAxis > 0.05) {
        col = mix(col, vec3(0.92, 0.24, 0.26), xAxis);
        alpha = max(alpha, xAxis * 0.92);
    }
    if (yAxis > 0.05) {
        col = mix(col, vec3(0.24, 0.80, 0.36), yAxis);
        alpha = max(alpha, yAxis * 0.92);
    }

    // Phase 1.13.4-fix1: Strict invariant fadeEnd(12x) < uGridExtent(20x) < farP(25x) — zero hard cut or blackout!
    float fadeRef = max(dCam, 4.5);
    float radialDist = length(p - uCamPos.xy);
    float fade = 1.0 - smoothstep(fadeRef * 3.0, fadeRef * 12.0, radialDist);
    alpha *= fade;
    if (alpha < 0.015) discard;
    FragColor = vec4(col, alpha);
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
    imagePlaneProgram_ = linkProgram(kImagePlaneVS, kImagePlaneFS);
}

const SceneObject* ForgeEngine::findObjectByIdConst(int id) const {
    for (const auto& o : objects_) {
        if (o.id == id) return &o;
    }
    return nullptr;
}

// True Blender Z-Up Ground Grid on XY plane (Z=0): X=Red, Y=Green, Z=Blue UP!
void ForgeEngine::initGrid() {
    static const float quadVerts[12] = {
        -1.0f, -1.0f,
         1.0f, -1.0f,
         1.0f,  1.0f,
        -1.0f, -1.0f,
         1.0f,  1.0f,
        -1.0f,  1.0f
    };
    gridVertexCount_ = 6;
    glGenVertexArrays(1, &gridVao_);
    glGenBuffers(1, &gridVbo_);
    glBindVertexArray(gridVao_);
    glBindBuffer(GL_ARRAY_BUFFER, gridVbo_);
    glBufferData(GL_ARRAY_BUFFER, sizeof(quadVerts), quadVerts, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 2 * sizeof(float), (void*)0);
    glBindVertexArray(0);
}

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
            float fovPct = std::clamp(camObj->cameraFov, 0.0f, 100.0f);
            float baseDeg = 15.0f + (fovPct / 100.0f) * 105.0f;
            float zoomScale = std::pow(2.0f, std::clamp(camObj->cameraZoom, -100.0f, 100.0f) / 50.0f);
            float effHalfRad = std::atan(std::tan(deg2rad(baseDeg) * 0.5f) / zoomScale);
            float effDeg = std::clamp(effHalfRad * (360.0f / 3.14159265f), 5.0f, 148.0f);
            proj = Mat4::perspective(effDeg, aspect, 0.05f, 2000.0f);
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
        float zExt = std::max(400.0f, distance_ * 25.0f);
        proj = Mat4::ortho(-halfW, halfW, -halfH, halfH, -zExt, zExt);
    } else {
        float nearP = (distance_ < 1.5f)
            ? std::max(0.015f, distance_ * 0.012f)
            : std::max(0.05f, distance_ * 0.015f);
        float farP  = std::max(400.0f, distance_ * 25.0f);
        proj = Mat4::perspective(45.0f, aspect, nearP, farP);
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
    return std::clamp(d * 0.165f, 0.08f, 500.0f);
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

    // Pass B: Draw Blender-exact Wireframe Cameras, Wireframe Lights & Graph Sheets
    // Only visible in Main Viewport (hidden in cleanRenderMode AND inside Scene Camera View!)
    if (!cleanRenderMode_ && activeCameraId_ == -1) {
        for (const auto& obj : objects_) {
            if (!obj.visible) continue;
            if (obj.objectType == 1) {
                drawCameraWireframe(obj, vp, showSelection && obj.id == selectedId_);
            } else if (obj.objectType == 2) {
                drawLightWireframe(obj, vp, camPos, showSelection && obj.id == selectedId_);
            } else if (obj.objectType == 4) {
                drawGraphSheet(obj, vp, showSelection && obj.id == selectedId_);
            }
        }

        if (auto* sel = findSelected(); sel && sel->visible) {
            if (mirrorPreviewEnabled_ && sel->objectType == 0 && !sel->vertices.empty()) {
                drawMirrorHologram(*sel, vp);
            }
            if ((sel->objectType != 0 || !sel->vertices.empty()) && activeTool_ >= 1 && activeTool_ <= 3) {
                drawGizmo(sel->position, vp);
            }
        }
    }
}

void ForgeEngine::drawGridAndAxes(const Mat4& vp) {
    glDisable(GL_CULL_FACE);
    Vec3 camPos = getCameraPosition();
    float camDist = std::max(distance_, 0.25f);
    float extent = std::max(120.0f, camDist * 20.0f);
    glUseProgram(gridProgram_);
    glUniformMatrix4fv(glGetUniformLocation(gridProgram_, "uVP"), 1, GL_FALSE, vp.m);
    glUniform3f(glGetUniformLocation(gridProgram_, "uCamPos"), camPos.x, camPos.y, camPos.z);
    glUniform1f(glGetUniformLocation(gridProgram_, "uCamDist"), camDist);
    glUniform1f(glGetUniformLocation(gridProgram_, "uGridExtent"), extent);
    glDepthMask(GL_FALSE);
    glBindVertexArray(gridVao_);
    glDrawArrays(GL_TRIANGLES, 0, gridVertexCount_);
    glBindVertexArray(0);
    glDepthMask(GL_TRUE);
}

// Exact Blender Wireframe 3D Camera (Pyramid Frustum + Solid Upward Triangle Marker)
void ForgeEngine::drawCameraWireframe(const SceneObject& obj, const Mat4& vp, bool isSelected) {
    Mat4 model = obj.getModelMatrix();
    float fovPct = std::clamp(obj.cameraFov, 0.0f, 100.0f);
    float baseDeg = 15.0f + (fovPct / 100.0f) * 105.0f;
    float zoomScale = std::pow(2.0f, std::clamp(obj.cameraZoom, -100.0f, 100.0f) / 50.0f);
    float effHalfRad = std::atan(std::tan(deg2rad(baseDeg) * 0.5f) / zoomScale);
    float fovRad = deg2rad(std::clamp(effHalfRad * (360.0f / 3.14159265f), 5.0f, 148.0f));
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
    float zOff = -0.004f;
    float verts[6 * 5] = {
        -hw, -hh, zOff,  0.0f, 1.0f,
         hw, -hh, zOff,  1.0f, 1.0f,
         hw,  hh, zOff,  1.0f, 0.0f,
        -hw, -hh, zOff,  0.0f, 1.0f,
         hw,  hh, zOff,  1.0f, 0.0f,
        -hw,  hh, zOff,  0.0f, 0.0f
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
    glEnable(GL_POLYGON_OFFSET_FILL);
    glPolygonOffset(2.0f, 4.0f);
    glDrawArrays(GL_TRIANGLES, 0, 6);
    glDisable(GL_POLYGON_OFFSET_FILL);

    glBindTexture(GL_TEXTURE_2D, 0);
    glBindVertexArray(0);
    glDeleteBuffers(1, &vbo);
    glDeleteVertexArrays(1, &vao);
    glDepthMask(GL_TRUE);
    glEnable(GL_DEPTH_TEST);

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

GLuint ForgeEngine::syncPbrTexture(int objId, int slotIdx, int mapType, const PbrTextureData& data) {
    if (data.width <= 0 || data.height <= 0 || data.rgba.empty()) return 0;
    uint64_t key = (static_cast<uint64_t>(objId) << 20) | (static_cast<uint64_t>(slotIdx & 0xFFF) << 4) | static_cast<uint64_t>(mapType & 0xF);
    auto& entry = pbrTextures_[key];
    if (entry.texId == 0) {
        glGenTextures(1, &entry.texId);
    }
    if (entry.version != data.version) {
        glBindTexture(GL_TEXTURE_2D, entry.texId);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, data.width, data.height, 0, GL_RGBA, GL_UNSIGNED_BYTE, data.rgba.data());
        glBindTexture(GL_TEXTURE_2D, 0);
        entry.version = data.version;
    }
    return entry.texId;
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
    glUniform1i(glGetUniformLocation(meshProgram_, "uProcTex"), obj.procTexture);
    glUniform1i(glGetUniformLocation(meshProgram_, "uSceneLightCount"), lightCount);
    if (lightCount > 0) {
        glUniform3fv(glGetUniformLocation(meshProgram_, "uSceneLightPos"), 4, lPos);
        glUniform3fv(glGetUniformLocation(meshProgram_, "uSceneLightCol"), 4, lCol);
        glUniform1fv(glGetUniformLocation(meshProgram_, "uSceneLightInt"), 4, lInt);
        glUniform1iv(glGetUniformLocation(meshProgram_, "uSceneLightType"), 4, lType);
    }

    // Ensure UVs exist for primitives without explicit UV coordinates
    std::vector<Vertex> drawVerts = obj.vertices;
    bool hasAnyUV = false;
    for (const auto& v : drawVerts) {
        if (std::abs(v.u) > 1e-5f || std::abs(v.v) > 1e-5f) { hasAnyUV = true; break; }
    }
    if (!hasAnyUV) {
        for (auto& v : drawVerts) {
            float ax = std::abs(v.nx), ay = std::abs(v.ny), az = std::abs(v.nz);
            if (az >= ax && az >= ay) { v.u = v.x + 0.5f; v.v = v.y + 0.5f; }
            else if (ax >= ay)        { v.u = v.y + 0.5f; v.v = v.z + 0.5f; }
            else                      { v.u = v.x + 0.5f; v.v = v.z + 0.5f; }
        }
    }

    // Bind PBR sampler units once
    glUniform1i(glGetUniformLocation(meshProgram_, "uAlbedoMap"), 0);
    glUniform1i(glGetUniformLocation(meshProgram_, "uNormalMap"), 1);
    glUniform1i(glGetUniformLocation(meshProgram_, "uRoughnessMap"), 2);
    glUniform1i(glGetUniformLocation(meshProgram_, "uMetallicMap"), 3);
    glUniform1i(glGetUniformLocation(meshProgram_, "uAoMap"), 4);
    glUniform1i(glGetUniformLocation(meshProgram_, "uEmissionMap"), 5);

    // Pass 1: Main 3D Object Mesh FIRST (writes exact depth so outline NEVER bleeds onto flattened front faces!)
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, drawVerts.size() * sizeof(Vertex), drawVerts.data(), GL_STREAM_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(3 * sizeof(float)));
    glEnableVertexAttribArray(2);
    glVertexAttribPointer(2, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(6 * sizeof(float)));

    glUniform1i(glGetUniformLocation(meshProgram_, "uPassType"), 0);
    glUniform1f(glGetUniformLocation(meshProgram_, "uOutlineExpand"), 0.0f);

    if (shadingMode_ == 0) {
        glUniform1i(glGetUniformLocation(meshProgram_, "uMapFlags"), 0);
        glUniform1i(glGetUniformLocation(meshProgram_, "uAlphaMode"), 0);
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
            glPolygonOffset(1.8f, 3.0f);
        }

        // Build effective sub-mesh list (single default slot if subMeshes is empty)
        MaterialSlot fallbackSlot;
        fallbackSlot.baseColor = obj.color;
        fallbackSlot.metallic = obj.metallic;
        fallbackSlot.roughness = obj.roughness;
        fallbackSlot.emission = obj.emission;
        fallbackSlot.opacity = obj.alpha;
        fallbackSlot.alphaMode = (obj.alpha < 0.99f) ? 2 : 0;

        std::vector<SubMesh> ranges = obj.subMeshes;
        if (ranges.empty()) {
            int defMat = (!obj.materials.empty()) ? std::clamp(obj.activeMaterialSlot, 0, static_cast<int>(obj.materials.size()) - 1) : 0;
            ranges.push_back({0u, static_cast<uint32_t>(obj.indices.size()), defMat});
        }

        auto drawSubMeshRange = [&](const SubMesh& sm, bool blendPass) {
            const MaterialSlot& slot = (!obj.materials.empty() && sm.materialIndex >= 0 && sm.materialIndex < static_cast<int>(obj.materials.size()))
                ? obj.materials[sm.materialIndex]
                : fallbackSlot;
            bool isBlend = (slot.alphaMode == 2) || (slot.alphaMode == 0 && slot.opacity < 0.99f);
            if (isBlend != blendPass) return;

            glUniform3f(glGetUniformLocation(meshProgram_, "uColor"), slot.baseColor.x, slot.baseColor.y, slot.baseColor.z);
            glUniform1f(glGetUniformLocation(meshProgram_, "uMetallic"), slot.metallic);
            glUniform1f(glGetUniformLocation(meshProgram_, "uRoughness"), slot.roughness);
            glUniform1f(glGetUniformLocation(meshProgram_, "uEmission"), slot.emission);
            glUniform1f(glGetUniformLocation(meshProgram_, "uAlpha"), slot.opacity);
            glUniform1i(glGetUniformLocation(meshProgram_, "uAlphaMode"), isBlend ? 2 : slot.alphaMode);
            glUniform1f(glGetUniformLocation(meshProgram_, "uNormalStrength"), slot.normalStrength);
            glUniform1f(glGetUniformLocation(meshProgram_, "uClearcoat"), slot.clearcoat);
            glUniform1f(glGetUniformLocation(meshProgram_, "uSheen"), slot.sheen);
            glUniform1f(glGetUniformLocation(meshProgram_, "uIor"), slot.ior);
            glUniform4f(glGetUniformLocation(meshProgram_, "uUvTransform"), slot.uvScaleX, slot.uvScaleY, slot.uvOffsetX, slot.uvOffsetY);

            int mapFlags = 0;
            for (int m = 0; m < 6; ++m) {
                if (slot.maps[m].width > 0 && slot.maps[m].height > 0 && !slot.maps[m].rgba.empty()) {
                    GLuint tid = syncPbrTexture(obj.id, sm.materialIndex, m, slot.maps[m]);
                    if (tid != 0) {
                        glActiveTexture(GL_TEXTURE0 + m);
                        glBindTexture(GL_TEXTURE_2D, tid);
                        mapFlags |= (1 << m);
                    }
                }
            }
            glUniform1i(glGetUniformLocation(meshProgram_, "uMapFlags"), mapFlags);

            if (slot.doubleSided) {
                glDisable(GL_CULL_FACE);
            }
            if (blendPass) glDepthMask(GL_FALSE);
            glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(sm.indexCount), GL_UNSIGNED_INT,
                           reinterpret_cast<const void*>(static_cast<uintptr_t>(sm.startIndex * sizeof(uint32_t))));
            if (blendPass) glDepthMask(GL_TRUE);
        };

        // Opaque & Mask sub-meshes first, then Blend (Glass/Transparent) sub-meshes!
        for (const auto& sm : ranges) drawSubMeshRange(sm, false);
        for (const auto& sm : ranges) drawSubMeshRange(sm, true);

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, 0);
        glUniform1i(glGetUniformLocation(meshProgram_, "uMapFlags"), 0);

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

    // Phase 1.13.2: Constant-size sleek Blender shafts & tips (~15% screen height)
    float shaftR   = s * 0.011f;
    float headR    = s * 0.050f;
    float headLen  = s * 0.21f;
    float startOff = s * 0.15f;
    float shaftEnd = s * 0.88f;

    Vec3 colX = (activeAxis_ == 0) ? Vec3(1.0f, 0.45f, 0.45f) : Vec3(0.95f, 0.23f, 0.26f);
    Vec3 colY = (activeAxis_ == 1) ? Vec3(0.42f, 1.0f, 0.52f) : Vec3(0.24f, 0.82f, 0.36f);
    Vec3 colZ = (activeAxis_ == 2) ? Vec3(0.45f, 0.76f, 1.0f) : Vec3(0.22f, 0.56f, 0.99f);

    Vec3 camPos = getCameraPosition();
    Vec3 fwd = (camPos - o).normalized();
    Vec3 worldUp = (std::abs(fwd.z) > 0.95f) ? Vec3(0, 1, 0) : Vec3(0, 0, 1);
    Vec3 camRight = cross(worldUp, fwd).normalized();
    Vec3 camUp    = cross(fwd, camRight).normalized();

    // Infinite Colored Axis Constraint Guide Line while dragging X/Y/Z in Move or Scale
    if ((activeTool_ == 1 || activeTool_ == 3) && activeAxis_ >= 0 && activeAxis_ <= 2) {
        Vec3 axisDir = (activeAxis_ == 0) ? Vec3(1, 0, 0) : (activeAxis_ == 1 ? Vec3(0, 1, 0) : Vec3(0, 0, 1));
        Vec3 guideCol = (activeAxis_ == 0) ? colX : (activeAxis_ == 1 ? colY : colZ);
        float ext = std::max(120.0f, distance_ * 12.0f);
        Vec3 pA = dragStartPos_ - axisDir * ext;
        Vec3 pB = dragStartPos_ + axisDir * ext;
        std::vector<float> infLine = {pA.x, pA.y, pA.z, pB.x, pB.y, pB.z};
        glLineWidth(1.6f);
        drawGizmoMesh(infLine, guideCol, 0.80f, vp, GL_LINES);
    }

    // Phase 1.13.2: Fixed Grey Origin Dot + Non-Stretching Translucent Grey Ghost Arrow pinned strictly at dragStartPos_!
    if ((activeTool_ == 1 || activeTool_ == 3) && activeAxis_ != -1) {
        float sStart = gizmoScaleForOrigin(dragStartPos_);
        Vec3 fwdS = (camPos - dragStartPos_).normalized();
        Vec3 wuS  = (std::abs(fwdS.z) > 0.95f) ? Vec3(0, 1, 0) : Vec3(0, 0, 1);
        Vec3 rS   = cross(wuS, fwdS).normalized();
        Vec3 uS   = cross(fwdS, rS).normalized();

        // Non-stretching translucent grey ghost arrow fixed at dragStartPos_ (Move X/Y/Z)
        if (activeTool_ == 1 && activeAxis_ >= 0 && activeAxis_ <= 2) {
            Vec3 d = (activeAxis_ == 0) ? Vec3(dragAxisSign_, 0, 0)
                   : (activeAxis_ == 1 ? Vec3(0, dragAxisSign_, 0) : Vec3(0, 0, dragAxisSign_));
            std::vector<float> ghostArrow;
            buildCylinder(ghostArrow, dragStartPos_ + d * (sStart * 0.06f), dragStartPos_ + d * (sStart * 0.82f), sStart * 0.016f);
            buildCone(ghostArrow, dragStartPos_ + d * (sStart * 0.82f), dragStartPos_ + d * (sStart * 1.04f), sStart * 0.056f);
            drawGizmoMesh(ghostArrow, Vec3(0.70f, 0.72f, 0.76f), 0.42f, vp);
        }

        // Fixed small solid grey origin dot + dark outline pinned at exact dragStartPos_
        std::vector<float> dotFill, dotRing;
        float dotR = sStart * 0.040f;
        const int dSegs = 20;
        for (int k = 0; k < dSegs; ++k) {
            float a0 = 2.0f * PI * float(k) / float(dSegs);
            float a1 = 2.0f * PI * float(k + 1) / float(dSegs);
            Vec3 p0 = dragStartPos_ + (rS * std::cos(a0) + uS * std::sin(a0)) * dotR;
            Vec3 p1 = dragStartPos_ + (rS * std::cos(a1) + uS * std::sin(a1)) * dotR;
            dotFill.insert(dotFill.end(), {dragStartPos_.x, dragStartPos_.y, dragStartPos_.z, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z});
            dotRing.insert(dotRing.end(), {p0.x, p0.y, p0.z});
        }
        drawGizmoMesh(dotFill, Vec3(0.68f, 0.70f, 0.74f), 0.96f, vp, GL_TRIANGLES);
        glLineWidth(1.6f);
        drawGizmoMesh(dotRing, Vec3(0.10f, 0.11f, 0.14f), 0.95f, vp, GL_LINE_LOOP);
    }

    // Phase 1.13.4: Auto-hide linear Move/Scale arrow ONLY when pointing straight at camera (unusable dot!)
    bool hideLinearX = (activeAxis_ == -1 && std::abs(camDir.x) > 0.96f);
    bool hideLinearY = (activeAxis_ == -1 && std::abs(camDir.y) > 0.96f);
    bool hideLinearZ = (activeAxis_ == -1 && std::abs(camDir.z) > 0.96f);

    bool showX = (activeAxis_ == 0) || ((activeAxis_ == -1 || activeAxis_ == 3) && !hideLinearX);
    bool showY = (activeAxis_ == 1) || ((activeAxis_ == -1 || activeAxis_ == 3) && !hideLinearY);
    bool showZ = (activeAxis_ == 2) || ((activeAxis_ == -1 || activeAxis_ == 3) && !hideLinearZ);

    std::vector<float> vx, vy, vz;
    if (activeTool_ == 1 || activeTool_ == 3) {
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
        } else {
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

        // Clean White Center Ring on BOTH Move and Scale (Blender style)
        float ringR = s * 0.145f;
        const int rSegs = 36;
        std::vector<float> centerRing;
        centerRing.reserve(rSegs * 3);
        for (int k = 0; k < rSegs; ++k) {
            float a = 2.0f * PI * float(k) / float(rSegs);
            Vec3 pt = o + (camRight * std::cos(a) + camUp * std::sin(a)) * ringR;
            centerRing.insert(centerRing.end(), {pt.x, pt.y, pt.z});
        }
        Vec3 ringCol = (activeAxis_ == 3) ? Vec3(1.0f, 0.68f, 0.18f) : Vec3(0.95f, 0.96f, 0.98f);
        glLineWidth(activeAxis_ == 3 ? 2.6f : 1.7f);
        drawGizmoMesh(centerRing, ringCol, activeAxis_ == 3 ? 0.98f : 0.84f, vp, GL_LINE_LOOP);
    } else if (activeTool_ == 2) {
        // Phase 1.13.3: Strictly Axis-Locked Curved Arrows (NO camera sliding, NO idle ring!)
        // + Double-sided Translucent Angle Wedge (visible in both + and - directions) + Always Visible!
        float rad = s * 1.12f;
        float tubeR = s * 0.016f;
        float coneR = s * 0.054f;
        float coneL = s * 0.155f;
        const int arcSegs = 20;

        // Phase 1.13.4-fix1: Red arrow over Red X-axis side (XZ plane), Green arrow over Green Y-axis side (YZ plane), Blue at bottom (XY plane)
        const Vec3 axisU[3] = {{0, 0, 1}, {0, 1, 0}, {1, 0, 0}};
        const Vec3 axisV[3] = {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}};
        // Discrete octant side-flipping (+X/-X, +Y/-Y, +Z/-Z) — NEVER slides while orbiting,
        // and cleanly flips to the camera-facing quadrant so arrows are NEVER buried behind the cube!
        const float octMidA[3] = {
            std::atan2(sx, sz), // Red X (XZ plane: u=+Z, v=+X, sits on Red X-axis side)
            std::atan2(sz, sy), // Green Y (YZ plane: u=+Y, v=+Z, sits on Green Y-axis side)
            std::atan2(sy, sx)  // Blue Z (XY plane: u=+X, v=+Y, sits at bottom)
        };
        const Vec3 axisCol[3] = {colX, colY, colZ};

        auto buildAxisRotateArc = [&](int axis, std::vector<float>& out, bool isActive) {
            Vec3 u = axisU[axis];
            Vec3 v = axisV[axis];
            float midA = octMidA[axis];
            float halfSpan = 0.42f; // Crisp compact arc centered cleanly inside its quadrant
            float aStart = isActive ? (rotStartAngle_ + deg2rad(rotAppliedDeg_) - halfSpan) : (midA - halfSpan);
            float aEnd   = isActive ? (rotStartAngle_ + deg2rad(rotAppliedDeg_) + halfSpan) : (midA + halfSpan);

            float mul = isActive ? 1.18f : 1.0f;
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

            // While actively rotating: 360° Circle + Double-Sided Translucent Angle Wedge + Start/Current Rays!
            if (isActive) {
                float sweepRad = deg2rad(rotAppliedDeg_);
                float clampedSweep = std::clamp(sweepRad, -2.0f * PI, 2.0f * PI);
                int wSegs = std::max(8, static_cast<int>(std::abs(clampedSweep) * 24.0f));
                if (std::abs(clampedSweep) > 0.005f) {
                    std::vector<float> wedgeTris;
                    wedgeTris.reserve(wSegs * 9);
                    for (int k = 0; k < wSegs; ++k) {
                        float t0 = rotStartAngle_ + clampedSweep * (float(k) / float(wSegs));
                        float t1 = rotStartAngle_ + clampedSweep * (float(k + 1) / float(wSegs));
                        Vec3 p0 = o + (u * std::cos(t0) + v * std::sin(t0)) * rad;
                        Vec3 p1 = o + (u * std::cos(t1) + v * std::sin(t1)) * rad;
                        wedgeTris.insert(wedgeTris.end(), {o.x, o.y, o.z, p0.x, p0.y, p0.z, p1.x, p1.y, p1.z});
                    }
                    glDisable(GL_CULL_FACE);
                    glDepthMask(GL_FALSE);
                    drawGizmoMesh(wedgeTris, axisCol[axis], 0.30f, vp, GL_TRIANGLES);
                    glDepthMask(GL_TRUE);
                }

                Vec3 pStartRay = o + (u * std::cos(rotStartAngle_) + v * std::sin(rotStartAngle_)) * rad;
                Vec3 pCurRay   = o + (u * std::cos(rotStartAngle_ + sweepRad) + v * std::sin(rotStartAngle_ + sweepRad)) * rad;
                std::vector<float> startRay = {o.x, o.y, o.z, pStartRay.x, pStartRay.y, pStartRay.z};
                std::vector<float> curRay   = {o.x, o.y, o.z, pCurRay.x, pCurRay.y, pCurRay.z};
                glLineWidth(1.5f);
                drawGizmoMesh(startRay, Vec3(0.85f, 0.87f, 0.90f), 0.65f, vp, GL_LINES);
                glLineWidth(2.2f);
                drawGizmoMesh(curRay, axisCol[axis], 0.95f, vp, GL_LINES);

                std::vector<float> guideRing;
                const int rSegs = 64;
                guideRing.reserve(rSegs * 3);
                for (int k = 0; k < rSegs; ++k) {
                    float a = 2.0f * PI * float(k) / float(rSegs);
                    Vec3 pt = o + (u * std::cos(a) + v * std::sin(a)) * rad;
                    guideRing.insert(guideRing.end(), {pt.x, pt.y, pt.z});
                }
                glLineWidth(1.8f);
                drawGizmoMesh(guideRing, axisCol[axis], 0.72f, vp, GL_LINE_LOOP);
            }
        };

        // Phase 1.13.4-fix1: Auto-hide Rotate arc ONLY when its visual plane is completely edge-on (<0.12)
        bool showRotX = (activeAxis_ == 0) || (activeAxis_ == -1 && std::abs(camDir.y) >= 0.12f);
        bool showRotY = (activeAxis_ == 1) || (activeAxis_ == -1 && std::abs(camDir.x) >= 0.12f);
        bool showRotZ = (activeAxis_ == 2) || (activeAxis_ == -1 && std::abs(camDir.z) >= 0.12f);

        if (showRotX) buildAxisRotateArc(0, vx, activeAxis_ == 0);
        if (showRotY) buildAxisRotateArc(1, vy, activeAxis_ == 1);
        if (showRotZ) buildAxisRotateArc(2, vz, activeAxis_ == 2);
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
    rotAppliedDeg_ = 0.0f;
    liveTransformText_.clear();
    auto* sel = findSelected();
    if (!sel || !sel->visible || sel->locked || (sel->objectType == 0 && sel->vertices.empty()) || activeTool_ < 1 || activeTool_ > 3) return -1;
    if (activeCameraId_ != -1) return -1;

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
            std::abs(camDir.x) > 0.96f,
            std::abs(camDir.y) > 0.96f,
            std::abs(camDir.z) > 0.96f
        };
        Vec3 dirs[3] = {{sx, 0, 0}, {0, sy, 0}, {0, 0, sz}};
        for (int i = 0; i < 3; ++i) {
            if (hidden[i]) continue;
            Vec3 spStart = projectToScreen(o + dirs[i] * (s * 0.15f), vp);
            Vec3 spTip = projectToScreen(o + dirs[i] * (s * 1.10f), vp);
            float d = distPointToSegment(normX, normY, spStart.x, spStart.y, spTip.x, spTip.y);
            if (d < bestDist) { bestDist = d; hit = i; }
        }
        if (hit == -1 && activeTool_ == 1) {
            Vec3 spCenter = projectToScreen(o, vp);
            float centerDist = std::hypot(normX - spCenter.x, normY - spCenter.y);
            if (centerDist < 0.075f) {
                hit = 3;
            } else if (sel->objectType == 0 && !sel->indices.empty()) {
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
        float rad = s * 1.12f;
        const Vec3 axisU[3] = {{0, 0, 1}, {0, 1, 0}, {1, 0, 0}};
        const Vec3 axisV[3] = {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}};
        const float octMidA[3] = {
            std::atan2(sx, sz),
            std::atan2(sz, sy),
            std::atan2(sy, sx)
        };
        bool rotHidden[3] = {
            std::abs(camDir.y) < 0.12f,
            std::abs(camDir.x) < 0.12f,
            std::abs(camDir.z) < 0.12f
        };
        const int segs = 20;
        for (int axis = 0; axis < 3; ++axis) {
            if (rotHidden[axis]) continue;
            float midA = octMidA[axis];
            float aStart = midA - 0.50f;
            float aEnd   = midA + 0.50f;
            for (int k = 0; k < segs; ++k) {
                float a0 = aStart + (aEnd - aStart) * (float(k) / segs);
                float a1 = aStart + (aEnd - aStart) * (float(k + 1) / segs);
                Vec3 p0 = projectToScreen(o + (axisU[axis] * std::cos(a0) + axisV[axis] * std::sin(a0)) * rad, vp);
                Vec3 p1 = projectToScreen(o + (axisU[axis] * std::cos(a1) + axisV[axis] * std::sin(a1)) * rad, vp);
                float dist = distPointToSegment(normX, normY, p0.x, p0.y, p1.x, p1.y);
                if (dist < bestDist) {
                    bestDist = dist;
                    hit = axis;
                    rotStartAngle_ = 0.5f * (a0 + a1);
                }
            }
        }
    }

    activeAxis_ = hit;
    if (hit != -1) {
        dragStartPos_ = sel->position;
        dragStartRot_ = sel->rotation;
        dragStartScl_ = sel->scale;
        dragAxisSign_ = (hit >= 0 && hit <= 2) ? signs[hit] : 1.0f;
        dragCurNormX_ = normX;
        dragCurNormY_ = normY;
        if (activeTool_ == 2 && hit >= 0 && hit <= 2) {
            Vec3 spO = projectToScreen(o, vp);
            dragPrevAngle_ = std::atan2((normY - spO.y) * float(height_), (normX - spO.x) * float(width_));
            // Plane normal matches (axisU x axisV): Red(XZ)->+Y, Green(YZ)->+X, Blue(XY)->+Z
            Vec3 planeNormal = (hit == 0) ? Vec3(0, 1, 0) : (hit == 1 ? Vec3(1, 0, 0) : Vec3(0, 0, 1));
            // Screen Y points down, so counter-clockwise on screen corresponds to -delta in atan2
            rotSign_ = (dot(camDir, planeNormal) >= 0.0f) ? -1.0f : 1.0f;
        }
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
    if (!sel || sel->locked) return;
    if (!undoPushedForDrag_) {
        pushUndoSnapshot();
        undoPushedForDrag_ = true;
    }

    // Screen-Space Free Move (activeAxis_ == 3)
    // Uses exact camera view basis from getViewProj() so finger drag matches screen 1:1 at every yaw/pitch (incl. Top-Down)
    if (activeTool_ == 1 && activeAxis_ == 3) {
        Vec3 eye = getCameraPosition();
        Vec3 upVec = (std::abs(pitch_) > 87.5f)
            ? Vec3(-std::cos(deg2rad(yaw_)), -std::sin(deg2rad(yaw_)), 0.0f)
            : Vec3(0.0f, 0.0f, 1.0f);
        Mat4 view = Mat4::lookAt(eye, target_, upVec);
        Vec3 right(view.m[0], view.m[4], view.m[8]);
        Vec3 up(view.m[1], view.m[5], view.m[9]);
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
        // Phase 1.13.2: Continuous Unwrapped Circular atan2 360°+ Rotation!
        dragCurNormX_ += dx / std::max(float(width_), 1.0f);
        dragCurNormY_ += dy / std::max(float(height_), 1.0f);
        float curAngle = std::atan2((dragCurNormY_ - spO.y) * float(height_), (dragCurNormX_ - spO.x) * float(width_));
        float delta = curAngle - dragPrevAngle_;
        while (delta > PI)  delta -= 2.0f * PI;
        while (delta < -PI) delta += 2.0f * PI;
        dragPrevAngle_ = curAngle;
        dragAccum_ += (delta * 180.0f / PI) * rotSign_;
        float rawApplied = snapEnabled_ ? (std::round(dragAccum_ / 15.0f) * 15.0f) : dragAccum_;
        float applied = std::fmod(rawApplied, 360.0f);
        if (std::abs(applied) < 1e-4f) applied = 0.0f;
        rotAppliedDeg_ = applied;
        // Phase 1.13.4-fix3: True World-Space Rotation (pre-multiply R_world * R_start)
        // Always rotates strictly in the arrow's World-Space plane regardless of prior object rotation!
        Mat4 startR = Mat4::rotationMatrix(dragStartRot_);
        Mat4 worldDelta = (activeAxis_ == 0) ? Mat4::rotateY(applied)
                        : (activeAxis_ == 1 ? Mat4::rotateX(applied) : Mat4::rotateZ(applied));
        Vec3 euler = Mat4::decomposeEulerXYZ(worldDelta * startR);
        sel->rotation = {wrapAngle360(euler.x), wrapAngle360(euler.y), wrapAngle360(euler.z)};
        std::snprintf(buf, sizeof(buf), "Rotate %s: %+.1f\xC2\xB0", axisName, applied);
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
    rotAppliedDeg_ = 0.0f;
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
        distance_ = std::clamp(distance_ / scaleFactor, 0.25f, 1000000.0f);
    }
}

void ForgeEngine::resetCamera() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    isOrtho_ = false;
    yaw_ = -52.0f; pitch_ = 28.0f; distance_ = 6.2f;
    if (auto* sel = findSelected()) target_ = sel->position;
    else target_ = {0.0f, 0.0f, 0.5f};
}

void ForgeEngine::focusSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    isOrtho_ = false;
    yaw_ = -52.0f;
    pitch_ = 28.0f;
    distance_ = 6.2f;
    if (auto* sel = findSelected()) {
        target_ = sel->position;
    } else {
        target_ = {0.0f, 0.0f, 0.5f};
    }
}

// Phase 1.13.2: 6-Axis Blender Z-Up Presets: 0=Reset, 1=+Z Top, 2=+X Right, 3=-Y Front, 4=-Z Bottom, 5=-X Left, 6=+Y Back
void ForgeEngine::setCameraPreset(int preset) {
    if (preset == 0) { resetCamera(); return; }
    std::lock_guard<std::mutex> lock(mutex_);
    activeCameraId_ = -1;
    if (preset == 1)      { yaw_ = -90.0f; pitch_ =  88.0f; } // +Z Top
    else if (preset == 2) { yaw_ =   0.0f; pitch_ =   0.0f; } // +X Right
    else if (preset == 3) { yaw_ = -90.0f; pitch_ =   0.0f; } // -Y Front
    else if (preset == 4) { yaw_ = -90.0f; pitch_ = -88.0f; } // -Z Bottom
    else if (preset == 5) { yaw_ = 180.0f; pitch_ =   0.0f; } // -X Left
    else if (preset == 6) { yaw_ =  90.0f; pitch_ =   0.0f; } // +Y Back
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
    snapEnabled_ = false;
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

int ForgeEngine::beginImportedMesh(const std::string& name,
                                   float px, float py, float pz,
                                   float rx, float ry, float rz,
                                   float sx, float sy, float sz,
                                   const float* interleavedVerts, int vertexCount,
                                   const uint32_t* indices, int indexCount,
                                   const int* subMeshTriples, int subMeshCount) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!interleavedVerts || vertexCount <= 0 || !indices || indexCount <= 0) return -1;
    pushUndoSnapshot();
    SceneObject obj;
    obj.id = nextId_++;
    obj.objectType = 0;
    obj.name = name.empty() ? ("Imported_" + std::to_string(obj.id)) : name;
    obj.position = {px, py, pz};
    obj.rotation = {wrapAngle360(rx), wrapAngle360(ry), wrapAngle360(rz)};
    obj.scale = {
        std::clamp(sx, 0.001f, 1000.0f),
        std::clamp(sy, 0.001f, 1000.0f),
        std::clamp(sz, 0.001f, 1000.0f)
    };
    obj.vertices.resize(static_cast<size_t>(vertexCount));
    bool hasNormals = false;
    for (int i = 0; i < vertexCount; ++i) {
        const float* v = interleavedVerts + static_cast<size_t>(i) * 8;
        obj.vertices[static_cast<size_t>(i)] = {v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7]};
        if (std::abs(v[3]) + std::abs(v[4]) + std::abs(v[5]) > 1e-4f) hasNormals = true;
    }
    obj.indices.assign(indices, indices + indexCount);
    if (!hasNormals) {
        recomputeFlatNormals(obj);
    }
    if (subMeshTriples && subMeshCount > 0) {
        obj.subMeshes.reserve(static_cast<size_t>(subMeshCount));
        for (int s = 0; s < subMeshCount; ++s) {
            uint32_t start = static_cast<uint32_t>(std::max(0, subMeshTriples[s * 3 + 0]));
            uint32_t count = static_cast<uint32_t>(std::max(0, subMeshTriples[s * 3 + 1]));
            int matIdx = std::max(0, subMeshTriples[s * 3 + 2]);
            if (start + count <= obj.indices.size() && count > 0) {
                obj.subMeshes.push_back({start, count, matIdx});
            }
        }
    }
    obj.ensureDefaultMaterial();
    int id = obj.id;
    objects_.push_back(std::move(obj));
    selectedId_ = id;
    return id;
}

void ForgeEngine::setImportedMaterialSlot(int objId, int slotIndex, const std::string& name,
                                          float r, float g, float b,
                                          float metallic, float roughness, float emission, float opacity,
                                          int alphaMode, bool doubleSided, float normalStrength) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (slotIndex < 0 || slotIndex > 128) return;
    for (auto& obj : objects_) {
        if (obj.id == objId) {
            if (static_cast<int>(obj.materials.size()) <= slotIndex) {
                obj.materials.resize(static_cast<size_t>(slotIndex + 1));
            }
            auto& slot = obj.materials[static_cast<size_t>(slotIndex)];
            slot.name = name.empty() ? ("Material " + std::to_string(slotIndex + 1)) : name;
            slot.baseColor = {std::clamp(r, 0.0f, 1.0f), std::clamp(g, 0.0f, 1.0f), std::clamp(b, 0.0f, 1.0f)};
            slot.metallic = std::clamp(metallic, 0.0f, 1.0f);
            slot.roughness = std::clamp(roughness, 0.05f, 1.0f);
            slot.emission = std::clamp(emission, 0.0f, 2.0f);
            slot.opacity = std::clamp(opacity, 0.02f, 1.0f);
            slot.alphaMode = std::clamp(alphaMode, 0, 2);
            slot.doubleSided = doubleSided;
            slot.normalStrength = std::clamp(normalStrength, 0.0f, 2.5f);
            if (slotIndex == 0) {
                obj.color = slot.baseColor;
                obj.metallic = slot.metallic;
                obj.roughness = slot.roughness;
                obj.emission = slot.emission;
                obj.alpha = slot.opacity;
            }
            return;
        }
    }
}

void ForgeEngine::setImportedMaterialTexture(int objId, int slotIndex, int mapType,
                                             int width, int height, const uint8_t* rgba) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!rgba || width <= 0 || height <= 0 || mapType < 0 || mapType > 5 || slotIndex < 0 || slotIndex > 128) return;
    for (auto& obj : objects_) {
        if (obj.id == objId) {
            if (static_cast<int>(obj.materials.size()) <= slotIndex) {
                obj.materials.resize(static_cast<size_t>(slotIndex + 1));
            }
            auto& tex = obj.materials[static_cast<size_t>(slotIndex)].maps[mapType];
            tex.width = width;
            tex.height = height;
            size_t byteCount = static_cast<size_t>(width) * static_cast<size_t>(height) * 4u;
            tex.rgba.assign(rgba, rgba + byteCount);
            tex.version = nextTexVersion_++;
            return;
        }
    }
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

    // Smart Clean Copy Naming: "Cube Copy", "Cube Copy 0", "Cube Copy 1", "Cube Copy 2"...
    std::string base = sel->name;
    // Strip trailing "_copy" repetitions if any
    while (base.size() >= 5 && base.substr(base.size() - 5) == "_copy") {
        base = base.substr(0, base.size() - 5);
    }
    // Strip trailing " Copy <digits>" or " Copy"
    auto copyPos = base.rfind(" Copy");
    if (copyPos != std::string::npos) {
        std::string tail = base.substr(copyPos + 5);
        bool allDigitsAfterSpace = (tail.empty()) ||
            (tail.size() >= 2 && tail[0] == ' ' && std::all_of(tail.begin() + 1, tail.end(), [](unsigned char c){ return std::isdigit(c); }));
        if (allDigitsAfterSpace) {
            base = base.substr(0, copyPos);
        }
    }
    if (base.empty()) base = "Object";

    auto nameExists = [&](const std::string& candidate) {
        for (const auto& o : objects_) {
            if (o.name == candidate) return true;
        }
        return false;
    };

    std::string nextName = base + " Copy";
    if (nameExists(nextName)) {
        int idx = 0;
        while (nameExists(base + " Copy " + std::to_string(idx))) {
            idx++;
        }
        nextName = base + " Copy " + std::to_string(idx);
    }
    copy.name = nextName;
    copy.position.x += 0.9f;
    objects_.push_back(copy);
    selectedId_ = copy.id;
}

void ForgeEngine::deleteSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (objects_.empty()) return;
    if (auto* sel = findSelected(); sel && sel->locked) return;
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

void ForgeEngine::setObjectLocked(int id, bool locked) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id) { o.locked = locked; break; }
    }
}

void ForgeEngine::setObjectGroup(int id, const std::string& groupName) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id) { o.groupName = groupName; break; }
    }
}

void ForgeEngine::resetSelectedOrigin() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        if (sel->locked) return;
        pushUndoSnapshot();
        sel->rotation = {0.0f, 0.0f, 0.0f};
        float zPlace = 0.0f;
        if (!sel->vertices.empty()) {
            float minZ = 1e9f;
            for (const auto& v : sel->vertices) {
                float vz = v.z * sel->scale.z;
                if (vz < minZ) minZ = vz;
            }
            if (minZ < 1e8f) zPlace = -minZ;
        }
        sel->position = {0.0f, 0.0f, zPlace};
    }
}

void ForgeEngine::setTransform(float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        if (sel->locked) return;
        pushUndoSnapshot();
        sel->position = {px, py, pz};
        float nrx = wrapAngle360(rx), nry = wrapAngle360(ry), nrz = wrapAngle360(rz);
        auto shortestDelta = [](float target, float cur) {
            float d = std::fmod(target - cur + 540.0f, 360.0f) - 180.0f;
            return d;
        };
        float dx = shortestDelta(nrx, sel->rotation.x);
        float dy = shortestDelta(nry, sel->rotation.y);
        float dz = shortestDelta(nrz, sel->rotation.z);
        int changed = (std::abs(dx) > 1e-3f ? 1 : 0) + (std::abs(dy) > 1e-3f ? 1 : 0) + (std::abs(dz) > 1e-3f ? 1 : 0);
        bool isReset = (nrx < 1e-3f && nry < 1e-3f && nrz < 1e-3f);
        if (changed == 1 && !isReset) {
            // Phase 1.13.4-fix3: Single-axis numeric rotation also applies in World Space
            Mat4 curR = Mat4::rotationMatrix(sel->rotation);
            Mat4 wDelta = (std::abs(dx) > 1e-3f) ? Mat4::rotateX(dx)
                        : ((std::abs(dy) > 1e-3f) ? Mat4::rotateY(dy) : Mat4::rotateZ(dz));
            Vec3 euler = Mat4::decomposeEulerXYZ(wDelta * curR);
            sel->rotation = {wrapAngle360(euler.x), wrapAngle360(euler.y), wrapAngle360(euler.z)};
        } else {
            sel->rotation = {nrx, nry, nrz};
        }
        sel->scale = {std::clamp(sx, 0.05f, 100.0f), std::clamp(sy, 0.05f, 100.0f), std::clamp(sz, 0.05f, 100.0f)};
    }
}

void ForgeEngine::setSelectedColor(float r, float g, float b) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->color = {r, g, b};
        sel->ensureDefaultMaterial();
        sel->materials[sel->activeMaterialSlot].baseColor = {r, g, b};
    }
}

void ForgeEngine::setSelectedMaterial(float roughness, float metallic, float emission, float alpha) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        sel->roughness = std::clamp(roughness, 0.05f, 1.0f);
        sel->metallic = std::clamp(metallic, 0.0f, 1.0f);
        sel->emission = std::clamp(emission, 0.0f, 2.0f);
        sel->alpha = std::clamp(alpha, 0.05f, 1.0f);
        sel->ensureDefaultMaterial();
        auto& slot = sel->materials[sel->activeMaterialSlot];
        slot.roughness = sel->roughness;
        slot.metallic = sel->metallic;
        slot.emission = sel->emission;
        slot.opacity = sel->alpha;
        if (slot.opacity < 0.99f && slot.alphaMode == 0) slot.alphaMode = 2;
    }
}

void ForgeEngine::selectMaterialSlot(int slotIndex) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        sel->ensureDefaultMaterial();
        sel->activeMaterialSlot = std::clamp(slotIndex, 0, static_cast<int>(sel->materials.size()) - 1);
    }
}

int ForgeEngine::addMaterialSlot(const std::string& name) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        sel->ensureDefaultMaterial();
        MaterialSlot slot;
        slot.name = name.empty() ? ("Material " + std::to_string(sel->materials.size() + 1)) : name;
        slot.baseColor = {0.72f, 0.74f, 0.78f};
        sel->materials.push_back(std::move(slot));
        sel->activeMaterialSlot = static_cast<int>(sel->materials.size()) - 1;
        return sel->activeMaterialSlot;
    }
    return 0;
}

void ForgeEngine::setMaterialSlotParams(int slotIndex, float r, float g, float b,
                                        float metallic, float roughness, float emission, float opacity,
                                        int alphaMode, bool doubleSided, float normalStrength,
                                        float uvScaleX, float uvScaleY, float uvOffX, float uvOffY) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        sel->ensureDefaultMaterial();
        int idx = std::clamp(slotIndex, 0, static_cast<int>(sel->materials.size()) - 1);
        auto& slot = sel->materials[idx];
        slot.baseColor = {std::clamp(r, 0.0f, 1.0f), std::clamp(g, 0.0f, 1.0f), std::clamp(b, 0.0f, 1.0f)};
        slot.metallic = std::clamp(metallic, 0.0f, 1.0f);
        slot.roughness = std::clamp(roughness, 0.05f, 1.0f);
        slot.emission = std::clamp(emission, 0.0f, 2.0f);
        slot.opacity = std::clamp(opacity, 0.02f, 1.0f);
        slot.alphaMode = std::clamp(alphaMode, 0, 2);
        slot.doubleSided = doubleSided;
        slot.normalStrength = std::clamp(normalStrength, 0.0f, 2.5f);
        slot.uvScaleX = std::clamp(uvScaleX, 0.05f, 32.0f);
        slot.uvScaleY = std::clamp(uvScaleY, 0.05f, 32.0f);
        slot.uvOffsetX = std::clamp(uvOffX, -10.0f, 10.0f);
        slot.uvOffsetY = std::clamp(uvOffY, -10.0f, 10.0f);
        if (idx == sel->activeMaterialSlot) {
            sel->color = slot.baseColor;
            sel->metallic = slot.metallic;
            sel->roughness = slot.roughness;
            sel->emission = slot.emission;
            sel->alpha = slot.opacity;
        }
    }
}

void ForgeEngine::setMaterialSlotAdvanced(int slotIndex, float clearcoat, float sheen, float ior) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        sel->ensureDefaultMaterial();
        int idx = std::clamp(slotIndex, 0, static_cast<int>(sel->materials.size()) - 1);
        auto& slot = sel->materials[idx];
        slot.clearcoat = std::clamp(clearcoat, 0.0f, 1.0f);
        slot.sheen = std::clamp(sheen, 0.0f, 1.0f);
        slot.ior = std::clamp(ior, 1.0f, 2.5f);
    }
}

void ForgeEngine::setMaterialSlotTexture(int slotIndex, int mapType, int width, int height, const uint8_t* rgba) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!rgba || width <= 0 || height <= 0 || mapType < 0 || mapType > 5) return;
    if (auto* sel = findSelected()) {
        sel->ensureDefaultMaterial();
        int idx = std::clamp(slotIndex, 0, static_cast<int>(sel->materials.size()) - 1);
        auto& tex = sel->materials[idx].maps[mapType];
        tex.width = width;
        tex.height = height;
        size_t byteCount = static_cast<size_t>(width) * static_cast<size_t>(height) * 4u;
        tex.rgba.assign(rgba, rgba + byteCount);
        tex.version = nextTexVersion_++;
    }
}

void ForgeEngine::clearMaterialSlotTexture(int slotIndex, int mapType) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (mapType < 0 || mapType > 5) return;
    if (auto* sel = findSelected()) {
        sel->ensureDefaultMaterial();
        int idx = std::clamp(slotIndex, 0, static_cast<int>(sel->materials.size()) - 1);
        auto& tex = sel->materials[idx].maps[mapType];
        tex.width = 0;
        tex.height = 0;
        tex.rgba.clear();
        tex.version = nextTexVersion_++;
    }
}

void ForgeEngine::setSelectedProcTexture(int texType) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0) {
        pushUndoSnapshot();
        sel->procTexture = std::clamp(texType, 0, 3);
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
            o.cameraFov = std::clamp(fov, 0.0f, 100.0f);
            break;
        }
    }
}

void ForgeEngine::setCameraZoom(int id, float zoom) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id && o.objectType == 1) {
            o.cameraZoom = std::clamp(zoom, -100.0f, 100.0f);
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
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyMirrorModifier(*sel, axis);
    }
    return false;
}

bool ForgeEngine::applyArrayModifier(int axis, int count, float offset) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyArrayModifier(*sel, axis, count, offset);
    }
    return false;
}

bool ForgeEngine::applySolidifyModifier(float thickness) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applySolidifyModifier(*sel, thickness);
    }
    return false;
}

void ForgeEngine::applyDecimateModifier() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        forge::applyDecimateModifier(*sel);
    }
}

// Phase 1.13.6 Part 4: Live Cyan Hologram Mirror + Glowing Orange Laser Seam
void ForgeEngine::drawMirrorHologram(const SceneObject& obj, const Mat4& vp) {
    if (obj.vertices.empty() || obj.indices.size() < 3) return;
    int axis3 = std::clamp(mirrorSignedAxis_ / 2, 0, 2);
    float piv = mirrorPivotOffset_;
    Mat4 model = obj.getModelMatrix();

    auto transformPt = [&](float lx, float ly, float lz) -> Vec3 {
        return Vec3{
            model.m[0] * lx + model.m[4] * ly + model.m[8] * lz + model.m[12],
            model.m[1] * lx + model.m[5] * ly + model.m[9] * lz + model.m[13],
            model.m[2] * lx + model.m[6] * ly + model.m[10] * lz + model.m[14]
        };
    };

    auto mirrorLocal = [&](const Vertex& v) -> Vec3 {
        float lx = v.x, ly = v.y, lz = v.z;
        if (axis3 == 0) lx = 2.0f * piv - lx;
        else if (axis3 == 1) ly = 2.0f * piv - ly;
        else lz = 2.0f * piv - lz;
        return transformPt(lx, ly, lz);
    };

    std::vector<size_t> triList;
    if (mirrorSelectionOnly_) {
        triList = collectSelectedFaceTriangles(obj);
    }
    bool useSubset = mirrorSelectionOnly_ && !triList.empty();

    std::vector<float> fillVerts;
    std::vector<float> wireVerts;
    size_t maxTris = std::min<size_t>(useSubset ? triList.size() : (obj.indices.size() / 3), 12000);
    fillVerts.reserve(maxTris * 9);
    wireVerts.reserve(maxTris * 18);

    float minA = 1e9f, maxA = -1e9f, minB = 1e9f, maxB = -1e9f;
    for (const auto& v : obj.vertices) {
        float a = (axis3 == 0) ? v.y : v.x;
        float b = (axis3 == 2) ? v.y : v.z;
        minA = std::min(minA, a); maxA = std::max(maxA, a);
        minB = std::min(minB, b); maxB = std::max(maxB, b);
    }
    float padA = std::max(0.18f, (maxA - minA) * 0.14f);
    float padB = std::max(0.18f, (maxB - minB) * 0.14f);
    minA -= padA; maxA += padA; minB -= padB; maxB += padB;

    for (size_t k = 0; k < maxTris; ++k) {
        size_t ti = useSubset ? (triList[k] * 3) : (k * 3);
        if (ti + 2 >= obj.indices.size()) continue;
        Vec3 p0 = mirrorLocal(obj.vertices[obj.indices[ti]]);
        Vec3 p1 = mirrorLocal(obj.vertices[obj.indices[ti + 1]]);
        Vec3 p2 = mirrorLocal(obj.vertices[obj.indices[ti + 2]]);
        fillVerts.insert(fillVerts.end(), {p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z});
        wireVerts.insert(wireVerts.end(), {
            p0.x, p0.y, p0.z, p1.x, p1.y, p1.z,
            p1.x, p1.y, p1.z, p2.x, p2.y, p2.z,
            p2.x, p2.y, p2.z, p0.x, p0.y, p0.z
        });
    }

    glDisable(GL_CULL_FACE);
    glDepthMask(GL_FALSE);
    if (!fillVerts.empty()) {
        drawGizmoMesh(fillVerts, {0.14f, 0.84f, 1.0f}, 0.22f, vp, GL_TRIANGLES);
    }
    if (!wireVerts.empty()) {
        glLineWidth(1.3f);
        drawGizmoMesh(wireVerts, {0.26f, 0.94f, 1.0f}, 0.78f, vp, GL_LINES);
    }
    auto seamPt = [&](float a, float b) -> Vec3 {
        if (axis3 == 0) return transformPt(piv, a, b);
        if (axis3 == 1) return transformPt(a, piv, b);
        return transformPt(a, b, piv);
    };
    Vec3 c0 = seamPt(minA, minB), c1 = seamPt(maxA, minB), c2 = seamPt(maxA, maxB), c3 = seamPt(minA, maxB);
    Vec3 topBase = seamPt((minA + maxA) * 0.5f, maxB);
    Vec3 topMid = seamPt((minA + maxA) * 0.5f, maxB + 0.14f);
    std::vector<float> seamLines = {
        c0.x, c0.y, c0.z, c1.x, c1.y, c1.z,
        c1.x, c1.y, c1.z, c2.x, c2.y, c2.z,
        c2.x, c2.y, c2.z, c3.x, c3.y, c3.z,
        c3.x, c3.y, c3.z, c0.x, c0.y, c0.z,
        topBase.x, topBase.y, topBase.z, topMid.x, topMid.y, topMid.z
    };
    glLineWidth(2.4f);
    drawGizmoMesh(seamLines, {1.0f, 0.55f, 0.16f}, 0.95f, vp, GL_LINES);
    glLineWidth(1.0f);
    glDepthMask(GL_TRUE);
}

void ForgeEngine::setMirrorPreview(bool enabled, int signedAxis, float pivotOffset, bool weldSeam, bool selectionOnly) {
    std::lock_guard<std::mutex> lock(mutex_);
    mirrorPreviewEnabled_ = enabled;
    mirrorSignedAxis_ = std::clamp(signedAxis, 0, 5);
    mirrorPivotOffset_ = std::clamp(pivotOffset, -5.0f, 5.0f);
    mirrorWeldSeam_ = weldSeam;
    mirrorSelectionOnly_ = selectionOnly;
}

bool ForgeEngine::applySmartMirror(int signedAxis, float pivotOffset, bool weldSeam, bool bisect) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        bool ok = forge::applySmartMirror(*sel, signedAxis, pivotOffset, weldSeam, bisect);
        mirrorPreviewEnabled_ = false;
        return ok;
    }
    return false;
}

bool ForgeEngine::applySubdivideMesh() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applySubdivideMesh(*sel);
    }
    return false;
}

bool ForgeEngine::applyInsetFaces(float amount) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyInsetFaces(*sel, amount);
    }
    return false;
}

bool ForgeEngine::applyMergeByDistance(float threshold) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyMergeByDistance(*sel, threshold);
    }
    return false;
}

bool ForgeEngine::applyExtrudeMesh(float amount) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyExtrudeMesh(*sel, amount);
    }
    return false;
}

bool ForgeEngine::applyBevelMesh(float amount) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyBevelMesh(*sel, amount);
    }
    return false;
}

bool ForgeEngine::applyLoopCutMesh(int axis, float offset) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyLoopCutMesh(*sel, axis, offset);
    }
    return false;
}

bool ForgeEngine::applySpinMesh(int axis, int steps) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applySpinMesh(*sel, axis, steps);
    }
    return false;
}

bool ForgeEngine::applyBridgeMesh() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected(); sel && sel->objectType == 0 && !sel->locked) {
        pushUndoSnapshot();
        return forge::applyBridgeMesh(*sel);
    }
    return false;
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
       << ",\"camYaw\":" << yaw_ << ",\"camPitch\":" << pitch_
       << ",\"objects\":[";
    for (size_t i = 0; i < objects_.size(); ++i) {
        const auto& o = objects_[i];
        ss << "{\"id\":" << o.id
           << ",\"type\":" << o.objectType
           << ",\"name\":\"" << escapeJson(o.name) << "\""
           << ",\"visible\":" << (o.visible ? "true" : "false")
           << ",\"locked\":" << (o.locked ? "true" : "false")
           << ",\"groupName\":\"" << escapeJson(o.groupName) << "\""
           << ",\"px\":" << o.position.x << ",\"py\":" << o.position.y << ",\"pz\":" << o.position.z
           << ",\"rx\":" << o.rotation.x << ",\"ry\":" << o.rotation.y << ",\"rz\":" << o.rotation.z
           << ",\"sx\":" << o.scale.x << ",\"sy\":" << o.scale.y << ",\"sz\":" << o.scale.z
           << ",\"cr\":" << o.color.x << ",\"cg\":" << o.color.y << ",\"cb\":" << o.color.z
           << ",\"rough\":" << o.roughness
           << ",\"metal\":" << o.metallic
           << ",\"emit\":" << o.emission
           << ",\"alpha\":" << o.alpha << ",\"ptex\":" << o.procTexture << ",\"smooth\":" << (o.smoothShading ? "true" : "false")
           << ",\"ltype\":" << o.lightType
           << ",\"lint\":" << o.lightIntensity
           << ",\"fov\":" << o.cameraFov
           << ",\"camZoom\":" << o.cameraZoom
           << ",\"tris\":" << o.triangleCount() << ",\"selFace\":" << o.selectedFace << ",\"tPts\":" << o.tracePoints.size() << ",\"tClosed\":" << (o.traceClosed ? "true" : "false")
           << ",\"activeMat\":" << o.activeMaterialSlot << ",\"materials\":[";
        if (o.materials.empty()) {
            ss << "{\"name\":\"Material 1\",\"r\":" << o.color.x << ",\"g\":" << o.color.y << ",\"b\":" << o.color.z
               << ",\"metal\":" << o.metallic << ",\"rough\":" << o.roughness << ",\"emit\":" << o.emission
               << ",\"alpha\":" << o.alpha << ",\"alphaMode\":" << (o.alpha < 0.99f ? 2 : 0)
               << ",\"ds\":false,\"nStr\":1.00,\"cc\":0.00,\"sh\":0.00,\"ior\":1.50,\"uvSX\":1.00,\"uvSY\":1.00,\"uvOX\":0.00,\"uvOY\":0.00,\"maps\":0}";
        } else {
            for (size_t m = 0; m < o.materials.size(); ++m) {
                const auto& ms = o.materials[m];
                ss << "{\"name\":\"" << escapeJson(ms.name) << "\""
                   << ",\"r\":" << ms.baseColor.x << ",\"g\":" << ms.baseColor.y << ",\"b\":" << ms.baseColor.z
                   << ",\"metal\":" << ms.metallic << ",\"rough\":" << ms.roughness << ",\"emit\":" << ms.emission
                   << ",\"alpha\":" << ms.opacity << ",\"alphaMode\":" << ms.alphaMode
                   << ",\"ds\":" << (ms.doubleSided ? "true" : "false")
                   << ",\"nStr\":" << ms.normalStrength
                   << ",\"cc\":" << ms.clearcoat << ",\"sh\":" << ms.sheen << ",\"ior\":" << ms.ior
                   << ",\"uvSX\":" << ms.uvScaleX << ",\"uvSY\":" << ms.uvScaleY
                   << ",\"uvOX\":" << ms.uvOffsetX << ",\"uvOY\":" << ms.uvOffsetY
                   << ",\"maps\":" << ms.mapBitmask() << "}"
                   << (m + 1 < o.materials.size() ? "," : "");
            }
        }
        ss << "]}"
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
