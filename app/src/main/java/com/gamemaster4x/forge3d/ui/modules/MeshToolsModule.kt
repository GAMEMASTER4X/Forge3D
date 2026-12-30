package com.gamemaster4x.forge3d.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamemaster4x.forge3d.NativeEngine
import com.gamemaster4x.forge3d.SceneObjectInfo
import com.gamemaster4x.forge3d.audio.ForgeSoundEngine
import com.gamemaster4x.forge3d.audio.UiSfx
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import kotlin.math.roundToInt

private val HoloCyan = Color(0xFF28D8FF)

private data class MeshOpItem(
    val label: String,
    val icon: ForgeIconType,
    val action: () -> Unit
)

/**
 * Modular Mesh Tools Panel (Wrench Icon — Phase 1.13.6 Part 4).
 * Features Forge3D Signature Hologram Smart Mirror (±X/±Y/±Z, Laser Seam, Cyan Hologram,
 * Pivot Offset Drag, Bisect Clip & Weld Seam) + Real C++17 Topology Operations & Generators.
 */
@Composable
fun MeshToolsModulePanel(
    sel: SceneObjectInfo?,
    onRenderAndRefresh: () -> Unit,
    onShowToast: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    // Smart Hologram Mirror state
    var mirrorSignedAxis by remember { mutableIntStateOf(0) } // 0=+X, 1=-X, 2=+Y, 3=-Y, 4=+Z, 5=-Z
    var mirrorSelectionOnly by remember { mutableStateOf(false) }
    var mirrorDragPivot by remember { mutableStateOf(false) }
    var mirrorPivotOffset by remember { mutableFloatStateOf(0f) }
    var mirrorWeldSeam by remember { mutableStateOf(true) }
    var mirrorBisect by remember { mutableStateOf(true) }

    // Generator states
    var arrayAxis by remember { mutableIntStateOf(0) }
    var arrayCount by remember { mutableIntStateOf(3) }
    var arrayOffset by remember { mutableFloatStateOf(1.4f) }
    var solidifyThickness by remember { mutableFloatStateOf(0.14f) }
    var expandedTool by remember { mutableStateOf<String?>("mirror") }

    val isMesh = sel != null && sel.type == 0
    val mirrorPreviewActive = isMesh && expandedTool == "mirror"

    // Sync live Cyan Hologram preview to OpenGL ES 3.0 engine
    LaunchedEffect(
        mirrorPreviewActive,
        mirrorSignedAxis,
        mirrorPivotOffset,
        mirrorWeldSeam,
        mirrorSelectionOnly,
        sel?.id
    ) {
        NativeEngine.setMirrorPreview(
            enabled = mirrorPreviewActive,
            signedAxis = mirrorSignedAxis,
            pivotOffset = if (mirrorDragPivot) mirrorPivotOffset else 0f,
            weldSeam = mirrorWeldSeam,
            selectionOnly = mirrorSelectionOnly
        )
        onRenderAndRefresh()
    }

    // Always clear hologram preview cleanly when leaving Mesh Tools panel
    DisposableEffect(Unit) {
        onDispose {
            NativeEngine.setMirrorPreview(false, 0, 0f, true, false)
            onRenderAndRefresh()
        }
    }

    // Header
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ForgeIcon(ForgeIconType.WRENCH, ForgeColors.BlenderOrange, 14.dp)
            Text(
                "Mesh Tools",
                color = ForgeColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF20242E))
                .clickable {
                    ForgeSoundEngine.play(UiSfx.CLOSE)
                    NativeEngine.setMirrorPreview(false, 0, 0f, true, false)
                    onClose()
                },
            contentAlignment = Alignment.Center
        ) {
            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 11.dp)
        }
    }

    if (!isMesh) {
        Text(
            "Select a 3D mesh to use Smart Mirror, Topology & Generators.",
            color = ForgeColors.TextSecondary,
            fontSize = 10.5.sp
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. SIGNATURE SMART HOLOGRAM MIRROR CARD
        ExpandableToolCard(
            title = "Smart Mirror",
            subtitle = if (mirrorPreviewActive) "Live Cyan Hologram" else "±X/±Y/±Z · Weld",
            icon = ForgeIconType.MIRROR,
            expanded = expandedTool == "mirror",
            accentBorder = mirrorPreviewActive,
            onToggle = {
                ForgeSoundEngine.play(UiSfx.TAB)
                expandedTool = if (expandedTool == "mirror") null else "mirror"
            }
        ) {
            // Scope: Object | Selection
            Text("Scope", color = ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(false to "Object", true to "Selection").forEach { (selOnly, lbl) ->
                    val active = mirrorSelectionOnly == selOnly
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) ForgeColors.OrangeSoft else Color(0xFF141820))
                            .border(
                                1.dp,
                                if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAB)
                                mirrorSelectionOnly = selOnly
                            }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            lbl,
                            color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // 6 Signed Axes (+X, -X, +Y, -Y, +Z, -Z)
            Text("Axis", color = ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf("+X", "-X", "+Y", "-Y", "+Z", "-Z").forEachIndexed { idx, lbl ->
                    val active = mirrorSignedAxis == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) ForgeColors.BlenderOrange else Color(0xFF141820))
                            .border(
                                1.dp,
                                if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAB)
                                mirrorSignedAxis = idx
                            }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            lbl,
                            color = if (active) Color(0xFF111318) else ForgeColors.TextPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Pivot: Center | Drag
            Text("Pivot", color = ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(false to "Center", true to "Drag Seam").forEach { (isDrag, lbl) ->
                    val active = mirrorDragPivot == isDrag
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) ForgeColors.OrangeSoft else Color(0xFF141820))
                            .border(
                                1.dp,
                                if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAB)
                                mirrorDragPivot = isDrag
                                if (!isDrag) mirrorPivotOffset = 0f
                            }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            lbl,
                            color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            if (mirrorDragPivot) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Seam Offset", color = HoloCyan, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        String.format("%.2fm", mirrorPivotOffset),
                        color = ForgeColors.TextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = mirrorPivotOffset,
                    onValueChange = { mirrorPivotOffset = it },
                    valueRange = -2.0f..2.0f,
                    modifier = Modifier.height(22.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = ForgeColors.BlenderOrange,
                        activeTrackColor = HoloCyan,
                        inactiveTrackColor = Color(0xFF282D38)
                    )
                )
            }

            // Bisect + Weld Seam Toggles
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                MiniToggleChip(
                    label = "Bisect Clip",
                    checked = mirrorBisect,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        ForgeSoundEngine.play(UiSfx.TAP)
                        mirrorBisect = !mirrorBisect
                    }
                )
                MiniToggleChip(
                    label = "Weld Seam",
                    checked = mirrorWeldSeam,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        ForgeSoundEngine.play(UiSfx.TAP)
                        mirrorWeldSeam = !mirrorWeldSeam
                    }
                )
            }

            // Apply Smart Mirror
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(ForgeColors.BlenderOrange)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        val offset = if (mirrorDragPivot) mirrorPivotOffset else 0f
                        val ok = NativeEngine.applySmartMirror(mirrorSignedAxis, offset, mirrorWeldSeam, mirrorBisect)
                        onRenderAndRefresh()
                        if (ok) {
                            expandedTool = null
                            onShowToast("Smart Mirror applied", false)
                        } else {
                            onShowToast("Mirror failed or mesh locked", true)
                        }
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Mirror", color = Color(0xFF111318), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 2. TOPOLOGY & MESH OPERATIONS (REAL C++17!)
        Text(
            "TOPOLOGY (C++17)",
            color = ForgeColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        val meshOps = listOf(
            MeshOpItem("Inset", ForgeIconType.INSET) {
                val ok = NativeEngine.applyInsetFaces(0.22f)
                onRenderAndRefresh()
                onShowToast(if (ok) "Inset applied" else "Mesh locked or too dense", !ok)
            },
            MeshOpItem("Subdivide", ForgeIconType.SUBDIVIDE) {
                val ok = NativeEngine.applySubdivideMesh()
                onRenderAndRefresh()
                onShowToast(if (ok) "Subdivided (1→4 tris)" else "Max triangle budget reached", !ok)
            },
            MeshOpItem("Bridge", ForgeIconType.BRIDGE) {
                val ok = NativeEngine.applyBridgeMesh()
                onRenderAndRefresh()
                onShowToast(if (ok) "Boundary seams bridged" else "Bridge skipped", !ok)
            },
            MeshOpItem("Merge", ForgeIconType.MERGE) {
                val ok = NativeEngine.applyMergeByDistance(0.02f)
                onRenderAndRefresh()
                onShowToast(if (ok) "Close vertices merged" else "Merge skipped", !ok)
            },
            MeshOpItem("Spin", ForgeIconType.SPIN) {
                val ok = NativeEngine.applySpinMesh(2, 6)
                onRenderAndRefresh()
                onShowToast(if (ok) "Spun 6× around Z" else "Spin limit reached", !ok)
            },
            MeshOpItem("Decimate", ForgeIconType.SLICE_SCISSORS) {
                NativeEngine.applyDecimateModifier()
                onRenderAndRefresh()
                onShowToast("Mesh decimated", false)
            }
        )
        meshOps.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                pair.forEach { (label, icon, action) ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF171B24))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAP)
                                action()
                            }
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ForgeIcon(icon, ForgeColors.TextPrimary, 14.dp)
                        Text(
                            label,
                            color = ForgeColors.TextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. SHADING
        Text(
            "SHADING",
            color = ForgeColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(true to "Shade Smooth", false to "Shade Flat").forEach { (smooth, label) ->
                val active = sel.smoothShading == smooth
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) ForgeColors.OrangeSoft else Color(0xFF171B24))
                        .border(
                            1.dp,
                            if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.TAB)
                            NativeEngine.setSmoothShading(smooth)
                            onRenderAndRefresh()
                            onShowToast(label, false)
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. GENERATORS (Array, Solidify)
        Text(
            "GENERATORS",
            color = ForgeColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )

        // Array Tool
        ExpandableToolCard(
            title = "Array",
            subtitle = "Linear repeat copies",
            icon = ForgeIconType.ARRAY,
            expanded = expandedTool == "array",
            accentBorder = false,
            onToggle = {
                ForgeSoundEngine.play(UiSfx.TAB)
                expandedTool = if (expandedTool == "array") null else "array"
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("X", "Y", "Z").forEachIndexed { idx, ax ->
                    val active = arrayAxis == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) ForgeColors.OrangeSoft else Color(0xFF141820))
                            .border(
                                1.dp,
                                if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAB)
                                arrayAxis = idx
                            }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(ax, color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Count: $arrayCount", color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
                Text("Gap: ${String.format("%.1fm", arrayOffset)}", color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
            }
            Slider(
                value = arrayCount.toFloat(),
                onValueChange = { arrayCount = it.roundToInt().coerceIn(2, 8) },
                valueRange = 2f..8f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(
                    thumbColor = ForgeColors.BlenderOrange,
                    activeTrackColor = ForgeColors.BlenderOrange,
                    inactiveTrackColor = Color(0xFF282D38)
                )
            )
            Slider(
                value = arrayOffset,
                onValueChange = { arrayOffset = it },
                valueRange = 0.5f..4.0f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(
                    thumbColor = ForgeColors.BlenderOrange,
                    activeTrackColor = ForgeColors.BlenderOrange,
                    inactiveTrackColor = Color(0xFF282D38)
                )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(ForgeColors.BlenderOrange)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        val ok = NativeEngine.applyArrayModifier(arrayAxis, arrayCount, arrayOffset)
                        onRenderAndRefresh()
                        onShowToast(if (ok) "Array ($arrayCount×) applied" else "Array failed", !ok)
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Array", color = Color(0xFF111318), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Solidify Tool
        ExpandableToolCard(
            title = "Solidify",
            subtitle = "Add shell thickness",
            icon = ForgeIconType.SOLIDIFY,
            expanded = expandedTool == "solidify",
            accentBorder = false,
            onToggle = {
                ForgeSoundEngine.play(UiSfx.TAB)
                expandedTool = if (expandedTool == "solidify") null else "solidify"
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Thickness", color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
                Text(String.format("%.2fm", solidifyThickness), color = ForgeColors.TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = solidifyThickness,
                onValueChange = { solidifyThickness = it },
                valueRange = 0.02f..0.50f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(
                    thumbColor = ForgeColors.BlenderOrange,
                    activeTrackColor = ForgeColors.BlenderOrange,
                    inactiveTrackColor = Color(0xFF282D38)
                )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(ForgeColors.BlenderOrange)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        val ok = NativeEngine.applySolidifyModifier(solidifyThickness)
                        onRenderAndRefresh()
                        onShowToast(if (ok) "Solidify applied" else "Solidify failed", !ok)
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Solidify", color = Color(0xFF111318), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MiniToggleChip(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (checked) ForgeColors.OrangeSoft else Color(0xFF141820))
            .border(
                1.dp,
                if (checked) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                RoundedCornerShape(6.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (checked) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            if (checked) "ON" else "OFF",
            color = if (checked) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ExpandableToolCard(
    title: String,
    subtitle: String,
    icon: ForgeIconType,
    expanded: Boolean,
    accentBorder: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF161A23))
            .border(
                1.dp,
                if (accentBorder) HoloCyan.copy(alpha = 0.65f) else if (expanded) ForgeColors.BlenderOrange.copy(alpha = 0.6f) else ForgeColors.PanelBorder,
                RoundedCornerShape(9.dp)
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                ForgeIcon(icon, if (expanded) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, 14.dp)
                Column {
                    Text(title, color = ForgeColors.TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(subtitle, color = if (accentBorder) HoloCyan else ForgeColors.TextSecondary, fontSize = 8.5.sp, maxLines = 1)
                }
            }
            ForgeIcon(
                if (expanded) ForgeIconType.CHEVRON_UP else ForgeIconType.CHEVRON_DOWN,
                ForgeColors.TextSecondary,
                12.dp
            )
        }
        if (expanded) {
            content()
        }
    }
}
