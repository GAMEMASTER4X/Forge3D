#include <jni.h>
#include "Engine.h"
#include <memory>
#include <string>
#include <vector>

static std::unique_ptr<forge::ForgeEngine> gEngine;
static forge::ForgeEngine& engine() {
    if (!gEngine) gEngine = std::make_unique<forge::ForgeEngine>();
    return *gEngine;
}

static std::string jstringToStd(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    std::string out = chars ? chars : "";
    if (chars) env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

extern "C" {

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_onSurfaceCreated(JNIEnv*, jobject) { engine().onSurfaceCreated(); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_onSurfaceChanged(JNIEnv*, jobject, jint w, jint h) { engine().onSurfaceChanged(w, h); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_onDrawFrame(JNIEnv*, jobject) { engine().onDrawFrame(); }

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_orbit(JNIEnv*, jobject, jfloat dx, jfloat dy) { engine().orbit(dx, dy); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_pan(JNIEnv*, jobject, jfloat dx, jfloat dy) { engine().pan(dx, dy); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_zoom(JNIEnv*, jobject, jfloat factor) { engine().zoom(factor); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_focusSelected(JNIEnv*, jobject) { engine().focusSelected(); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setCameraPreset(JNIEnv*, jobject, jint preset) { engine().setCameraPreset(preset); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setOrtho(JNIEnv*, jobject, jboolean ortho) { engine().setOrtho(ortho == JNI_TRUE); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setSnapEnabled(JNIEnv*, jobject, jboolean enabled) { engine().setSnapEnabled(enabled == JNI_TRUE); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setActiveCameraView(JNIEnv*, jobject, jint cameraId) { engine().setActiveCameraView(cameraId); }

JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_onTouchDown(JNIEnv*, jobject, jfloat nx, jfloat ny) { return engine().onTouchDown(nx, ny); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_onTouchDrag(JNIEnv*, jobject, jfloat dx, jfloat dy) { engine().onTouchDrag(dx, dy); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_onTouchUp(JNIEnv*, jobject) { engine().onTouchUp(); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_tapSelect(JNIEnv*, jobject, jfloat nx, jfloat ny) { engine().tapSelect(nx, ny); }

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_resetScene(JNIEnv*, jobject, jint starterType) {
    engine().resetScene(starterType);
}
JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_addPrimitive(JNIEnv*, jobject, jint type) { return engine().addPrimitive(type); }
JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_importOBJ(JNIEnv* env, jobject, jstring objText, jstring name) {
    return engine().importOBJ(jstringToStd(env, objText), jstringToStd(env, name));
}
JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_importSTL(JNIEnv* env, jobject, jbyteArray data, jstring name) {
    if (!data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(data, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    return engine().importSTL(buf.data(), buf.size(), jstringToStd(env, name));
}
JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_loadF3D(JNIEnv* env, jobject, jstring jsonText) {
    return engine().loadF3D(jstringToStd(env, jsonText)) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_renameObject(JNIEnv* env, jobject, jint id, jstring newName) {
    engine().renameObject(id, jstringToStd(env, newName));
}

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_duplicateSelected(JNIEnv*, jobject) { engine().duplicateSelected(); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_deleteSelected(JNIEnv*, jobject) { engine().deleteSelected(); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_selectObjectById(JNIEnv*, jobject, jint id) { engine().selectObjectById(id); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_toggleObjectVisibility(JNIEnv*, jobject, jint id) { engine().toggleObjectVisibility(id); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_resetSelectedOrigin(JNIEnv*, jobject) { engine().resetSelectedOrigin(); }

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setTransform(
    JNIEnv*, jobject, jfloat px, jfloat py, jfloat pz,
    jfloat rx, jfloat ry, jfloat rz, jfloat sx, jfloat sy, jfloat sz) {
    engine().setTransform(px, py, pz, rx, ry, rz, sx, sy, sz);
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setSelectedColor(JNIEnv*, jobject, jfloat r, jfloat g, jfloat b) { engine().setSelectedColor(r, g, b); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setSelectedMaterial(JNIEnv*, jobject, jfloat roughness, jfloat metallic, jfloat emission, jfloat alpha) {
    engine().setSelectedMaterial(roughness, metallic, emission, alpha);
}

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setSelectedProcTexture(JNIEnv*, jobject, jint texType) {
    engine().setSelectedProcTexture(texType);
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setObjectLightProps(JNIEnv*, jobject, jint id, jint lightType, jfloat intensity, jfloat r, jfloat g, jfloat b) {
    engine().setObjectLightProps(id, lightType, intensity, r, g, b);
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setCameraFov(JNIEnv*, jobject, jint id, jfloat fov) {
    engine().setCameraFov(id, fov);
}


JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setAppMode(JNIEnv*, jobject, jint mode) { engine().setAppMode(mode); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setEditSubMode(JNIEnv*, jobject, jint subMode) { engine().setEditSubMode(subMode); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setActiveTool(JNIEnv*, jobject, jint tool) { engine().setActiveTool(tool); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setShadingMode(JNIEnv*, jobject, jint mode) { engine().setShadingMode(mode); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setLightPreset(JNIEnv*, jobject, jint preset) { engine().setLightPreset(preset); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setWireframeOverlay(JNIEnv*, jobject, jboolean on) { engine().setWireframeOverlay(on == JNI_TRUE); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setBackdropPreset(JNIEnv*, jobject, jint preset) { engine().setBackdropPreset(preset); }
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setCleanRenderMode(JNIEnv*, jobject, jboolean clean) { engine().setCleanRenderMode(clean == JNI_TRUE); }

JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_undo(JNIEnv*, jobject) { return engine().undo() ? JNI_TRUE : JNI_FALSE; }
JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_redo(JNIEnv*, jobject) { return engine().redo() ? JNI_TRUE : JNI_FALSE; }

JNIEXPORT jstring JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_getSceneStateJson(JNIEnv* env, jobject) {
    return env->NewStringUTF(engine().getSceneStateJson().c_str());
}
JNIEXPORT jstring JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_exportOBJ(JNIEnv* env, jobject, jint upAxis) {
    return env->NewStringUTF(engine().exportOBJ(upAxis).c_str());
}
JNIEXPORT jstring JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_exportF3D(JNIEnv* env, jobject) {
    return env->NewStringUTF(engine().exportF3D().c_str());
}


JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_addImagePlane(
        JNIEnv* env, jobject, jbyteArray rgbaArr, jint width, jint height, jstring name) {
    jsize len = env->GetArrayLength(rgbaArr);
    if (len <= 0 || width <= 0 || height <= 0) return -1;
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(rgbaArr, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    return gEngine->addImagePlane(buf.data(), width, height, jstringToStd(env, name));
}

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setSmoothShading(JNIEnv*, jobject, jboolean smooth) {
    gEngine->setSmoothShading(smooth == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_applyMirrorModifier(JNIEnv*, jobject, jint axis) {
    return gEngine->applyMirrorModifier(axis) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_applyArrayModifier(JNIEnv*, jobject, jint axis, jint count, jfloat offset) {
    return gEngine->applyArrayModifier(axis, count, offset) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_applySolidifyModifier(JNIEnv*, jobject, jfloat thickness) {
    return gEngine->applySolidifyModifier(thickness) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_applyDecimateModifier(JNIEnv*, jobject) {
    gEngine->applyDecimateModifier();
}


JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_joinObjects(JNIEnv* env, jobject, jintArray idsArr) {
    if (!idsArr) return JNI_FALSE;
    jsize len = env->GetArrayLength(idsArr);
    if (len < 2) return JNI_FALSE;
    std::vector<int> ids(static_cast<size_t>(len));
    jint* elems = env->GetIntArrayElements(idsArr, nullptr);
    for (jsize i = 0; i < len; ++i) ids[static_cast<size_t>(i)] = static_cast<int>(elems[i]);
    env->ReleaseIntArrayElements(idsArr, elems, JNI_ABORT);
    return engine().joinObjects(ids) ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setTraceDrawMode(JNIEnv*, jobject, jboolean enabled) {
    engine().setTraceDrawMode(enabled == JNI_TRUE);
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_undoTracePoint(JNIEnv*, jobject) {
    engine().undoTracePoint();
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_clearTracePoints(JNIEnv*, jobject) {
    engine().clearTracePoints();
}
JNIEXPORT jboolean JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_closeTraceShape(JNIEnv*, jobject) {
    return engine().closeTraceShape() ? JNI_TRUE : JNI_FALSE;
}
JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_convertTraceTo3D(JNIEnv*, jobject, jfloat depth, jfloat roundness, jint smoothSteps) {
    return engine().convertTraceTo3D(depth, roundness, smoothSteps);
}


JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_selectMaterialSlot(JNIEnv*, jobject, jint slotIndex) {
    engine().selectMaterialSlot(slotIndex);
}
JNIEXPORT jint JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_addMaterialSlot(JNIEnv* env, jobject, jstring name) {
    const char* c = name ? env->GetStringUTFChars(name, nullptr) : "";
    std::string s(c ? c : "");
    if (name && c) env->ReleaseStringUTFChars(name, c);
    return engine().addMaterialSlot(s);
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setMaterialSlotParams(
    JNIEnv*, jobject, jint slotIndex,
    jfloat r, jfloat g, jfloat b,
    jfloat metallic, jfloat roughness, jfloat emission, jfloat opacity,
    jint alphaMode, jboolean doubleSided, jfloat normalStrength,
    jfloat uvScaleX, jfloat uvScaleY, jfloat uvOffX, jfloat uvOffY
) {
    engine().setMaterialSlotParams(
        slotIndex, r, g, b, metallic, roughness, emission, opacity,
        alphaMode, doubleSided == JNI_TRUE, normalStrength,
        uvScaleX, uvScaleY, uvOffX, uvOffY
    );
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_setMaterialSlotTexture(
    JNIEnv* env, jobject, jint slotIndex, jint mapType, jint width, jint height, jbyteArray rgbaArr
) {
    if (!rgbaArr || width <= 0 || height <= 0) return;
    jsize len = env->GetArrayLength(rgbaArr);
    size_t expected = static_cast<size_t>(width) * static_cast<size_t>(height) * 4u;
    if (static_cast<size_t>(len) < expected) return;
    jbyte* elems = env->GetByteArrayElements(rgbaArr, nullptr);
    if (elems) {
        engine().setMaterialSlotTexture(slotIndex, mapType, width, height, reinterpret_cast<const uint8_t*>(elems));
        env->ReleaseByteArrayElements(rgbaArr, elems, JNI_ABORT);
    }
}
JNIEXPORT void JNICALL Java_com_gamemaster4x_forge3d_NativeEngine_clearMaterialSlotTexture(JNIEnv*, jobject, jint slotIndex, jint mapType) {
    engine().clearMaterialSlotTexture(slotIndex, mapType);
}

} // extern "C"
