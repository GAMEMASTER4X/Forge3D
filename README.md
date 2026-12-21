# Forge3D — Mobile 3D Modeling Studio for Android

<p align="center">
  <img src="docs/forge3d_logo.png" width="128" alt="Forge3D Logo" />
</p>

**Forge3D** is an open-source, Blender-inspired 3D modeling app for Android built with **Kotlin + Jetpack Compose** (clean auto-collapse landscape UI) and a high-performance **C++17 + OpenGL ES 3.0** native engine.

## Phase 1 Features
- **Smooth Native 3D Engine (C++ / OpenGL ES 3.0):** Grid floor, RGB world axes, 3D gizmo, Orbit / Pan / Pinch-Zoom camera, tap selection.
- **Logical Auto-Collapse UI:** Landscape Blender-style dark workspace (`#1E1E20` + `#E87D0D`), custom self-explanatory vector icons, `Mesh Tools` 3×3 flyout, `Model / Sculpt / Modifier / UV / Material` dropdown tray, and contextual bottom parameter pill.
- **Modeling & Scene Tools:** Add primitives (Cube, Sphere, Cylinder, Cone, Plane, Torus), Move / Rotate / Scale, Color picker, Layers outliner (Visibility, Duplicate, Delete), Shading modes (`Wireframe`, `Solid`, `Shaded`, `MatCap`).
- **Edit Mode:** `Vertex | Edge | Face` switcher + live **Extrude**, **Inset**, and **Subdivide**.
- **Undo / Redo & Export:** 30-step C++ undo/redo stack + `.obj` and `.f3d` export via Android Storage Access Framework.

## How to Build
### Option 1: GitHub Actions (Easiest — Zero Local SDK Setup)
1. Push this repository to GitHub.
2. Open the **Actions** tab → run **Build Forge3D APK**.
3. Download `Forge3D-Phase1-Debug-APK` from Artifacts and install on your Android phone.

### Option 2: Termux (On Android)
```bash
chmod +x termux_build.sh
./termux_build.sh
```

## Roadmap
- **Phase 2:** Bevel, Loop Cut, Knife, Bridge, Merge + Modifiers (Mirror, Subsurf, Solidify, Array) + `.glb` export.
- **Phase 3:** Sculpt Mode brushes + Smart UV & PBR Materials.
- **Phase 4:** Basic Rigging & Collapsible Animation Timeline.
