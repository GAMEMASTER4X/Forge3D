package com.gamemaster4x.forge3d.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gamemaster4x.forge3d.*
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import kotlinx.coroutines.delay
import java.util.Locale

private enum class ActivePopup { NONE, ADD_MENU, MESH_TOOLS, CATEGORY_TRAY }
private enum class RightWindow { NONE, OBJECT, MODIFIERS, MATERIAL, LIGHT, LAYERS }

@Composable
fun ForgeStudioScreen(
    onRequestExportObj: () -> Unit,
    onRequestExportF3d: () -> Unit
) {
    var snapshot by remember { mutableStateOf(NativeEngine.fetchSnapshot()) }
    var appMode by remember { mutableIntStateOf(0) }        // 0=Object, 1=Edit
    var editSubMode by remember { mutableIntStateOf(0) }    // 0=Vertex, 1=Edge, 2=Face
    var activeTool by remember { mutableIntStateOf(1) }     // 0=Select, 1=Move, 2=Rotate, 3=Scale
    var shadingMode by remember { mutableIntStateOf(2) }    // 0=Wire, 1=Solid, 2=Shaded, 3=MatCap
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var rightWindow by remember { mutableStateOf(RightWindow.NONE) } // Closable Modular Right Windows!
    var transformTab by remember { mutableIntStateOf(0) }   // 0=Pos, 1=Rot, 2=Scl
    var categoryTab by remember { mutableStateOf("Modifier") }

    // Manual numeric keypad dialog state (tap X, Y, or Z to type exact number!)
    var editingAxis by remember { mutableStateOf<Triple<String, Int, Int>?>(null) } // (label, mode 0=Pos/1=Rot/2=Scl, axis 0=X/1=Y/2=Z)
    var editingText by remember { mutableStateOf("") }

    // Edit-mode contextual bottom pill state (Extrude / Inset)
    var activeParamTool by remember { mutableStateOf<String?>(null) }
    var paramValue by remember { mutableFloatStateOf(0.35f) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        snapshot = NativeEngine.fetchSnapshot()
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
                    onSceneMutated = { refresh() }
                )
            }
        )

        // 2. Slim Floating Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                contentDescription = "Forge3D",
                modifier = Modifier.size(24.dp).clip(CircleShape)
            )
            Text(
                text = "Forge3D",
                color = ForgeColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            VerticalDividerDot()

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
                if (NativeEngine.undo()) refresh()
            }
            MiniIconButton(ForgeIconType.REDO, enabled = snapshot.canRedo) {
                if (NativeEngine.redo()) refresh()
            }

            VerticalDividerDot()

            ActionChip(ForgeIconType.ADD, "Add", activePopup == ActivePopup.ADD_MENU) {
                activePopup = if (activePopup == ActivePopup.ADD_MENU) ActivePopup.NONE else ActivePopup.ADD_MENU
            }
            ActionChip(ForgeIconType.TOOLS, "Tools", activePopup == ActivePopup.CATEGORY_TRAY) {
                activePopup = if (activePopup == ActivePopup.CATEGORY_TRAY) ActivePopup.NONE else ActivePopup.CATEGORY_TRAY
            }
            ActionChip(ForgeIconType.EXPORT, "Export", false) {
                activePopup = ActivePopup.NONE
                onRequestExportObj()
            }
        }

        // 3. Top-Right Interactive XYZ Camera Presets + Home Camera Reset Button!
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp, top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AxisBadge("X", ForgeColors.AxisRed) { NativeEngine.setCameraPreset(2) }
            AxisBadge("Y", ForgeColors.AxisGreen) { NativeEngine.setCameraPreset(3) }
            AxisBadge("Z", ForgeColors.AxisBlue) { NativeEngine.setCameraPreset(1) }
            Box(
                modifier = Modifier
                    .size(25.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2D2E35))
                    .border(1.dp, ForgeColors.TextSecondary.copy(alpha = 0.6f), CircleShape)
                    .clickable {
                        NativeEngine.setCameraPreset(0)
                        statusToast = "Camera reset"
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.HOME_RESET, ForgeColors.TextPrimary, 14.dp)
            }
        }

        // 4. Edit Mode Sub-Strip (Vertex | Edge | Face)
        AnimatedVisibility(
            visible = appMode == 1,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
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

        // 5. Left Floating Vertical Tool Pill (Select, Move, Rotate, Scale + Edit Mesh Tools)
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

        // 6. Auto-Collapse Left Flyout: Mesh Tools (3x3 Logical Grid)
        AnimatedVisibility(
            visible = activePopup == ActivePopup.MESH_TOOLS,
            enter = fadeIn(),
            exit = fadeOut(),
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
                            refresh()
                            statusToast = "Subdivided mesh"
                        }
                        else -> statusToast = "$toolName — coming in Phase 2"
                    }
                }
            )
        }

        // 7. Auto-Collapse Top Dropdown: Add Primitives Menu
        AnimatedVisibility(
            visible = activePopup == ActivePopup.ADD_MENU,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val prims = listOf("Cube", "Sphere", "Cylinder", "Cone", "Plane", "Torus")
                prims.forEachIndexed { idx, name ->
                    CompactChipButton(name) {
                        NativeEngine.addPrimitive(idx)
                        refresh()
                        activePopup = ActivePopup.NONE
                    }
                }
            }
        }

        // 8. Auto-Collapse Top Category Tray
        AnimatedVisibility(
            visible = activePopup == ActivePopup.CATEGORY_TRAY,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (appMode == 1) 96.dp else 56.dp)
        ) {
            CategoryDropdownTray(
                selectedTab = categoryTab,
                onSelectTab = { categoryTab = it },
                onCollapse = { activePopup = ActivePopup.NONE },
                onToolClicked = { tool ->
                    activePopup = ActivePopup.NONE
                    when (tool) {
                        "Duplicate" -> { NativeEngine.duplicateSelected(); refresh() }
                        "Delete" -> { NativeEngine.deleteSelected(); refresh() }
                        "Subdivide" -> { NativeEngine.applySubdivide(); refresh() }
                        "Save .f3d" -> onRequestExportF3d()
                        else -> statusToast = "$tool — scheduled for Phase 2/3"
                    }
                }
            )
        }

        // 9. RIGHT-SIDE SLIM 5-ICON RAIL (Blender Properties Style!)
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

        // 10. CLOSABLE MODULAR RIGHT WINDOW (Opens beside right rail, closes cleanly with ×!)
        val sel = snapshot.selectedObject
        AnimatedVisibility(
            visible = rightWindow != RightWindow.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 62.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(196.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Window Header with × close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val title = when (rightWindow) {
                        RightWindow.OBJECT -> "Object: ${sel?.name ?: "None"}"
                        RightWindow.MODIFIERS -> "Modifiers"
                        RightWindow.MATERIAL -> "Material & Color"
                        RightWindow.LIGHT -> "Viewport Light"
                        RightWindow.LAYERS -> "Layers (${snapshot.objects.size})"
                        RightWindow.NONE -> ""
                    }
                    Text(title, color = ForgeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable {
                        rightWindow = RightWindow.NONE
                    })
                }

                when (rightWindow) {
                    RightWindow.OBJECT -> {
                        if (sel != null) {
                            // Pos | Rot | Scl Tabs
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactChipButton("Reset Origin") {
                                    NativeEngine.resetSelectedOrigin(); refresh()
                                }
                                CompactChipButton("Duplicate") {
                                    NativeEngine.duplicateSelected(); refresh()
                                }
                            }
                        }
                    }
                    RightWindow.MODIFIERS -> {
                        val mods = listOf("Subdivide", "Mirror", "Subsurf", "Solidify", "Array", "Boolean")
                        mods.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { m ->
                                    Box(Modifier.weight(1f)) {
                                        CompactChipButton(m) {
                                            if (m == "Subdivide") {
                                                NativeEngine.applySubdivide(); refresh(); statusToast = "Subdivided mesh"
                                            } else statusToast = "$m — Phase 2"
                                        }
                                    }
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
                                                refresh()
                                            }
                                    )
                                }
                            }
                        }
                    }
                    RightWindow.LIGHT -> {
                        val presets = listOf("Wireframe" to 0, "Flat Solid" to 1, "Studio Shaded" to 2, "Glossy MatCap" to 3)
                        presets.forEach { (label, idx) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (shadingMode == idx) ForgeColors.OrangeSoft else Color(0xFF232429))
                                    .clickable { shadingMode = idx; NativeEngine.setShadingMode(idx) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, color = if (shadingMode == idx) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                    RightWindow.LAYERS -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactChipButton("Duplicate") { NativeEngine.duplicateSelected(); refresh() }
                            CompactChipButton("Delete") { NativeEngine.deleteSelected(); refresh() }
                        }
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 150.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(snapshot.objects) { obj ->
                                val isSel = obj.id == snapshot.selectedId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) ForgeColors.OrangeSoft else Color.Transparent)
                                        .clickable { NativeEngine.selectObjectById(obj.id); refresh() }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        obj.name,
                                        color = if (isSel) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                                        fontSize = 11.sp
                                    )
                                    ForgeIcon(
                                        ForgeIconType.EYE,
                                        tint = if (obj.visible) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
                                        size = 14.dp,
                                        modifier = Modifier.clickable {
                                            NativeEngine.toggleObjectVisibility(obj.id); refresh()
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

        // 11. Bottom-Left Viewport Shading Switcher
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 10.dp)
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

        // 12. BOTTOM-CENTER INTERACTIVE MANUAL X / Y / Z PILL (Move, Rotate, Scale) OR Edit-Tool Pill!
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
                            refresh()
                            activeParamTool = null
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.CHECK, Color.White, 15.dp)
                }
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 16.dp, Modifier.clickable { activeParamTool = null })
            }
        } else if (sel != null && activeTool in 1..3) {
            val modeIdx = activeTool - 1 // 0=Move, 1=Rotate, 2=Scale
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
                ManualAxisPill("X", vx, unit, ForgeColors.AxisRed, snapshot.activeAxis == 0) {
                    openNumberInput(modeIdx, 0)
                }
                ManualAxisPill("Y", vy, unit, ForgeColors.AxisGreen, snapshot.activeAxis == 1) {
                    openNumberInput(modeIdx, 1)
                }
                ManualAxisPill("Z", vz, unit, ForgeColors.AxisBlue, snapshot.activeAxis == 2) {
                    openNumberInput(modeIdx, 2)
                }
            }
        }

        // Subtle Status Toast (top-center above edit strip or bottom-center)
        if (statusToast != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(statusToast!!, color = ForgeColors.TextPrimary, fontSize = 11.sp)
            }
        }

        // 13. Bottom-Right Subtle HUD
        Text(
            text = "Grid: 0.5m | Persp | Tris: ${snapshot.totalTris}",
            color = ForgeColors.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 12.dp)
        )

        // 14. Manual Exact Number Entry Dialog (when tapping X / Y / Z)
        val editTarget = editingAxis
        if (editTarget != null) {
            AlertDialog(
                onDismissRequest = { editingAxis = null },
                containerColor = ForgeColors.PanelElevated,
                titleContentColor = ForgeColors.TextPrimary,
                title = { Text("Set ${editTarget.first}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text("Value", color = ForgeColors.TextSecondary) }
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        editingText.toFloatOrNull()?.let { v ->
                            applyTransformValue(editTarget.second, editTarget.third, v)
                        }
                        editingAxis = null
                    }) {
                        Text("Apply", color = ForgeColors.BlenderOrange, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingAxis = null }) {
                        Text("Cancel", color = ForgeColors.TextSecondary)
                    }
                }
            )
        }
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
private fun CategoryDropdownTray(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    onCollapse: () -> Unit,
    onToolClicked: (String) -> Unit
) {
    val tabs = listOf("Model", "Sculpt", "Modifier", "UV", "Material")
    val toolsByTab = mapOf(
        "Model" to listOf(
            ForgeIconType.DUPLICATE to "Duplicate",
            ForgeIconType.SUBDIVIDE to "Subdivide",
            ForgeIconType.TRASH to "Delete",
            ForgeIconType.EXPORT to "Save .f3d"
        ),
        "Sculpt" to listOf(
            ForgeIconType.SMOOTH to "Draw",
            ForgeIconType.DISPLACE to "Grab",
            ForgeIconType.SUBSURF to "Inflate",
            ForgeIconType.KNIFE to "Crease"
        ),
        "Modifier" to listOf(
            ForgeIconType.MIRROR to "Mirror",
            ForgeIconType.SUBSURF to "Subsurf",
            ForgeIconType.BOOLEAN_OP to "Boolean",
            ForgeIconType.ARRAY to "Array",
            ForgeIconType.SOLIDIFY to "Solidify",
            ForgeIconType.SMOOTH to "Smooth",
            ForgeIconType.DISPLACE to "Displace"
        ),
        "UV" to listOf(
            ForgeIconType.FACE to "Smart UV",
            ForgeIconType.SUBDIVIDE to "Box Proj",
            ForgeIconType.INSET to "Paint"
        ),
        "Material" to listOf(
            ForgeIconType.SHADED to "PBR Base",
            ForgeIconType.MATCAP to "Metallic",
            ForgeIconType.SOLID to "Emission"
        )
    )

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ForgeColors.PanelElevated)
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEach { tab ->
                val active = tab == selectedTab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        tab,
                        color = if (active) Color.White else ForgeColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (toolsByTab[selectedTab] ?: emptyList()).forEach { (icon, label) ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToolClicked(label) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ForgeIcon(icon, ForgeColors.TextPrimary, 18.dp)
                    Text(label, color = ForgeColors.TextSecondary, fontSize = 10.sp)
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(0.25f)
                .clickable { onCollapse() },
            contentAlignment = Alignment.Center
        ) {
            ForgeIcon(ForgeIconType.CHEVRON_UP, ForgeColors.TextSecondary, 14.dp)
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
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
            fontSize = 12.sp,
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
        ForgeIcon(icon, if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 14.dp)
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
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(
            icon,
            tint = if (enabled) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
            size = 16.dp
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ForgeIcon(icon, if (highlight) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, 14.dp)
        Text(label, color = if (highlight) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 12.sp)
    }
}

@Composable
private fun CompactChipButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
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
