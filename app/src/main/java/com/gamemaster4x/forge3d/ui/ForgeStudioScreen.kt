package com.gamemaster4x.forge3d.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gamemaster4x.forge3d.*
import com.gamemaster4x.forge3d.data.AssetCatalog
import com.gamemaster4x.forge3d.data.AssetCategory
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ActivePopup { NONE, ADD_LIBRARY, PROJECT_SETTINGS, MESH_TOOLS, CAMERAS_WINDOW }
private enum class RightWindow { NONE, OBJECT, MODIFIERS, MATERIAL, LIGHT, LAYERS }

@Composable
fun ForgeStudioScreen(
    projectName: String,
    sceneVersion: Int,
    onBackHome: () -> Unit,
    onRenameProject: (String) -> Unit,
    onSaveLocalNow: () -> Unit,
    onRequestExportObj: () -> Unit,
    onRequestBackupF3d: () -> Unit,
    onRequestImportFile: () -> Unit
) {
    var snapshot by remember { mutableStateOf(NativeEngine.fetchSnapshot()) }
    var appMode by remember { mutableIntStateOf(0) }        // 0=Object, 1=Edit
    var editSubMode by remember { mutableIntStateOf(0) }    // 0=Vertex, 1=Edge, 2=Face
    var activeTool by remember { mutableIntStateOf(1) }     // 0=Select, 1=Move, 2=Rotate, 3=Scale
    var shadingMode by remember { mutableIntStateOf(2) }    // 0=Wire, 1=Solid, 2=Shaded, 3=MatCap
    var isOrtho by remember { mutableStateOf(false) }
    var snapEnabled by remember { mutableStateOf(false) }
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var rightWindow by remember { mutableStateOf(RightWindow.NONE) }
    var transformTab by remember { mutableIntStateOf(0) }   // 0=Pos, 1=Rot, 2=Scl
    var toolsTab by remember { mutableStateOf("Modifiers") }
    var libraryTab by remember { mutableStateOf(AssetCategory.LOW_POLY) }

    // Custom Forge3D Floating Mini Numpad state
    var editingAxis by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var editingText by remember { mutableStateOf("") }
    var editingFresh by remember { mutableStateOf(true) }

    // Edit-mode contextual bottom pill state
    var activeParamTool by remember { mutableStateOf<String?>(null) }
    var paramValue by remember { mutableFloatStateOf(0.35f) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        snapshot = NativeEngine.fetchSnapshot()
    }

    LaunchedEffect(sceneVersion) {
        refresh()
    }

    fun closeAllFloatingPanels() {
        if (activePopup != ActivePopup.NONE) activePopup = ActivePopup.NONE
        if (rightWindow != RightWindow.NONE) rightWindow = RightWindow.NONE
        if (editingAxis != null) editingAxis = null
    }

    fun openNumberInput(modeIdx: Int, axisIdx: Int) {
        val sel = snapshot.selectedObject ?: return
        val modeName = when (modeIdx) { 0 -> "Move"; 1 -> "Rotate"; else -> "Scale" }
        val axisName = when (axisIdx) { 0 -> "X"; 1 -> "Y"; else -> "Z" }
        val curVal = when (modeIdx) {
            0 -> when (axisIdx) { 0 -> sel.px; 1 -> sel.py; else -> sel.pz }
            1 -> when (axisIdx) { 0 -> sel.rx; 1 -> sel.ry; else -> sel.rz }
            else -> when (axisIdx) { 0 -> sel.sx; 1 -> sel.sy; else -> sel.sz }
        }
        editingAxis = Triple("$modeName $axisName", modeIdx, axisIdx)
        editingText = String.format(Locale.US, "%.2f", curVal)
        editingFresh = true
    }

    fun applyTransformValue(modeIdx: Int, axisIdx: Int, newVal: Float) {
        val sel = snapshot.selectedObject ?: return
        var px = sel.px; var py = sel.py; var pz = sel.pz
        var rx = sel.rx; var ry = sel.ry; var rz = sel.rz
        var sx = sel.sx; var sy = sel.sy; var sz = sel.sz
        when (modeIdx) {
            0 -> when (axisIdx) { 0 -> px = newVal; 1 -> py = newVal; else -> pz = newVal }
            1 -> when (axisIdx) { 0 -> rx = newVal; 1 -> ry = newVal; else -> rz = newVal }
            else -> when (axisIdx) {
                0 -> sx = newVal.coerceAtLeast(0.05f)
                1 -> sy = newVal.coerceAtLeast(0.05f)
                else -> sz = newVal.coerceAtLeast(0.05f)
            }
        }
        NativeEngine.setTransform(px, py, pz, rx, ry, rz, sx, sy, sz)
        refresh()
        onSaveLocalNow()
    }

    LaunchedEffect(statusToast) {
        if (statusToast != null) {
            delay(1800)
            statusToast = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ForgeColors.BgCharcoal)
    ) {
        // 1. Full-Screen C++ OpenGL ES 3.0 Viewport
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ForgeViewport(
                    context = ctx,
                    onSceneMutated = {
                        refresh()
                        onSaveLocalNow()
                    },
                    onViewportTouchDown = { closeAllFloatingPanels() }
                )
            }
        )

        // Subtle Camera Viewfinder Frame when looking through a Scene Camera
        val activeCam = snapshot.activeCamera
        if (activeCam != null) {
            CameraViewfinderOverlay(
                cameraName = activeCam.name,
                cameraCount = snapshot.cameras.size,
                onSwitchCameras = { activePopup = ActivePopup.CAMERAS_WINDOW },
                onExitCameraView = {
                    NativeEngine.setActiveCameraView(-1)
                    refresh()
                    statusToast = "Exited Camera View"
                }
            )
        }

        // 2. Slim Compact Floating Top Bar (Zero Collision with Top-Right XYZ Capsule)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Back to Home Projects Screen
            Box(
                modifier = Modifier
                    .size(27.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF23252C))
                    .clickable {
                        onSaveLocalNow()
                        onBackHome()
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.ARROW_LEFT, ForgeColors.TextPrimary, 14.dp)
            }

            // Ultra-Compact Project Name Pill (~4 chars + "..." + Settings gear)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (activePopup == ActivePopup.PROJECT_SETTINGS) ForgeColors.OrangeSoft else Color(0xFF1A1B1F))
                    .border(
                        1.dp,
                        if (activePopup == ActivePopup.PROJECT_SETTINGS) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                        RoundedCornerShape(9.dp)
                    )
                    .clickable {
                        activePopup = if (activePopup == ActivePopup.PROJECT_SETTINGS) ActivePopup.NONE else ActivePopup.PROJECT_SETTINGS
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Image(
                    painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                    contentDescription = "Project",
                    modifier = Modifier.size(17.dp).clip(CircleShape)
                )
                Text(
                    text = projectName,
                    color = ForgeColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 52.dp)
                )
                ForgeIcon(ForgeIconType.SETTINGS, ForgeColors.TextSecondary, 12.dp)
            }

            VerticalDividerDot()

            // Object | Edit Mode Switch
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A1B1E))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                    .padding(2.dp)
            ) {
                ModePill("Object", appMode == 0) {
                    appMode = 0; NativeEngine.setAppMode(0)
                    if (activePopup == ActivePopup.MESH_TOOLS) activePopup = ActivePopup.NONE
                }
                ModePill("Edit", appMode == 1) {
                    appMode = 1; NativeEngine.setAppMode(1)
                }
            }

            VerticalDividerDot()

            MiniIconButton(ForgeIconType.UNDO, enabled = snapshot.canUndo) {
                if (NativeEngine.undo()) { refresh(); onSaveLocalNow() }
            }
            MiniIconButton(ForgeIconType.REDO, enabled = snapshot.canRedo) {
                if (NativeEngine.redo()) { refresh(); onSaveLocalNow() }
            }

            VerticalDividerDot()

            // "+ Add" opens Asset Library + Scene Essentials (Camera & Light)
            ActionChip(ForgeIconType.ADD, "Add", activePopup == ActivePopup.ADD_LIBRARY) {
                activePopup = if (activePopup == ActivePopup.ADD_LIBRARY) ActivePopup.NONE else ActivePopup.ADD_LIBRARY
            }
            ActionChip(ForgeIconType.EXPORT, "Export", false) {
                activePopup = ActivePopup.NONE
                onRequestExportObj()
            }
        }

        // 3. Top-Right Interactive XYZ Camera Presets + Focus Reset + Persp/Ortho + Snap
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AxisBadge("X", ForgeColors.AxisRed) { NativeEngine.setCameraPreset(2); refresh() }
            AxisBadge("Y", ForgeColors.AxisGreen) { NativeEngine.setCameraPreset(3); refresh() }
            AxisBadge("Z", ForgeColors.AxisBlue) { NativeEngine.setCameraPreset(1); refresh() }
            TopRightIconToggle(
                icon = ForgeIconType.CAMERA_RESET,
                active = false,
                onClick = {
                    NativeEngine.setCameraPreset(0)
                    refresh()
                    statusToast = "Camera recentered"
                }
            )
            VerticalDividerDot()
            TopRightIconToggle(
                icon = ForgeIconType.PERSP_ORTHO,
                active = isOrtho,
                onClick = {
                    isOrtho = !isOrtho
                    NativeEngine.setOrtho(isOrtho)
                    refresh()
                    statusToast = if (isOrtho) "Orthographic view" else "Perspective view"
                }
            )
            TopRightIconToggle(
                icon = ForgeIconType.SNAP_MAGNET,
                active = snapEnabled,
                onClick = {
                    snapEnabled = !snapEnabled
                    NativeEngine.setSnapEnabled(snapEnabled)
                    refresh()
                    statusToast = if (snapEnabled) "Snap ON (0.5m / 15°)" else "Snap OFF"
                }
            )
        }

        // 4. Edit Mode Sub-Strip (Vertex | Edge | Face)
        AnimatedVisibility(
            visible = appMode == 1 && activeCam == null,
            enter = fadeIn(tween(160)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(130)) + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelDark)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SubModeChip(ForgeIconType.VERTEX, "Vertex", editSubMode == 0) {
                    editSubMode = 0; NativeEngine.setEditSubMode(0)
                }
                SubModeChip(ForgeIconType.EDGE, "Edge", editSubMode == 1) {
                    editSubMode = 1; NativeEngine.setEditSubMode(1)
                }
                SubModeChip(ForgeIconType.FACE, "Face", editSubMode == 2) {
                    editSubMode = 2; NativeEngine.setEditSubMode(2)
                }
            }
        }

        // 5. Left Floating Vertical Tool Pill
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ToolRailButton(ForgeIconType.SELECT, activeTool == 0) {
                activeTool = 0; NativeEngine.setActiveTool(0); activePopup = ActivePopup.NONE
            }
            ToolRailButton(ForgeIconType.MOVE, activeTool == 1) {
                activeTool = 1; transformTab = 0; NativeEngine.setActiveTool(1); activePopup = ActivePopup.NONE
            }
            ToolRailButton(ForgeIconType.ROTATE, activeTool == 2) {
                activeTool = 2; transformTab = 1; NativeEngine.setActiveTool(2); activePopup = ActivePopup.NONE
            }
            ToolRailButton(ForgeIconType.SCALE, activeTool == 3) {
                activeTool = 3; transformTab = 2; NativeEngine.setActiveTool(3); activePopup = ActivePopup.NONE
            }
            if (appMode == 1) {
                ToolRailButton(
                    icon = ForgeIconType.EXTRUDE,
                    selected = activePopup == ActivePopup.MESH_TOOLS || activeParamTool != null
                ) {
                    activePopup = if (activePopup == ActivePopup.MESH_TOOLS) ActivePopup.NONE else ActivePopup.MESH_TOOLS
                }
            }
        }

        // 6. Auto-Collapse Left Flyout: Mesh Tools (3x3 Grid)
        AnimatedVisibility(
            visible = activePopup == ActivePopup.MESH_TOOLS,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 66.dp)
        ) {
            MeshToolsPopup(
                onClose = { activePopup = ActivePopup.NONE },
                onSelectTool = { toolName ->
                    activePopup = ActivePopup.NONE
                    when (toolName) {
                        "Extrude" -> { activeParamTool = "Extrude"; paramValue = 0.35f }
                        "Inset" -> { activeParamTool = "Inset"; paramValue = 0.25f }
                        "Subdivide" -> {
                            NativeEngine.applySubdivide()
                            refresh(); onSaveLocalNow()
                            statusToast = "Subdivided mesh"
                        }
                        else -> statusToast = "$toolName — coming in Phase 2"
                    }
                }
            )
        }

        // 7. RIGHT-SIDE SLIM 5-ICON RAIL
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RightRailButton(ForgeIconType.OBJECT_PROPS, rightWindow == RightWindow.OBJECT) {
                rightWindow = if (rightWindow == RightWindow.OBJECT) RightWindow.NONE else RightWindow.OBJECT
            }
            RightRailButton(ForgeIconType.WRENCH, rightWindow == RightWindow.MODIFIERS) {
                rightWindow = if (rightWindow == RightWindow.MODIFIERS) RightWindow.NONE else RightWindow.MODIFIERS
            }
            RightRailButton(ForgeIconType.SHADED, rightWindow == RightWindow.MATERIAL) {
                rightWindow = if (rightWindow == RightWindow.MATERIAL) RightWindow.NONE else RightWindow.MATERIAL
            }
            RightRailButton(ForgeIconType.LIGHTBULB, rightWindow == RightWindow.LIGHT) {
                rightWindow = if (rightWindow == RightWindow.LIGHT) RightWindow.NONE else RightWindow.LIGHT
            }
            RightRailButton(ForgeIconType.LAYERS, rightWindow == RightWindow.LAYERS) {
                rightWindow = if (rightWindow == RightWindow.LAYERS) RightWindow.NONE else RightWindow.LAYERS
            }
        }

        // 8. CLOSABLE MODULAR RIGHT WINDOW (Smooth Fade + Scale Animation)
        val sel = snapshot.selectedObject
        AnimatedVisibility(
            visible = rightWindow != RightWindow.NONE,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.94f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 62.dp)
        ) {
            val panelWidth = if (rightWindow == RightWindow.MODIFIERS) 238.dp else 200.dp
            Column(
                modifier = Modifier
                    .width(panelWidth)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val title = when (rightWindow) {
                        RightWindow.OBJECT -> "Object: ${sel?.name ?: "None"}"
                        RightWindow.MODIFIERS -> "Tools & Modifiers"
                        RightWindow.MATERIAL -> "Material & Color"
                        RightWindow.LIGHT -> "Viewport Lighting"
                        RightWindow.LAYERS -> "Layers (${snapshot.objects.size})"
                        RightWindow.NONE -> ""
                    }
                    Text(
                        title,
                        color = ForgeColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable {
                        rightWindow = RightWindow.NONE
                    })
                }

                when (rightWindow) {
                    RightWindow.OBJECT -> {
                        if (sel != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1A1B1E))
                                    .padding(2.dp)
                            ) {
                                listOf("Pos", "Rot", "Scl").forEachIndexed { idx, lbl ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (transformTab == idx) ForgeColors.BlenderOrange else Color.Transparent)
                                            .clickable { transformTab = idx }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            lbl,
                                            color = if (transformTab == idx) Color.White else ForgeColors.TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            val step = when (transformTab) { 0 -> 0.25f; 1 -> 15.0f; else -> 0.20f }
                            val vx = when (transformTab) { 0 -> sel.px; 1 -> sel.rx; else -> sel.sx }
                            val vy = when (transformTab) { 0 -> sel.py; 1 -> sel.ry; else -> sel.sy }
                            val vz = when (transformTab) { 0 -> sel.pz; 1 -> sel.rz; else -> sel.sz }

                            AxisStepperRow("X", ForgeColors.AxisRed, vx,
                                onTapValue = { openNumberInput(transformTab, 0) },
                                onNudge = { d -> applyTransformValue(transformTab, 0, vx + d * step) }
                            )
                            AxisStepperRow("Y", ForgeColors.AxisGreen, vy,
                                onTapValue = { openNumberInput(transformTab, 1) },
                                onNudge = { d -> applyTransformValue(transformTab, 1, vy + d * step) }
                            )
                            AxisStepperRow("Z", ForgeColors.AxisBlue, vz,
                                onTapValue = { openNumberInput(transformTab, 2) },
                                onNudge = { d -> applyTransformValue(transformTab, 2, vz + d * step) }
                            )
                            Box(modifier = Modifier.fillMaxWidth()) {
                                CompactChipButton("Reset Origin", Modifier.fillMaxWidth()) {
                                    NativeEngine.resetSelectedOrigin(); refresh(); onSaveLocalNow()
                                }
                            }
                        } else {
                            Text("No object selected", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                        }
                    }

                    RightWindow.MODIFIERS -> {
                        // Upgraded Tabbed Tools & Modifiers with Icon-Above-Label Tiles
                        val tabs = listOf("Model", "Modifiers", "Sculpt", "UV")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1A1B1E))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            tabs.forEach { tab ->
                                val active = toolsTab == tab
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                        .clickable { toolsTab = tab }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        tab,
                                        color = if (active) Color.White else ForgeColors.TextSecondary,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        val tabItems: List<Triple<ForgeIconType, String, Boolean>> = when (toolsTab) {
                            "Model" -> listOf(
                                Triple(ForgeIconType.SUBDIVIDE, "Subdivide", true),
                                Triple(ForgeIconType.DUPLICATE, "Duplicate", true),
                                Triple(ForgeIconType.TRASH, "Delete", true),
                                Triple(ForgeIconType.SAVE, "Save .f3d", true)
                            )
                            "Modifiers" -> listOf(
                                Triple(ForgeIconType.SUBDIVIDE, "Subdivide", true),
                                Triple(ForgeIconType.MIRROR, "Mirror", false),
                                Triple(ForgeIconType.SUBSURF, "Subsurf", false),
                                Triple(ForgeIconType.SOLIDIFY, "Solidify", false),
                                Triple(ForgeIconType.ARRAY, "Array", false),
                                Triple(ForgeIconType.BOOLEAN_OP, "Boolean", false)
                            )
                            "Sculpt" -> listOf(
                                Triple(ForgeIconType.SMOOTH, "Draw", false),
                                Triple(ForgeIconType.DISPLACE, "Grab", false),
                                Triple(ForgeIconType.SUBSURF, "Inflate", false),
                                Triple(ForgeIconType.KNIFE, "Crease", false)
                            )
                            else -> listOf(
                                Triple(ForgeIconType.FACE, "Smart UV", false),
                                Triple(ForgeIconType.SUBDIVIDE, "Box Proj", false),
                                Triple(ForgeIconType.INSET, "Paint", false)
                            )
                        }

                        tabItems.chunked(3).forEach { rowTiles ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowTiles.forEach { (icon, label, isLive) ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isLive) Color(0xFF2B2E36) else Color(0xFF212329))
                                            .border(
                                                1.dp,
                                                if (isLive) ForgeColors.PanelBorder else Color(0xFF2C2E35),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                when (label) {
                                                    "Subdivide" -> {
                                                        NativeEngine.applySubdivide()
                                                        refresh(); onSaveLocalNow()
                                                        statusToast = "Subdivided mesh"
                                                    }
                                                    "Duplicate" -> {
                                                        NativeEngine.duplicateSelected()
                                                        refresh(); onSaveLocalNow()
                                                        statusToast = "Duplicated object"
                                                    }
                                                    "Delete" -> {
                                                        NativeEngine.deleteSelected()
                                                        refresh(); onSaveLocalNow()
                                                        statusToast = "Deleted object"
                                                    }
                                                    "Save .f3d" -> {
                                                        rightWindow = RightWindow.NONE
                                                        onRequestBackupF3d()
                                                    }
                                                    else -> statusToast = "$label — coming in Phase 2"
                                                }
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ForgeIcon(
                                            icon,
                                            tint = if (isLive) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                            size = 18.dp
                                        )
                                        Text(
                                            label,
                                            color = if (isLive) ForgeColors.TextPrimary else ForgeColors.TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                repeat(3 - rowTiles.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    RightWindow.MATERIAL -> {
                        val palette = listOf(
                            Color(0xFFB8C0CC), Color(0xFFE87D0D), Color(0xFFE5484D), Color(0xFF46A758),
                            Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFFACC15), Color(0xFF374151)
                        )
                        palette.chunked(4).forEach { rowColors ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                rowColors.forEach { c ->
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                            .clickable {
                                                NativeEngine.setSelectedColor(c.red, c.green, c.blue)
                                                refresh(); onSaveLocalNow()
                                            }
                                    )
                                }
                            }
                        }
                    }

                    RightWindow.LIGHT -> {
                        // Real Viewport Lighting Presets (separate from Bottom-Left Shading Modes!)
                        val presets = listOf(
                            Triple(0, "Studio Neutral", Color(0xFFE5E7EB)),
                            Triple(1, "Warm Sun", Color(0xFFFBBF24)),
                            Triple(2, "Cool Rim", Color(0xFF60A5FA)),
                            Triple(3, "Soft Ambient", Color(0xFFC4B5FD))
                        )
                        presets.forEach { (idx, label, dotColor) ->
                            val active = snapshot.lightPreset == idx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) ForgeColors.OrangeSoft else Color(0xFF232429))
                                    .border(
                                        1.dp,
                                        if (active) ForgeColors.BlenderOrange else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        NativeEngine.setLightPreset(idx)
                                        refresh()
                                        statusToast = "Light: $label"
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                Text(
                                    label,
                                    color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2B2E36))
                                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    NativeEngine.addPrimitive(21)
                                    refresh(); onSaveLocalNow()
                                    statusToast = "Added 3D Light"
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            ForgeIcon(ForgeIconType.SCENE_LIGHT, ForgeColors.BlenderOrange, 13.dp)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "+ Add 3D Light (${snapshot.lights.size})",
                                color = ForgeColors.TextPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    RightWindow.LAYERS -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactChipButton("Duplicate", Modifier.weight(1f)) {
                                NativeEngine.duplicateSelected(); refresh(); onSaveLocalNow()
                            }
                            CompactChipButton("Delete", Modifier.weight(1f)) {
                                NativeEngine.deleteSelected(); refresh(); onSaveLocalNow()
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 155.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(snapshot.objects) { obj ->
                                val isSel = obj.id == snapshot.selectedId
                                val objIcon = when (obj.type) {
                                    1 -> ForgeIconType.SCENE_CAMERA
                                    2 -> ForgeIconType.SCENE_LIGHT
                                    else -> ForgeIconType.OBJECT_PROPS
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) ForgeColors.OrangeSoft else Color.Transparent)
                                        .clickable { NativeEngine.selectObjectById(obj.id); refresh() }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForgeIcon(
                                        objIcon,
                                        tint = if (isSel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                        size = 13.dp
                                    )
                                    Text(
                                        obj.name,
                                        color = if (isSel) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ForgeIcon(
                                        ForgeIconType.EYE,
                                        tint = if (obj.visible) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
                                        size = 14.dp,
                                        modifier = Modifier.clickable {
                                            NativeEngine.toggleObjectVisibility(obj.id); refresh(); onSaveLocalNow()
                                        }
                                    )
                                }
                            }
                        }
                    }
                    RightWindow.NONE -> {}
                }
            }
        }

        // 9. Bottom-Left Viewport Shading Switcher + Smart Camera View Button
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 4 Shading Balls Capsule
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelDark)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val modes = listOf(ForgeIconType.WIREFRAME, ForgeIconType.SOLID, ForgeIconType.SHADED, ForgeIconType.MATCAP)
                modes.forEachIndexed { idx, icon ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (shadingMode == idx) ForgeColors.OrangeSoft else Color.Transparent)
                            .clickable { shadingMode = idx; NativeEngine.setShadingMode(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        ForgeIcon(icon, if (shadingMode == idx) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 16.dp)
                    }
                }
            }

            // Smart Camera View Button (Next to Shading Balls)
            val cams = snapshot.cameras
            val inCamView = snapshot.activeCameraId != -1
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (inCamView) ForgeColors.OrangeSoft else ForgeColors.PanelDark)
                    .border(
                        1.dp,
                        if (inCamView) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        when {
                            cams.isEmpty() -> {
                                activePopup = ActivePopup.CAMERAS_WINDOW
                            }
                            cams.size == 1 -> {
                                if (inCamView) {
                                    NativeEngine.setActiveCameraView(-1)
                                    refresh()
                                    statusToast = "Exited Camera View"
                                } else {
                                    NativeEngine.setActiveCameraView(cams[0].id)
                                    refresh()
                                    statusToast = "Camera View: ${cams[0].name}"
                                }
                            }
                            else -> {
                                activePopup = if (activePopup == ActivePopup.CAMERAS_WINDOW) {
                                    ActivePopup.NONE
                                } else {
                                    ActivePopup.CAMERAS_WINDOW
                                }
                            }
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ForgeIcon(
                    ForgeIconType.CAMERA_VIEW,
                    tint = if (inCamView) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                    size = 16.dp
                )
                if (cams.size > 1) {
                    Text(
                        text = "${cams.size}",
                        color = if (inCamView) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 10. Bottom-Center Interactive X / Y / Z Pill OR Edit-Tool Pill
        if (activeParamTool != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(activeParamTool ?: "", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("−", color = ForgeColors.TextPrimary, fontSize = 15.sp, modifier = Modifier.clickable { paramValue = (paramValue - 0.1f).coerceAtLeast(0.05f) }.padding(horizontal = 4.dp))
                Text(String.format(Locale.US, "%.2fm", paramValue), color = ForgeColors.BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("+", color = ForgeColors.TextPrimary, fontSize = 15.sp, modifier = Modifier.clickable { paramValue = (paramValue + 0.1f).coerceAtMost(2.0f) }.padding(horizontal = 4.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForgeColors.BlenderOrange)
                        .clickable {
                            if (activeParamTool == "Extrude") NativeEngine.applyExtrude(paramValue)
                            else if (activeParamTool == "Inset") NativeEngine.applyInset(paramValue.coerceAtMost(0.8f))
                            refresh(); onSaveLocalNow()
                            activeParamTool = null
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.CHECK, Color.White, 15.dp)
                }
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 16.dp, Modifier.clickable { activeParamTool = null })
            }
        } else if (sel != null && activeTool in 1..3) {
            val modeIdx = activeTool - 1
            val toolTitle = when (modeIdx) { 0 -> "Move"; 1 -> "Rotate"; else -> "Scale" }
            val unit = when (modeIdx) { 0 -> "m"; 1 -> "°"; else -> "×" }
            val vx = when (modeIdx) { 0 -> sel.px; 1 -> sel.rx; else -> sel.sx }
            val vy = when (modeIdx) { 0 -> sel.py; 1 -> sel.ry; else -> sel.sy }
            val vz = when (modeIdx) { 0 -> sel.pz; 1 -> sel.rz; else -> sel.sz }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelDark)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(toolTitle, color = ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                ManualAxisPill("X", vx, unit, ForgeColors.AxisRed, snapshot.activeAxis == 0 || editingAxis?.third == 0) {
                    openNumberInput(modeIdx, 0)
                }
                ManualAxisPill("Y", vy, unit, ForgeColors.AxisGreen, snapshot.activeAxis == 1 || editingAxis?.third == 1) {
                    openNumberInput(modeIdx, 1)
                }
                ManualAxisPill("Z", vz, unit, ForgeColors.AxisBlue, snapshot.activeAxis == 2 || editingAxis?.third == 2) {
                    openNumberInput(modeIdx, 2)
                }
            }
        }

        // 11. Floating Mini Numpad (Compact 28dp Keys + Smooth Animation)
        val editTarget = editingAxis
        AnimatedVisibility(
            visible = editTarget != null,
            enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.94f, animationSpec = tween(170)),
            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.94f, animationSpec = tween(130)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp)
        ) {
            if (editTarget != null) {
                FloatingMiniNumpad(
                    title = editTarget.first,
                    modeIdx = editTarget.second,
                    axisIdx = editTarget.third,
                    textValue = editingText,
                    onDigit = { ch ->
                        if (editingFresh) {
                            editingText = if (ch == ".") "0." else ch
                            editingFresh = false
                        } else {
                            if (ch == "." && editingText.contains(".")) return@FloatingMiniNumpad
                            if (editingText.length < 9) editingText += ch
                        }
                    },
                    onToggleSign = {
                        editingFresh = false
                        editingText = if (editingText.startsWith("-")) editingText.drop(1)
                        else if (editingText == "0" || editingText.isEmpty()) "-" else "-$editingText"
                    },
                    onBackspace = {
                        editingFresh = false
                        editingText = if (editingText.length > 1) editingText.dropLast(1) else "0"
                    },
                    onClear = {
                        editingText = "0"
                        editingFresh = true
                    },
                    onPreset = { presetVal ->
                        editingText = presetVal
                        editingFresh = true
                        presetVal.toFloatOrNull()?.let { v ->
                            applyTransformValue(editTarget.second, editTarget.third, v)
                        }
                    },
                    onApply = {
                        editingText.toFloatOrNull()?.let { v ->
                            applyTransformValue(editTarget.second, editTarget.third, v)
                        }
                        editingAxis = null
                    },
                    onClose = { editingAxis = null }
                )
            }
        }

        // 12. WINDOW 4: "+ Add" Asset Library Modal (with Top Scene Essentials: Camera & Light)
        AnimatedVisibility(
            visible = activePopup == ActivePopup.ADD_LIBRARY,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            AddToSceneLibraryModal(
                selectedCategory = libraryTab,
                onSelectCategory = { libraryTab = it },
                onPickAsset = { typeId, name ->
                    NativeEngine.addPrimitive(typeId)
                    refresh()
                    onSaveLocalNow()
                    activePopup = ActivePopup.NONE
                    statusToast = "Added $name"
                },
                onImportFile = {
                    activePopup = ActivePopup.NONE
                    onRequestImportFile()
                },
                onDismiss = { activePopup = ActivePopup.NONE }
            )
        }

        // 13. WINDOW 3: In-Editor Project Settings & Clear-Data-Safe Backup Modal
        AnimatedVisibility(
            visible = activePopup == ActivePopup.PROJECT_SETTINGS,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            ProjectSettingsModal(
                currentName = projectName,
                objectCount = snapshot.objects.size,
                triCount = snapshot.totalTris,
                onRename = { newName ->
                    onRenameProject(newName)
                    statusToast = "Renamed to $newName"
                },
                onSaveLocal = {
                    onSaveLocalNow()
                    statusToast = "Saved locally"
                },
                onBackupF3d = {
                    activePopup = ActivePopup.NONE
                    onRequestBackupF3d()
                },
                onExportObj = {
                    activePopup = ActivePopup.NONE
                    onRequestExportObj()
                },
                onBackHome = {
                    activePopup = ActivePopup.NONE
                    onSaveLocalNow()
                    onBackHome()
                },
                onDismiss = { activePopup = ActivePopup.NONE }
            )
        }

        // 14. CAMERAS WINDOW: Smart Multi-Camera Switcher + Manual Camera Rename
        AnimatedVisibility(
            visible = activePopup == ActivePopup.CAMERAS_WINDOW,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(180)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            CamerasWindowModal(
                cameras = snapshot.cameras,
                activeCameraId = snapshot.activeCameraId,
                onToggleView = { camId, camName ->
                    val targetId = if (snapshot.activeCameraId == camId) -1 else camId
                    NativeEngine.setActiveCameraView(targetId)
                    refresh()
                    activePopup = ActivePopup.NONE
                    statusToast = if (targetId == -1) "Exited Camera View" else "Camera View: $camName"
                },
                onRenameCamera = { camId, newName ->
                    NativeEngine.renameObject(camId, newName)
                    refresh()
                    onSaveLocalNow()
                    statusToast = "Renamed camera to $newName"
                },
                onSelectCamera = { camId ->
                    NativeEngine.selectObjectById(camId)
                    refresh()
                    activePopup = ActivePopup.NONE
                },
                onAddCamera = {
                    NativeEngine.addPrimitive(20)
                    refresh()
                    onSaveLocalNow()
                    statusToast = "Added new Camera"
                },
                onDismiss = { activePopup = ActivePopup.NONE }
            )
        }

        // Subtle Status Toast
        AnimatedVisibility(
            visible = statusToast != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 50.dp)
        ) {
            if (statusToast != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ForgeColors.PanelElevated)
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(statusToast!!, color = ForgeColors.TextPrimary, fontSize = 11.sp)
                }
            }
        }

        // 15. Bottom-Right Subtle HUD
        val projLabel = if (activeCam != null) "Cam: ${activeCam.name}" else if (isOrtho) "Ortho" else "Persp"
        val snapLabel = if (snapEnabled) " | Snap" else ""
        Text(
            text = "Grid: 0.5m | $projLabel$snapLabel | Tris: ${snapshot.totalTris}",
            color = ForgeColors.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 12.dp)
        )
    }
}

// Camera Viewfinder Overlay when actively looking through a Scene Camera
@Composable
private fun BoxScope.CameraViewfinderOverlay(
    cameraName: String,
    cameraCount: Int,
    onSwitchCameras: () -> Unit,
    onExitCameraView: () -> Unit
) {
    // Subtle corner viewfinder brackets
    Canvas(modifier = Modifier.fillMaxSize()) {
        val marginX = 72.dp.toPx()
        val marginY = 58.dp.toPx()
        val cornerLen = 20.dp.toPx()
        val strokeW = 2.dp.toPx()
        val c = ForgeColors.BlenderOrange.copy(alpha = 0.75f)
        val left = marginX
        val right = size.width - marginX
        val top = marginY
        val bottom = size.height - marginY

        // Top-Left
        drawLine(c, Offset(left, top), Offset(left + cornerLen, top), strokeW)
        drawLine(c, Offset(left, top), Offset(left, top + cornerLen), strokeW)
        // Top-Right
        drawLine(c, Offset(right, top), Offset(right - cornerLen, top), strokeW)
        drawLine(c, Offset(right, top), Offset(right, top + cornerLen), strokeW)
        // Bottom-Left
        drawLine(c, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeW)
        drawLine(c, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeW)
        // Bottom-Right
        drawLine(c, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeW)
        drawLine(c, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeW)
    }

    // Floating Camera Active Indicator Pill
    Row(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xE81C1D22))
            .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(ForgeColors.BlenderOrange))
        Text(
            text = "CAM: $cameraName",
            color = ForgeColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = if (cameraCount > 1) "Cameras" else "Manage",
            color = ForgeColors.BlenderOrange,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(ForgeColors.OrangeSoft)
                .clickable { onSwitchCameras() }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
        Text(
            text = "Exit",
            color = ForgeColors.TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF2B2D35))
                .clickable { onExitCameraView() }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

// CAMERAS WINDOW: Smart Multi-Camera Switcher + Inline Manual Rename
@Composable
private fun CamerasWindowModal(
    cameras: List<SceneObjectInfo>,
    activeCameraId: Int,
    onToggleView: (camId: Int, camName: String) -> Unit,
    onRenameCamera: (camId: Int, newName: String) -> Unit,
    onSelectCamera: (camId: Int) -> Unit,
    onAddCamera: () -> Unit,
    onDismiss: () -> Unit
) {
    var renamingId by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .heightIn(max = 320.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ForgeColors.PanelElevated)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ForgeIcon(ForgeIconType.CAMERA_VIEW, ForgeColors.BlenderOrange, 18.dp)
                    Text(
                        "Scene Cameras (${cameras.size})",
                        color = ForgeColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ForgeColors.OrangeSoft)
                            .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(8.dp))
                            .clickable { onAddCamera() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ForgeIcon(ForgeIconType.ADD, ForgeColors.BlenderOrange, 13.dp)
                        Text("Add Camera", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 17.dp, Modifier.clickable { onDismiss() })
                }
            }

            if (cameras.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E2026))
                        .padding(vertical = 22.dp, horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForgeIcon(ForgeIconType.SCENE_CAMERA, ForgeColors.TextSecondary, 28.dp)
                    Text("No Cameras in Scene", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Add a 3D Camera to frame shots and switch viewpoints anytime.",
                        color = ForgeColors.TextSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(cameras, key = { it.id }) { cam ->
                        val isActive = cam.id == activeCameraId
                        val isRenaming = renamingId == cam.id

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isActive) ForgeColors.OrangeSoft else Color(0xFF212329))
                                .border(
                                    1.dp,
                                    if (isActive) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                    RoundedCornerShape(11.dp)
                                )
                                .clickable { if (!isRenaming) onSelectCamera(cam.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ForgeIcon(
                                ForgeIconType.SCENE_CAMERA,
                                tint = if (isActive) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                size = 16.dp
                            )

                            if (isRenaming) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF15161A))
                                        .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(7.dp))
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    BasicTextField(
                                        value = renameText,
                                        onValueChange = { if (it.length <= 24) renameText = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                        cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(ForgeColors.BlenderOrange)
                                        .clickable {
                                            val clean = renameText.trim()
                                            if (clean.isNotEmpty()) {
                                                onRenameCamera(cam.id, clean)
                                            }
                                            renamingId = null
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ForgeIcon(ForgeIconType.CHECK, Color.White, 14.dp)
                                }
                            } else {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        cam.name,
                                        color = if (isActive) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        String.format(Locale.US, "Pos: %.1f, %.1f, %.1f", cam.px, cam.py, cam.pz),
                                        color = ForgeColors.TextSecondary,
                                        fontSize = 9.5.sp
                                    )
                                }

                                // Manual Rename Pencil Button
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF2B2E36))
                                        .clickable {
                                            renamingId = cam.id
                                            renameText = cam.name
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ForgeIcon(ForgeIconType.PENCIL, ForgeColors.TextSecondary, 13.dp)
                                }

                                // 1-Tap Switch / Exit Camera View Button
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isActive) ForgeColors.BlenderOrange else Color(0xFF2D303A))
                                        .clickable { onToggleView(cam.id, cam.name) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (isActive) "Exit" else "View",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// WINDOW 4: Add to Scene Asset Library Modal (with Top Scene Essentials: Camera & Light)
@Composable
private fun AddToSceneLibraryModal(
    selectedCategory: AssetCategory,
    onSelectCategory: (AssetCategory) -> Unit,
    onPickAsset: (typeId: Int, name: String) -> Unit,
    onImportFile: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 480.dp, max = 590.dp)
                .heightIn(max = 365.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ForgeColors.PanelElevated)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Add to Scene", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 18.dp, Modifier.clickable { onDismiss() })
            }

            // TOP-OF-LIBRARY: Scene Essentials (Camera & Light)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssetCatalog.sceneEssentials.forEach { essential ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFF24262E))
                            .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                            .clickable { onPickAsset(essential.typeId, essential.name) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForgeColors.OrangeSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            ForgeIcon(essential.icon, ForgeColors.BlenderOrange, 17.dp)
                        }
                        Column {
                            Text(
                                "+ ${essential.name}",
                                color = ForgeColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                essential.subtitle,
                                color = ForgeColors.TextSecondary,
                                fontSize = 9.5.sp
                            )
                        }
                    }
                }
            }

            // Category Tabs + Import File CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1B1F))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(AssetCategory.SHAPES_2D, AssetCategory.SHAPES_3D, AssetCategory.LOW_POLY).forEach { cat ->
                        val active = selectedCategory == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                .clickable { onSelectCategory(cat) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                cat.title,
                                color = if (active) Color.White else ForgeColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(ForgeColors.OrangeSoft)
                            .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(9.dp))
                            .clickable { onImportFile() }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ForgeIcon(ForgeIconType.IMPORT, ForgeColors.BlenderOrange, 14.dp)
                        Text("Import File", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(".OBJ · .STL · .F3D", color = ForgeColors.TextSecondary, fontSize = 9.sp)
                }
            }

            val assets = AssetCatalog.byCategory(selectedCategory)
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(assets) { item ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF212329))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                            .clickable { onPickAsset(item.typeId, item.name) }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(ForgeColors.OrangeSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            ForgeIcon(item.icon, ForgeColors.BlenderOrange, 19.dp)
                        }
                        Text(item.name, color = ForgeColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(item.subtitle, color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
                    }
                }
            }
        }
    }
}

// WINDOW 3: In-Editor Project Settings & Clear-Data-Safe Backup Modal
@Composable
private fun ProjectSettingsModal(
    currentName: String,
    objectCount: Int,
    triCount: Int,
    onRename: (String) -> Unit,
    onSaveLocal: () -> Unit,
    onBackupF3d: () -> Unit,
    onExportObj: () -> Unit,
    onBackHome: () -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember(currentName) { mutableStateOf(currentName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(390.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ForgeColors.PanelElevated)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ForgeIcon(ForgeIconType.SETTINGS, ForgeColors.BlenderOrange, 18.dp)
                    Text("Project Settings & Backup", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 17.dp, Modifier.clickable { onDismiss() })
            }

            // Rename Project Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF17181C))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    BasicTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 40) nameInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(ForgeColors.BlenderOrange)
                        .clickable {
                            if (nameInput.isNotBlank() && nameInput != currentName) {
                                onRename(nameInput.trim())
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Rename", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Scene Stats Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1D1F25))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Objects: $objectCount", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                Text("Triangles: $triCount", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                Text("Auto-Save: ON", color = ForgeColors.AxisGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            // Clear-Data-Safe Backup CTA
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.OrangeSoft)
                    .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(12.dp))
                    .clickable { onBackupF3d() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ForgeIcon(ForgeIconType.SHIELD_CHECK, ForgeColors.BlenderOrange, 20.dp)
                    Column {
                        Text("Save Backup (.F3D)", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Clear-Data-Safe external copy", color = ForgeColors.TextSecondary, fontSize = 10.sp)
                    }
                }
                ForgeIcon(ForgeIconType.SAVE, ForgeColors.BlenderOrange, 16.dp)
            }

            // Quick Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF262830))
                        .clickable { onSaveLocal() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Save Now", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF262830))
                        .clickable { onExportObj() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Export .OBJ", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF262830))
                        .clickable { onBackHome() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("All Projects", color = ForgeColors.BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun OrangePulseSplashOverlay(onFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.76f) }
    val pulseScale = remember { Animatable(0.65f) }
    val pulseAlpha = remember { Animatable(0.85f) }
    val textAlpha = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch { logoScale.animateTo(1.0f, tween(340, easing = FastOutSlowInEasing)) }
        launch { pulseScale.animateTo(2.1f, tween(580, easing = FastOutSlowInEasing)) }
        launch { pulseAlpha.animateTo(0f, tween(580, easing = FastOutSlowInEasing)) }
        launch {
            delay(110)
            textAlpha.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
        delay(620)
        overlayAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overlayAlpha.value)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF231D18), Color(0xFF16171B))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(130.dp).scale(pulseScale.value)) {
            drawCircle(
                color = ForgeColors.BlenderOrange.copy(alpha = pulseAlpha.value * 0.45f),
                radius = size.minDimension * 0.48f,
                style = Stroke(width = 4.dp.toPx())
            )
            drawCircle(
                color = ForgeColors.BlenderOrange.copy(alpha = pulseAlpha.value * 0.16f),
                radius = size.minDimension * 0.44f
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                contentDescription = "Forge3D Logo",
                modifier = Modifier
                    .size(84.dp)
                    .scale(logoScale.value)
                    .clip(CircleShape)
            )
            Column(
                modifier = Modifier.alpha(textAlpha.value),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Forge3D",
                    color = ForgeColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "MOBILE 3D STUDIO",
                    color = ForgeColors.BlenderOrange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp
                )
            }
        }
    }
}

@Composable
private fun FloatingMiniNumpad(
    title: String,
    modeIdx: Int,
    axisIdx: Int,
    textValue: String,
    onDigit: (String) -> Unit,
    onToggleSign: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onPreset: (String) -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit
) {
    val axisColor = when (axisIdx) {
        0 -> ForgeColors.AxisRed
        1 -> ForgeColors.AxisGreen
        else -> ForgeColors.AxisBlue
    }
    val unit = when (modeIdx) { 0 -> "m"; 1 -> "°"; else -> "×" }
    val presets = when (modeIdx) {
        0 -> listOf("0" to "0", "0.5" to "0.5", "1" to "1", "2" to "2")
        1 -> listOf("0°" to "0", "45°" to "45", "90°" to "90", "180°" to "180")
        else -> listOf("0.5×" to "0.5", "1×" to "1", "2×" to "2", "3×" to "3")
    }

    Column(
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF522242A))
            .border(1.dp, Color(0xFF3E414B), RoundedCornerShape(16.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(axisColor))
                Text(title, color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { onClose() })
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF15161A))
                .border(1.dp, axisColor.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = textValue.ifEmpty { "0" },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(unit, color = axisColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            presets.forEach { (lbl, raw) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF2D3038))
                        .border(1.dp, Color(0xFF3E414B), RoundedCornerShape(7.dp))
                        .clickable { onPreset(raw) }
                        .padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey("7", Modifier.weight(1f)) { onDigit("7") }
            NumpadKey("8", Modifier.weight(1f)) { onDigit("8") }
            NumpadKey("9", Modifier.weight(1f)) { onDigit("9") }
            NumpadKey("⌫", Modifier.weight(1f), isSecondary = true) { onBackspace() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey("4", Modifier.weight(1f)) { onDigit("4") }
            NumpadKey("5", Modifier.weight(1f)) { onDigit("5") }
            NumpadKey("6", Modifier.weight(1f)) { onDigit("6") }
            NumpadKey("C", Modifier.weight(1f), isSecondary = true) { onClear() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey("1", Modifier.weight(1f)) { onDigit("1") }
            NumpadKey("2", Modifier.weight(1f)) { onDigit("2") }
            NumpadKey("3", Modifier.weight(1f)) { onDigit("3") }
            NumpadKey("±", Modifier.weight(1f), isSecondary = true) { onToggleSign() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NumpadKey("0", Modifier.weight(1f)) { onDigit("0") }
            NumpadKey(".", Modifier.weight(1f)) { onDigit(".") }
            Box(
                modifier = Modifier
                    .weight(2f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ForgeColors.BlenderOrange)
                    .clickable { onApply() },
                contentAlignment = Alignment.Center
            ) {
                Text("Apply", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NumpadKey(
    label: String,
    modifier: Modifier = Modifier,
    isSecondary: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSecondary) Color(0xFF343740) else Color(0xFF2A2C33))
            .border(1.dp, Color(0xFF3C3F49), RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isSecondary) ForgeColors.TextSecondary else Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TopRightIconToggle(icon: ForgeIconType, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(25.dp)
            .clip(CircleShape)
            .background(if (active) ForgeColors.OrangeSoft else Color(0xFF2D2E35))
            .border(
                1.dp,
                if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary.copy(alpha = 0.55f),
                CircleShape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(icon, if (active) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, 14.dp)
    }
}

@Composable
private fun ManualAxisPill(axis: String, value: Float, unit: String, color: Color, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) color.copy(alpha = 0.28f) else Color(0xFF1D1E23))
            .border(1.dp, if (active) color else ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(axis, color = color, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        Text(String.format(Locale.US, "%.2f%s", value, unit), color = ForgeColors.TextPrimary, fontSize = 11.sp)
    }
}

@Composable
private fun RightRailButton(icon: ForgeIconType, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ForgeColors.OrangeSoft else Color.Transparent)
            .border(1.dp, if (selected) ForgeColors.BlenderOrange else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(icon, if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 18.dp)
    }
}

@Composable
private fun MeshToolsPopup(onClose: () -> Unit, onSelectTool: (String) -> Unit) {
    val items = listOf(
        Triple(ForgeIconType.EXTRUDE, "Extrude", true),
        Triple(ForgeIconType.INSET, "Inset", true),
        Triple(ForgeIconType.BEVEL, "Bevel", false),
        Triple(ForgeIconType.LOOP_CUT, "Loop Cut", false),
        Triple(ForgeIconType.KNIFE, "Knife", false),
        Triple(ForgeIconType.SUBDIVIDE, "Subdivide", true),
        Triple(ForgeIconType.BRIDGE, "Bridge", false),
        Triple(ForgeIconType.SPIN, "Spin", false),
        Triple(ForgeIconType.MERGE, "Merge", false)
    )
    Column(
        modifier = Modifier
            .width(214.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ForgeColors.PanelElevated)
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Mesh Tools", color = ForgeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 14.dp, Modifier.clickable { onClose() })
        }
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (col in 0 until 3) {
                    val (icon, label, live) = items[row * 3 + col]
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (live) Color(0xFF32343A) else Color(0xFF25262B))
                            .border(1.dp, if (live) ForgeColors.PanelBorder else Color(0xFF2E3036), RoundedCornerShape(10.dp))
                            .clickable { onSelectTool(label) }
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        ForgeIcon(icon, if (live) ForgeColors.TextPrimary else ForgeColors.TextSecondary, 18.dp)
                        Text(label, color = if (live) ForgeColors.TextPrimary else ForgeColors.TextSecondary, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) ForgeColors.OrangeSoft else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun SubModeChip(icon: ForgeIconType, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) ForgeColors.OrangeSoft else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ForgeIcon(icon, if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 15.dp)
        Text(label, color = if (selected) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 11.sp)
    }
}

@Composable
private fun ToolRailButton(icon: ForgeIconType, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ForgeColors.BlenderOrange else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(icon, if (selected) Color.White else ForgeColors.TextPrimary, 20.dp)
    }
}

@Composable
private fun MiniIconButton(icon: ForgeIconType, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(25.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(
            icon,
            tint = if (enabled) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
            size = 14.5.dp
        )
    }
}

@Composable
private fun ActionChip(icon: ForgeIconType, label: String, highlight: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (highlight) ForgeColors.OrangeSoft else Color(0xFF2D2E34))
            .border(1.dp, if (highlight) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ForgeIcon(icon, if (highlight) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, 13.5.dp)
        Text(label, color = if (highlight) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 11.sp)
    }
}

@Composable
private fun CompactChipButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF32343B))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = ForgeColors.TextPrimary, fontSize = 11.sp)
    }
}

@Composable
private fun AxisBadge(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.22f))
            .border(1.dp, color, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AxisStepperRow(
    axis: String,
    axisColor: Color,
    value: Float,
    onTapValue: () -> Unit,
    onNudge: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1D1E22))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.clickable { onTapValue() },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(axis, color = axisColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(String.format(Locale.US, "%.2f", value), color = ForgeColors.TextPrimary, fontSize = 11.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("−", color = ForgeColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.clickable { onNudge(-1f) })
            Text("+", color = ForgeColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.clickable { onNudge(1f) })
        }
    }
}

@Composable
private fun VerticalDividerDot() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(ForgeColors.PanelBorder)
    )
}
