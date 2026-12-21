#include "Engine.h"
#include <android/log.h>
#include <sstream>
#include <iomanip>
#include <cmath>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Forge3D", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Forge3D", __VA_ARGS__)

namespace forge {

static const char* kMeshVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
uniform mat4 uMVP;
uniform mat4 uModel;
out vec3 vNormal;
out vec3 vWorldPos;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(uModel) * aNormal);
    gl_Position = uMVP * vec4(aPos, 1.0);
}
)";

static const char* kMeshFrag = R"(#version 300 es
precision mediump float;
in vec3 vNormal;
in vec3 vWorldPos;
uniform vec3 uColor;
uniform vec3 uCamPos;
uniform int uShadingMode;
uniform int uIsOutline;
out vec4 FragColor;
void main() {
    if (uIsOutline == 1) {
        FragColor = vec4(0.91, 0.49, 0.05, 1.0); // Blender Orange #E87D0D
        return;
    }
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    if (uShadingMode == 0) {
        FragColor = vec4(uColor * 0.9, 1.0);
        return;
    }
    if (uShadingMode == 1) {
        float hemi = 0.55 + 0.45 * clamp(dot(N, normalize(vec3(0.4, 0.9, 0.5))), -0.3, 1.0);
        FragColor = vec4(uColor * hemi, 1.0);
        return;
    }
    // Key + Fill + Rim lighting (Shaded / MatCap-style)
    vec3 L1 = normalize(vec3(3.0, 5.0, 4.0));
    vec3 L2 = normalize(vec3(-4.0, 2.0, -3.0));
    float diff1 = max(dot(N, L1), 0.0);
    float diff2 = max(dot(N, L2), 0.0) * 0.35;
    vec3 H = normalize(L1 + V);
    float specPower = (uShadingMode == 3) ? 64.0 : 24.0;
    float specStr = (uShadingMode == 3) ? 0.55 : 0.22;
    float spec = pow(max(dot(N, H), 0.0), specPower) * specStr;
    float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * (uShadingMode == 3 ? 0.35 : 0.12);
    vec3 col = uColor * (0.24 + diff1 * 0.72 + diff2) + vec3(spec + rim);
    FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
)";

static const char* kLineVert = R"(#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aCol;
uniform mat4 uVP;
out vec3 vCol;
void main() {
    vCol = aCol;
    gl_Position = uVP * vec4(aPos, 1.0);
}
)";

static const char* kLineFrag = R"(#version 300 es
precision mediump float;
in vec3 vCol;
out vec4 FragColor;
void main() {
    FragColor = vec4(vCol, 1.0);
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

ForgeEngine::ForgeEngine() {
    // Start with a clean Blender-like default Cube in the center
    SceneObject cube = createPrimitive(PrimitiveType::Cube, nextId_++, "Cube");
    cube.color = {0.72f, 0.75f, 0.80f};
    objects_.push_back(cube);
    selectedId_ = cube.id;
}

void ForgeEngine::onSurfaceCreated() {
    std::lock_guard<std::mutex> lock(mutex_);
    glClearColor(0.118f, 0.118f, 0.125f, 1.0f); // #1E1E20 Charcoal
    glEnable(GL_DEPTH_TEST);
    glDepthFunc(GL_LEQUAL);
    initShaders();
    initGrid();
    LOGI("Forge3D OpenGL ES 3.0 initialized");
}

void ForgeEngine::onSurfaceChanged(int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);
    width_ = std::max(1, width);
    height_ = std::max(1, height);
    glViewport(0, 0, width_, height_);
}

void ForgeEngine::initShaders() {
    meshProgram_ = linkProgram(kMeshVert, kMeshFrag);
    lineProgram_ = linkProgram(kLineVert, kLineFrag);
}

void ForgeEngine::initGrid() {
    std::vector<float> verts;
    const int half = 12;
    const float step = 0.5f;
    auto pushLine = [&](Vec3 a, Vec3 b, Vec3 col) {
        verts.insert(verts.end(), {a.x, a.y, a.z, col.x, col.y, col.z,
                                   b.x, b.y, b.z, col.x, col.y, col.z});
    };
    for (int i = -half; i <= half; ++i) {
        float p = i * step;
        float lim = half * step;
        if (i == 0) {
            pushLine({-lim, 0, 0}, {lim, 0, 0}, {0.82f, 0.25f, 0.27f}); // Red X axis
            pushLine({0, 0, -lim}, {0, 0, lim}, {0.28f, 0.68f, 0.36f}); // Green Z/Y floor axis
        } else {
            Vec3 c = (i % 2 == 0) ? Vec3(0.24f, 0.24f, 0.26f) : Vec3(0.18f, 0.18f, 0.20f);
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

Vec3 ForgeEngine::getCameraPosition() const {
    float ry = deg2rad(yaw_);
    float rp = deg2rad(pitch_);
    float cx = distance_ * std::cos(rp) * std::sin(ry);
    float cy = distance_ * std::sin(rp);
    float cz = distance_ * std::cos(rp) * std::cos(ry);
    return target_ + Vec3(cx, cy, cz);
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
    if (!meshProgram_ || !lineProgram_) return;

    float aspect = float(width_) / float(height_);
    Vec3 camPos = getCameraPosition();
    Mat4 proj = Mat4::perspective(45.0f, aspect, 0.05f, 150.0f);
    Mat4 view = Mat4::lookAt(camPos, target_, {0.0f, 1.0f, 0.0f});
    Mat4 vp = proj * view;

    drawGridAndAxes(vp);

    for (const auto& obj : objects_) {
        if (!obj.visible) continue;
        drawObject(obj, vp, camPos, obj.id == selectedId_);
    }

    if (auto* sel = findSelected(); sel && sel->visible && activeTool_ >= 1 && activeTool_ <= 3) {
        drawGizmo(sel->position, vp);
    }
}

void ForgeEngine::drawGridAndAxes(const Mat4& vp) {
    glUseProgram(lineProgram_);
    glUniformMatrix4fv(glGetUniformLocation(lineProgram_, "uVP"), 1, GL_FALSE, vp.m);
    glBindVertexArray(gridVao_);
    glLineWidth(1.5f);
    glDrawArrays(GL_LINES, 0, gridVertexCount_);
    glBindVertexArray(0);
}

void ForgeEngine::drawObject(const SceneObject& obj, const Mat4& vp, const Vec3& camPos, bool isSelected) {
    if (obj.vertices.empty() || obj.indices.empty()) return;

    GLuint vao, vbo, ebo;
    glGenVertexArrays(1, &vao);
    glGenBuffers(1, &vbo);
    glGenBuffers(1, &ebo);
    glBindVertexArray(vao);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, obj.vertices.size() * sizeof(Vertex), obj.vertices.data(), GL_STREAM_DRAW);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
    glBufferData(GL_ELEMENT_ARRAY_BUFFER, obj.indices.size() * sizeof(uint32_t), obj.indices.data(), GL_STREAM_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(3 * sizeof(float)));

    Mat4 model = obj.getModelMatrix();
    Mat4 mvp = vp * model;

    glUseProgram(meshProgram_);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uModel"), 1, GL_FALSE, model.m);
    glUniformMatrix4fv(glGetUniformLocation(meshProgram_, "uMVP"), 1, GL_FALSE, mvp.m);
    glUniform3f(glGetUniformLocation(meshProgram_, "uColor"), obj.color.x, obj.color.y, obj.color.z);
    glUniform3f(glGetUniformLocation(meshProgram_, "uCamPos"), camPos.x, camPos.y, camPos.z);
    glUniform1i(glGetUniformLocation(meshProgram_, "uShadingMode"), shadingMode_);
    glUniform1i(glGetUniformLocation(meshProgram_, "uIsOutline"), 0);

    if (shadingMode_ == 0) {
        // Wireframe-style line edges
        glLineWidth(1.5f);
        glDrawElements(GL_LINES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
    } else {
        glEnable(GL_POLYGON_OFFSET_FILL);
        glPolygonOffset(1.0f, 1.0f);
        glDrawElements(GL_TRIANGLES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
        glDisable(GL_POLYGON_OFFSET_FILL);
    }

    // Orange Blender-style selection / Edit Mode overlay
    if (isSelected) {
        glUniform1i(glGetUniformLocation(meshProgram_, "uIsOutline"), 1);
        glLineWidth(appMode_ == 1 ? 2.2f : 1.6f);
        glDrawElements(GL_LINE_LOOP, static_cast<GLsizei>(std::min<size_t>(obj.indices.size(), 6)), GL_UNSIGNED_INT, 0);
        if (appMode_ == 1) {
            glDrawElements(GL_LINES, static_cast<GLsizei>(obj.indices.size()), GL_UNSIGNED_INT, 0);
        }
    }

    glBindVertexArray(0);
    glDeleteBuffers(1, &vbo);
    glDeleteBuffers(1, &ebo);
    glDeleteVertexArrays(1, &vao);
}

void ForgeEngine::drawGizmo(const Vec3& o, const Mat4& vp) {
    glDisable(GL_DEPTH_TEST);
    float len = 0.85f;
    float data[] = {
        o.x, o.y, o.z, 0.92f, 0.26f, 0.28f,  o.x + len, o.y, o.z, 0.92f, 0.26f, 0.28f, // Red X
        o.x, o.y, o.z, 0.27f, 0.72f, 0.38f,  o.x, o.y + len, o.z, 0.27f, 0.72f, 0.38f, // Green Y
        o.x, o.y, o.z, 0.23f, 0.55f, 0.96f,  o.x, o.y, o.z + len, 0.23f, 0.55f, 0.96f  // Blue Z
    };
    GLuint vao, vbo;
    glGenVertexArrays(1, &vao);
    glGenBuffers(1, &vbo);
    glBindVertexArray(vao);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(data), data, GL_STREAM_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 3, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)(3 * sizeof(float)));

    glUseProgram(lineProgram_);
    glUniformMatrix4fv(glGetUniformLocation(lineProgram_, "uVP"), 1, GL_FALSE, vp.m);
    glLineWidth(5.0f);
    glDrawArrays(GL_LINES, 0, 6);

    glBindVertexArray(0);
    glDeleteBuffers(1, &vbo);
    glDeleteVertexArrays(1, &vao);
    glEnable(GL_DEPTH_TEST);
}

void ForgeEngine::orbit(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    yaw_ -= dx * 0.35f;
    pitch_ = std::clamp(pitch_ + dy * 0.30f, -85.0f, 85.0f);
}

void ForgeEngine::pan(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    float ry = deg2rad(yaw_);
    Vec3 right{std::cos(ry), 0.0f, -std::sin(ry)};
    Vec3 up{0.0f, 1.0f, 0.0f};
    float speed = distance_ * 0.0018f;
    target_ = target_ - right * (dx * speed) + up * (dy * speed);
}

void ForgeEngine::zoom(float scaleFactor) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (scaleFactor > 0.01f) {
        distance_ = std::clamp(distance_ / scaleFactor, 1.2f, 45.0f);
    }
}

void ForgeEngine::resetCamera() {
    std::lock_guard<std::mutex> lock(mutex_);
    yaw_ = 42.0f; pitch_ = 28.0f; distance_ = 5.2f; target_ = {0.0f, 0.5f, 0.0f};
}

void ForgeEngine::setCameraPreset(int preset) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (preset == 1) { yaw_ = 0.0f; pitch_ = 0.0f; }        // Front
    else if (preset == 2) { yaw_ = 90.0f; pitch_ = 0.0f; }  // Right
    else if (preset == 3) { yaw_ = 0.0f; pitch_ = 85.0f; }  // Top
    else { yaw_ = 42.0f; pitch_ = 28.0f; }                  // Perspective
}

void ForgeEngine::tapSelect(float normX, float normY) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (objects_.empty()) return;
    float aspect = float(width_) / float(height_);
    Vec3 camPos = getCameraPosition();
    Mat4 vp = Mat4::perspective(45.0f, aspect, 0.05f, 150.0f) * Mat4::lookAt(camPos, target_, {0, 1, 0});

    // Pick closest visible object center in screen space within radius
    float bestDist = 0.18f;
    int bestId = -1;
    for (const auto& o : objects_) {
        if (!o.visible) continue;
        Vec3 ndc = vp.transformPoint(o.position);
        float sx = (ndc.x + 1.0f) * 0.5f;
        float sy = (1.0f - ndc.y) * 0.5f;
        float d = std::hypot(sx - normX, sy - normY);
        if (d < bestDist) {
            bestDist = d;
            bestId = o.id;
        }
    }
    if (bestId != -1) selectedId_ = bestId;
}

void ForgeEngine::dragActiveTool(float dx, float dy) {
    std::lock_guard<std::mutex> lock(mutex_);
    auto* sel = findSelected();
    if (!sel) return;
    float ry = deg2rad(yaw_);
    Vec3 right{std::cos(ry), 0.0f, -std::sin(ry)};
    if (activeTool_ == 1) { // Move
        float s = distance_ * 0.0022f;
        sel->position += right * (dx * s) + Vec3(0, -dy * s, 0);
    } else if (activeTool_ == 2) { // Rotate
        sel->rotation.y += dx * 0.45f;
        sel->rotation.x += dy * 0.45f;
    } else if (activeTool_ == 3) { // Scale
        float delta = (dx - dy) * 0.004f;
        sel->scale.x = std::clamp(sel->scale.x + delta, 0.1f, 20.0f);
        sel->scale.y = std::clamp(sel->scale.y + delta, 0.1f, 20.0f);
        sel->scale.z = std::clamp(sel->scale.z + delta, 0.1f, 20.0f);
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

int ForgeEngine::addPrimitive(int primitiveType) {
    std::lock_guard<std::mutex> lock(mutex_);
    pushUndoSnapshot();
    const char* names[] = {"Cube", "Sphere", "Cylinder", "Cone", "Plane", "Torus"};
    int idx = std::clamp(primitiveType, 0, 5);
    int id = nextId_++;
    std::string nm = std::string(names[idx]) + "." + std::to_string(id);
    SceneObject obj = createPrimitive(static_cast<PrimitiveType>(idx), id, nm);
    // Offset slightly if another object is at origin
    obj.position.x = ((id - 1) % 3) * 0.6f - 0.6f;
    if (id == 1) obj.position.x = 0.0f;
    objects_.push_back(obj);
    selectedId_ = id;
    return id;
}

void ForgeEngine::duplicateSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    auto* sel = findSelected();
    if (!sel) return;
    pushUndoSnapshot();
    SceneObject copy = *sel;
    copy.id = nextId_++;
    copy.name = sel->name + "_copy";
    copy.position.x += 0.8f;
    objects_.push_back(copy);
    selectedId_ = copy.id;
}

void ForgeEngine::deleteSelected() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (objects_.empty()) return;
    pushUndoSnapshot();
    objects_.erase(std::remove_if(objects_.begin(), objects_.end(),
        [&](const SceneObject& o) { return o.id == selectedId_; }), objects_.end());
    selectedId_ = objects_.empty() ? -1 : objects_.back().id;
}

void ForgeEngine::selectObjectById(int id) {
    std::lock_guard<std::mutex> lock(mutex_);
    selectedId_ = id;
}

void ForgeEngine::toggleObjectVisibility(int id) {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& o : objects_) {
        if (o.id == id) { o.visible = !o.visible; break; }
    }
}

void ForgeEngine::setTransform(float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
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
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        extrudeTopFace(*sel, distance);
    }
}

void ForgeEngine::applyInset(float factor) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        insetTopFace(*sel, factor);
    }
}

void ForgeEngine::applySubdivide() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (auto* sel = findSelected()) {
        pushUndoSnapshot();
        subdivideMesh(*sel);
    }
}

void ForgeEngine::setAppMode(int mode) { std::lock_guard<std::mutex> l(mutex_); appMode_ = mode; }
void ForgeEngine::setEditSubMode(int subMode) { std::lock_guard<std::mutex> l(mutex_); editSubMode_ = subMode; }
void ForgeEngine::setActiveTool(int tool) { std::lock_guard<std::mutex> l(mutex_); activeTool_ = tool; }
void ForgeEngine::setShadingMode(int mode) { std::lock_guard<std::mutex> l(mutex_); shadingMode_ = mode; }

std::string ForgeEngine::getSceneStateJson() {
    std::lock_guard<std::mutex> lock(mutex_);
    int totalTris = 0;
    for (const auto& o : objects_) if (o.visible) totalTris += o.triangleCount();
    std::ostringstream ss;
    ss << std::fixed << std::setprecision(2);
    ss << "{\"selectedId\":" << selectedId_
       << ",\"totalTris\":" << totalTris
       << ",\"canUndo\":" << (undoStack_.empty() ? "false" : "true")
       << ",\"canRedo\":" << (redoStack_.empty() ? "false" : "true")
       << ",\"objects\":[";
    for (size_t i = 0; i < objects_.size(); ++i) {
        const auto& o = objects_[i];
        ss << "{\"id\":" << o.id
           << ",\"name\":\"" << o.name << "\""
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
