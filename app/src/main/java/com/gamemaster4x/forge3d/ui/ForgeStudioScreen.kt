package com.gamemaster4x.forge3d.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ActivePopup { NONE, ADD_LIBRARY, PROJECT_SETTINGS, CAMERAS_WINDOW }
private enum class RightWindow { NONE, OBJECT, MODIFIERS, MATERIAL, LIGHT, LAYERS }

@Composable
private fun Modifier.blockViewportTouch(): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = {}
)

@Composable
fun ForgeStudioScreen(
    projectName: String,
    sceneVersion: Int,
    referenceBitmap: Bitmap?,
    onClearReferenceImage: () -> Unit,
    onRequestPickReferenceImage: () -> Unit,
    onBackHome: (Bitmap?) -> Unit,
    onRenameProject: (String) -> Unit,
    onSaveLocalNow: (Bitmap?) -> Unit,
    onRequestExportObj: () -> Unit,
    onRequestBackupF3d: () -> Unit,
    onRequestSaveRenderPng: (Bitmap) -> Unit,
    onRequestImportFile: () -> Unit
) {
    var viewportRef by remember { mutableStateOf<ForgeViewport?>(null) }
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
    var libraryTab by remember { mutableStateOf(AssetCategory.SHAPES_3D) }

    // Reference Board state
    var showRefBoard by remember { mutableStateOf(true) }
    var refBoardTranslucent by remember { mutableStateOf(false) }
    var refBoardLarge by remember { mutableStateOf(false) }

    // Outliner inline rename state (for ANY object)
    var renamingObjectId by remember { mutableIntStateOf(-1) }
    var renamingObjectText by remember { mutableStateOf("") }

    // Custom Forge3D Floating Mini Numpad with Cursor Editing
    var editingAxis by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var editingText by remember { mutableStateOf("") }
    var editingCursor by remember { mutableIntStateOf(0) }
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

    LaunchedEffect(referenceBitmap) {
        if (referenceBitmap != null) showRefBoard = true
    }

    fun closeAllFloatingPanels() {
        if (activePopup != ActivePopup.NONE) activePopup = ActivePopup.NONE
        if (rightWindow != RightWindow.NONE) rightWindow = RightWindow.NONE
        if (editingAxis != null) editingAxis = null
        renamingObjectId = -1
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
        val formatted = String.format(Locale.US, "%.2f", curVal)
        editingAxis = Triple("$modeName $axisName", modeIdx, axisIdx)
        editingText = formatted
        editingCursor = formatted.length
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
        onSaveLocalNow(null)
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
        // 1. Full-Screen C++ OpenGL ES 3.0 Viewport (Blender Z-Up)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ForgeViewport(
                    context = ctx,
                    onSceneMutated = {
                        refresh()
                        onSaveLocalNow(null)
                    },
                    onViewportTouchDown = { closeAllFloatingPanels() }
                ).also { viewportRef = it }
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

        // Reference Board Floating Card (Pin reference image while modeling)
        if (referenceBitmap != null && showRefBoard) {
            ReferenceBoardCard(
                bitmap = referenceBitmap,
                translucent = refBoardTranslucent,
                large = refBoardLarge,
                onToggleOpacity = { refBoardTranslucent = !refBoardTranslucent },
                onToggleSize = { refBoardLarge = !refBoardLarge },
                onPickNew = onRequestPickReferenceImage,
                onClose = { showRefBoard = false },
                onClear = {
                    showRefBoard = false
                    onClearReferenceImage()
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 64.dp, top = 58.dp)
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
                .blockViewportTouch()
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Back to Home Projects Screen (auto-captures live thumbnail!)
            Box(
                modifier = Modifier
                    .size(27.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF23252C))
                    .clickable {
                        val vp = viewportRef
                        if (vp != null) {
                            vp.captureFrame(cleanRender = false) { bmp ->
                                onBackHome(bmp)
                            }
                        } else {
                            onBackHome(null)
                        }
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
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("Object", "Edit").forEachIndexed { idx, label ->
                    val sel = appMode == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) ForgeColors.OrangeSoft else Color.Transparent)
                            .clickable {
                                appMode = idx
                                NativeEngine.setAppMode(idx)
                                if (idx == 0) activeParamTool = null
                                refresh()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            label,
                            color = if (sel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            // Edit Sub-Mode (Vertex / Edge / Face) when in Edit Mode
            if (appMode == 1) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF1A1B1E))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val subIcons = listOf(ForgeIconType.VERTEX, ForgeIconType.EDGE, ForgeIconType.FACE)
                    subIcons.forEachIndexed { idx, ic ->
                        val sel = editSubMode == idx
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (sel) ForgeColors.OrangeSoft else Color.Transparent)
                                .clickable {
                                    editSubMode = idx
                                    NativeEngine.setEditSubMode(idx)
                                    refresh()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            ForgeIcon(ic, if (sel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 14.dp)
                        }
                    }
                }
            }

            VerticalDividerDot()

            // Undo / Redo
            IconButtonSmall(
                icon = ForgeIconType.UNDO,
                enabled = snapshot.canUndo,
                onClick = {
                    if (NativeEngine.undo()) {
                        refresh()
                        onSaveLocalNow(null)
                        statusToast = "Undo"
                    }
                }
            )
            IconButtonSmall(
                icon = ForgeIconType.REDO,
                enabled = snapshot.canRedo,
                onClick = {
                    if (NativeEngine.redo()) {
                        refresh()
                        onSaveLocalNow(null)
                        statusToast = "Redo"
                    }
                }
            )

            VerticalDividerDot()

            // + Add Library Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (activePopup == ActivePopup.ADD_LIBRARY) ForgeColors.BlenderOrange else Color(0xFF252830))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                    .clickable {
                        activePopup = if (activePopup == ActivePopup.ADD_LIBRARY) ActivePopup.NONE else ActivePopup.ADD_LIBRARY
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ForgeIcon(ForgeIconType.ADD, if (activePopup == ActivePopup.ADD_LIBRARY) Color.White else ForgeColors.TextPrimary, 13.dp)
                Text("Add", color = if (activePopup == ActivePopup.ADD_LIBRARY) Color.White else ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            // Export .OBJ Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF252830))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                    .clickable { onRequestExportObj() }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ForgeIcon(ForgeIconType.EXPORT, ForgeColors.TextPrimary, 13.dp)
                Text("Export", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        // 3. Top-Right Axis & View Capsule (True Blender Z-Up Presets + Reference Board toggle)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                .blockViewportTouch()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Exact Z-Up Mapping: X=Right(2), Y=Front(3), Z=Top(1)
            AxisCircleBadge("X", ForgeColors.AxisRed) {
                NativeEngine.setCameraPreset(2)
                statusToast = "Right View (+X)"
            }
            AxisCircleBadge("Y", ForgeColors.AxisGreen) {
                NativeEngine.setCameraPreset(3)
                statusToast = "Front View (+Y)"
            }
            AxisCircleBadge("Z", ForgeColors.AxisBlue) {
                NativeEngine.setCameraPreset(1)
                statusToast = "Top View (+Z)"
            }

            // Reset Camera View
            CircleIconButton(
                icon = ForgeIconType.CAMERA_RESET,
                active = false,
                onClick = {
                    NativeEngine.setCameraPreset(0)
                    statusToast = "Reset Viewport"
                }
            )
            // Perspective / Ortho toggle
            CircleIconButton(
                icon = ForgeIconType.PERSP_ORTHO,
                active = isOrtho,
                onClick = {
                    isOrtho = !isOrtho
                    NativeEngine.setOrtho(isOrtho)
                    refresh()
                    statusToast = if (isOrtho) "Orthographic" else "Perspective"
                }
            )
            // Grid Snap toggle
            CircleIconButton(
                icon = ForgeIconType.SNAP_MAGNET,
                active = snapEnabled,
                onClick = {
                    snapEnabled = !snapEnabled
                    NativeEngine.setSnapEnabled(snapEnabled)
                    refresh()
                    statusToast = if (snapEnabled) "Snap ON (0.25m)" else "Snap OFF"
                }
            )
            // Reference Board Toggle / Pick Image
            CircleIconButton(
                icon = ForgeIconType.IMAGE_REF,
                active = referenceBitmap != null && showRefBoard,
                onClick = {
                    if (referenceBitmap == null) {
                        onRequestPickReferenceImage()
                    } else {
                        showRefBoard = !showRefBoard
                    }
                }
            )
        }

        // 4. Left Floating Transform / Edit Toolbar
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(15.dp))
                .blockViewportTouch()
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (appMode == 0) {
                val tools = listOf(
                    0 to ForgeIconType.SELECT,
                    1 to ForgeIconType.MOVE,
                    2 to ForgeIconType.ROTATE,
                    3 to ForgeIconType.SCALE
                )
                tools.forEach { (id, ic) ->
                    val sel = activeTool == id
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) ForgeColors.BlenderOrange else Color.Transparent)
                            .clickable {
                                activeTool = id
                                NativeEngine.setActiveTool(id)
                                if (id in 1..3) transformTab = id - 1
                                refresh()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ForgeIcon(ic, if (sel) Color.White else ForgeColors.TextPrimary, 19.dp)
                    }
                }
            } else {
                // Edit Mode Direct Mesh Tools
                val editTools = listOf(
                    Triple("Extrude", ForgeIconType.EXTRUDE) {
                        activeParamTool = "Extrude"; paramValue = 0.35f
                    },
                    Triple("Inset", ForgeIconType.INSET) {
                        activeParamTool = "Inset"; paramValue = 0.25f
                    },
                    Triple("Subdivide", ForgeIconType.SUBDIVIDE) {
                        NativeEngine.applySubdivide()
                        refresh()
                        onSaveLocalNow(null)
                        statusToast = "Subdivided Mesh"
                    },
                    Triple("Duplicate", ForgeIconType.DUPLICATE) {
                        NativeEngine.duplicateSelected()
                        refresh()
                        onSaveLocalNow(null)
                        statusToast = "Duplicated"
                    }
                )
                editTools.forEach { (name, ic, action) ->
                    val sel = activeParamTool == name
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) ForgeColors.BlenderOrange else Color.Transparent)
                            .clickable { action() },
                        contentAlignment = Alignment.Center
                    ) {
                        ForgeIcon(ic, if (sel) Color.White else ForgeColors.TextPrimary, 19.dp)
                    }
                }
            }
        }

        // 5. Right Icon Rail (Object, Modifiers, Material, Lighting, Layers)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(15.dp))
                .blockViewportTouch()
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val railItems = listOf(
                RightWindow.OBJECT to ForgeIconType.OBJECT_PROPS,
                RightWindow.MODIFIERS to ForgeIconType.WRENCH,
                RightWindow.MATERIAL to ForgeIconType.SHADED,
                RightWindow.LIGHT to ForgeIconType.LIGHTBULB,
                RightWindow.LAYERS to ForgeIconType.LAYERS
            )
            railItems.forEach { (win, ic) ->
                val sel = rightWindow == win
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) ForgeColors.OrangeSoft else Color.Transparent)
                        .border(
                            1.dp,
                            if (sel) ForgeColors.BlenderOrange else Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            rightWindow = if (rightWindow == win) RightWindow.NONE else win
                            activePopup = ActivePopup.NONE
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ic, if (sel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 19.dp)
                }
            }
        }

        // 6. Bottom-Left Shading Bar + Camera View + 1-Tap Render PNG
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelDark)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                    .blockViewportTouch()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val modes = listOf(
                    0 to ForgeIconType.WIREFRAME,
                    1 to ForgeIconType.SOLID,
                    2 to ForgeIconType.SHADED,
                    3 to ForgeIconType.MATCAP
                )
                modes.forEach { (m, ic) ->
                    val sel = shadingMode == m
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) ForgeColors.OrangeSoft else Color.Transparent)
                            .clickable {
                                shadingMode = m
                                NativeEngine.setShadingMode(m)
                                refresh()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ForgeIcon(ic, if (sel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 16.dp)
                    }
                }
            }

            // Camera View / Cameras Window Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (activeCam != null || activePopup == ActivePopup.CAMERAS_WINDOW) ForgeColors.OrangeSoft else ForgeColors.PanelDark)
                    .border(
                        1.dp,
                        if (activeCam != null || activePopup == ActivePopup.CAMERAS_WINDOW) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        activePopup = if (activePopup == ActivePopup.CAMERAS_WINDOW) ActivePopup.NONE else ActivePopup.CAMERAS_WINDOW
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(
                    ForgeIconType.CAMERA_VIEW,
                    if (activeCam != null || activePopup == ActivePopup.CAMERAS_WINDOW) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                    17.dp
                )
            }

            // 1-Tap Clean Render PNG Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelDark)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        val vp = viewportRef
                        if (vp != null) {
                            statusToast = "Rendering clean PNG..."
                            vp.captureFrame(cleanRender = true) { bmp ->
                                if (bmp != null) {
                                    onRequestSaveRenderPng(bmp)
                                } else {
                                    statusToast = "Render capture failed"
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.RENDER_IMAGE, ForgeColors.BlenderOrange, 17.dp)
            }
        }

        // 7. Bottom-Center Contextual Edit-Mode Parameter Pill ONLY (Redundant XYZ Pill Removed!)
        if (appMode == 1 && activeParamTool != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .blockViewportTouch()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    activeParamTool ?: "",
                    color = ForgeColors.BlenderOrange,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF262932))
                        .clickable { paramValue = (paramValue - 0.05f).coerceAtLeast(0.05f) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("−", color = ForgeColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    String.format(Locale.US, "%.2f", paramValue),
                    color = ForgeColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF262932))
                        .clickable { paramValue = (paramValue + 0.05f).coerceAtMost(2.0f) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = ForgeColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForgeColors.BlenderOrange)
                        .clickable {
                            when (activeParamTool) {
                                "Extrude" -> NativeEngine.applyExtrude(paramValue)
                                "Inset" -> NativeEngine.applyInset(paramValue)
                            }
                            refresh()
                            onSaveLocalNow(null)
                            statusToast = "Applied $activeParamTool"
                            activeParamTool = null
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("Apply", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 14.dp, Modifier.clickable { activeParamTool = null })
            }
        }

        // 8. Bottom-Right Stats Strip (Z-Up Studio Info)
        Text(
            text = "Z-Up | ${if (isOrtho) "Ortho" else "Persp"} | Tris: ${snapshot.totalTris}",
            color = ForgeColors.TextSecondary.copy(alpha = 0.8f),
            fontSize = 10.5.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 10.dp)
        )

        // 9. Right Floating Inspector Window (Object / Modifiers / Material / Lighting / Layers)
        AnimatedVisibility(
            visible = rightWindow != RightWindow.NONE,
            enter = fadeIn() + scaleIn(initialScale = 0.95f),
            exit = fadeOut() + scaleOut(targetScale = 0.95f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 62.dp, top = 56.dp, bottom = 44.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .heightIn(max = 290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ForgeColors.PanelElevated)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                    .blockViewportTouch()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (rightWindow) {
                    RightWindow.OBJECT -> {
                        val sel = snapshot.selectedObject
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    sel?.name ?: "No Selection",
                                    color = ForgeColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (sel != null) {
                                    val badge = when (sel.type) { 1 -> "CAM"; 2 -> "LIGHT"; else -> "MESH" }
                                    Text(
                                        badge,
                                        color = ForgeColors.BlenderOrange,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(ForgeColors.OrangeSoft)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { rightWindow = RightWindow.NONE })
                        }

                        if (sel != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                // Pos | Rot | Scl Tabs
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xFF18191D))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf("Pos", "Rot", "Scl").forEachIndexed { idx, t ->
                                        val active = transformTab == idx
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                                .clickable { transformTab = idx }
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(t, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                val vals = when (transformTab) {
                                    0 -> Triple(sel.px, sel.py, sel.pz)
                                    1 -> Triple(sel.rx, sel.ry, sel.rz)
                                    else -> Triple(sel.sx, sel.sy, sel.sz)
                                }
                                val step = when (transformTab) { 0 -> 0.25f; 1 -> 15f; else -> 0.25f }
                                val unit = when (transformTab) { 0 -> "m"; 1 -> "°"; else -> "×" }

                                TransformStepperRow("X", ForgeColors.AxisRed, vals.first, unit,
                                    onMinus = { applyTransformValue(transformTab, 0, vals.first - step) },
                                    onPlus = { applyTransformValue(transformTab, 0, vals.first + step) },
                                    onTapValue = { openNumberInput(transformTab, 0) }
                                )
                                TransformStepperRow("Y", ForgeColors.AxisGreen, vals.second, unit,
                                    onMinus = { applyTransformValue(transformTab, 1, vals.second - step) },
                                    onPlus = { applyTransformValue(transformTab, 1, vals.second + step) },
                                    onTapValue = { openNumberInput(transformTab, 1) }
                                )
                                TransformStepperRow("Z", ForgeColors.AxisBlue, vals.third, unit,
                                    onMinus = { applyTransformValue(transformTab, 2, vals.third - step) },
                                    onPlus = { applyTransformValue(transformTab, 2, vals.third + step) },
                                    onTapValue = { openNumberInput(transformTab, 2) }
                                )

                                // SMART CONTEXT PANEL: Camera Properties
                                if (sel.type == 1) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF1B1D23))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Camera FOV", color = ForgeColors.TextSecondary, fontSize = 10.5.sp)
                                            Text("${sel.cameraFov.toInt()}°", color = ForgeColors.BlenderOrange, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Slider(
                                            value = sel.cameraFov,
                                            onValueChange = {
                                                NativeEngine.setCameraFov(sel.id, it)
                                                refresh()
                                            },
                                            onValueChangeFinished = { onSaveLocalNow(null) },
                                            valueRange = 20f..110f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = ForgeColors.BlenderOrange,
                                                activeTrackColor = ForgeColors.BlenderOrange
                                            ),
                                            modifier = Modifier.height(22.dp)
                                        )
                                        val isViewing = snapshot.activeCameraId == sel.id
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isViewing) Color(0xFF2B2E38) else ForgeColors.BlenderOrange)
                                                .clickable {
                                                    NativeEngine.setActiveCameraView(if (isViewing) -1 else sel.id)
                                                    refresh()
                                                }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                if (isViewing) "Exit Camera View" else "Look Through Camera",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                // SMART CONTEXT PANEL: Light Properties
                                if (sel.type == 2) {
                                    LightContextEditor(
                                        light = sel,
                                        onUpdate = { lType, lInt, r, g, b ->
                                            NativeEngine.setObjectLightProps(sel.id, lType, lInt, r, g, b)
                                            refresh()
                                        },
                                        onFinished = { onSaveLocalNow(null) }
                                    )
                                }

                                // Focus + Reset Origin Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF252831))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                            .clickable {
                                                NativeEngine.focusSelected()
                                                statusToast = "Focused ${sel.name}"
                                            }
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ForgeIcon(ForgeIconType.FOCUS_TARGET, ForgeColors.BlenderOrange, 13.dp)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Focus", color = ForgeColors.TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF252831))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                            .clickable {
                                                NativeEngine.resetSelectedOrigin()
                                                refresh()
                                                onSaveLocalNow(null)
                                                statusToast = "Reset Origin"
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Reset Origin", color = ForgeColors.TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        } else {
                            Text("Tap any object in viewport to inspect.", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                        }
                    }

                    RightWindow.MODIFIERS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mesh & Modifiers", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { rightWindow = RightWindow.NONE })
                        }
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ModifierActionRow("Subdivide Surface", "Smoothly split faces (4×)", ForgeIconType.SUBDIVIDE) {
                                NativeEngine.applySubdivide()
                                refresh()
                                onSaveLocalNow(null)
                                statusToast = "Subdivided"
                            }
                            ModifierActionRow("Extrude Faces", "Pull faces outward +0.35m", ForgeIconType.EXTRUDE) {
                                NativeEngine.applyExtrude(0.35f)
                                refresh()
                                onSaveLocalNow(null)
                                statusToast = "Extruded +0.35m"
                            }
                            ModifierActionRow("Inset Faces", "Create inner face bevel", ForgeIconType.INSET) {
                                NativeEngine.applyInset(0.25f)
                                refresh()
                                onSaveLocalNow(null)
                                statusToast = "Inset Applied"
                            }
                            ModifierActionRow("Duplicate Object", "Clone selected object", ForgeIconType.DUPLICATE) {
                                NativeEngine.duplicateSelected()
                                refresh()
                                onSaveLocalNow(null)
                                statusToast = "Duplicated"
                            }
                        }
                    }

                    RightWindow.MATERIAL -> {
                        val sel = snapshot.selectedObject
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("PBR Material", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { rightWindow = RightWindow.NONE })
                        }
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Color Swatches
                            val swatches = listOf(
                                Color(0xFFB5BDC9), Color(0xFFE67E22), Color(0xFFE74C3C), Color(0xFF2ECC71),
                                Color(0xFF3498DB), Color(0xFF9B59B6), Color(0xFFF1C40F), Color(0xFF1ABC9C),
                                Color(0xFFECF0F1), Color(0xFF7F8C8D), Color(0xFF34495E), Color(0xFF1F2229)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                swatches.chunked(6).forEach { rowCols ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        rowCols.forEach { c ->
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(c)
                                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                                    .clickable {
                                                        NativeEngine.setSelectedColor(c.red, c.green, c.blue)
                                                        refresh()
                                                        onSaveLocalNow(null)
                                                    }
                                            )
                                        }
                                    }
                                }
                            }

                            // 5 One-Tap PBR Material Presets
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val presets = listOf(
                                    Triple("Clay", Pair(0.65f, 0.0f), Pair(0.0f, 1.0f)),
                                    Triple("Metal", Pair(0.28f, 0.85f), Pair(0.0f, 1.0f)),
                                    Triple("Chrome", Pair(0.08f, 1.0f), Pair(0.0f, 1.0f)),
                                    Triple("Glass", Pair(0.10f, 0.15f), Pair(0.0f, 0.35f)),
                                    Triple("Neon", Pair(0.25f, 0.0f), Pair(1.4f, 1.0f))
                                )
                                presets.forEach { (label, rm, ea) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Color(0xFF242730))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                            .clickable {
                                                NativeEngine.setSelectedMaterial(rm.first, rm.second, ea.first, ea.second)
                                                refresh()
                                                onSaveLocalNow(null)
                                                statusToast = "Material: $label"
                                            }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, color = ForgeColors.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            if (sel != null) {
                                CompactSliderRow("Roughness", sel.roughness, 0.04f..1.0f) { v ->
                                    NativeEngine.setSelectedMaterial(v, sel.metallic, sel.emission, sel.alpha)
                                    refresh()
                                }
                                CompactSliderRow("Metallic", sel.metallic, 0f..1.0f) { v ->
                                    NativeEngine.setSelectedMaterial(sel.roughness, v, sel.emission, sel.alpha)
                                    refresh()
                                }
                                CompactSliderRow("Emission", sel.emission, 0f..2.0f) { v ->
                                    NativeEngine.setSelectedMaterial(sel.roughness, sel.metallic, v, sel.alpha)
                                    refresh()
                                }
                                CompactSliderRow("Opacity", sel.alpha, 0.15f..1.0f) { v ->
                                    NativeEngine.setSelectedMaterial(sel.roughness, sel.metallic, sel.emission, v)
                                    refresh()
                                }
                            }

                            // Wireframe Overlay Toggle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (snapshot.wireframeOverlay) ForgeColors.OrangeSoft else Color(0xFF202229))
                                    .border(
                                        1.dp,
                                        if (snapshot.wireframeOverlay) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable {
                                        NativeEngine.setWireframeOverlay(!snapshot.wireframeOverlay)
                                        refresh()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ForgeIcon(ForgeIconType.WIREFRAME_OVERLAY, if (snapshot.wireframeOverlay) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 14.dp)
                                    Text("Wireframe Overlay", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    if (snapshot.wireframeOverlay) "ON" else "OFF",
                                    color = if (snapshot.wireframeOverlay) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    RightWindow.LIGHT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lighting & Studio", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { rightWindow = RightWindow.NONE })
                        }

                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Add 3D Light Button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(ForgeColors.OrangeSoft)
                                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                                    .clickable {
                                        NativeEngine.addPrimitive(21)
                                        refresh()
                                        onSaveLocalNow(null)
                                        statusToast = "Added 3D Light"
                                    }
                                    .padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ForgeIcon(ForgeIconType.SCENE_LIGHT, ForgeColors.BlenderOrange, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("+ Add 3D Light (${snapshot.lights.size})", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }

                            // Scene Lights List
                            if (snapshot.lights.isNotEmpty()) {
                                Text("Scene Lights", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                snapshot.lights.forEach { lt ->
                                    val sel = snapshot.selectedId == lt.id
                                    val ltTypeLabel = when (lt.lightType) { 0 -> "Point"; 1 -> "Sun"; else -> "Spot" }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) ForgeColors.OrangeSoft else Color(0xFF1D1F25))
                                            .border(1.dp, if (sel) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                            .clickable {
                                                NativeEngine.selectObjectById(lt.id)
                                                refresh()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(lt.cr, lt.cg, lt.cb))
                                            )
                                            Text(lt.name, color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                            Text(ltTypeLabel, color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
                                        }
                                        ForgeIcon(
                                            ForgeIconType.EYE,
                                            if (lt.visible) ForgeColors.BlenderOrange else ForgeColors.TextSecondary.copy(alpha = 0.4f),
                                            14.dp,
                                            Modifier.clickable {
                                                NativeEngine.toggleObjectVisibility(lt.id)
                                                refresh()
                                                onSaveLocalNow(null)
                                            }
                                        )
                                    }
                                    if (sel) {
                                        LightContextEditor(
                                            light = lt,
                                            onUpdate = { lType, lInt, r, g, b ->
                                                NativeEngine.setObjectLightProps(lt.id, lType, lInt, r, g, b)
                                                refresh()
                                            },
                                            onFinished = { onSaveLocalNow(null) }
                                        )
                                    }
                                }
                            }

                            // Studio Ambient Presets
                            Text("Ambient Mood", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            val lightPresets = listOf(
                                Triple(0, "Studio Neutral", Color(0xFFE5E7EB)),
                                Triple(1, "Warm Sun", Color(0xFFFBBF24)),
                                Triple(2, "Cool Rim", Color(0xFF60A5FA)),
                                Triple(3, "Soft Ambient", Color(0xFFC084FC))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lightPresets.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        pair.forEach { (id, title, dotColor) ->
                                            val active = snapshot.lightPreset == id
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (active) ForgeColors.OrangeSoft else Color(0xFF1D1F25))
                                                    .border(1.dp, if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        NativeEngine.setLightPreset(id)
                                                        refresh()
                                                    }
                                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                                                Text(title, color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }

                            // Studio Backdrop Selector
                            Text("Studio Backdrop", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("Dark", "Twilight", "Day", "Blueprint").forEachIndexed { idx, label ->
                                    val active = snapshot.backdropPreset == idx
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (active) ForgeColors.BlenderOrange else Color(0xFF202229))
                                            .clickable {
                                                NativeEngine.setBackdropPreset(idx)
                                                refresh()
                                                onSaveLocalNow(null)
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    RightWindow.LAYERS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Scene Outliner (${snapshot.objects.size})", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { rightWindow = RightWindow.NONE })
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(snapshot.objects, key = { it.id }) { obj ->
                                val sel = snapshot.selectedId == obj.id
                                val isRenaming = renamingObjectId == obj.id
                                val typeIcon = when (obj.type) {
                                    1 -> ForgeIconType.SCENE_CAMERA
                                    2 -> ForgeIconType.SCENE_LIGHT
                                    else -> ForgeIconType.OBJECT_PROPS
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (sel) ForgeColors.OrangeSoft else Color(0xFF1E2026))
                                        .border(1.dp, if (sel) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                                        .clickable {
                                            NativeEngine.selectObjectById(obj.id)
                                            refresh()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ForgeIcon(typeIcon, if (sel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 13.dp)
                                    if (isRenaming) {
                                        BasicTextField(
                                            value = renamingObjectText,
                                            onValueChange = { if (it.length <= 24) renamingObjectText = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 11.5.sp),
                                            cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0xFF141519))
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                        ForgeIcon(
                                            ForgeIconType.CHECK,
                                            ForgeColors.AxisGreen,
                                            14.dp,
                                            Modifier.clickable {
                                                if (renamingObjectText.isNotBlank()) {
                                                    NativeEngine.renameObject(obj.id, renamingObjectText.trim())
                                                    refresh()
                                                    onSaveLocalNow(null)
                                                }
                                                renamingObjectId = -1
                                            }
                                        )
                                    } else {
                                        Text(
                                            obj.name,
                                            color = if (obj.visible) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.45f),
                                            fontSize = 11.5.sp,
                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ForgeIcon(
                                            ForgeIconType.PENCIL,
                                            ForgeColors.TextSecondary,
                                            12.dp,
                                            Modifier.clickable {
                                                renamingObjectId = obj.id
                                                renamingObjectText = obj.name
                                            }
                                        )
                                        ForgeIcon(
                                            ForgeIconType.EYE,
                                            if (obj.visible) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
                                            13.dp,
                                            Modifier.clickable {
                                                NativeEngine.toggleObjectVisibility(obj.id)
                                                refresh()
                                                onSaveLocalNow(null)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Outliner Actions (Focus, Duplicate, Delete)
                        if (snapshot.selectedObject != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                OutlinerFooterBtn(ForgeIconType.FOCUS_TARGET, "Focus", Modifier.weight(1f)) {
                                    NativeEngine.focusSelected()
                                    statusToast = "Focused"
                                }
                                OutlinerFooterBtn(ForgeIconType.DUPLICATE, "Copy", Modifier.weight(1f)) {
                                    NativeEngine.duplicateSelected()
                                    refresh()
                                    onSaveLocalNow(null)
                                }
                                OutlinerFooterBtn(ForgeIconType.TRASH, "Del", Modifier.weight(1f), ForgeColors.AxisRed) {
                                    NativeEngine.deleteSelected()
                                    refresh()
                                    onSaveLocalNow(null)
                                }
                            }
                        }
                    }

                    RightWindow.NONE -> {}
                }
            }
        }

        // 10. + Add Library Popup (Real 3D Shaded Previews + Camera & Light at Top!)
        if (activePopup == ActivePopup.ADD_LIBRARY) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { activePopup = ActivePopup.NONE },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 460.dp, max = 560.dp)
                        .heightIn(max = 330.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ForgeColors.PanelElevated)
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(18.dp))
                        .blockViewportTouch()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Add to Scene", color = ForgeColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 16.dp, Modifier.clickable { activePopup = ActivePopup.NONE })
                    }

                    // Top Featured Row: 3D Camera & 3D Light (Blender Wireframe Previews)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssetCatalog.sceneEssentials.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color(0xFF1F2229))
                                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                                    .clickable {
                                        NativeEngine.addPrimitive(item.typeId)
                                        refresh()
                                        onSaveLocalNow(null)
                                        statusToast = "Added ${item.name}"
                                        activePopup = ActivePopup.NONE
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AssetPreview3D(typeId = item.typeId, size = 34.dp)
                                Column {
                                    Text(item.name, color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(item.subtitle, color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
                                }
                            }
                        }
                    }

                    // Category Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(AssetCategory.SHAPES_3D, AssetCategory.SHAPES_2D, AssetCategory.LOW_POLY).forEach { cat ->
                                val active = libraryTab == cat
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) ForgeColors.BlenderOrange else Color(0xFF23252C))
                                        .clickable { libraryTab = cat }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(cat.title, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForgeColors.OrangeSoft)
                                .clickable {
                                    activePopup = ActivePopup.NONE
                                    onRequestImportFile()
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ForgeIcon(ForgeIconType.IMPORT, ForgeColors.BlenderOrange, 13.dp)
                            Text("Import 3D", color = ForgeColors.BlenderOrange, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Real 3D Shaded Asset Grid
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(AssetCatalog.byCategory(libraryTab)) { item ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1F2127))
                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        NativeEngine.addPrimitive(item.typeId)
                                        refresh()
                                        onSaveLocalNow(null)
                                        statusToast = "Added ${item.name}"
                                        activePopup = ActivePopup.NONE
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                AssetPreview3D(typeId = item.typeId, size = 38.dp)
                                Text(item.name, color = ForgeColors.TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 11. Project Settings Popup (Rename, Save Local + Thumbnail, Backup .F3D, Import 3D)
        if (activePopup == ActivePopup.PROJECT_SETTINGS) {
            var editName by remember(projectName) { mutableStateOf(projectName) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { activePopup = ActivePopup.NONE },
                contentAlignment = Alignment.TopStart
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 12.dp, top = 54.dp)
                        .width(275.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ForgeColors.PanelElevated)
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                        .blockViewportTouch()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Project Settings", color = ForgeColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { activePopup = ActivePopup.NONE })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF17181C))
                                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            BasicTextField(
                                value = editName,
                                onValueChange = { if (it.length <= 40) editName = it },
                                singleLine = true,
                                textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 12.sp),
                                cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ForgeColors.BlenderOrange)
                                .clickable {
                                    if (editName.isNotBlank()) onRenameProject(editName.trim())
                                    statusToast = "Renamed Project"
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text("Save", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    SettingsMenuRow(ForgeIconType.SAVE, "Save Project & Snapshot") {
                        activePopup = ActivePopup.NONE
                        val vp = viewportRef
                        if (vp != null) {
                            vp.captureFrame(cleanRender = false) { bmp ->
                                onSaveLocalNow(bmp)
                                statusToast = "Saved Locally"
                            }
                        } else {
                            onSaveLocalNow(null)
                            statusToast = "Saved Locally"
                        }
                    }
                    SettingsMenuRow(ForgeIconType.SHIELD_CHECK, "Backup to Phone (.F3D)", ForgeColors.BlenderOrange) {
                        activePopup = ActivePopup.NONE
                        onRequestBackupF3d()
                    }
                    SettingsMenuRow(ForgeIconType.IMPORT, "Import .OBJ / .STL / .F3D") {
                        activePopup = ActivePopup.NONE
                        onRequestImportFile()
                    }
                    SettingsMenuRow(ForgeIconType.EXPORT, "Export Mesh (.OBJ)") {
                        activePopup = ActivePopup.NONE
                        onRequestExportObj()
                    }
                }
            }
        }

        // 12. Scene Cameras Manager Popup
        if (activePopup == ActivePopup.CAMERAS_WINDOW) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { activePopup = ActivePopup.NONE },
                contentAlignment = Alignment.BottomStart
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 14.dp, bottom = 56.dp)
                        .width(260.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ForgeColors.PanelElevated)
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                        .blockViewportTouch()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scene Cameras (${snapshot.cameras.size})", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { activePopup = ActivePopup.NONE })
                    }

                    if (snapshot.cameras.isEmpty()) {
                        Text("No 3D cameras in scene yet.", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                    } else {
                        snapshot.cameras.forEach { cam ->
                            val viewing = snapshot.activeCameraId == cam.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (viewing) ForgeColors.OrangeSoft else Color(0xFF1D1F25))
                                    .border(1.dp, if (viewing) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                                    .clickable {
                                        NativeEngine.setActiveCameraView(if (viewing) -1 else cam.id)
                                        refresh()
                                        activePopup = ActivePopup.NONE
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ForgeIcon(ForgeIconType.SCENE_CAMERA, if (viewing) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 14.dp)
                                    Text(cam.name, color = ForgeColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    if (viewing) "Active" else "View",
                                    color = if (viewing) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(ForgeColors.BlenderOrange)
                            .clickable {
                                NativeEngine.addPrimitive(20)
                                refresh()
                                onSaveLocalNow(null)
                                statusToast = "Added 3D Camera"
                            }
                            .padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ForgeIcon(ForgeIconType.ADD, Color.White, 14.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("Add 3D Camera", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 13. Custom Forge3D Floating Mini Numpad (Touch-Through Blocked + Cursor Editing!)
        val editTarget = editingAxis
        if (editTarget != null) {
            FloatingMiniNumpad(
                title = editTarget.first,
                modeIdx = editTarget.second,
                axisIdx = editTarget.third,
                valueText = editingText,
                cursorPos = editingCursor,
                onMoveCursor = { delta ->
                    editingFresh = false
                    editingCursor = (editingCursor + delta).coerceIn(0, editingText.length)
                },
                onInsertChar = { ch ->
                    if (editingFresh) {
                        editingText = if (ch == ".") "0." else ch
                        editingCursor = editingText.length
                        editingFresh = false
                    } else if (ch != "." || !editingText.contains(".")) {
                        val pos = editingCursor.coerceIn(0, editingText.length)
                        editingText = editingText.substring(0, pos) + ch + editingText.substring(pos)
                        editingCursor = pos + ch.length
                    }
                },
                onBackspace = {
                    editingFresh = false
                    val pos = editingCursor.coerceIn(0, editingText.length)
                    if (pos > 0) {
                        editingText = editingText.substring(0, pos - 1) + editingText.substring(pos)
                        editingCursor = pos - 1
                    }
                },
                onClear = {
                    editingText = ""
                    editingCursor = 0
                    editingFresh = false
                },
                onToggleSign = {
                    editingFresh = false
                    if (editingText.startsWith("-")) {
                        editingText = editingText.removePrefix("-")
                        editingCursor = (editingCursor - 1).coerceAtLeast(0)
                    } else {
                        editingText = "-$editingText"
                        editingCursor = (editingCursor + 1).coerceAtMost(editingText.length)
                    }
                },
                onPreset = { presetStr ->
                    editingText = presetStr
                    editingCursor = presetStr.length
                    editingFresh = false
                },
                onApply = {
                    val parsed = editingText.toFloatOrNull()
                    if (parsed != null) {
                        applyTransformValue(editTarget.second, editTarget.third, parsed)
                    }
                    editingAxis = null
                },
                onDismiss = { editingAxis = null }
            )
        }

        // 14. Subtle Status Toast Pill
        AnimatedVisibility(
            visible = statusToast != null,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD1C1E24))
                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(statusToast ?: "", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun TransformStepperRow(
    axisLabel: String,
    axisColor: Color,
    value: Float,
    unit: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onTapValue: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF1A1C22))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(axisLabel, color = axisColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(14.dp))
        Text(
            text = String.format(Locale.US, "%.2f%s", value, unit),
            color = ForgeColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .clickable { onTapValue() }
                .padding(horizontal = 4.dp, vertical = 4.dp)
        )
        // Large Tactile 28.dp Bordered [ − ] and [ + ] Steppers
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF282B34))
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                .clickable { onMinus() },
            contentAlignment = Alignment.Center
        ) {
            Text("−", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF282B34))
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                .clickable { onPlus() },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LightContextEditor(
    light: SceneObjectInfo,
    onUpdate: (lightType: Int, intensity: Float, r: Float, g: Float, b: Float) -> Unit,
    onFinished: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A1C22))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Point | Sun | Spot chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Point", "Sun", "Spot").forEachIndexed { idx, label ->
                val active = light.lightType == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) ForgeColors.BlenderOrange else Color(0xFF252831))
                        .clickable {
                            onUpdate(idx, light.lightIntensity, light.cr, light.cg, light.cb)
                            onFinished()
                        }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Intensity slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Intensity", color = ForgeColors.TextSecondary, fontSize = 10.sp)
            Text(String.format(Locale.US, "%.1fx", light.lightIntensity), color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = light.lightIntensity.coerceIn(0.2f, 4.0f),
            onValueChange = { v -> onUpdate(light.lightType, v, light.cr, light.cg, light.cb) },
            onValueChangeFinished = onFinished,
            valueRange = 0.2f..4.0f,
            colors = SliderDefaults.colors(
                thumbColor = ForgeColors.BlenderOrange,
                activeTrackColor = ForgeColors.BlenderOrange
            ),
            modifier = Modifier.height(20.dp)
        )

        // 6 Quick Light Color Dots
        val colors = listOf(
            Color(0xFFFFF3CC), Color(0xFFFFFFFF), Color(0xFFAAD4FF),
            Color(0xFFFF9A4D), Color(0xFF66FFE0), Color(0xFFFF66CC)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            colors.forEach { c ->
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                        .clickable {
                            onUpdate(light.lightType, light.lightIntensity, c.red, c.green, c.blue)
                            onFinished()
                        }
                )
            }
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = ForgeColors.TextSecondary, fontSize = 10.sp)
            Text(String.format(Locale.US, "%.2f", value), color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ForgeColors.BlenderOrange,
                activeTrackColor = ForgeColors.BlenderOrange
            ),
            modifier = Modifier.height(20.dp)
        )
    }
}

@Composable
private fun FloatingMiniNumpad(
    title: String,
    modeIdx: Int,
    axisIdx: Int,
    valueText: String,
    cursorPos: Int,
    onMoveCursor: (Int) -> Unit,
    onInsertChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onToggleSign: () -> Unit,
    onPreset: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val axisColor = when (axisIdx) { 0 -> ForgeColors.AxisRed; 1 -> ForgeColors.AxisGreen; else -> ForgeColors.AxisBlue }
    val presets = when (modeIdx) {
        1 -> listOf("0", "45", "90", "180")
        2 -> listOf("0.5", "1", "2", "3")
        else -> listOf("0", "0.5", "1", "2")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(244.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ForgeColors.PanelElevated)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                .blockViewportTouch()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(axisColor))
                    Text(title, color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { onDismiss() })
            }

            // Display Box with Live Orange Caret + Cursor Left/Right Buttons
            val safeCursor = cursorPos.coerceIn(0, valueText.length)
            val displayAnnotated = buildAnnotatedString {
                append(valueText.substring(0, safeCursor))
                withStyle(SpanStyle(color = ForgeColors.BlenderOrange, fontWeight = FontWeight.ExtraBold)) {
                    append("|")
                }
                append(valueText.substring(safeCursor))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF14161B))
                    .border(1.dp, axisColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayAnnotated,
                    color = ForgeColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF242730))
                            .clickable { onMoveCursor(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("◀", color = ForgeColors.TextPrimary, fontSize = 10.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF242730))
                            .clickable { onMoveCursor(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("▶", color = ForgeColors.TextPrimary, fontSize = 10.sp)
                    }
                }
            }

            // Quick Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                presets.forEach { p ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF22252E))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                            .clickable { onPreset(p) }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (modeIdx == 1) "${p}°" else if (modeIdx == 2) "${p}×" else p,
                            color = ForgeColors.BlenderOrange,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Keypad Rows
            val rows = listOf(
                listOf("7", "8", "9", "⌫"),
                listOf("4", "5", "6", "C"),
                listOf("1", "2", "3", "±")
            )
            rows.forEach { r ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    r.forEach { key ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (key in listOf("⌫", "C", "±")) Color(0xFF2B2F3A) else Color(0xFF22252E))
                                .clickable {
                                    when (key) {
                                        "⌫" -> onBackspace()
                                        "C" -> onClear()
                                        "±" -> onToggleSign()
                                        else -> onInsertChar(key)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(key, color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Bottom Row: 0, ., Apply
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF22252E))
                        .clickable { onInsertChar("0") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("0", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF22252E))
                        .clickable { onInsertChar(".") },
                    contentAlignment = Alignment.Center
                ) {
                    Text(".", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(2f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForgeColors.BlenderOrange)
                        .clickable { onApply() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Apply", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ReferenceBoardCard(
    bitmap: Bitmap,
    translucent: Boolean,
    large: Boolean,
    onToggleOpacity: () -> Unit,
    onToggleSize: () -> Unit,
    onPickNew: () -> Unit,
    onClose: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val imgBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    Column(
        modifier = modifier
            .width(if (large) 205.dp else 138.dp)
            .alpha(if (translucent) 0.55f else 0.96f)
            .clip(RoundedCornerShape(12.dp))
            .background(ForgeColors.PanelDark)
            .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .blockViewportTouch()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1B1D24))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ref", color = ForgeColors.BlenderOrange, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (translucent) "55%" else "100%",
                    color = ForgeColors.TextSecondary,
                    fontSize = 9.sp,
                    modifier = Modifier.clickable { onToggleOpacity() }
                )
                Text(
                    if (large) "S" else "L",
                    color = ForgeColors.TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onToggleSize() }
                )
                ForgeIcon(ForgeIconType.IMAGE_REF, ForgeColors.TextSecondary, 11.dp, Modifier.clickable { onPickNew() })
                ForgeIcon(ForgeIconType.TRASH, ForgeColors.AxisRed, 11.dp, Modifier.clickable { onClear() })
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 11.dp, Modifier.clickable { onClose() })
            }
        }
        Image(
            bitmap = imgBitmap,
            contentDescription = "Reference Board",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (large) 136.dp else 92.dp)
        )
    }
}

@Composable
private fun CameraViewfinderOverlay(
    cameraName: String,
    cameraCount: Int,
    onSwitchCameras: () -> Unit,
    onExitCameraView: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padX = size.width * 0.14f
            val padY = size.height * 0.14f
            val left = padX; val right = size.width - padX
            val top = padY; val bottom = size.height - padY
            val corner = 24f
            val col = ForgeColors.BlenderOrange.copy(alpha = 0.85f)
            val sw = 3f
            // 4 L-shaped viewfinder corners
            drawLine(col, Offset(left, top), Offset(left + corner, top), sw)
            drawLine(col, Offset(left, top), Offset(left, top + corner), sw)
            drawLine(col, Offset(right, top), Offset(right - corner, top), sw)
            drawLine(col, Offset(right, top), Offset(right, top + corner), sw)
            drawLine(col, Offset(left, bottom), Offset(left + corner, bottom), sw)
            drawLine(col, Offset(left, bottom), Offset(left, bottom - corner), sw)
            drawLine(col, Offset(right, bottom), Offset(right - corner, bottom), sw)
            drawLine(col, Offset(right, bottom), Offset(right, bottom - corner), sw)
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xDD1A1C22))
                .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(10.dp))
                .blockViewportTouch()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ForgeIcon(ForgeIconType.SCENE_CAMERA, ForgeColors.BlenderOrange, 13.dp)
            Text(cameraName, color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            if (cameraCount > 1) {
                Text(
                    "Switch",
                    color = ForgeColors.BlenderOrange,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onSwitchCameras() }
                )
            }
            Text(
                "Exit",
                color = ForgeColors.AxisRed,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onExitCameraView() }
            )
        }
    }
}

@Composable
private fun ModifierActionRow(title: String, subtitle: String, icon: ForgeIconType, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF1E2027))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ForgeIcon(icon, ForgeColors.BlenderOrange, 16.dp)
        Column {
            Text(title, color = ForgeColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
        }
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ForgeIconType,
    label: String,
    tint: Color = ForgeColors.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF1D1F25))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ForgeIcon(icon, tint, 15.dp)
        Text(label, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OutlinerFooterBtn(
    icon: ForgeIconType,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = ForgeColors.TextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF242731))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForgeIcon(icon, tint, 12.dp)
        Spacer(Modifier.width(3.dp))
        Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Medium)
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

@Composable
private fun IconButtonSmall(icon: ForgeIconType, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(
            icon,
            if (enabled) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
            15.dp
        )
    }
}

@Composable
private fun AxisCircleBadge(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.20f))
            .border(1.2.dp, color, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CircleIconButton(icon: ForgeIconType, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (active) ForgeColors.OrangeSoft else Color(0xFF23252C))
            .border(1.dp, if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(icon, if (active) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, 13.dp)
    }
}

@Composable
fun OrangePulseSplashOverlay(onFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.76f) }
    val logoAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.65f) }
    val ringAlpha = remember { Animatable(0.85f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1.04f, tween(360, easing = FastOutSlowInEasing))
            logoScale.animateTo(1.0f, tween(180, easing = FastOutSlowInEasing))
        }
        launch {
            ringScale.animateTo(1.75f, tween(650, easing = FastOutSlowInEasing))
        }
        launch {
            ringAlpha.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
        }
        delay(680)
        overlayAlpha.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overlayAlpha.value)
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF231D18), Color(0xFF141519))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(160.dp)) {
            val r = (size.minDimension * 0.34f) * ringScale.value
            drawCircle(
                color = ForgeColors.BlenderOrange.copy(alpha = ringAlpha.value * 0.7f),
                radius = r,
                style = Stroke(width = 4.dp.toPx())
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .scale(logoScale.value)
                .alpha(logoAlpha.value)
        ) {
            Image(
                painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                contentDescription = "Forge3D",
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
            )
            Text(
                "Forge3D",
                color = ForgeColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
