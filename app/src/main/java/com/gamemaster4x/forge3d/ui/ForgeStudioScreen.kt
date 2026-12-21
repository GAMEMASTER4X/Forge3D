package com.gamemaster4x.forge3d.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ActivePopup { NONE, ADD_LIBRARY, PROJECT_SETTINGS, CAMERAS_WINDOW }
private enum class RightWindow { NONE, OBJECT, MODIFIERS, MATERIAL, LIGHT, LAYERS }
private enum class MiniTool { NONE, SLICE, SHAPE_MOLD, MAKE_3D }

private data class PbrPreset(
    val label: String,
    val rough: Float,
    val metal: Float,
    val emit: Float,
    val alpha: Float,
    val r: Float? = null,
    val g: Float? = null,
    val b: Float? = null
)

private val kPbrPresets = listOf(
    PbrPreset("Clay", 0.72f, 0.0f, 0.0f, 1.0f),
    PbrPreset("Plastic", 0.28f, 0.02f, 0.0f, 1.0f),
    PbrPreset("Wood", 0.65f, 0.0f, 0.0f, 1.0f, 0.62f, 0.43f, 0.25f),
    PbrPreset("Metal", 0.24f, 0.88f, 0.0f, 1.0f, 0.76f, 0.79f, 0.84f),
    PbrPreset("Gold", 0.20f, 0.96f, 0.0f, 1.0f, 0.96f, 0.76f, 0.26f),
    PbrPreset("Chrome", 0.08f, 1.0f, 0.0f, 1.0f, 0.90f, 0.93f, 0.97f),
    PbrPreset("Glass", 0.08f, 0.10f, 0.0f, 0.40f, 0.74f, 0.90f, 0.98f),
    PbrPreset("Neon", 0.20f, 0.0f, 1.0f, 1.0f, 0.22f, 0.88f, 0.98f)
)

private val kMaterialSwatches = listOf(
    Color(0xFFBAC4D2), Color(0xFFFFFFFF), Color(0xFF6B7280), Color(0xFF1F242D), Color(0xFFE8862B), Color(0xFFE53935),
    Color(0xFFF59E0B), Color(0xFFFACC15), Color(0xFF4ADE80), Color(0xFF10B981), Color(0xFF38BDF8), Color(0xFF3B82F6),
    Color(0xFF6366F1), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFA6784B), Color(0xFF991B1B), Color(0xFF0F766E)
)

private val kLightSwatches = listOf(
    Color(0xFFFFF4DC), Color(0xFFFFFFFF), Color(0xFFFFB74D), Color(0xFFFF6E40),
    Color(0xFF64B5F6), Color(0xFF4DD0E1), Color(0xFFBA68C8), Color(0xFF81C784)
)

@Composable
private fun Modifier.blockViewportTouch(): Modifier = this.clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = {}
)

@Composable
private fun Modifier.forgePressable(
    active: Boolean = false,
    corner: androidx.compose.ui.unit.Dp = 8.dp,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val highlight = active || pressed
    return this
        .clip(RoundedCornerShape(corner))
        .background(if (highlight) ForgeColors.OrangeSoft else Color(0xFF22242B))
        .border(
            1.dp,
            if (highlight) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
            RoundedCornerShape(corner)
        )
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
}

@Composable
fun ForgeStudioScreen(
    projectName: String,
    sceneVersion: Int,
    onRequestImportImagePlane: () -> Unit,
    onBackHome: (Bitmap?) -> Unit,
    onRenameProject: (String) -> Unit,
    onSaveLocalNow: (Bitmap?) -> Unit,
    onRequestExportObj: () -> Unit,
    onRequestBackupF3d: () -> Unit,
    onRequestSaveRenderPng: (Bitmap) -> Unit,
    onRequestImportFile: () -> Unit
) {
    val scope = rememberCoroutineScope()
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
    var activeMiniTool by remember { mutableStateOf(MiniTool.NONE) }
    var joinIds by remember { mutableStateOf(setOf<Int>()) }
    var sliceAxis by remember { mutableIntStateOf(2) }
    var sliceSlabs by remember { mutableIntStateOf(2) }
    var sliceSplit by remember { mutableStateOf(false) }
    var moldType by remember { mutableIntStateOf(0) }
    var moldAmount by remember { mutableFloatStateOf(0.45f) }
    var traceDepth by remember { mutableFloatStateOf(0.30f) }
    var traceRound by remember { mutableFloatStateOf(0.40f) }
    var traceSmooth by remember { mutableIntStateOf(1) }
    var transformTab by remember { mutableIntStateOf(0) }   // 0=Pos, 1=Rot, 2=Scl
    var libraryTab by remember { mutableStateOf(AssetCategory.SHAPES_3D) }

    // Modifier UI parameters (kept local & responsive)
    var mirrorAxis by remember { mutableIntStateOf(0) }      // 0=X, 1=Y, 2=Z
    var arrayAxis by remember { mutableIntStateOf(0) }       // 0=X, 1=Y, 2=Z
    var arrayCount by remember { mutableIntStateOf(3) }
    var arrayOffset by remember { mutableFloatStateOf(1.4f) }
    var solidifyThickness by remember { mutableFloatStateOf(0.14f) }

    // Status Toast Banner
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastIsWarning by remember { mutableStateOf(false) }

    // Outliner inline rename state
    var renamingObjectId by remember { mutableIntStateOf(-1) }
    var renamingObjectText by remember { mutableStateOf("") }

    // Floating Mini Numpad
    var editingAxis by remember { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var editingText by remember { mutableStateOf("") }
    var editingCursor by remember { mutableIntStateOf(0) }
    var editingFresh by remember { mutableStateOf(true) }

    fun showToast(msg: String, warning: Boolean = false) {
        toastMsg = msg
        toastIsWarning = warning
        scope.launch {
            delay(2300)
            if (toastMsg == msg) toastMsg = null
        }
    }

    fun refresh() {
        val snap = NativeEngine.fetchSnapshot()
        snapshot = snap
        isOrtho = snap.isOrtho
        snapEnabled = snap.snapEnabled
    }

    LaunchedEffect(sceneVersion) {
        refresh()
        viewportRef?.requestRender()
    }

    fun triggerCleanRenderPng() {
        val vp = viewportRef ?: return
        vp.captureFrame(cleanRender = true) { bmp ->
            vp.requestRender()
            if (bmp != null) {
                onRequestSaveRenderPng(bmp)
            } else {
                showToast("Render capture failed — try again", true)
            }
        }
    }

    val sel = snapshot.selectedObject

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF18191D))) {
        // 1. Live OpenGL ES 3.0 3D Viewport
        AndroidView(
            factory = { ctx ->
                ForgeViewport(
                    context = ctx,
                    onSceneMutated = { refresh() },
                    onViewportTouchDown = {
                        if (rightWindow != RightWindow.NONE) rightWindow = RightWindow.NONE
                        if (activeMiniTool != MiniTool.NONE) activeMiniTool = MiniTool.NONE
                    }
                ).also { viewportRef = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top-Left Studio Bar (Home, Project, Object|Edit, Undo/Redo, +Add, Export, Render PNG)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark.copy(alpha = 0.92f))
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .blockViewportTouch()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Back to Projects Home
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val vp = viewportRef
                        if (vp != null) {
                            vp.captureFrame(cleanRender = false) { bmp -> onBackHome(bmp) }
                        } else {
                            onBackHome(null)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.ARROW_LEFT, ForgeColors.TextPrimary, 16.dp)
            }

            // Project Pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF202229))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                    .clickable { activePopup = ActivePopup.PROJECT_SETTINGS }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Image(
                    painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                    contentDescription = "Forge3D",
                    modifier = Modifier.size(18.dp).clip(CircleShape)
                )
                Text(
                    projectName,
                    color = ForgeColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 78.dp)
                )
                ForgeIcon(ForgeIconType.SETTINGS, ForgeColors.TextSecondary, 13.dp)
            }

            // Object / Edit Mode Switch
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF191B20))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("Object", "Edit").forEachIndexed { idx, label ->
                    val active = appMode == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) ForgeColors.OrangeSoft else Color.Transparent)
                            .clickable {
                                appMode = idx
                                NativeEngine.setAppMode(idx)
                                viewportRef?.requestRender()
                                refresh()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            label,
                            color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }



            // Undo / Redo
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(enabled = snapshot.canUndo) {
                        if (NativeEngine.undo()) {
                            viewportRef?.requestRender()
                            refresh()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(
                    ForgeIconType.UNDO,
                    if (snapshot.canUndo) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
                    15.dp
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(enabled = snapshot.canRedo) {
                        if (NativeEngine.redo()) {
                            viewportRef?.requestRender()
                            refresh()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(
                    ForgeIconType.REDO,
                    if (snapshot.canRedo) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.35f),
                    15.dp
                )
            }

            // + Add Button
            Row(
                modifier = Modifier
                    .forgePressable(active = activePopup == ActivePopup.ADD_LIBRARY, corner = 8.dp) {
                        activePopup = if (activePopup == ActivePopup.ADD_LIBRARY) ActivePopup.NONE else ActivePopup.ADD_LIBRARY
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ForgeIcon(ForgeIconType.ADD, ForgeColors.BlenderOrange, 13.dp)
                Text("Add", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            // Export Button
            Row(
                modifier = Modifier
                    .forgePressable(active = activePopup == ActivePopup.PROJECT_SETTINGS, corner = 8.dp) {
                        activePopup = ActivePopup.PROJECT_SETTINGS
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ForgeIcon(ForgeIconType.EXPORT, ForgeColors.TextPrimary, 13.dp)
                Text("Export", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }

            // Phase 1.11: Clean dark Render PNG button (orange ring appears ONLY while pressed!)
            Box(
                modifier = Modifier
                    .size(29.dp)
                    .forgePressable(active = false, corner = 8.dp) { triggerCleanRenderPng() },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.RENDER_IMAGE, ForgeColors.TextPrimary, 15.dp)
            }
        }

        // 3. Top-Right Viewport Controls Capsule (Z-Up X/Y/Z + Focus + Persp/Ortho + Snap + 3D Image Plane)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 10.dp, top = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark.copy(alpha = 0.92f))
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .blockViewportTouch()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Exact Blender Z-Up Axis Presets: X=2 (Right), Y=3 (Front), Z=1 (Top)
            AxisDotButton("X", ForgeColors.AxisRed) {
                NativeEngine.setCameraPreset(2)
                viewportRef?.requestRender()
            }
            AxisDotButton("Y", ForgeColors.AxisGreen) {
                NativeEngine.setCameraPreset(3)
                viewportRef?.requestRender()
            }
            AxisDotButton("Z", ForgeColors.AxisBlue) {
                NativeEngine.setCameraPreset(1)
                viewportRef?.requestRender()
            }

            // Focus Selected
            SmallTopIconBtn(ForgeIconType.FOCUS_TARGET, active = false) {
                NativeEngine.focusSelected()
                viewportRef?.requestRender()
            }
            // Persp / Ortho
            SmallTopIconBtn(ForgeIconType.PERSP_ORTHO, active = isOrtho) {
                val next = !isOrtho
                isOrtho = next
                NativeEngine.setOrtho(next)
                viewportRef?.requestRender()
                refresh()
            }
            // Grid Snap
            SmallTopIconBtn(ForgeIconType.SNAP_MAGNET, active = snapEnabled) {
                val next = !snapEnabled
                snapEnabled = next
                NativeEngine.setSnapEnabled(next)
                refresh()
            }
            // Phase 1.10: Import 3D Reference Image Plane directly onto XY Ground Grid
            SmallTopIconBtn(ForgeIconType.IMAGE_REF, active = sel?.type == 3) {
                onRequestImportImagePlane()
            }
        }

        // 3B. Floating Edit Sub-Mode Pill (Vertex / Edge / Face) cleanly BELOW Top-Left Bar (ZERO Top-Bar overlap!)
        AnimatedVisibility(
            visible = appMode == 1,
            enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { -it / 2 },
            exit = fadeOut(tween(130)) + slideOutVertically(tween(130)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 52.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForgeColors.PanelDark.copy(alpha = 0.94f))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                    .blockViewportTouch()
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf(
                    Triple(0, ForgeIconType.VERTEX, "Vert"),
                    Triple(1, ForgeIconType.EDGE, "Edge"),
                    Triple(2, ForgeIconType.FACE, "Face")
                ).forEach { (idx, ico, lbl) ->
                    val active = editSubMode == idx
                    Row(
                        modifier = Modifier
                            .forgePressable(active = active, corner = 7.dp) {
                                editSubMode = idx
                                NativeEngine.setEditSubMode(idx)
                                viewportRef?.requestRender()
                            }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ForgeIcon(ico, if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 13.dp)
                        Text(lbl, color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 3C. Floating Graph Trace Bar cleanly BELOW Top-Left ONLY when a GraphSheet is selected in Object Mode!
        AnimatedVisibility(
            visible = appMode == 0 && sel?.type == 4,
            enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { -it / 2 },
            exit = fadeOut(tween(130)) + slideOutVertically(tween(130)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 52.dp)
        ) {
            val pts = sel?.tracePoints ?: 0
            val closed = sel?.traceClosed == true
            val drawing = snapshot.traceDrawMode
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(ForgeColors.PanelDark.copy(alpha = 0.94f))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                    .blockViewportTouch()
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .forgePressable(active = drawing, corner = 7.dp) {
                            val next = !drawing
                            NativeEngine.setTraceDrawMode(next)
                            viewportRef?.requestRender()
                            refresh()
                            showToast(if (next) "Tap Graph Sheet to draw points" else "Trace draw paused")
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ForgeIcon(ForgeIconType.TRACE_PEN, if (drawing) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 13.dp)
                    Text("Draw", color = if (drawing) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .forgePressable(active = false, corner = 6.dp) {
                            NativeEngine.undoTracePoint()
                            viewportRef?.requestRender()
                            refresh()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.UNDO, ForgeColors.TextPrimary, 12.dp)
                }
                Row(
                    modifier = Modifier
                        .forgePressable(active = closed, corner = 7.dp) {
                            val ok = NativeEngine.closeTraceShape()
                            viewportRef?.requestRender()
                            refresh()
                            if (ok) showToast("Outline closed — tap Make 3D!") else showToast("Need at least 3 points", true)
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ForgeIcon(ForgeIconType.CHECK, if (closed) ForgeColors.AxisGreen else ForgeColors.TextSecondary, 12.dp)
                    Text("Close", color = if (closed) ForgeColors.AxisGreen else ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
                Row(
                    modifier = Modifier
                        .forgePressable(active = activeMiniTool == MiniTool.MAKE_3D, corner = 7.dp) {
                            if (pts < 3) {
                                showToast("Trace at least 3 points first", true)
                            } else {
                                rightWindow = RightWindow.NONE
                                activeMiniTool = if (activeMiniTool == MiniTool.MAKE_3D) MiniTool.NONE else MiniTool.MAKE_3D
                            }
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ForgeIcon(ForgeIconType.OBJECT_PROPS, ForgeColors.BlenderOrange, 12.dp)
                    Text("Make 3D ($pts)", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Left Vertical Tool Shelf (Stage 0 Safe-Zone: 88dp top clearance whenever Sub-Mode Pill is visible!)
        val hasSubPill = (appMode == 1) || (appMode == 0 && sel?.type == 4)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp, top = if (hasSubPill) 88.dp else 56.dp, bottom = 58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark.copy(alpha = 0.92f))
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .blockViewportTouch()
                .padding(4.dp)
        ) {
            AnimatedContent(
                targetState = appMode,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 6 }) togetherWith
                        (fadeOut(tween(130)) + slideOutVertically(tween(130)) { -it / 6 })
                },
                label = "LeftToolShelfMode"
            ) { mode ->
                if (mode == 0) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val objTools = listOf(
                            0 to ForgeIconType.SELECT,
                            1 to ForgeIconType.MOVE,
                            2 to ForgeIconType.ROTATE,
                            3 to ForgeIconType.SCALE
                        )
                        objTools.forEach { (id, ico) ->
                            val active = activeTool == id
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                    .clickable {
                                        activeTool = id
                                        NativeEngine.setActiveTool(id)
                                        viewportRef?.requestRender()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                ForgeIcon(ico, if (active) Color.White else ForgeColors.TextSecondary, 18.dp)
                            }
                        }
                    }
                } else {
                    // Dedicated Edit Mode Mesh Tools (7 real mesh operations, zero overlap with Modifiers!)
                    Column(
                        modifier = Modifier
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EditShelfButton(ForgeIconType.EXTRUDE, "Extrude") {
                            NativeEngine.applyExtrude(0.35f)
                            viewportRef?.requestRender()
                            refresh()
                            showToast("Extrude applied")
                        }
                        EditShelfButton(ForgeIconType.INSET, "Inset") {
                            NativeEngine.applyInset(0.25f)
                            viewportRef?.requestRender()
                            refresh()
                            showToast("Inset applied")
                        }
                        EditShelfButton(ForgeIconType.BEVEL, "Bevel") {
                            NativeEngine.applyBevel(0.18f)
                            viewportRef?.requestRender()
                            refresh()
                            showToast("Bevel applied")
                        }
                        EditShelfButton(ForgeIconType.LOOP_CUT, "Loop Cut") {
                            NativeEngine.applyLoopCut()
                            viewportRef?.requestRender()
                            refresh()
                            showToast("Loop Cut added")
                        }
                        EditShelfButton(ForgeIconType.SUBDIVIDE, "Subdivide") {
                            val ok = NativeEngine.applySubdivide()
                            viewportRef?.requestRender()
                            refresh()
                            if (ok) {
                                showToast("Subdivided cleanly")
                            } else {
                                showToast("Max 12,000 tris limit — anti-lag cap!", warning = true)
                            }
                        }
                        EditShelfButton(ForgeIconType.SMOOTH, "Smooth") {
                            NativeEngine.applySmoothMesh(0.38f)
                            viewportRef?.requestRender()
                            refresh()
                            showToast("Mesh smoothed")
                        }
                        EditShelfButton(ForgeIconType.SLICE_SCISSORS, "Slice") {
                            rightWindow = RightWindow.NONE
                            activeMiniTool = if (activeMiniTool == MiniTool.SLICE) MiniTool.NONE else MiniTool.SLICE
                        }
                        EditShelfButton(ForgeIconType.ASSET_TRIANGLE, "Triang.") {
                            val ok = NativeEngine.applyTriangulate()
                            viewportRef?.requestRender()
                            refresh()
                            showToast(if (ok) "Mesh triangulated" else "Max 12k tris limit reached", !ok)
                        }
                        EditShelfButton(ForgeIconType.SHAPE_MOLD, "Shape") {
                            rightWindow = RightWindow.NONE
                            activeMiniTool = if (activeMiniTool == MiniTool.SHAPE_MOLD) MiniTool.NONE else MiniTool.SHAPE_MOLD
                        }
                        EditShelfButton(ForgeIconType.MERGE, "Weld") {
                            NativeEngine.applyMergeWeld(0.06f)
                            viewportRef?.requestRender()
                            refresh()
                            showToast("Nearby vertices welded")
                        }
                        EditShelfButton(ForgeIconType.TRASH, "Del Face") {
                            val ok = NativeEngine.deleteSelectedFace()
                            viewportRef?.requestRender()
                            refresh()
                            showToast(if (ok) "Selected face deleted" else "Cannot delete below 4 tris", !ok)
                        }
                    }
                }
            }
        }

        // 5. Right Vertical Inspector Rail (Object, Modifiers, Material, Light, Layers)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ForgeColors.PanelDark.copy(alpha = 0.92f))
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                .blockViewportTouch()
                .padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val tabs = listOf(
                RightWindow.OBJECT to ForgeIconType.OBJECT_PROPS,
                RightWindow.MODIFIERS to ForgeIconType.WRENCH,
                RightWindow.MATERIAL to ForgeIconType.SHADED,
                RightWindow.LIGHT to ForgeIconType.LIGHTBULB,
                RightWindow.LAYERS to ForgeIconType.LAYERS
            )
            tabs.forEach { (win, ico) ->
                val open = rightWindow == win
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (open) ForgeColors.OrangeSoft else Color.Transparent)
                        .border(
                            1.dp,
                            if (open) ForgeColors.BlenderOrange else Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            activeMiniTool = MiniTool.NONE
                            rightWindow = if (open) RightWindow.NONE else win
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ico, if (open) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 18.dp)
                }
            }
        }

        // 6. Floating Animated Right Inspector Drawer
        AnimatedVisibility(
            visible = rightWindow != RightWindow.NONE,
            enter = fadeIn(tween(180)) + slideInHorizontally(tween(200)) { it / 4 },
            exit = fadeOut(tween(140)) + slideOutHorizontally(tween(160)) { it / 4 },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 62.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .heightIn(max = 290.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelElevated.copy(alpha = 0.96f))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                    .blockViewportTouch()
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (rightWindow) {
                    RightWindow.OBJECT -> {
                        val title = when (sel?.type) {
                            1 -> "Camera: ${sel.name}"
                            2 -> "Light: ${sel.name}"
                            3 -> "Image: ${sel.name}"
                            else -> "Object: ${sel?.name ?: "None"}"
                        }
                        PanelHeader(title) { rightWindow = RightWindow.NONE }

                        if (sel == null) {
                            Text("Tap any object in the 3D viewport to inspect.", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                        } else {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Smart Context Controls per Object Type
                                if (sel.type == 1) {
                                    val looking = snapshot.activeCameraId == sel.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (looking) ForgeColors.BlenderOrange else ForgeColors.OrangeSoft)
                                            .clickable {
                                                NativeEngine.setActiveCameraView(if (looking) -1 else sel.id)
                                                viewportRef?.requestRender()
                                                refresh()
                                            }
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (looking) "Exit Camera View" else "Look Through Camera",
                                            color = if (looking) Color.White else ForgeColors.BlenderOrange,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LabeledSlider("Lens FOV", sel.cameraFov, 20f..90f, "${sel.cameraFov.toInt()}°") { fov ->
                                        NativeEngine.setCameraFov(sel.id, fov)
                                        viewportRef?.requestRender()
                                        refresh()
                                    }
                                } else if (sel.type == 2) {
                                    // Light Type Selector (Point = clean, no cone; Sun = rays; Spot = subtle cone)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf("Point", "Sun", "Spot").forEachIndexed { idx, lbl ->
                                            val active = sel.lightType == idx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(if (active) ForgeColors.BlenderOrange else Color(0xFF23252C))
                                                    .clickable {
                                                        NativeEngine.setObjectLightProps(sel.id, idx, sel.lightIntensity, sel.cr, sel.cg, sel.cb)
                                                        viewportRef?.requestRender()
                                                        refresh()
                                                    }
                                                    .padding(vertical = 5.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(lbl, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    LabeledSlider("Power", sel.lightIntensity, 0.2f..4.0f, String.format(Locale.US, "%.1fx", sel.lightIntensity)) { power ->
                                        NativeEngine.setObjectLightProps(sel.id, sel.lightType, power, sel.cr, sel.cg, sel.cb)
                                        viewportRef?.requestRender()
                                        refresh()
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        kLightSwatches.forEach { col ->
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(col)
                                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                                    .clickable {
                                                        NativeEngine.setObjectLightProps(sel.id, sel.lightType, sel.lightIntensity, col.red, col.green, col.blue)
                                                        viewportRef?.requestRender()
                                                        refresh()
                                                    }
                                            )
                                        }
                                    }
                                } else if (sel.type == 3) {
                                    // Phase 1.10: 3D Ground Reference Image Plane Controls
                                    LabeledSlider("Opacity", sel.alpha, 0.1f..1.0f, "${(sel.alpha * 100).toInt()}%") { a ->
                                        NativeEngine.setSelectedMaterial(sel.roughness, sel.metallic, sel.emission, a)
                                        viewportRef?.requestRender()
                                        refresh()
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(ForgeColors.OrangeSoft)
                                                .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                                .clickable {
                                                    NativeEngine.setTransform(sel.px, sel.py, maxOf(sel.pz, 1.0f), 90f, 0f, sel.rz, sel.sx, sel.sy, sel.sz)
                                                    viewportRef?.requestRender()
                                                    refresh()
                                                    showToast("Standing upright (90°)")
                                                }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Stand 90°", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF23252C))
                                                .clickable {
                                                    NativeEngine.setTransform(sel.px, sel.py, 0.015f, 0f, 0f, 0f, sel.sx, sel.sy, sel.sz)
                                                    viewportRef?.requestRender()
                                                    refresh()
                                                    showToast("Laid flat on XY grid")
                                                }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Lay Flat", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                // Pos / Rot / Scl Tabs
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF191B20))
                                        .padding(2.dp)
                                ) {
                                    listOf("Pos", "Rot", "Scl").forEachIndexed { idx, lbl ->
                                        val active = transformTab == idx
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                                .clickable { transformTab = idx }
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(lbl, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                val vals = when (transformTab) {
                                    0 -> listOf(sel.px, sel.py, sel.pz)
                                    1 -> listOf(sel.rx, sel.ry, sel.rz)
                                    else -> listOf(sel.sx, sel.sy, sel.sz)
                                }
                                val step = when (transformTab) { 0 -> 0.25f; 1 -> 15f; else -> 0.1f }
                                val axisLabels = listOf("X" to ForgeColors.AxisRed, "Y" to ForgeColors.AxisGreen, "Z" to ForgeColors.AxisBlue)

                                axisLabels.forEachIndexed { axisIdx, (axisName, axisCol) ->
                                    val v = vals[axisIdx]
                                    TransformAxisRow(
                                        axisLabel = axisName,
                                        axisColor = axisCol,
                                        value = v,
                                        onDelta = { delta ->
                                            val nv = if (transformTab == 2) (v + delta).coerceAtLeast(0.05f) else v + delta
                                            applySingleTransformAxis(sel, transformTab, axisIdx, nv)
                                            viewportRef?.requestRender()
                                            refresh()
                                        },
                                        onTapValue = {
                                            val modeTitle = when (transformTab) { 0 -> "Pos"; 1 -> "Rot"; else -> "Scl" }
                                            editingAxis = Triple("$modeTitle $axisName", transformTab, axisIdx)
                                            editingText = String.format(Locale.US, "%.2f", v)
                                            editingCursor = editingText.length
                                            editingFresh = true
                                        },
                                        step = step
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF252830))
                                        .clickable {
                                            NativeEngine.resetSelectedOrigin()
                                            viewportRef?.requestRender()
                                            refresh()
                                            showToast("Transform reset to origin")
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Reset Origin", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    // Phase 1.10: REAL Parametric Modifiers (100% distinct from Edit Mode!)
                    RightWindow.MODIFIERS -> {
                        PanelHeader("Modifiers") { rightWindow = RightWindow.NONE }
                        if (sel == null || sel.type != 0) {
                            Text("Select a 3D mesh to apply parametric modifiers.", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                        } else {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 1. Mirror Modifier
                                ModifierCard(ForgeIconType.MIRROR, "Mirror") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf("X", "Y", "Z").forEachIndexed { idx, lbl ->
                                            val active = mirrorAxis == idx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (active) ForgeColors.BlenderOrange else Color(0xFF1B1D23))
                                                    .clickable { mirrorAxis = idx }
                                                    .padding(vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(lbl, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ForgeColors.OrangeSoft)
                                                .clickable {
                                                    val ok = NativeEngine.applyMirrorModifier(mirrorAxis)
                                                    viewportRef?.requestRender()
                                                    refresh()
                                                    val ax = listOf("X", "Y", "Z")[mirrorAxis]
                                                    if (ok) showToast("Mirror $ax applied") else showToast("Poly limit reached (12k tris)", true)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Apply", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                // 2. Array Modifier
                                ModifierCard(ForgeIconType.ARRAY, "Array") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf("X", "Y", "Z").forEachIndexed { idx, lbl ->
                                            val active = arrayAxis == idx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (active) ForgeColors.BlenderOrange else Color(0xFF1B1D23))
                                                    .clickable { arrayAxis = idx }
                                                    .padding(vertical = 3.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(lbl, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Text("×$arrayCount", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0xFF1B1D23))
                                                .clickable { if (arrayCount > 2) arrayCount-- },
                                            contentAlignment = Alignment.Center
                                        ) { Text("-", color = ForgeColors.TextPrimary, fontSize = 11.sp) }
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0xFF1B1D23))
                                                .clickable { if (arrayCount < 5) arrayCount++ },
                                            contentAlignment = Alignment.Center
                                        ) { Text("+", color = ForgeColors.TextPrimary, fontSize = 11.sp) }
                                    }
                                    LabeledSlider("Gap", arrayOffset, 0.5f..3.0f, String.format(Locale.US, "%.1fm", arrayOffset)) {
                                        arrayOffset = it
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ForgeColors.OrangeSoft)
                                            .clickable {
                                                val ok = NativeEngine.applyArrayModifier(arrayAxis, arrayCount, arrayOffset)
                                                viewportRef?.requestRender()
                                                refresh()
                                                if (ok) showToast("Array ×$arrayCount applied") else showToast("Poly limit reached (12k tris)", true)
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Apply Array", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                // 3. Solidify Modifier
                                ModifierCard(ForgeIconType.SOLIDIFY, "Solidify") {
                                    LabeledSlider("Thick", solidifyThickness, 0.04f..0.45f, String.format(Locale.US, "%.2fm", solidifyThickness)) {
                                        solidifyThickness = it
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ForgeColors.OrangeSoft)
                                            .clickable {
                                                val ok = NativeEngine.applySolidifyModifier(solidifyThickness)
                                                viewportRef?.requestRender()
                                                refresh()
                                                if (ok) showToast("Solidify shell added") else showToast("Poly limit reached (12k tris)", true)
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Apply Solidify", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                // 4. Smooth / Flat Normals + Decimate Optimize
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel.smoothShading) ForgeColors.BlenderOrange else Color(0xFF23252C))
                                            .clickable {
                                                val next = !sel.smoothShading
                                                NativeEngine.setSmoothShading(next)
                                                viewportRef?.requestRender()
                                                refresh()
                                                showToast(if (next) "Smooth Shading ON" else "Flat Shading ON")
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            if (sel.smoothShading) "Smooth: ON" else "Shade Smooth",
                                            color = if (sel.smoothShading) Color.White else ForgeColors.TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF23252C))
                                            .clickable {
                                                NativeEngine.applyDecimateModifier()
                                                viewportRef?.requestRender()
                                                refresh()
                                                showToast("Decimate reduced polygons")
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Decimate", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // Phase 1.10: Expanded PBR Materials (18 Swatches + 8 Pro PBR Presets + Wire Overlay)
                    RightWindow.MATERIAL -> {
                        PanelHeader("PBR Material") { rightWindow = RightWindow.NONE }
                        if (sel == null) {
                            Text("Select an object to edit its material.", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                        } else {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 18 Color Swatches (3 rows x 6)
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    kMaterialSwatches.chunked(6).forEach { rowCols ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            rowCols.forEach { col ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(col)
                                                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(7.dp))
                                                        .clickable {
                                                            NativeEngine.setSelectedColor(col.red, col.green, col.blue)
                                                            viewportRef?.requestRender()
                                                            refresh()
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 8 Pro PBR Presets (2 rows x 4)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    kPbrPresets.chunked(4).forEach { rowPresets ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            rowPresets.forEach { preset ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Color(0xFF23252C))
                                                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                                        .clickable {
                                                            if (preset.r != null && preset.g != null && preset.b != null) {
                                                                NativeEngine.setSelectedColor(preset.r, preset.g, preset.b)
                                                            }
                                                            NativeEngine.setSelectedMaterial(preset.rough, preset.metal, preset.emit, preset.alpha)
                                                            viewportRef?.requestRender()
                                                            refresh()
                                                            showToast("${preset.label} preset applied")
                                                        }
                                                        .padding(vertical = 5.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(preset.label, color = ForgeColors.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick Toggles: Smooth Shading + Wireframe Overlay
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (sel.smoothShading) ForgeColors.OrangeSoft else Color(0xFF23252C))
                                            .border(1.dp, if (sel.smoothShading) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                            .clickable {
                                                NativeEngine.setSmoothShading(!sel.smoothShading)
                                                viewportRef?.requestRender()
                                                refresh()
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            if (sel.smoothShading) "Smooth" else "Flat",
                                            color = if (sel.smoothShading) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (snapshot.wireframeOverlay) ForgeColors.OrangeSoft else Color(0xFF23252C))
                                            .border(1.dp, if (snapshot.wireframeOverlay) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                            .clickable {
                                                NativeEngine.setWireframeOverlay(!snapshot.wireframeOverlay)
                                                viewportRef?.requestRender()
                                                refresh()
                                            }
                                            .padding(vertical = 5.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ForgeIcon(
                                            ForgeIconType.WIREFRAME_OVERLAY,
                                            if (snapshot.wireframeOverlay) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                            12.dp
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "Wire",
                                            color = if (snapshot.wireframeOverlay) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                LabeledSlider("Roughness", sel.roughness, 0.05f..1.0f, "${(sel.roughness * 100).toInt()}%") { v ->
                                    NativeEngine.setSelectedMaterial(v, sel.metallic, sel.emission, sel.alpha)
                                    viewportRef?.requestRender()
                                    refresh()
                                }
                                LabeledSlider("Metallic", sel.metallic, 0.0f..1.0f, "${(sel.metallic * 100).toInt()}%") { v ->
                                    NativeEngine.setSelectedMaterial(sel.roughness, v, sel.emission, sel.alpha)
                                    viewportRef?.requestRender()
                                    refresh()
                                }
                                LabeledSlider("Emission", sel.emission, 0.0f..1.0f, "${(sel.emission * 100).toInt()}%") { v ->
                                    NativeEngine.setSelectedMaterial(sel.roughness, sel.metallic, v, sel.alpha)
                                    viewportRef?.requestRender()
                                    refresh()
                                }
                                LabeledSlider("Opacity", sel.alpha, 0.1f..1.0f, "${(sel.alpha * 100).toInt()}%") { v ->
                                    NativeEngine.setSelectedMaterial(sel.roughness, sel.metallic, sel.emission, v)
                                    viewportRef?.requestRender()
                                    refresh()
                                }
                            }
                        }
                    }

                    // Lighting & Backdrop Panel
                    RightWindow.LIGHT -> {
                        PanelHeader("Lighting & Studio") { rightWindow = RightWindow.NONE }
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val presets = listOf(
                                Triple(0, "Studio Neutral", Color(0xFFFFFFFF)),
                                Triple(1, "Warm Sun", Color(0xFFFFB74D)),
                                Triple(2, "Cool Rim", Color(0xFF64B5F6)),
                                Triple(3, "Soft Ambient", Color(0xFFCE93D8))
                            )
                            presets.forEach { (idx, label, dotCol) ->
                                val active = snapshot.lightPreset == idx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) ForgeColors.OrangeSoft else Color(0xFF22242B))
                                        .border(1.dp, if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                        .clickable {
                                            NativeEngine.setLightPreset(idx)
                                            viewportRef?.requestRender()
                                            refresh()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(dotCol))
                                    Text(label, color = if (active) ForgeColors.TextPrimary else ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }

                            Text("Viewport Backdrop", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                listOf("Dark", "Slate", "Navy", "Light").forEachIndexed { idx, lbl ->
                                    val active = snapshot.backdropPreset == idx
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (active) ForgeColors.BlenderOrange else Color(0xFF23252C))
                                            .clickable {
                                                NativeEngine.setBackdropPreset(idx)
                                                viewportRef?.requestRender()
                                                refresh()
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(lbl, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ForgeColors.OrangeSoft)
                                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        NativeEngine.addPrimitive(21)
                                        viewportRef?.requestRender()
                                        refresh()
                                        showToast("Point Light added (clean, no cone)")
                                    }
                                    .padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ForgeIcon(ForgeIconType.SCENE_LIGHT, ForgeColors.BlenderOrange, 14.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("+ Add 3D Point Light (${snapshot.lights.size})", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Scene Outliner / Layers
                    RightWindow.LAYERS -> {
                        PanelHeader("Scene Outliner (${snapshot.objects.size})") { rightWindow = RightWindow.NONE }
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(snapshot.objects, key = { it.id }) { obj ->
                                val isSel = obj.id == snapshot.selectedId
                                val typeIcon = when (obj.type) {
                                    1 -> ForgeIconType.SCENE_CAMERA
                                    2 -> ForgeIconType.SCENE_LIGHT
                                    3 -> ForgeIconType.IMAGE_REF
                                    4 -> ForgeIconType.GRAPH_SHEET
                                    else -> ForgeIconType.OBJECT_PROPS
                                }
                                val isJoinChecked = joinIds.contains(obj.id)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) ForgeColors.OrangeSoft else Color(0xFF21232A))
                                        .border(1.dp, if (isSel) ForgeColors.BlenderOrange else Color.Transparent, RoundedCornerShape(8.dp))
                                        .clickable {
                                            NativeEngine.selectObjectById(obj.id)
                                            viewportRef?.requestRender()
                                            refresh()
                                        }
                                        .padding(horizontal = 7.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (obj.type == 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (isJoinChecked) ForgeColors.BlenderOrange else Color(0xFF2B2E38))
                                                .border(1.dp, if (isJoinChecked) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(4.dp))
                                                .clickable {
                                                    joinIds = if (isJoinChecked) joinIds - obj.id else joinIds + obj.id
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isJoinChecked) ForgeIcon(ForgeIconType.CHECK, Color.White, 10.dp)
                                        }
                                    }
                                    ForgeIcon(typeIcon, if (isSel) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 13.dp)
                                    if (renamingObjectId == obj.id) {
                                        BasicTextField(
                                            value = renamingObjectText,
                                            onValueChange = { if (it.length <= 28) renamingObjectText = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 11.sp),
                                            cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                                            modifier = Modifier.weight(1f)
                                        )
                                        ForgeIcon(ForgeIconType.CHECK, ForgeColors.AxisGreen, 14.dp, Modifier.clickable {
                                            if (renamingObjectText.isNotBlank()) {
                                                NativeEngine.renameObject(obj.id, renamingObjectText.trim())
                                                refresh()
                                            }
                                            renamingObjectId = -1
                                        })
                                    } else {
                                        Text(
                                            obj.name,
                                            color = if (obj.visible) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.45f),
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ForgeIcon(ForgeIconType.PENCIL, ForgeColors.TextSecondary, 12.dp, Modifier.clickable {
                                            renamingObjectId = obj.id
                                            renamingObjectText = obj.name
                                        })
                                        ForgeIcon(
                                            ForgeIconType.EYE,
                                            if (obj.visible) ForgeColors.TextPrimary else ForgeColors.TextSecondary.copy(alpha = 0.3f),
                                            13.dp,
                                            Modifier.clickable {
                                                NativeEngine.toggleObjectVisibility(obj.id)
                                                viewportRef?.requestRender()
                                                refresh()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Phase 1.12: 1-Tap Join Selected Meshes Bar
                        val validJoinIds = joinIds.filter { id -> snapshot.objects.any { it.id == id && it.type == 0 } }
                        if (validJoinIds.size >= 2) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .forgePressable(active = true, corner = 8.dp) {
                                        val ok = NativeEngine.joinObjects(validJoinIds.toIntArray())
                                        joinIds = emptySet()
                                        viewportRef?.requestRender()
                                        refresh()
                                        showToast(if (ok) "Objects joined into 1 mesh!" else "Join exceeded 12k tris limit", !ok)
                                    }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ForgeIcon(ForgeIconType.JOIN_COMBINE, ForgeColors.BlenderOrange, 13.dp)
                                Spacer(Modifier.width(5.dp))
                                Text("Join (${validJoinIds.size} Meshes)", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Quick Outliner Actions
                        if (sel != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF23252C))
                                        .clickable {
                                            NativeEngine.duplicateSelected()
                                            viewportRef?.requestRender()
                                            refresh()
                                            showToast("Object duplicated")
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForgeIcon(ForgeIconType.DUPLICATE, ForgeColors.TextPrimary, 12.dp)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Duplicate", color = ForgeColors.TextPrimary, fontSize = 10.sp)
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF332024))
                                        .clickable {
                                            NativeEngine.deleteSelected()
                                            viewportRef?.requestRender()
                                            refresh()
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForgeIcon(ForgeIconType.TRASH, ForgeColors.AxisRed, 12.dp)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = ForgeColors.AxisRed, fontSize = 10.sp)
                                }
                            }
                        }
                    }

                    RightWindow.NONE -> {}
                }
            }
        }

        // 6B. Phase 1.12 Compact Floating Mini-Tool Popover (Slice / Shape Mold / Graph Make 3D)
        AnimatedVisibility(
            visible = activeMiniTool != MiniTool.NONE,
            enter = fadeIn(tween(150)) + slideInVertically(tween(170)) { it / 3 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 54.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 250.dp, max = 330.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeColors.PanelDark.copy(alpha = 0.96f))
                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .blockViewportTouch()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                when (activeMiniTool) {
                    MiniTool.SLICE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Slab Cut / Slice", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 14.dp, Modifier.clickable { activeMiniTool = MiniTool.NONE })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf("X", "Y", "Z").forEachIndexed { idx, lbl ->
                                Box(
                                    modifier = Modifier
                                        .forgePressable(active = sliceAxis == idx, corner = 6.dp) { sliceAxis = idx }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(lbl, color = if (sliceAxis == idx) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            listOf(2, 3, 4).forEach { n ->
                                Box(
                                    modifier = Modifier
                                        .forgePressable(active = sliceSlabs == n, corner = 6.dp) { sliceSlabs = n }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("${n}x", color = if (sliceSlabs == n) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .forgePressable(active = !sliceSplit, corner = 7.dp) { sliceSplit = false }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Keep Joined", color = if (!sliceSplit) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .forgePressable(active = sliceSplit, corner = 7.dp) { sliceSplit = true }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Split Parts", color = if (sliceSplit) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(ForgeColors.BlenderOrange)
                                    .clickable {
                                        val ok = NativeEngine.applySlabSlice(sliceAxis, sliceSlabs, sliceSplit)
                                        viewportRef?.requestRender()
                                        refresh()
                                        activeMiniTool = MiniTool.NONE
                                        showToast(if (ok) "Sliced into $sliceSlabs slabs!" else "Slice failed or 12k limit", !ok)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Apply", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    MiniTool.SHAPE_MOLD -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Shape Mold", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 14.dp, Modifier.clickable { activeMiniTool = MiniTool.NONE })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Taper", "Bend", "Twist", "Round").forEachIndexed { idx, lbl ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .forgePressable(active = moldType == idx, corner = 6.dp) { moldType = idx }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl, color = if (moldType == idx) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(
                                value = moldAmount,
                                onValueChange = { moldAmount = it },
                                valueRange = -1.0f..1.0f,
                                modifier = Modifier.weight(1f).height(24.dp),
                                colors = SliderDefaults.colors(thumbColor = ForgeColors.BlenderOrange, activeTrackColor = ForgeColors.BlenderOrange)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(ForgeColors.BlenderOrange)
                                    .clickable {
                                        val ok = NativeEngine.applyShapeMold(moldType, moldAmount)
                                        viewportRef?.requestRender()
                                        refresh()
                                        showToast(if (ok) "Shape Mold applied!" else "Adjust slider > 0", !ok)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text("Apply", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    MiniTool.MAKE_3D -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Build 3D from Graph Trace", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 14.dp, Modifier.clickable { activeMiniTool = MiniTool.NONE })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Depth", color = ForgeColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(42.dp))
                            Slider(
                                value = traceDepth,
                                onValueChange = { traceDepth = it },
                                valueRange = 0.06f..1.5f,
                                modifier = Modifier.weight(1f).height(22.dp),
                                colors = SliderDefaults.colors(thumbColor = ForgeColors.BlenderOrange, activeTrackColor = ForgeColors.BlenderOrange)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Round", color = ForgeColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(42.dp))
                            Slider(
                                value = traceRound,
                                onValueChange = { traceRound = it },
                                valueRange = 0.0f..1.0f,
                                modifier = Modifier.weight(1f).height(22.dp),
                                colors = SliderDefaults.colors(thumbColor = ForgeColors.BlenderOrange, activeTrackColor = ForgeColors.BlenderOrange)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Smooth:", color = ForgeColors.TextSecondary, fontSize = 10.sp)
                            listOf(0, 1, 2).forEach { st ->
                                Box(
                                    modifier = Modifier
                                        .forgePressable(active = traceSmooth == st, corner = 6.dp) { traceSmooth = st }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text("$st", color = if (traceSmooth == st) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 10.sp)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(ForgeColors.BlenderOrange)
                                    .clickable {
                                        val newId = NativeEngine.convertTraceTo3D(traceDepth, traceRound, traceSmooth)
                                        viewportRef?.requestRender()
                                        refresh()
                                        activeMiniTool = MiniTool.NONE
                                        showToast(if (newId > 0) "3D Model created from Trace!" else "Need closed 3+ point outline", newId <= 0)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text("Build 3D", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    MiniTool.NONE -> {}
                }
            }
        }

        // 7. Bottom-Left Shading + Camera Bar (Sleek & Uncluttered!)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.PanelDark.copy(alpha = 0.92f))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .blockViewportTouch()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf(
                    0 to ForgeIconType.WIREFRAME,
                    1 to ForgeIconType.SOLID,
                    2 to ForgeIconType.SHADED,
                    3 to ForgeIconType.MATCAP
                ).forEach { (id, ico) ->
                    val active = shadingMode == id
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) ForgeColors.OrangeSoft else Color.Transparent)
                            .clickable {
                                shadingMode = id
                                NativeEngine.setShadingMode(id)
                                viewportRef?.requestRender()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ForgeIcon(ico, if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 16.dp)
                    }
                }
            }

            // Camera View Switcher Pill
            val inCam = snapshot.activeCameraId >= 0
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (inCam) ForgeColors.BlenderOrange else ForgeColors.PanelDark.copy(alpha = 0.92f))
                    .border(1.dp, if (inCam) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .blockViewportTouch()
                    .clickable {
                        activePopup = if (activePopup == ActivePopup.CAMERAS_WINDOW) ActivePopup.NONE else ActivePopup.CAMERAS_WINDOW
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.CAMERA_VIEW, if (inCam) Color.White else ForgeColors.TextPrimary, 17.dp)
            }
        }

        // 8. Bottom-Center Area: Live Gizmo Readout OR Sleek Phase 2 Timeline Dock Handle + Action Toast
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(
                visible = toastMsg != null,
                enter = fadeIn(tween(150)) + slideInVertically(tween(180)) { it / 2 },
                exit = fadeOut(tween(150))
            ) {
                val msg = toastMsg ?: ""
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (toastIsWarning) Color(0xEE3A2414) else Color(0xEE1F232B))
                        .border(1.dp, if (toastIsWarning) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        msg,
                        color = if (toastIsWarning) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (sel != null && snapshot.activeAxis in 0..2) {
                val label = when (activeTool) { 1 -> "Move"; 2 -> "Rotate"; 3 -> "Scale"; else -> "Transform" }
                val suffix = when (activeTool) { 1 -> "m"; 2 -> "°"; 3 -> "×"; else -> "" }
                val (vx, vy, vz) = when (activeTool) {
                    2 -> Triple(sel.rx, sel.ry, sel.rz)
                    3 -> Triple(sel.sx, sel.sy, sel.sz)
                    else -> Triple(sel.px, sel.py, sel.pz)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForgeColors.PanelDark.copy(alpha = 0.94f))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(label, color = ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    AxisValueChip("X", vx, suffix, ForgeColors.AxisRed, snapshot.activeAxis == 0)
                    AxisValueChip("Y", vy, suffix, ForgeColors.AxisGreen, snapshot.activeAxis == 1)
                    AxisValueChip("Z", vz, suffix, ForgeColors.AxisBlue, snapshot.activeAxis == 2)
                }
            } else {
                // Phase 1.10 Animation-Ready Collapsed Timeline Dock Handle (Phase 2 Animation!)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForgeColors.PanelDark.copy(alpha = 0.88f))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                        .blockViewportTouch()
                        .clickable {
                            showToast("Animation Timeline & Keyframes — Phase 2 Next!")
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Timeline", color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    ForgeIcon(ForgeIconType.CHEVRON_UP, ForgeColors.BlenderOrange, 13.dp)
                    Box(Modifier.width(1.dp).height(11.dp).background(ForgeColors.PanelBorder))
                    Text("1 / 250", color = ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // 9. Bottom-Right Live Viewport Telemetry
        val highPoly = snapshot.totalTris >= 10000
        Text(
            text = "Z-Up | ${if (isOrtho) "Ortho" else "Persp"} | Tris: ${snapshot.totalTris}",
            color = if (highPoly) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 12.dp)
        )

        // 10. Animated Popups (Add Asset Library, Project Settings, Cameras)
        AnimatedVisibility(
            visible = activePopup != ActivePopup.NONE,
            enter = fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.94f),
            exit = fadeOut(tween(120)) + scaleOut(tween(130), targetScale = 0.95f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable { activePopup = ActivePopup.NONE },
                contentAlignment = Alignment.Center
            ) {
                when (activePopup) {
                    ActivePopup.ADD_LIBRARY -> {
                        AddAssetModal(
                            selectedCategory = libraryTab,
                            onSelectCategory = { libraryTab = it },
                            onDismiss = { activePopup = ActivePopup.NONE },
                            onAddAsset = { typeId ->
                                NativeEngine.addPrimitive(typeId)
                                viewportRef?.requestRender()
                                refresh()
                                activePopup = ActivePopup.NONE
                            },
                            onImport3DFile = {
                                activePopup = ActivePopup.NONE
                                onRequestImportFile()
                            },
                            onImportImagePlane = {
                                activePopup = ActivePopup.NONE
                                onRequestImportImagePlane()
                            }
                        )
                    }

                    ActivePopup.PROJECT_SETTINGS -> {
                        ProjectSettingsModal(
                            projectName = projectName,
                            onDismiss = { activePopup = ActivePopup.NONE },
                            onRename = { newName ->
                                onRenameProject(newName)
                                activePopup = ActivePopup.NONE
                                showToast("Project renamed")
                            },
                            onSaveNow = {
                                activePopup = ActivePopup.NONE
                                val vp = viewportRef
                                if (vp != null) {
                                    vp.captureFrame(cleanRender = false) { bmp ->
                                        onSaveLocalNow(bmp)
                                        showToast("Saved locally!")
                                    }
                                } else {
                                    onSaveLocalNow(null)
                                    showToast("Saved locally!")
                                }
                            },
                            onBackupF3d = {
                                activePopup = ActivePopup.NONE
                                onRequestBackupF3d()
                            },
                            onExportObj = {
                                activePopup = ActivePopup.NONE
                                onRequestExportObj()
                            },
                            onRenderPng = {
                                activePopup = ActivePopup.NONE
                                triggerCleanRenderPng()
                            }
                        )
                    }

                    ActivePopup.CAMERAS_WINDOW -> {
                        CamerasModal(
                            cameras = snapshot.cameras,
                            activeCameraId = snapshot.activeCameraId,
                            onDismiss = { activePopup = ActivePopup.NONE },
                            onSelectCameraView = { camId ->
                                NativeEngine.setActiveCameraView(camId)
                                viewportRef?.requestRender()
                                refresh()
                                activePopup = ActivePopup.NONE
                            },
                            onAddCamera = {
                                NativeEngine.addPrimitive(20)
                                viewportRef?.requestRender()
                                refresh()
                                showToast("3D Camera added")
                            },
                            onResetViewport = {
                                NativeEngine.setActiveCameraView(-1)
                                NativeEngine.setCameraPreset(0)
                                viewportRef?.requestRender()
                                refresh()
                                activePopup = ActivePopup.NONE
                            }
                        )
                    }

                    ActivePopup.NONE -> {}
                }
            }
        }

        // 11. Floating Mini Numpad (Cursor-Editable Precision Transform Input)
        val editTarget = editingAxis
        if (editTarget != null && sel != null) {
            FloatingMiniNumpad(
                title = editTarget.first,
                text = editingText,
                cursorIndex = editingCursor,
                onInsert = { ch ->
                    if (editingFresh) {
                        editingText = ch
                        editingCursor = ch.length
                        editingFresh = false
                    } else if (editingText.length < 10) {
                        val c = editingCursor.coerceIn(0, editingText.length)
                        editingText = editingText.substring(0, c) + ch + editingText.substring(c)
                        editingCursor = c + ch.length
                    }
                },
                onToggleSign = {
                    editingFresh = false
                    if (editingText.startsWith("-")) {
                        editingText = editingText.drop(1)
                        editingCursor = (editingCursor - 1).coerceAtLeast(0)
                    } else {
                        editingText = "-$editingText"
                        editingCursor = (editingCursor + 1).coerceAtMost(editingText.length)
                    }
                },
                onBackspace = {
                    editingFresh = false
                    val c = editingCursor.coerceIn(0, editingText.length)
                    if (c > 0) {
                        editingText = editingText.removeRange(c - 1, c)
                        editingCursor = c - 1
                    }
                },
                onClear = {
                    editingText = ""
                    editingCursor = 0
                    editingFresh = false
                },
                onMoveCursor = { delta ->
                    editingFresh = false
                    editingCursor = (editingCursor + delta).coerceIn(0, editingText.length)
                },
                onDismiss = { editingAxis = null },
                onConfirm = {
                    val parsed = editingText.toFloatOrNull()
                    if (parsed != null) {
                        val safe = if (editTarget.second == 2) parsed.coerceAtLeast(0.05f) else parsed
                        applySingleTransformAxis(sel, editTarget.second, editTarget.third, safe)
                        viewportRef?.requestRender()
                        refresh()
                    }
                    editingAxis = null
                }
            )
        }
    }
}

private fun applySingleTransformAxis(sel: SceneObjectInfo, tab: Int, axis: Int, value: Float) {
    var px = sel.px; var py = sel.py; var pz = sel.pz
    var rx = sel.rx; var ry = sel.ry; var rz = sel.rz
    var sx = sel.sx; var sy = sel.sy; var sz = sel.sz
    when (tab) {
        0 -> when (axis) { 0 -> px = value; 1 -> py = value; else -> pz = value }
        1 -> when (axis) { 0 -> rx = value; 1 -> ry = value; else -> rz = value }
        else -> when (axis) { 0 -> sx = value; 1 -> sy = value; else -> sz = value }
    }
    NativeEngine.setTransform(px, py, pz, rx, ry, rz, sx, sy, sz)
}

@Composable
private fun AxisDotButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.22f))
            .border(1.dp, color, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SmallTopIconBtn(icon: ForgeIconType, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .forgePressable(active = active, corner = 8.dp, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        ForgeIcon(icon, if (active) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, 14.dp)
    }
}

@Composable
private fun EditShelfButton(icon: ForgeIconType, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(42.dp)
            .forgePressable(active = false, corner = 9.dp, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        ForgeIcon(icon, ForgeColors.TextPrimary, 14.dp)
        Text(label, color = ForgeColors.TextSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PanelHeader(title: String, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 15.dp, Modifier.clickable { onClose() })
    }
}

@Composable
private fun ModifierCard(
    icon: ForgeIconType,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF21232A))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ForgeIcon(icon, ForgeColors.BlenderOrange, 14.dp)
            Text(title, color = ForgeColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        content()
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = ForgeColors.TextSecondary, fontSize = 10.sp)
            Text(valueLabel, color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(24.dp),
            colors = SliderDefaults.colors(
                thumbColor = ForgeColors.BlenderOrange,
                activeTrackColor = ForgeColors.BlenderOrange,
                inactiveTrackColor = Color(0xFF2B2E38)
            )
        )
    }
}

@Composable
private fun TransformAxisRow(
    axisLabel: String,
    axisColor: Color,
    value: Float,
    step: Float,
    onDelta: (Float) -> Unit,
    onTapValue: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1F2128))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .clickable { onTapValue() }
        ) {
            Text(axisLabel, color = axisColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                String.format(Locale.US, "%.2f", value),
                color = ForgeColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF2A2D36))
                    .clickable { onDelta(-step) },
                contentAlignment = Alignment.Center
            ) { Text("-", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF2A2D36))
                    .clickable { onDelta(step) },
                contentAlignment = Alignment.Center
            ) { Text("+", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun AxisValueChip(axis: String, value: Float, suffix: String, color: Color, active: Boolean) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append("$axis ") }
            withStyle(SpanStyle(color = if (active) Color.White else ForgeColors.TextPrimary, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)) {
                append(String.format(Locale.US, "%.2f%s", value, suffix))
            }
        },
        fontSize = 11.sp
    )
}

@Composable
private fun AddAssetModal(
    selectedCategory: AssetCategory,
    onSelectCategory: (AssetCategory) -> Unit,
    onDismiss: () -> Unit,
    onAddAsset: (Int) -> Unit,
    onImport3DFile: () -> Unit,
    onImportImagePlane: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 470.dp, max = 590.dp)
            .heightIn(max = 350.dp)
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
            Text("Add 3D Object", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 18.dp, Modifier.clickable { onDismiss() })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AssetCategory.entries.forEach { cat ->
                    val active = selectedCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) ForgeColors.BlenderOrange else Color(0xFF23252C))
                            .clickable { onSelectCategory(cat) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(cat.title, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF23252C))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                        .clickable { onImportImagePlane() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ForgeIcon(ForgeIconType.IMAGE_REF, ForgeColors.BlenderOrange, 12.dp)
                    Text("3D Image", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForgeColors.OrangeSoft)
                        .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable { onImport3DFile() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ForgeIcon(ForgeIconType.IMPORT, ForgeColors.BlenderOrange, 12.dp)
                    Text("Import", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        val items = AssetCatalog.byCategory(selectedCategory)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items) { asset ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF202228))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .clickable { onAddAsset(asset.typeId) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssetPreview3D(typeId = asset.typeId, size = 40.dp)
                    Text(asset.name, color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ProjectSettingsModal(
    projectName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onSaveNow: () -> Unit,
    onBackupF3d: () -> Unit,
    onExportObj: () -> Unit,
    onRenderPng: () -> Unit
) {
    var nameText by remember(projectName) { mutableStateOf(projectName) }

    Column(
        modifier = Modifier
            .width(360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ForgeColors.PanelElevated)
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
            .blockViewportTouch()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PanelHeader("Project & Export") { onDismiss() }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF17181C))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                BasicTextField(
                    value = nameText,
                    onValueChange = { if (it.length <= 40) nameText = it },
                    singleLine = true,
                    textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 12.sp),
                    cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(ForgeColors.BlenderOrange)
                    .clickable { if (nameText.isNotBlank()) onRename(nameText.trim()) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Rename", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        SettingsActionRow(ForgeIconType.SAVE, "Save Scene & Thumbnail Now", ForgeColors.TextPrimary, onSaveNow)
        SettingsActionRow(ForgeIconType.RENDER_IMAGE, "Render Clean Studio PNG", ForgeColors.BlenderOrange, onRenderPng)
        SettingsActionRow(ForgeIconType.SHIELD_CHECK, "Backup Project (.F3D)", ForgeColors.AxisGreen, onBackupF3d)
        SettingsActionRow(ForgeIconType.EXPORT, "Export 3D Model (.OBJ)", ForgeColors.TextPrimary, onExportObj)
    }
}

@Composable
private fun SettingsActionRow(icon: ForgeIconType, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF21232A))
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ForgeIcon(icon, tint, 16.dp)
        Text(label, color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CamerasModal(
    cameras: List<SceneObjectInfo>,
    activeCameraId: Int,
    onDismiss: () -> Unit,
    onSelectCameraView: (Int) -> Unit,
    onAddCamera: () -> Unit,
    onResetViewport: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(320.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ForgeColors.PanelElevated)
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
            .blockViewportTouch()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PanelHeader("Scene Cameras") { onDismiss() }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(if (activeCameraId < 0) ForgeColors.OrangeSoft else Color(0xFF21232A))
                .border(1.dp, if (activeCameraId < 0) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                .clickable { onResetViewport() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Free Viewport Camera", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("Reset", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }

        cameras.forEach { cam ->
            val active = activeCameraId == cam.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) ForgeColors.OrangeSoft else Color(0xFF21232A))
                    .border(1.dp, if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                    .clickable { onSelectCameraView(cam.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ForgeIcon(ForgeIconType.SCENE_CAMERA, if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 14.dp)
                    Text(cam.name, color = ForgeColors.TextPrimary, fontSize = 12.sp)
                }
                Text("${cam.cameraFov.toInt()}°", color = ForgeColors.TextSecondary, fontSize = 11.sp)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(ForgeColors.BlenderOrange)
                .clickable { onAddCamera() }
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ForgeIcon(ForgeIconType.ADD, Color.White, 14.dp)
            Spacer(Modifier.width(5.dp))
            Text("Add New 3D Camera", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FloatingMiniNumpad(
    title: String,
    text: String,
    cursorIndex: Int,
    onInsert: (String) -> Unit,
    onToggleSign: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onMoveCursor: (Int) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(236.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ForgeColors.PanelElevated)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                .blockViewportTouch()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PanelHeader(title) { onDismiss() }

            val safeIdx = cursorIndex.coerceIn(0, text.length)
            val displayWithCursor = text.substring(0, safeIdx) + "|" + text.substring(safeIdx)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF17181C))
                    .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.65f), RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    displayWithCursor,
                    color = ForgeColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Cursor Navigation & Clear Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                NumpadBtn("◀", Modifier.weight(1f)) { onMoveCursor(-1) }
                NumpadBtn("▶", Modifier.weight(1f)) { onMoveCursor(1) }
                NumpadBtn("⌫", Modifier.weight(1f)) { onBackspace() }
                NumpadBtn("C", Modifier.weight(1f), accent = true) { onClear() }
            }

            val rows = listOf(
                listOf("7", "8", "9"),
                listOf("4", "5", "6"),
                listOf("1", "2", "3"),
                listOf("±", "0", ".")
            )
            rows.forEach { rowKeys ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    rowKeys.forEach { key ->
                        NumpadBtn(key, Modifier.weight(1f)) {
                            when (key) {
                                "±" -> onToggleSign()
                                "." -> if (!text.contains(".")) onInsert(".")
                                else -> onInsert(key)
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(ForgeColors.BlenderOrange)
                    .clickable { onConfirm() }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Value", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NumpadBtn(label: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (accent) ForgeColors.OrangeSoft else Color(0xFF242730))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (accent) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Animated Forge3D Orange-Pulse Splash Overlay shown smoothly on app launch.
 */
@Composable
fun OrangePulseSplashOverlay(onFinished: () -> Unit) {
    val ringScale = remember { Animatable(0.55f) }
    val ringAlpha = remember { Animatable(0.9f) }
    val logoScale = remember { Animatable(0.72f) }
    val rootAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch {
            ringScale.animateTo(1.75f, tween(900, easing = FastOutSlowInEasing))
        }
        launch {
            ringAlpha.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1.0f, tween(520, easing = FastOutSlowInEasing))
        }
        delay(980)
        rootAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(rootAlpha.value)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF261C14), Color(0xFF141519))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(160.dp).scale(ringScale.value)) {
            drawCircle(
                color = ForgeColors.BlenderOrange.copy(alpha = ringAlpha.value),
                radius = size.minDimension * 0.44f,
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                style = Stroke(width = 4.dp.toPx())
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.scale(logoScale.value)
        ) {
            Image(
                painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                contentDescription = "Forge3D",
                modifier = Modifier.size(72.dp).clip(CircleShape)
            )
            Text(
                "Forge3D",
                color = ForgeColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Mobile 3D Studio · Phase 1.11",
                color = ForgeColors.BlenderOrange,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
