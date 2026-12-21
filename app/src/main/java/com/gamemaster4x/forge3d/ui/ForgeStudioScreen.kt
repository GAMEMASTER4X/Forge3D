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
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gamemaster4x.forge3d.*
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import kotlinx.coroutines.delay
import java.util.Locale

private enum class ActivePopup { NONE, ADD_MENU, MESH_TOOLS, CATEGORY_TRAY, LAYERS, COLORS }

@Composable
fun ForgeStudioScreen(
    onRequestExportObj: () -> Unit,
    onRequestExportF3d: () -> Unit
) {
    var snapshot by remember { mutableStateOf(NativeEngine.fetchSnapshot()) }
    var appMode by remember { mutableIntStateOf(0) }        // 0=Object, 1=Edit
    var editSubMode by remember { mutableIntStateOf(2) }    // 0=Vertex, 1=Edge, 2=Face
    var activeTool by remember { mutableIntStateOf(1) }     // 0=Select, 1=Move, 2=Rotate, 3=Scale, 4=Extrude, 5=Inset
    var shadingMode by remember { mutableIntStateOf(2) }    // 0=Wire, 1=Solid, 2=Shaded, 3=MatCap
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var categoryTab by remember { mutableStateOf("Modifier") }
    var inspectorExpanded by remember { mutableStateOf(true) }
    var transformDragEnabled by remember { mutableStateOf(false) }

    // Auto-collapsed contextual bottom pill state (e.g., Extrude / Inset live controls)
    var activeParamTool by remember { mutableStateOf<String?>(null) }
    var paramValue by remember { mutableFloatStateOf(0.35f) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        snapshot = NativeEngine.fetchSnapshot()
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
                    isTransformDragMode = { transformDragEnabled && activeTool in 1..3 },
                    onSceneMutated = { refresh() }
                )
            }
        )

        // 2. Slim Floating Top Bar (Forge3D | Object / Edit | Undo / Redo | + Add | Tools | Export)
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
                painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.ic_launcher_foreground),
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

            // Object | Edit Segmented Pill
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

            // Undo / Redo
            MiniIconButton(ForgeIconType.UNDO, enabled = snapshot.canUndo) {
                if (NativeEngine.undo()) refresh()
            }
            MiniIconButton(ForgeIconType.REDO, enabled = snapshot.canRedo) {
                if (NativeEngine.redo()) refresh()
            }

            VerticalDividerDot()

            // + Add Button
            ActionChip(
                icon = ForgeIconType.ADD,
                label = "Add",
                highlight = activePopup == ActivePopup.ADD_MENU
            ) {
                activePopup = if (activePopup == ActivePopup.ADD_MENU) ActivePopup.NONE else ActivePopup.ADD_MENU
            }

            // All Tools Dropdown Tray Button
            ActionChip(
                icon = ForgeIconType.TOOLS,
                label = "Tools",
                highlight = activePopup == ActivePopup.CATEGORY_TRAY
            ) {
                activePopup = if (activePopup == ActivePopup.CATEGORY_TRAY) ActivePopup.NONE else ActivePopup.CATEGORY_TRAY
            }

            // Export (.obj)
            ActionChip(
                icon = ForgeIconType.EXPORT,
                label = "Export",
                highlight = false
            ) {
                activePopup = ActivePopup.NONE
                onRequestExportObj()
            }
        }

        // 3. Top-Right Interactive XYZ Camera Preset Gizmo
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp, top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AxisBadge("X", ForgeColors.AxisRed) { NativeEngine.setCameraPreset(2) }
            AxisBadge("Y", ForgeColors.AxisGreen) { NativeEngine.setCameraPreset(3) }
            AxisBadge("Z", ForgeColors.AxisBlue) { NativeEngine.setCameraPreset(1) }
            AxisBadge("3D", ForgeColors.TextSecondary) { NativeEngine.setCameraPreset(0) }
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
                activeTool = 0; transformDragEnabled = false
                NativeEngine.setActiveTool(0); activePopup = ActivePopup.NONE
            }
            ToolRailButton(ForgeIconType.MOVE, activeTool == 1) {
                activeTool = 1; transformDragEnabled = true
                NativeEngine.setActiveTool(1); activePopup = ActivePopup.NONE
                statusToast = "Move: Drag viewport to move object (Select tool for orbit)"
            }
            ToolRailButton(ForgeIconType.ROTATE, activeTool == 2) {
                activeTool = 2; transformDragEnabled = true
                NativeEngine.setActiveTool(2); activePopup = ActivePopup.NONE
            }
            ToolRailButton(ForgeIconType.SCALE, activeTool == 3) {
                activeTool = 3; transformDragEnabled = true
                NativeEngine.setActiveTool(3); activePopup = ActivePopup.NONE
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
                    activePopup = ActivePopup.NONE // Auto-collapse back to sharp viewport!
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
                        activePopup = ActivePopup.NONE // Auto-collapse!
                    }
                }
            }
        }

        // 8. Auto-Collapse Top Category Tray (Model | Sculpt | Modifier | UV | Material)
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
                    activePopup = ActivePopup.NONE // Auto-collapse!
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

        // 9. Right Collapsible Transform / Color / Layers Inspector Card
        val sel = snapshot.selectedObject
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .width(156.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { inspectorExpanded = !inspectorExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sel?.name ?: "Transform",
                    color = ForgeColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
                ForgeIcon(ForgeIconType.CHEVRON_UP, ForgeColors.TextSecondary, 14.dp)
            }

            if (inspectorExpanded && sel != null) {
                AxisStepperRow("X", ForgeColors.AxisRed, sel.px) { delta ->
                    NativeEngine.setTransform(sel.px + delta, sel.py, sel.pz, sel.rx, sel.ry, sel.rz, sel.sx, sel.sy, sel.sz)
                    refresh()
                }
                AxisStepperRow("Y", ForgeColors.AxisGreen, sel.py) { delta ->
                    NativeEngine.setTransform(sel.px, sel.py + delta, sel.pz, sel.rx, sel.ry, sel.rz, sel.sx, sel.sy, sel.sz)
                    refresh()
                }
                AxisStepperRow("Z", ForgeColors.AxisBlue, sel.pz) { delta ->
                    NativeEngine.setTransform(sel.px, sel.py, sel.pz + delta, sel.rx, sel.ry, sel.rz, sel.sx, sel.sy, sel.sz)
                    refresh()
                }

                // Quick Color Swatch Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            activePopup = if (activePopup == ActivePopup.COLORS) ActivePopup.NONE else ActivePopup.COLORS
                        }
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(sel.cr, sel.cg, sel.cb))
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                    )
                    Text("Color", color = ForgeColors.TextSecondary, fontSize = 12.sp)
                }

                // Layers Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            activePopup = if (activePopup == ActivePopup.LAYERS) ActivePopup.NONE else ActivePopup.LAYERS
                        }
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForgeIcon(ForgeIconType.LAYERS, ForgeColors.TextSecondary, 16.dp)
                    Text("Layers (${snapshot.objects.size})", color = ForgeColors.TextSecondary, fontSize = 12.sp)
                }
            }
        }

        // Right-side Color Picker Mini-Popup
        if (activePopup == ActivePopup.COLORS) {
            val palette = listOf(
                Color(0xFFB8C0CC), Color(0xFFE87D0D), Color(0xFFE5484D),
                Color(0xFF46A758), Color(0xFF3B82F6), Color(0xFFA855F7),
                Color(0xFFFACC15), Color(0xFF374151)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 176.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                palette.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(c)
                            .clickable {
                                NativeEngine.setSelectedColor(c.red, c.green, c.blue)
                                refresh()
                                activePopup = ActivePopup.NONE
                            }
                    )
                }
            }
        }

        // Right-side Layers / Outliner Mini-Popup
        if (activePopup == ActivePopup.LAYERS) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 176.dp)
                    .width(180.dp)
                    .heightIn(max = 200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Scene Layers", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ForgeIcon(ForgeIconType.DUPLICATE, ForgeColors.TextSecondary, 16.dp, Modifier.clickable {
                            NativeEngine.duplicateSelected(); refresh()
                        })
                        ForgeIcon(ForgeIconType.TRASH, ForgeColors.AxisRed, 16.dp, Modifier.clickable {
                            NativeEngine.deleteSelected(); refresh()
                        })
                    }
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
        }

        // 10. Bottom-Left Viewport Shading Switcher (Wireframe | Solid | Shaded | MatCap)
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
            val modes = listOf(
                ForgeIconType.WIREFRAME,
                ForgeIconType.SOLID,
                ForgeIconType.SHADED,
                ForgeIconType.MATCAP
            )
            modes.forEachIndexed { idx, icon ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (shadingMode == idx) ForgeColors.OrangeSoft else Color.Transparent)
                        .clickable { shadingMode = idx; NativeEngine.setShadingMode(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(
                        type = icon,
                        tint = if (shadingMode == idx) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                        size = 16.dp
                    )
                }
            }
        }

        // 11. Bottom-Center Auto-Collapsed Active Tool Pill (e.g., Extrude | 0.35m | ✓ | ×)
        AnimatedVisibility(
            visible = activeParamTool != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(activeParamTool ?: "", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(
                    "−",
                    color = ForgeColors.TextPrimary,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable { paramValue = (paramValue - 0.1f).coerceAtLeast(0.05f) }.padding(horizontal = 4.dp)
                )
                Text(
                    String.format(Locale.US, "%.2fm", paramValue),
                    color = ForgeColors.BlenderOrange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "+",
                    color = ForgeColors.TextPrimary,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable { paramValue = (paramValue + 0.1f).coerceAtMost(2.0f) }.padding(horizontal = 4.dp)
                )
                // Apply ✓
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
                // Cancel ×
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 16.dp, Modifier.clickable {
                    activeParamTool = null
                })
            }
        }

        // Subtle Status Toast (when needed)
        if (statusToast != null && activeParamTool == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(statusToast!!, color = ForgeColors.TextPrimary, fontSize = 11.sp)
            }
        }

        // 12. Bottom-Right Subtle HUD
        Text(
            text = "Grid: 0.5m | Persp | Tris: ${snapshot.totalTris}",
            color = ForgeColors.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 12.dp)
        )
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
            .padding(horizontal = 10.dp, vertical = 5.dp)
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
private fun AxisStepperRow(axis: String, axisColor: Color, value: Float, onNudge: (Float) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1D1E22))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(axis, color = axisColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(String.format(Locale.US, "%.2f", value), color = ForgeColors.TextPrimary, fontSize = 11.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("−", color = ForgeColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.clickable { onNudge(-0.25f) })
            Text("+", color = ForgeColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.clickable { onNudge(0.25f) })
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
