package com.gamemaster4x.forge3d.ui

import com.gamemaster4x.forge3d.audio.ForgeSoundEngine
import com.gamemaster4x.forge3d.audio.UiSfx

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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

private enum class ActivePopup { NONE, ADD_LIBRARY, PROJECT_SETTINGS, CAMERAS_WINDOW }
private enum class RightWindow { NONE, OBJECT, MODIFIERS, MATERIAL, LIGHT, LAYERS }
private enum class MiniTool { NONE, MAKE_3D }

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
    pbrThumbnails: Map<String, Bitmap> = emptyMap(),
    onRequestPickPbrMap: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onClearPbrMapThumb: (String) -> Unit = {},
    onBackHome: (Bitmap?) -> Unit,
    onRenameProject: (String) -> Unit,
    onSaveLocalNow: (Bitmap?) -> Unit,
    onRequestExportObj: (Int) -> Unit,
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
    var materialTab by remember { mutableIntStateOf(0) }
    var slotDropdownOpen by remember { mutableStateOf(false) }
    var showMaterialPresets by remember { mutableStateOf(false) }
    var showAddColorRow by remember { mutableStateOf(false) }
    var customColorR by remember { mutableFloatStateOf(0.95f) }
    var customColorG by remember { mutableFloatStateOf(0.55f) }
    var customColorB by remember { mutableFloatStateOf(0.18f) }
    val customPalette = remember {
        mutableStateListOf(
            Color(0xFFFFFFFF),
            Color(0xFFB8BDC7),
            Color(0xFF3E424B),
            Color(0xFFF57C00),
            Color(0xFFE53935),
            Color(0xFF1E88E5)
        )
    }    // 0=Color, 1=PBR, 2=Texture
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

    // Phase 1.13.3: Debounced auto-save + compact thumbnail capture so swiping app away NEVER resets thumbnail!
    LaunchedEffect(sceneVersion, snapshot.objects.size, snapshot.totalTris, snapshot.selectedId) {
        delay(1200L)
        val vp = viewportRef
        if (vp != null && snapshot.activeCameraId == -1) {
            vp.captureFrame(cleanRender = false) { bmp ->
                onSaveLocalNow(bmp)
            }
        }
    }

    val sel = snapshot.selectedObject
    val inCameraView = snapshot.activeCameraId > 0
    var cameraAspectIdx by remember { mutableIntStateOf(0) } // 0=16:9, 1=9:16, 2=1:1, 3=4:3, 4=Custom
    var cameraCustomW by remember { mutableIntStateOf(21) }
    var cameraCustomH by remember { mutableIntStateOf(9) }
    var showCustomRatioDialog by remember { mutableStateOf(false) }
    var cameraShowGrid by remember { mutableStateOf(false) }
    var showCameraLensPopover by remember { mutableStateOf(false) }
    var camNumericEditTarget by remember { mutableStateOf<Triple<Int, Boolean, Int>?>(null) } // (camId, isZoom, initialVal)
    val density = LocalDensity.current

    fun triggerCleanRenderPng() {
        val vp = viewportRef ?: return
        val cropToCameraFrame = inCameraView
        val aspectRatio = when (cameraAspectIdx) {
            1 -> 9f / 16f
            2 -> 1f
            3 -> 4f / 3f
            4 -> cameraCustomW.coerceAtLeast(1).toFloat() / cameraCustomH.coerceAtLeast(1).toFloat()
            else -> 16f / 9f
        }
        val safeTopPx = with(density) { 52.dp.toPx() }
        val safeBottomPx = with(density) { 58.dp.toPx() }
        val safeSidePx = with(density) { 22.dp.toPx() }
        vp.captureFrame(cleanRender = true) { bmp ->
            vp.requestRender()
            if (bmp != null) {
                val finalBmp = if (cropToCameraFrame && bmp.width > 80 && bmp.height > 80) {
                    val w = bmp.width.toFloat()
                    val h = bmp.height.toFloat()
                    val availW = (w - safeSidePx * 2f).coerceAtLeast(60f)
                    val availH = (h - safeTopPx - safeBottomPx).coerceAtLeast(60f)
                    val frameW: Float
                    val frameH: Float
                    if (availW / availH > aspectRatio) {
                        frameH = availH
                        frameW = frameH * aspectRatio
                    } else {
                        frameW = availW
                        frameH = frameW / aspectRatio
                    }
                    val left = ((w - frameW) / 2f).toInt().coerceIn(0, bmp.width - 1)
                    val top = (safeTopPx + (availH - frameH) / 2f).toInt().coerceIn(0, bmp.height - 1)
                    val cropW = frameW.toInt().coerceIn(1, bmp.width - left)
                    val cropH = frameH.toInt().coerceIn(1, bmp.height - top)
                    Bitmap.createBitmap(bmp, left, top, cropW, cropH)
                } else {
                    bmp
                }
                onRequestSaveRenderPng(finalBmp)
            } else {
                showToast("Render capture failed — try again", true)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF18191D))) {
        // 1. Live OpenGL ES 3.0 3D Viewport
        AndroidView(
            factory = { ctx ->
                ForgeViewport(
                    context = ctx,
                    onSceneMutated = { refresh() },
                    onViewportTouchDown = {
                        val hadOverlay = (rightWindow != RightWindow.NONE) || (activeMiniTool != MiniTool.NONE)
                        if (rightWindow != RightWindow.NONE) rightWindow = RightWindow.NONE
                        if (activeMiniTool != MiniTool.NONE) activeMiniTool = MiniTool.NONE
                        hadOverlay
                    }
                ).also { viewportRef = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 1B. Phase 1.13.1: Blender-Style Clean Passepartout Camera View (Dark matte outside exact capture frame, 0 modeling clutter!)
        if (inCameraView) {
            val aspectRatio = when (cameraAspectIdx) {
                1 -> 9f / 16f
                2 -> 1f
                3 -> 4f / 3f
                4 -> cameraCustomW.coerceAtLeast(1).toFloat() / cameraCustomH.coerceAtLeast(1).toFloat()
                else -> 16f / 9f
            }
            val ratioLabel = when (cameraAspectIdx) {
                1 -> "9:16"
                2 -> "1:1"
                3 -> "4:3"
                4 -> "${cameraCustomW}:${cameraCustomH}"
                else -> "16:9"
            }
            val activeCam = snapshot.activeCamera

            // Exact Passepartout Dark Matte Mask + Crisp Capture Border + Optional 3x3 Rule of Thirds Grid (touch passthrough!)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val safeTop = 52.dp.toPx()
                val safeBottom = 58.dp.toPx()
                val safeSide = 22.dp.toPx()
                val availW = (size.width - safeSide * 2f).coerceAtLeast(60f)
                val availH = (size.height - safeTop - safeBottom).coerceAtLeast(60f)
                val frameW: Float
                val frameH: Float
                if (availW / availH > aspectRatio) {
                    frameH = availH
                    frameW = frameH * aspectRatio
                } else {
                    frameW = availW
                    frameH = frameW / aspectRatio
                }
                val left = (size.width - frameW) / 2f
                val top = safeTop + (availH - frameH) / 2f
                val right = left + frameW
                val bottom = top + frameH
                val matte = Color.Black.copy(alpha = 0.48f)

                // 4 Outer Passepartout Matte Strips (hides everything outside camera capture!)
                drawRect(matte, Offset(0f, 0f), Size(size.width, top))
                drawRect(matte, Offset(0f, bottom), Size(size.width, (size.height - bottom).coerceAtLeast(0f)))
                drawRect(matte, Offset(0f, top), Size(left.coerceAtLeast(0f), frameH))
                drawRect(matte, Offset(right, top), Size((size.width - right).coerceAtLeast(0f), frameH))

                // Subtle 3x3 Rule of Thirds Composition Grid inside capture frame
                if (cameraShowGrid) {
                    val gridCol = Color(0x4DFFFFFF)
                    val gStroke = 1.dp.toPx()
                    val thirdW = frameW / 3f
                    val thirdH = frameH / 3f
                    drawLine(gridCol, Offset(left + thirdW, top), Offset(left + thirdW, bottom), gStroke)
                    drawLine(gridCol, Offset(left + thirdW * 2f, top), Offset(left + thirdW * 2f, bottom), gStroke)
                    drawLine(gridCol, Offset(left, top + thirdH), Offset(right, top + thirdH), gStroke)
                    drawLine(gridCol, Offset(left, top + thirdH * 2f), Offset(right, top + thirdH * 2f), gStroke)
                }

                // Crisp thin capture frame outline + 90-degree corner ticks
                drawRect(
                    color = Color(0x88FFFFFF),
                    topLeft = Offset(left, top),
                    size = Size(frameW, frameH),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                val arm = minOf(frameW, frameH) * 0.08f
                val tickW = 2.4.dp.toPx()
                val tickCol = Color(0xF2FF9433)
                drawLine(tickCol, Offset(left, top), Offset(left + arm, top), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(left, top), Offset(left, top + arm), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(right, top), Offset(right - arm, top), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(right, top), Offset(right, top + arm), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(left, bottom), Offset(left + arm, bottom), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(left, bottom), Offset(left, bottom - arm), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(right, bottom), Offset(right - arm, bottom), tickW, StrokeCap.Square)
                drawLine(tickCol, Offset(right, bottom), Offset(right, bottom - arm), tickW, StrokeCap.Square)
            }

            // Camera Control 1 (Top-Left): 1-Tap Exit Camera View
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.BlenderOrange)
                    .blockViewportTouch()
                    .clickable {
                        NativeEngine.setActiveCameraView(-1)
                        showCameraLensPopover = false
                        refresh()
                        viewportRef?.requestRender()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForgeIcon(ForgeIconType.CAMERA_VIEW, Color.White, 15.dp)
                Text(
                    "Exit Camera",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Camera Control 2 (Top-Right): Compact Lens / Ratio / Grid Settings Pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (showCameraLensPopover) Color(0xEE2B2E38) else ForgeColors.PanelDark.copy(alpha = 0.92f))
                    .border(1.dp, if (showCameraLensPopover) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                    .blockViewportTouch()
                    .clickable { showCameraLensPopover = !showCameraLensPopover }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForgeIcon(ForgeIconType.SCENE_CAMERA, ForgeColors.BlenderOrange, 15.dp)
                Text(
                    "FOV ${(activeCam?.cameraFov ?: 48f).toInt()}% · $ratioLabel",
                    color = ForgeColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Outside-tap dismiss scrim for Camera Lens Popover
            if (showCameraLensPopover && activeCam != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showCameraLensPopover = false }
                )
            }

            // Floating Compact Camera Lens Popover (FOV 0..100% + Center-Zero Zoom -100..+100 + Custom Natural Ratio)
            if (showCameraLensPopover && activeCam != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 12.dp, top = 48.dp)
                        .width(262.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ForgeColors.PanelDark.copy(alpha = 0.96f))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                        .blockViewportTouch()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CameraCapsuleStepper(
                        label = "FOV",
                        value = activeCam.cameraFov.coerceIn(0f, 100f),
                        minVal = 0f,
                        maxVal = 100f,
                        step = 5f,
                        centerZero = false,
                        valueText = "${activeCam.cameraFov.coerceIn(0f, 100f).toInt()}%",
                        onValueChange = { fov ->
                            NativeEngine.setCameraFov(activeCam.id, fov.coerceIn(0f, 100f))
                            refresh()
                            viewportRef?.requestRender()
                        },
                        onCenterTap = {
                            camNumericEditTarget = Triple(activeCam.id, false, activeCam.cameraFov.coerceIn(0f, 100f).toInt())
                        }
                    )
                    CameraCapsuleStepper(
                        label = "Zoom",
                        value = activeCam.cameraZoom.coerceIn(-100f, 100f),
                        minVal = -100f,
                        maxVal = 100f,
                        step = 5f,
                        centerZero = true,
                        valueText = run {
                            val z = activeCam.cameraZoom.coerceIn(-100f, 100f).toInt()
                            if (z > 0) "+$z" else "$z"
                        },
                        onValueChange = { z ->
                            NativeEngine.setCameraZoom(activeCam.id, z.coerceIn(-100f, 100f))
                            refresh()
                            viewportRef?.requestRender()
                        },
                        onCenterTap = {
                            camNumericEditTarget = Triple(activeCam.id, true, activeCam.cameraZoom.coerceIn(-100f, 100f).toInt())
                        }
                    )
                    Text("Frame Ratio", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("16:9", "9:16", "1:1", "4:3").forEachIndexed { idx, lbl ->
                            val selR = (cameraAspectIdx == idx)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selR) ForgeColors.BlenderOrange else Color(0xFF22252D))
                                    .clickable { cameraAspectIdx = idx }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = if (selR) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    // Custom Natural-Number Aspect Ratio Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (cameraAspectIdx == 4) ForgeColors.BlenderOrange else Color(0xFF22252D))
                            .border(1.dp, if (cameraAspectIdx == 4) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                            .clickable { showCustomRatioDialog = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Custom Ratio",
                            color = if (cameraAspectIdx == 4) Color.White else ForgeColors.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            "${cameraCustomW}:${cameraCustomH}",
                            color = if (cameraAspectIdx == 4) Color.White else ForgeColors.BlenderOrange,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (cameraShowGrid) Color(0x33FF8C2E) else Color(0xFF22252D))
                            .border(1.dp, if (cameraShowGrid) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                            .clickable { cameraShowGrid = !cameraShowGrid }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("3×3 Composition Grid", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        Text(if (cameraShowGrid) "ON" else "OFF", color = if (cameraShowGrid) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Camera Control 3 (Bottom-Left): Quick Zoom In / Out Capsule (-100..+100, center 0)
            if (activeCam != null) {
                val curZoom = activeCam.cameraZoom.coerceIn(-100f, 100f)
                val zInt = curZoom.toInt()
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ForgeColors.PanelDark.copy(alpha = 0.92f))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                        .blockViewportTouch()
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF23252C))
                            .clickable {
                                NativeEngine.setCameraZoom(activeCam.id, (curZoom - 10f).coerceIn(-100f, 100f))
                                refresh()
                                viewportRef?.requestRender()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("−", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                camNumericEditTarget = Triple(activeCam.id, true, zInt)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (zInt > 0) "Zoom +$zInt" else "Zoom $zInt",
                            color = ForgeColors.BlenderOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF23252C))
                            .clickable {
                                NativeEngine.setCameraZoom(activeCam.id, (curZoom + 10f).coerceIn(-100f, 100f))
                                refresh()
                                viewportRef?.requestRender()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Camera Control 4 (Bottom-Right): Clean Render / Capture Photo Button
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeColors.BlenderOrange)
                    .blockViewportTouch()
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.SHUTTER)
                        triggerCleanRenderPng()
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForgeIcon(ForgeIconType.RENDER_IMAGE, Color.White, 15.dp)
                Text(
                    "Capture Photo",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 1C. Phase 1.13.2: Single Clean Live Transform Readout Pill (+ SNAP Badge when Magnet is ON)
        if (!inCameraView && snapshot.dragLabel.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xEE181A20))
                    .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = snapshot.dragLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (snapshot.snapEnabled) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFFFFB020))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "SNAP",
                            color = Color(0xFF16181D),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // All Modeling Bars, Shelves & Drawers stay hidden inside Clean Camera View!
        if (!inCameraView) {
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
                        ForgeSoundEngine.play(UiSfx.TAP)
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
                        ForgeSoundEngine.play(UiSfx.TAP)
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

        // 3. Top-Right Viewport Controls Capsule (Camera Reset + Persp/Ortho + Snap + 3D Image Plane)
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
            // Camera Reset / Focus Selected (Approved Camera + Dual Reset Arrows Icon)
            SmallTopIconBtn(ForgeIconType.FOCUS_TARGET, active = false) {
                NativeEngine.focusSelected()
                viewportRef?.requestRender()
                refresh()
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

        // 3A. Phase 1.13.2: Blender-Style Interactive 6-Axis (±X, ±Y, ±Z) 3D Navigation Gizmo
        // Placed cleanly below Top-Right Capsule and left of Right Inspector Rail (0.0dp overlap on all screens!)
        AnimatedVisibility(
            visible = rightWindow == RightWindow.NONE,
            enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.9f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 64.dp, top = 52.dp)
        ) {
            BlenderNavGizmo3D(
                camYawDeg = snapshot.camYaw,
                camPitchDeg = snapshot.camPitch,
                onSnapAxisPreset = { preset ->
                    NativeEngine.setCameraPreset(preset)
                    viewportRef?.requestRender()
                    refresh()
                },
                onOrbitDrag = { dx, dy ->
                    NativeEngine.orbit(dx, dy)
                    viewportRef?.requestRender()
                    refresh()
                }
            )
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
                .padding(start = 10.dp, top = if (hasSubPill) 94.dp else 56.dp, bottom = 58.dp)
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
                    // Phase 1.13 Clean Slate: Old Edit Mode tools cleared for Phase 1.14 mobile redesign.
                    // Keep clean Transform controls (Select / Move / Rotate / Scale) with Vert/Edge/Face selection.
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val editNavTools = listOf(
                            0 to ForgeIconType.SELECT,
                            1 to ForgeIconType.MOVE,
                            2 to ForgeIconType.ROTATE,
                            3 to ForgeIconType.SCALE
                        )
                        editNavTools.forEach { (id, ico) ->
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
                .padding(top = 56.dp, bottom = 54.dp, end = 62.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .heightIn(max = 248.dp)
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
                                    CameraCapsuleStepper(
                                        label = "FOV",
                                        value = sel.cameraFov.coerceIn(0f, 100f),
                                        minVal = 0f,
                                        maxVal = 100f,
                                        step = 5f,
                                        centerZero = false,
                                        valueText = "${sel.cameraFov.coerceIn(0f, 100f).toInt()}%",
                                        onValueChange = { fov ->
                                            NativeEngine.setCameraFov(sel.id, fov.coerceIn(0f, 100f))
                                            viewportRef?.requestRender()
                                            refresh()
                                        },
                                        onCenterTap = {
                                            camNumericEditTarget = Triple(sel.id, false, sel.cameraFov.coerceIn(0f, 100f).toInt())
                                        }
                                    )
                                    CameraCapsuleStepper(
                                        label = "Zoom",
                                        value = sel.cameraZoom.coerceIn(-100f, 100f),
                                        minVal = -100f,
                                        maxVal = 100f,
                                        step = 5f,
                                        centerZero = true,
                                        valueText = run {
                                            val z = sel.cameraZoom.coerceIn(-100f, 100f).toInt()
                                            if (z > 0) "+$z" else "$z"
                                        },
                                        onValueChange = { z ->
                                            NativeEngine.setCameraZoom(sel.id, z.coerceIn(-100f, 100f))
                                            viewportRef?.requestRender()
                                            refresh()
                                        },
                                        onCenterTap = {
                                            camNumericEditTarget = Triple(sel.id, true, sel.cameraZoom.coerceIn(-100f, 100f).toInt())
                                        }
                                    )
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
                                    1 -> listOf(sel.ry, sel.rx, sel.rz) // Synced 1:1 with Red X-arc (rotateY), Green Y-arc (rotateX), Blue Z-arc (rotateZ)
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
                            val axisLabels = listOf("+X", "+Y", "+Z", "-X", "-Y", "-Z")
                            val projectedArrayTris = sel.tris.toLong() * arrayCount.toLong()
                            val projectedMirrorTris = sel.tris.toLong() * 2L
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 1. Mirror Modifier (6 Directions: +X/+Y/+Z & -X/-Y/-Z)
                                ModifierCard(ForgeIconType.MIRROR, "Mirror") {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        (0..2).forEach { idx ->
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
                                                Text(axisLabels[idx], color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        (3..5).forEach { idx ->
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
                                                Text(axisLabels[idx], color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                    if (projectedMirrorTris > 15000L) {
                                        Text(
                                            "Warning: ~${projectedMirrorTris} tris may lag or crash your phone!",
                                            color = Color(0xFFFFB020),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ForgeColors.OrangeSoft)
                                            .clickable {
                                                val ok = NativeEngine.applyMirrorModifier(mirrorAxis)
                                                viewportRef?.requestRender()
                                                refresh()
                                                val ax = axisLabels.getOrElse(mirrorAxis) { "+X" }
                                                if (ok) showToast("Mirror $ax applied") else showToast("Emergency 500k OOM guard reached!", true)
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Apply Mirror (${axisLabels.getOrElse(mirrorAxis) { "+X" }})", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }

                                // 2. Array Modifier (6 Directions + Unlimited Count + Lag/Crash Warning!)
                                ModifierCard(ForgeIconType.ARRAY, "Array") {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        (0..2).forEach { idx ->
                                            val active = arrayAxis == idx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (active) ForgeColors.BlenderOrange else Color(0xFF1B1D23))
                                                    .clickable { arrayAxis = idx }
                                                    .padding(vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(axisLabels[idx], color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        (3..5).forEach { idx ->
                                            val active = arrayAxis == idx
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(if (active) ForgeColors.BlenderOrange else Color(0xFF1B1D23))
                                                    .clickable { arrayAxis = idx }
                                                    .padding(vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(axisLabels[idx], color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Count: ×$arrayCount", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFF1B1D23))
                                                    .clickable { if (arrayCount > 2) arrayCount-- },
                                                contentAlignment = Alignment.Center
                                            ) { Text("-", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFF1B1D23))
                                                    .clickable { arrayCount++ },
                                                contentAlignment = Alignment.Center
                                            ) { Text("+", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                    LabeledSlider("Gap", arrayOffset, 0.2f..6.0f, String.format(Locale.US, "%.1fm", arrayOffset)) {
                                        arrayOffset = it
                                    }
                                    if (arrayCount > 8 || projectedArrayTris > 15000L) {
                                        Text(
                                            "Warning: ×$arrayCount (~$projectedArrayTris tris) — high count can lag or crash your phone!",
                                            color = Color(0xFFFFB020),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Medium
                                        )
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
                                                val ax = axisLabels.getOrElse(arrayAxis) { "+X" }
                                                if (ok) showToast("Array $ax ×$arrayCount applied") else showToast("Emergency 500k OOM guard reached!", true)
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Apply Array (${axisLabels.getOrElse(arrayAxis) { "+X" }})", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }

                                // 3. Solidify Modifier (Positive or Negative thickness)
                                ModifierCard(ForgeIconType.SOLIDIFY, "Solidify") {
                                    LabeledSlider("Thick", solidifyThickness, -1.0f..1.5f, String.format(Locale.US, "%.2fm", solidifyThickness)) {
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
                                                if (ok) showToast("Solidify shell applied") else showToast("Solidify failed", true)
                                            }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Apply Solidify", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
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
                                        Text("Decimate", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    // Phase 1.13.5: Redesigned 3-Tab Pro PBR Material Panel (Surface | Maps | Settings)
                    RightWindow.MATERIAL -> {
                        PanelHeader("Material") { rightWindow = RightWindow.NONE }
                        if (sel == null) {
                            Text("Select an object to edit its material.", color = ForgeColors.TextSecondary, fontSize = 11.sp)
                        } else {
                            val activeSlotIdx = sel.activeMaterialSlot
                            val mat = sel.activeMaterial
                            fun pushSlot(
                                r: Float = mat.r, g: Float = mat.g, b: Float = mat.b,
                                metal: Float = mat.metallic, rough: Float = mat.roughness,
                                emit: Float = mat.emission, op: Float = mat.opacity,
                                alphaMode: Int = mat.alphaMode, ds: Boolean = mat.doubleSided,
                                nStr: Float = mat.normalStrength,
                                uvSX: Float = mat.uvScaleX, uvSY: Float = mat.uvScaleY,
                                uvOX: Float = mat.uvOffsetX, uvOY: Float = mat.uvOffsetY
                            ) {
                                NativeEngine.setMaterialSlotParams(
                                    activeSlotIdx, r, g, b, metal, rough, emit, op,
                                    alphaMode, ds, nStr, uvSX, uvSY, uvOX, uvOY
                                )
                                viewportRef?.requestRender()
                                refresh()
                            }

                            // Compact 3-Tab Bar: Surface | Maps | Settings
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF17191E))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf("Surface", "Maps", "Settings").forEachIndexed { idx, lbl ->
                                    val active = materialTab == idx
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                            .clickable { materialTab = idx }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            lbl,
                                            color = if (active) Color.White else ForgeColors.TextSecondary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when (materialTab) {
                                    0 -> {
                                        // TAB 0: SURFACE — Material Slot Dropdown + Compact Rounded Color Dots (+ Add) + 4 Sliders + Flat/Wire
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF1A1C22))
                                                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                                .clickable { slotDropdownOpen = !slotDropdownOpen }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(mat.r, mat.g, mat.b))
                                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                )
                                                Text(
                                                    "Slot ${activeSlotIdx + 1}: ${mat.name}",
                                                    color = ForgeColors.TextPrimary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                if (slotDropdownOpen) "▲" else "▼",
                                                color = ForgeColors.TextSecondary,
                                                fontSize = 9.sp
                                            )
                                        }

                                        if (slotDropdownOpen) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF15171C))
                                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                                    .padding(4.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                val slots = if (sel.materials.isNotEmpty()) sel.materials else listOf(mat)
                                                slots.forEachIndexed { sIdx, sItem ->
                                                    val isCur = sIdx == activeSlotIdx
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(if (isCur) ForgeColors.OrangeSoft else Color.Transparent)
                                                            .clickable {
                                                                NativeEngine.selectMaterialSlot(sIdx)
                                                                slotDropdownOpen = false
                                                                viewportRef?.requestRender()
                                                                refresh()
                                                            }
                                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(10.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(sItem.r, sItem.g, sItem.b))
                                                        )
                                                        Text(
                                                            "Slot ${sIdx + 1}: ${sItem.name}",
                                                            color = if (isCur) ForgeColors.BlenderOrange else ForgeColors.TextPrimary,
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFF23252C))
                                                        .clickable {
                                                            val nextNum = (if (sel.materials.isNotEmpty()) sel.materials.size else 1) + 1
                                                            NativeEngine.addMaterialSlot("Material $nextNum")
                                                            slotDropdownOpen = false
                                                            viewportRef?.requestRender()
                                                            refresh()
                                                            showToast("Added Material Slot $nextNum")
                                                        }
                                                        .padding(vertical = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("+ Add Material Slot", color = ForgeColors.BlenderOrange, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }

                                        // Compact Horizontal Rounded Color Dots + "+" Custom Color Button
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text("Color", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                customPalette.forEach { col ->
                                                    val isMatch = abs(col.red - mat.r) < 0.05f && abs(col.green - mat.g) < 0.05f && abs(col.blue - mat.b) < 0.05f
                                                    Box(
                                                        modifier = Modifier
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(col)
                                                            .border(
                                                                if (isMatch) 2.dp else 1.dp,
                                                                if (isMatch) ForgeColors.BlenderOrange else Color.White.copy(alpha = 0.25f),
                                                                CircleShape
                                                            )
                                                            .clickable {
                                                                pushSlot(r = col.red, g = col.green, b = col.blue)
                                                            }
                                                    )
                                                }
                                                // "+" Add Custom Color Dot
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(if (showAddColorRow) ForgeColors.OrangeSoft else Color(0xFF23262E))
                                                        .border(1.dp, if (showAddColorRow) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, CircleShape)
                                                        .clickable {
                                                            customColorR = mat.r
                                                            customColorG = mat.g
                                                            customColorB = mat.b
                                                            showAddColorRow = !showAddColorRow
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("+", color = if (showAddColorRow) ForgeColors.BlenderOrange else ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }

                                            if (showAddColorRow) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF17191E))
                                                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                                        .padding(7.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(16.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color(customColorR, customColorG, customColorB))
                                                                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                                            )
                                                            Text("Custom Color", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(ForgeColors.BlenderOrange)
                                                                .clickable {
                                                                    val nc = Color(customColorR, customColorG, customColorB)
                                                                    if (customPalette.none { abs(it.red - nc.red) < 0.03f && abs(it.green - nc.green) < 0.03f && abs(it.blue - nc.blue) < 0.03f }) {
                                                                        customPalette.add(nc)
                                                                    }
                                                                    pushSlot(r = customColorR, g = customColorG, b = customColorB)
                                                                    showAddColorRow = false
                                                                    showToast("Custom color added!")
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                                        ) {
                                                            Text("Add", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                    LabeledSlider("R", customColorR, 0f..1f, "${(customColorR * 255).toInt()}") { v ->
                                                        customColorR = v; pushSlot(r = v, g = customColorG, b = customColorB)
                                                    }
                                                    LabeledSlider("G", customColorG, 0f..1f, "${(customColorG * 255).toInt()}") { v ->
                                                        customColorG = v; pushSlot(r = customColorR, g = v, b = customColorB)
                                                    }
                                                    LabeledSlider("B", customColorB, 0f..1f, "${(customColorB * 255).toInt()}") { v ->
                                                        customColorB = v; pushSlot(r = customColorR, g = customColorG, b = v)
                                                    }
                                                }
                                            }
                                        }

                                        // 4 Pro PBR Sliders
                                        LabeledSlider("Metallic", mat.metallic, 0.0f..1.0f, String.format(Locale.US, "%.2f", mat.metallic)) { v ->
                                            pushSlot(metal = v)
                                        }
                                        LabeledSlider("Roughness", mat.roughness, 0.05f..1.0f, String.format(Locale.US, "%.2f", mat.roughness)) { v ->
                                            pushSlot(rough = v)
                                        }
                                        LabeledSlider("Emission", mat.emission, 0.0f..2.0f, String.format(Locale.US, "%.2f", mat.emission)) { v ->
                                            pushSlot(emit = v)
                                        }
                                        LabeledSlider("Opacity", mat.opacity, 0.05f..1.0f, String.format(Locale.US, "%.2f", mat.opacity)) { v ->
                                            val autoMode = if (v < 0.99f && mat.alphaMode == 0) 2 else mat.alphaMode
                                            pushSlot(op = v, alphaMode = autoMode)
                                        }

                                        // Bottom Flat / Smooth & Wire Toggles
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
                                                    .background(if (showMaterialPresets) ForgeColors.OrangeSoft else Color(0xFF23252C))
                                                    .border(1.dp, if (showMaterialPresets) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                                    .clickable { showMaterialPresets = !showMaterialPresets }
                                                    .padding(vertical = 5.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                ForgeIcon(
                                                    ForgeIconType.TOOLS,
                                                    if (showMaterialPresets) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                                    12.dp
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    "Presets",
                                                    color = if (showMaterialPresets) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        if (showMaterialPresets) {
                                            val presets: List<Triple<String, Color, () -> Unit>> = listOf(
                                                Triple("Clay", Color(0xFFC27352), {
                                                    pushSlot(r = 0.76f, g = 0.45f, b = 0.32f, metal = 0.0f, rough = 0.82f, emit = 0.0f, op = 1.0f, alphaMode = 0, ds = false)
                                                }),
                                                Triple("Glass", Color(0xFF9ADDF5), {
                                                    pushSlot(r = 0.80f, g = 0.92f, b = 0.98f, metal = 0.15f, rough = 0.08f, emit = 0.0f, op = 0.30f, alphaMode = 2, ds = true)
                                                }),
                                                Triple("Gold", Color(0xFFF5C447), {
                                                    pushSlot(r = 0.96f, g = 0.77f, b = 0.28f, metal = 0.96f, rough = 0.22f, emit = 0.0f, op = 1.0f, alphaMode = 0, ds = false)
                                                }),
                                                Triple("Chrome", Color(0xFFE5EAF2), {
                                                    pushSlot(r = 0.90f, g = 0.92f, b = 0.95f, metal = 1.0f, rough = 0.08f, emit = 0.0f, op = 1.0f, alphaMode = 0, ds = false)
                                                }),
                                                Triple("Neon", Color(0xFF2EEBFF), {
                                                    pushSlot(r = 0.18f, g = 0.92f, b = 1.0f, metal = 0.05f, rough = 0.25f, emit = 1.65f, op = 1.0f, alphaMode = 0, ds = false)
                                                }),
                                                Triple("Reset", Color(0xFFB8BDC7), {
                                                    pushSlot(r = 0.72f, g = 0.74f, b = 0.78f, metal = 0.05f, rough = 0.45f, emit = 0.0f, op = 1.0f, alphaMode = 0, ds = false)
                                                })
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF17191E))
                                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                                    .padding(5.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                presets.chunked(3).forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        rowItems.forEach { (label, swatch, applyPreset) ->
                                                            Row(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .background(Color(0xFF23252C))
                                                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                                                                    .clickable { applyPreset() }
                                                                    .padding(horizontal = 4.dp, vertical = 5.dp),
                                                                horizontalArrangement = Arrangement.Center,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(7.dp)
                                                                        .clip(CircleShape)
                                                                        .background(swatch)
                                                                )
                                                                Spacer(Modifier.width(3.dp))
                                                                Text(
                                                                    label,
                                                                    color = ForgeColors.TextPrimary,
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    1 -> {
                                        // TAB 1: PBR TEXTURES — Universal 6 PBR Texture Slots + Inline Texture Edit (UV & Normal)
                                        val mapSpecs = listOf(
                                            Pair(0, "Base Color"),
                                            Pair(1, "Normal Map"),
                                            Pair(2, "Roughness"),
                                            Pair(3, "Metallic"),
                                            Pair(4, "AO Map"),
                                            Pair(5, "Emission")
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "PBR Textures (${mat.name})",
                                                    color = ForgeColors.TextSecondary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    "Tap + to add",
                                                    color = ForgeColors.BlenderOrange,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            mapSpecs.chunked(2).forEach { pairRow ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    pairRow.forEach { (mapType, mapLabel) ->
                                                        val hasMap = mat.hasMap(mapType)
                                                        val mapKey = "${sel.id}_${activeSlotIdx}_${mapType}"
                                                        val thumbBmp = pbrThumbnails[mapKey]
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(9.dp))
                                                                .background(Color(0xFF1A1C22))
                                                                .border(
                                                                    1.dp,
                                                                    if (hasMap) ForgeColors.BlenderOrange.copy(alpha = 0.75f) else ForgeColors.PanelBorder,
                                                                    RoundedCornerShape(9.dp)
                                                                )
                                                                .clickable {
                                                                    onRequestPickPbrMap(sel.id, activeSlotIdx, mapType)
                                                                }
                                                                .padding(6.dp)
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(44.dp)
                                                                        .clip(RoundedCornerShape(7.dp))
                                                                        .background(if (hasMap) Color(0xFF2A2E38) else Color(0xFF14161B))
                                                                        .border(1.dp, Color.White.copy(alpha = if (hasMap) 0.25f else 0.10f), RoundedCornerShape(7.dp)),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    if (hasMap && thumbBmp != null) {
                                                                        Image(
                                                                            bitmap = thumbBmp.asImageBitmap(),
                                                                            contentDescription = mapLabel,
                                                                            contentScale = ContentScale.Crop,
                                                                            modifier = Modifier.fillMaxSize()
                                                                        )
                                                                    } else if (hasMap) {
                                                                        Text("ON", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                    } else {
                                                                        Text("+", color = ForgeColors.TextSecondary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                                                    }
                                                                }
                                                                Text(
                                                                    mapLabel,
                                                                    color = if (hasMap) ForgeColors.TextPrimary else ForgeColors.TextSecondary,
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                            if (hasMap) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .align(Alignment.TopEnd)
                                                                        .size(16.dp)
                                                                        .clip(CircleShape)
                                                                        .background(Color(0xCC14161B))
                                                                        .clickable {
                                                                            NativeEngine.clearMaterialSlotTexture(activeSlotIdx, mapType)
                                                                            onClearPbrMapThumb(mapKey)
                                                                            viewportRef?.requestRender()
                                                                            refresh()
                                                                            showToast("$mapLabel cleared")
                                                                        },
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    Text("×", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            // Inline Texture Edit (UV Tiling, Offset & Normal Strength)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF17191E))
                                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                                    .padding(7.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Texture Edit (UV)", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        "Reset",
                                                        color = ForgeColors.BlenderOrange,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.clickable {
                                                            pushSlot(nStr = 1f, uvSX = 1f, uvSY = 1f, uvOX = 0f, uvOY = 0f)
                                                            showToast("UV & Normal reset")
                                                        }
                                                    )
                                                }
                                                LabeledSlider("Tile X", mat.uvScaleX, 0.2f..8.0f, String.format(Locale.US, "%.1fx", mat.uvScaleX)) { v ->
                                                    pushSlot(uvSX = v)
                                                }
                                                LabeledSlider("Tile Y", mat.uvScaleY, 0.2f..8.0f, String.format(Locale.US, "%.1fx", mat.uvScaleY)) { v ->
                                                    pushSlot(uvSY = v)
                                                }
                                                LabeledSlider("Offset X", mat.uvOffsetX, -1.0f..1.0f, String.format(Locale.US, "%.2f", mat.uvOffsetX)) { v ->
                                                    pushSlot(uvOX = v)
                                                }
                                                LabeledSlider("Offset Y", mat.uvOffsetY, -1.0f..1.0f, String.format(Locale.US, "%.2f", mat.uvOffsetY)) { v ->
                                                    pushSlot(uvOY = v)
                                                }
                                                LabeledSlider("Normal Depth", mat.normalStrength, 0.0f..2.5f, String.format(Locale.US, "%.2f", mat.normalStrength)) { v ->
                                                    pushSlot(nStr = v)
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        // TAB 2: SETTINGS — Alpha Mode (Opaque|Mask|Blend), Double-Sided, Normal Strength, UV Tiling & Offset
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Alpha Mode", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF17191E))
                                                    .padding(2.dp),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                listOf("Opaque", "Mask", "Blend").forEachIndexed { modeIdx, modeLbl ->
                                                    val active = mat.alphaMode == modeIdx
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(if (active) ForgeColors.BlenderOrange else Color.Transparent)
                                                            .clickable {
                                                                val newOp = if (modeIdx == 2 && mat.opacity > 0.95f) 0.45f else if (modeIdx == 0) 1.0f else mat.opacity
                                                                pushSlot(alphaMode = modeIdx, op = newOp)
                                                            }
                                                            .padding(vertical = 4.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            modeLbl,
                                                            color = if (active) Color.White else ForgeColors.TextSecondary,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Double-Sided Toggle Row
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { pushSlot(ds = !mat.doubleSided) }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Double-Sided", color = ForgeColors.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                            Box(
                                                modifier = Modifier
                                                    .width(34.dp)
                                                    .height(18.dp)
                                                    .clip(CircleShape)
                                                    .background(if (mat.doubleSided) ForgeColors.BlenderOrange else Color(0xFF2B2F3A))
                                                    .padding(2.dp),
                                                contentAlignment = if (mat.doubleSided) Alignment.CenterEnd else Alignment.CenterStart
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White)
                                                )
                                            }
                                        }

                                        // Normal Strength Slider
                                        LabeledSlider(
                                            "Normal Strength",
                                            mat.normalStrength,
                                            0.0f..2.0f,
                                            String.format(Locale.US, "%.2f", mat.normalStrength)
                                        ) { v ->
                                            pushSlot(nStr = v)
                                        }

                                        // UV Tiling (X / Y)
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("UV Tiling", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                listOf(Pair("X", mat.uvScaleX), Pair("Y", mat.uvScaleY)).forEachIndexed { i, (ax, curV) ->
                                                    Row(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(7.dp))
                                                            .background(Color(0xFF1A1C22))
                                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                                            .padding(horizontal = 5.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(ax, color = ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                        Text(
                                                            "−",
                                                            color = ForgeColors.TextSecondary,
                                                            fontSize = 11.sp,
                                                            modifier = Modifier.clickable {
                                                                val nv = (curV - 0.5f).coerceAtLeast(0.5f)
                                                                if (i == 0) pushSlot(uvSX = nv) else pushSlot(uvSY = nv)
                                                            }.padding(horizontal = 3.dp)
                                                        )
                                                        Text(String.format(Locale.US, "%.1f", curV), color = ForgeColors.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                                        Text(
                                                            "+",
                                                            color = ForgeColors.BlenderOrange,
                                                            fontSize = 11.sp,
                                                            modifier = Modifier.clickable {
                                                                val nv = (curV + 0.5f).coerceAtMost(16.0f)
                                                                if (i == 0) pushSlot(uvSX = nv) else pushSlot(uvSY = nv)
                                                            }.padding(horizontal = 3.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // UV Offset (X / Y)
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("UV Offset", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                listOf(Pair("X", mat.uvOffsetX), Pair("Y", mat.uvOffsetY)).forEachIndexed { i, (ax, curV) ->
                                                    Row(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(7.dp))
                                                            .background(Color(0xFF1A1C22))
                                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                                            .padding(horizontal = 5.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(ax, color = ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                        Text(
                                                            "−",
                                                            color = ForgeColors.TextSecondary,
                                                            fontSize = 11.sp,
                                                            modifier = Modifier.clickable {
                                                                val nv = (curV - 0.1f).coerceIn(-5.0f, 5.0f)
                                                                if (i == 0) pushSlot(uvOX = nv) else pushSlot(uvOY = nv)
                                                            }.padding(horizontal = 3.dp)
                                                        )
                                                        Text(String.format(Locale.US, "%.1f", curV), color = ForgeColors.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                                        Text(
                                                            "+",
                                                            color = ForgeColors.BlenderOrange,
                                                            fontSize = 11.sp,
                                                            modifier = Modifier.clickable {
                                                                val nv = (curV + 0.1f).coerceIn(-5.0f, 5.0f)
                                                                if (i == 0) pushSlot(uvOX = nv) else pushSlot(uvOY = nv)
                                                            }.padding(horizontal = 3.dp)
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
                        val validCheckedIds = joinIds.filter { id -> snapshot.objects.any { it.id == id } }
                        PanelHeader("Scene Outliner (${snapshot.objects.size})") { rightWindow = RightWindow.NONE }

                        // Multi-Select Header Strip: [X Selected] ... [All] [Clear]
                        if (snapshot.objects.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (validCheckedIds.isNotEmpty()) ForgeColors.BlenderOrange else Color(0xFF23252C))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        if (validCheckedIds.isNotEmpty()) "${validCheckedIds.size} Selected" else "Multi-Select",
                                        color = if (validCheckedIds.isNotEmpty()) Color.White else ForgeColors.TextSecondary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF23252C))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                                            .clickable {
                                                joinIds = snapshot.objects.map { it.id }.toSet()
                                            }
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text("All", color = ForgeColors.TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF23252C))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                                            .clickable {
                                                joinIds = emptySet()
                                                NativeEngine.selectObjectById(-1)
                                                viewportRef?.requestRender()
                                                refresh()
                                            }
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text("Clear", color = ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(snapshot.objects, key = { it.id }) { obj ->
                                val isSel = obj.id == snapshot.selectedId
                                val isChecked = joinIds.contains(obj.id)
                                val isHighlighted = isSel || isChecked
                                val typeIcon = when (obj.type) {
                                    1 -> ForgeIconType.SCENE_CAMERA
                                    2 -> ForgeIconType.SCENE_LIGHT
                                    3 -> ForgeIconType.IMAGE_REF
                                    4 -> ForgeIconType.GRAPH_SHEET
                                    else -> ForgeIconType.OBJECT_PROPS
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isHighlighted) ForgeColors.OrangeSoft else Color(0xFF21232A))
                                        .border(1.dp, if (isHighlighted) ForgeColors.BlenderOrange else Color.Transparent, RoundedCornerShape(8.dp))
                                        .clickable {
                                            // Re-tap active selected row to unselect; otherwise select it!
                                            NativeEngine.selectObjectById(if (isSel) -1 else obj.id)
                                            viewportRef?.requestRender()
                                            refresh()
                                        }
                                        .padding(horizontal = 7.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isChecked) ForgeColors.BlenderOrange else Color(0xFF2B2E38))
                                            .border(1.dp, if (isChecked) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(4.dp))
                                            .clickable {
                                                joinIds = if (isChecked) joinIds - obj.id else joinIds + obj.id
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isChecked) ForgeIcon(ForgeIconType.CHECK, Color.White, 10.dp)
                                    }
                                    ForgeIcon(typeIcon, if (isHighlighted) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 13.dp)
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
                                            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Normal,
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

                        // 1-Tap Join Selected Meshes Bar (when 2+ meshes are multi-selected)
                        val validJoinMeshIds = validCheckedIds.filter { id -> snapshot.objects.any { it.id == id && it.type == 0 } }
                        if (validJoinMeshIds.size >= 2) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .forgePressable(active = true, corner = 8.dp) {
                                        val ok = NativeEngine.joinObjects(validJoinMeshIds.toIntArray())
                                        joinIds = emptySet()
                                        viewportRef?.requestRender()
                                        refresh()
                                        showToast(if (ok) "Objects joined into 1 mesh!" else "Join exceeded 12k tris limit", !ok)
                                    }
                                    .padding(vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ForgeIcon(ForgeIconType.JOIN_COMBINE, ForgeColors.BlenderOrange, 13.dp)
                                Spacer(Modifier.width(5.dp))
                                Text("Join (${validJoinMeshIds.size} Meshes)", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Multi-Select & Single Outliner Action Bar: Duplicate | Hide | Delete
                        val actionTargetIds = if (validCheckedIds.isNotEmpty()) validCheckedIds else listOfNotNull(sel?.id)
                        if (actionTargetIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF23252C))
                                        .clickable {
                                            actionTargetIds.forEach { tid ->
                                                NativeEngine.selectObjectById(tid)
                                                NativeEngine.duplicateSelected()
                                            }
                                            joinIds = emptySet()
                                            viewportRef?.requestRender()
                                            refresh()
                                            showToast(if (actionTargetIds.size > 1) "${actionTargetIds.size} objects duplicated" else "Object duplicated")
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForgeIcon(ForgeIconType.DUPLICATE, ForgeColors.TextPrimary, 11.dp)
                                    Spacer(Modifier.width(3.dp))
                                    Text("Duplicate", color = ForgeColors.TextPrimary, fontSize = 9.sp, maxLines = 1)
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF23252C))
                                        .clickable {
                                            actionTargetIds.forEach { tid ->
                                                NativeEngine.toggleObjectVisibility(tid)
                                            }
                                            viewportRef?.requestRender()
                                            refresh()
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForgeIcon(ForgeIconType.EYE, ForgeColors.TextPrimary, 11.dp)
                                    Spacer(Modifier.width(3.dp))
                                    Text("Hide", color = ForgeColors.TextPrimary, fontSize = 9.sp, maxLines = 1)
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF332024))
                                        .clickable {
                                            actionTargetIds.forEach { tid ->
                                                NativeEngine.selectObjectById(tid)
                                                ForgeSoundEngine.play(UiSfx.DELETE)
                                                NativeEngine.deleteSelected()
                                            }
                                            joinIds = emptySet()
                                            viewportRef?.requestRender()
                                            refresh()
                                            showToast(if (actionTargetIds.size > 1) "${actionTargetIds.size} objects deleted" else "Object deleted")
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ForgeIcon(ForgeIconType.TRASH, ForgeColors.AxisRed, 11.dp)
                                    Spacer(Modifier.width(3.dp))
                                    Text("Delete", color = ForgeColors.AxisRed, fontSize = 9.sp, maxLines = 1)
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
                    4 to ForgeIconType.SOLID_QUAD_WIRE,
                    5 to ForgeIconType.SOLID_TRI_WIRE,
                    1 to ForgeIconType.SOLID,
                    2 to ForgeIconType.SHADED,
                    3 to ForgeIconType.MATCAP
                ).forEach { (id, ico) ->
                    val active = shadingMode == id
                    Box(
                        modifier = Modifier
                            .size(28.dp)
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

        // 7B. Custom Aspect Ratio Dialog (Strict Natural Numbers Only: >= 1, No Decimals)
        if (showCustomRatioDialog) {
            CustomRatioNaturalDialog(
                initialW = cameraCustomW,
                initialH = cameraCustomH,
                onDismiss = { showCustomRatioDialog = false },
                onApply = { wVal, hVal ->
                    cameraCustomW = wVal
                    cameraCustomH = hVal
                    cameraAspectIdx = 4
                    showCustomRatioDialog = false
                }
            )
        }

        // 7C. Manual Numeric Input Dialog for Camera FOV (0..100) or Zoom (-100..+100)
        camNumericEditTarget?.let { (camId, isZoom, initialVal) ->
            CameraManualNumericDialog(
                title = if (isZoom) "Camera Zoom (-100 to +100)" else "Camera FOV (0 to 100%)",
                initialValue = initialVal,
                minVal = if (isZoom) -100 else 0,
                maxVal = 100,
                allowNegative = isZoom,
                onDismiss = { camNumericEditTarget = null },
                onApply = { entered ->
                    if (isZoom) {
                        NativeEngine.setCameraZoom(camId, entered.toFloat())
                    } else {
                        NativeEngine.setCameraFov(camId, entered.toFloat())
                    }
                    refresh()
                    viewportRef?.requestRender()
                    camNumericEditTarget = null
                }
            )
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

            if (sel != null && snapshot.activeAxis in 0..2 && snapshot.dragLabel.isEmpty()) {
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
            }
        }

        // 9. Bottom-Right Live Viewport Telemetry (hidden inside Clean Camera View)
        if (!inCameraView) {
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
        }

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
                            onExportObj = { upAxis ->
                                activePopup = ActivePopup.NONE
                                onRequestExportObj(upAxis)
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
        1 -> when (axis) { 0 -> ry = value; 1 -> rx = value; else -> rz = value }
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
    onExportObj: (Int) -> Unit,
    onRenderPng: () -> Unit
) {
    var nameText by remember(projectName) { mutableStateOf(projectName) }
    var exportUpAxis by remember { mutableStateOf(2) } // 0=X-Up, 1=Y-Up (Godot/Unity), 2=Z-Up (Blender/Forge3D default)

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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Up Axis:", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            listOf(
                0 to "X-Up",
                1 to "Y-Up (Godot)",
                2 to "Z-Up (Blender)"
            ).forEach { (axId, lbl) ->
                val active = exportUpAxis == axId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) ForgeColors.BlenderOrange else Color(0xFF1B1D23))
                        .clickable { exportUpAxis = axId }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, color = if (active) Color.White else ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        SettingsActionRow(ForgeIconType.EXPORT, "Export 3D Model (.OBJ)", ForgeColors.TextPrimary) { onExportObj(exportUpAxis) }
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
                Text("${cam.cameraFov.toInt()}%", color = ForgeColors.TextSecondary, fontSize = 11.sp)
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
                "Mobile 3D Studio · Phase 1.13.4",
                color = ForgeColors.BlenderOrange,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Phase 1.13.2: Blender-Style Interactive 6-Axis (±X, ±Y, ±Z) 3D Navigation Gizmo.
 * Syncs live with C++ Z-Up camera (camYaw, camPitch), sorts axes back-to-front by depth,
 * supports tap-to-snap (±X/±Y/±Z) and drag-to-orbit directly on the gizmo.
 */
private data class NavAxisItem(
    val label: String,
    val preset: Int,
    val positive: Boolean,
    val color: Color,
    val sx: Float,
    val sy: Float,
    val depth: Float
)

@Composable
private fun BlenderNavGizmo3D(
    camYawDeg: Float,
    camPitchDeg: Float,
    onSnapAxisPreset: (Int) -> Unit,
    onOrbitDrag: (Float, Float) -> Unit
) {
    val sizeDp = 68.dp
    val centerDp = 34f
    val armRadiusDp = 21f

    // Exact match to Engine.cpp Z-Up getCameraPosition() + Mat4::lookAt()
    val ry = Math.toRadians(camYawDeg.toDouble()).toFloat()
    val rp = Math.toRadians(camPitchDeg.toDouble()).toFloat()
    val ex = cos(rp) * cos(ry)
    val ey = cos(rp) * sin(ry)
    val ez = sin(rp)
    val fx = -ex; val fy = -ey; val fz = -ez

    val upX: Float; val upY: Float; val upZ: Float
    if (abs(camPitchDeg) > 87.5f) {
        upX = -cos(ry); upY = -sin(ry); upZ = 0f
    } else {
        upX = 0f; upY = 0f; upZ = 1f
    }
    // right = normalize(cross(f, up))
    val rxRaw = fy * upZ - fz * upY
    val ryRaw = fz * upX - fx * upZ
    val rzRaw = fx * upY - fy * upX
    val rLen = sqrt(rxRaw * rxRaw + ryRaw * ryRaw + rzRaw * rzRaw).coerceAtLeast(1e-5f)
    val rX = rxRaw / rLen; val rY = ryRaw / rLen; val rZ = rzRaw / rLen
    // trueUp = cross(right, f)
    val uX = rY * fz - rZ * fy
    val uY = rZ * fx - rX * fz
    val uZ = rX * fy - rY * fx

    fun projectAxis(vx: Float, vy: Float, vz: Float, label: String, preset: Int, positive: Boolean, color: Color): NavAxisItem {
        val sx = vx * rX + vy * rY + vz * rZ
        val sy = vx * uX + vy * uY + vz * uZ
        val depth = vx * ex + vy * ey + vz * ez
        return NavAxisItem(label, preset, positive, color, sx, sy, depth)
    }

    // Presets match Engine.cpp setCameraPreset(1..6): 1=+Z Top, 2=+X Right, 3=-Y Front, 4=-Z Bottom, 5=-X Left, 6=+Y Back
    val axesSorted = listOf(
        projectAxis(1f, 0f, 0f, "X", 2, true, ForgeColors.AxisRed),
        projectAxis(-1f, 0f, 0f, "-X", 5, false, ForgeColors.AxisRed),
        projectAxis(0f, 1f, 0f, "Y", 6, true, ForgeColors.AxisGreen),
        projectAxis(0f, -1f, 0f, "-Y", 3, false, ForgeColors.AxisGreen),
        projectAxis(0f, 0f, 1f, "Z", 1, true, ForgeColors.AxisBlue),
        projectAxis(0f, 0f, -1f, "-Z", 4, false, ForgeColors.AxisBlue)
    ).sortedBy { it.depth }

    val latestAxes by rememberUpdatedState(axesSorted)
    val latestOnSnap by rememberUpdatedState(onSnapAxisPreset)
    val latestOnOrbit by rememberUpdatedState(onOrbitDrag)
    var isInteracting by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(if (isInteracting) Color(0x6E1E212B) else Color(0x3A15171E))
            .border(0.75.dp, if (isInteracting) Color(0x44FFFFFF) else Color(0x22FFFFFF), CircleShape)
            .pointerInput(Unit) {
                // Strictly isolated gesture: only activates when touch STARTS inside the gizmo!
                // Random swipes passing over from the main viewport never trigger fast orbit.
                val touchSlopPx = 6.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isInteracting = true
                    var totalDrag = 0f
                    var isDragging = false
                    var lastPos = down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val delta = change.positionChange()
                            if (delta != Offset.Zero) {
                                totalDrag += hypot(delta.x, delta.y)
                                lastPos = change.position
                                if (totalDrag >= touchSlopPx) {
                                    isDragging = true
                                }
                                if (isDragging) {
                                    change.consume()
                                    // Fast, smooth ~3.5x Blender-style 360-degree orbit on gizmo drag
                                    latestOnOrbit(delta.x * 3.5f, delta.y * 3.5f)
                                }
                            }
                        }
                        if (!isDragging) {
                            val cxPx = size.width * 0.5f
                            val cyPx = size.height * 0.5f
                            val armPx = size.width * (armRadiusDp / 68f)
                            val hitRadiusPx = size.width * 0.21f
                            var best: NavAxisItem? = null
                            var bestDist = hitRadiusPx
                            for (ax in latestAxes.asReversed()) {
                                val px = cxPx + ax.sx * armPx
                                val py = cyPx - ax.sy * armPx
                                val d = hypot(lastPos.x - px, lastPos.y - py)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = ax
                                }
                            }
                            if (best != null) {
                                latestOnSnap(best.preset)
                            }
                        }
                    } finally {
                        isInteracting = false
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val arm = size.width * (armRadiusDp / 68f)
            val posR = size.width * 0.130f
            val negR = size.width * 0.112f
            val rodW = 2.1.dp.toPx()

            axesSorted.forEach { ax ->
                val endX = cx + ax.sx * arm
                val endY = cy - ax.sy * arm
                val fade = (0.48f + 0.52f * ((ax.depth + 1f) * 0.5f)).coerceIn(0.38f, 1f)
                val negFront = !ax.positive && ax.depth > 0.85f

                // Connecting rod for both positive and negative axes (matches Blender)
                drawLine(
                    color = ax.color.copy(alpha = (if (ax.positive || negFront) 0.90f else 0.62f) * fade),
                    start = Offset(cx, cy),
                    end = Offset(endX, endY),
                    strokeWidth = rodW,
                    cap = StrokeCap.Round
                )

                if (ax.positive) {
                    drawCircle(
                        color = ax.color.copy(alpha = fade),
                        radius = posR,
                        center = Offset(endX, endY)
                    )
                } else if (negFront) {
                    // Front-facing negative axis (-X / -Y / -Z): solid bright fill + crisp white rim (Blender exact)
                    drawCircle(
                        color = ax.color,
                        radius = posR,
                        center = Offset(endX, endY)
                    )
                    drawCircle(
                        color = Color(0xEEFFFFFF),
                        radius = posR,
                        center = Offset(endX, endY),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                } else {
                    // Recessed negative axis: dark translucent fill + colored ring
                    drawCircle(
                        color = ax.color.copy(alpha = 0.28f * fade),
                        radius = negR,
                        center = Offset(endX, endY)
                    )
                    drawCircle(
                        color = ax.color.copy(alpha = 0.88f * fade),
                        radius = negR,
                        center = Offset(endX, endY),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }
        }

        // Crisp labels: positive axes (unless hidden directly behind front axis) + front-facing negative axes (-X/-Y/-Z)
        axesSorted.forEach { ax ->
            val showLabel = if (ax.positive) ax.depth >= -0.85f else ax.depth > 0.85f
            if (showLabel) {
                val xDp = (centerDp + ax.sx * armRadiusDp - 10f).dp
                val yDp = (centerDp - ax.sy * armRadiusDp - 8f).dp
                Box(
                    modifier = Modifier
                        .offset(x = xDp, y = yDp)
                        .size(width = 20.dp, height = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ax.label,
                        color = Color(0xFF14161A),
                        fontSize = if (ax.positive) 9.sp else 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}


@Composable
private fun CameraCapsuleStepper(
    label: String,
    value: Float,
    minVal: Float,
    maxVal: Float,
    step: Float,
    centerZero: Boolean,
    valueText: String,
    onValueChange: (Float) -> Unit,
    onCenterTap: () -> Unit
) {
    val currentVal by rememberUpdatedState(value)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = ForgeColors.TextPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF23252C))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAP)
                        onValueChange((currentVal - step).coerceIn(minVal, maxVal))
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("−", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A1C22))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                    .pointerInput(minVal, maxVal) {
                        detectTapGestures(onTap = { onCenterTap() })
                    }
                    .pointerInput(minVal, maxVal) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val delta = (dragAmount / widthPx) * (maxVal - minVal)
                            onValueChange((currentVal + delta).coerceIn(minVal, maxVal))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (centerZero) {
                        val half = w / 2f
                        val norm = (value / maxVal).coerceIn(-1f, 1f)
                        if (norm > 0f) {
                            drawRect(
                                color = Color(0xCCFF8C2E),
                                topLeft = Offset(half, 0f),
                                size = Size(half * norm, h)
                            )
                        } else if (norm < 0f) {
                            val fw = half * (-norm)
                            drawRect(
                                color = Color(0xCCFF8C2E),
                                topLeft = Offset(half - fw, 0f),
                                size = Size(fw, h)
                            )
                        }
                        drawLine(
                            color = Color(0xCCFFFFFF),
                            start = Offset(half, 2.dp.toPx()),
                            end = Offset(half, h - 2.dp.toPx()),
                            strokeWidth = 1.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    } else {
                        val frac = ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f)
                        drawRect(
                            color = Color(0xCCFF8C2E),
                            topLeft = Offset(0f, 0f),
                            size = Size(w * frac, h)
                        )
                    }
                }
                Text(
                    text = valueText,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF23252C))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAP)
                        onValueChange((currentVal + step).coerceIn(minVal, maxVal))
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CustomRatioNaturalDialog(
    initialW: Int,
    initialH: Int,
    onDismiss: () -> Unit,
    onApply: (Int, Int) -> Unit
) {
    var wText by remember { mutableStateOf(initialW.toString()) }
    var hText by remember { mutableStateOf(initialH.toString()) }
    val parsedW = wText.toIntOrNull()
    val parsedH = hText.toIntOrNull()
    val valid = parsedW != null && parsedH != null && parsedW >= 1 && parsedH >= 1

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(270.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Custom Aspect Ratio", color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                "Enter natural numbers only (no decimals, e.g. 21 : 9)",
                color = ForgeColors.TextSecondary,
                fontSize = 10.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF1A1C22))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    BasicTextField(
                        value = wText,
                        onValueChange = { s -> wText = s.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(":", color = ForgeColors.BlenderOrange, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF1A1C22))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    BasicTextField(
                        value = hText,
                        onValueChange = { s -> hText = s.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF23252C))
                        .clickable { onDismiss() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (valid) ForgeColors.BlenderOrange else Color(0xFF3A3D45))
                        .clickable(enabled = valid) {
                            if (parsedW != null && parsedH != null) onApply(parsedW, parsedH)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Apply", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CameraManualNumericDialog(
    title: String,
    initialValue: Int,
    minVal: Int,
    maxVal: Int,
    allowNegative: Boolean,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    var text by remember { mutableStateOf(initialValue.toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in minVal..maxVal

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(250.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ForgeColors.PanelDark)
                .border(1.dp, ForgeColors.BlenderOrange, RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF1A1C22))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(9.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { raw ->
                        val cleaned = buildString {
                            raw.forEachIndexed { idx, ch ->
                                if (ch.isDigit()) append(ch)
                                else if (allowNegative && ch == '-' && idx == 0 && isEmpty()) append(ch)
                            }
                        }.take(4)
                        text = cleaned
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF23252C))
                        .clickable { onDismiss() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (valid) ForgeColors.BlenderOrange else Color(0xFF3A3D45))
                        .clickable(enabled = valid) {
                            if (parsed != null) onApply(parsed.coerceIn(minVal, maxVal))
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Set", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
