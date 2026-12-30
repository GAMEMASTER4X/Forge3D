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

/**
 * Modular Mesh Tools Panel (Wrench Icon — Phase 1.13.6 Part 3).
 * Houses advanced mesh editing operations, shading controls, and generators
 * so the top Edit bar stays ultra-slim with only 7 everyday tools.
 */
@Composable
fun MeshToolsModulePanel(
    sel: SceneObjectInfo?,
    onRenderAndRefresh: () -> Unit,
    onShowToast: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    var mirrorAxis by remember { mutableIntStateOf(0) }
    var arrayAxis by remember { mutableIntStateOf(0) }
    var arrayCount by remember { mutableIntStateOf(3) }
    var arrayOffset by remember { mutableFloatStateOf(1.4f) }
    var solidifyThickness by remember { mutableFloatStateOf(0.14f) }
    var expandedTool by remember { mutableStateOf<String?>(null) }

    // Header
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Mesh Tools",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    ForgeSoundEngine.play(UiSfx.CLOSE)
                    onClose()
                },
            contentAlignment = Alignment.Center
        ) {
            ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 14.dp)
        }
    }

    if (sel == null || sel.type != 0) {
        Text(
            text = "Select a 3D mesh to use Mesh Tools.",
            color = ForgeColors.TextSecondary,
            fontSize = 11.sp
        )
        return
    }

    val axisLabels = listOf("+X", "+Y", "+Z", "-X", "-Y", "-Z")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Modeling Operations Grid (moved from top bar to keep viewport spacious)
        Text("Modeling Ops", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        val meshOps = listOf(
            Triple(ForgeIconType.INSET, "Inset", "Inset ready for interactive face editing"),
            Triple(ForgeIconType.SUBDIVIDE, "Subdivide", "Subdivide ready for next Mesh Op update"),
            Triple(ForgeIconType.BRIDGE, "Bridge", "Bridge ready for edge/face linking"),
            Triple(ForgeIconType.MERGE, "Merge", "Merge vertices ready for next update"),
            Triple(ForgeIconType.SPIN, "Spin", "Radial Spin ready for next update"),
            Triple(ForgeIconType.SLICE_SCISSORS, "Decimate", "DECIMATE")
        )
        meshOps.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { (ico, lbl, action) ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF171B24))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                if (action == "DECIMATE") {
                                    ForgeSoundEngine.play(UiSfx.PRIMARY)
                                    NativeEngine.applyDecimateModifier()
                                    onRenderAndRefresh()
                                    onShowToast("Mesh simplified (Decimate)", false)
                                } else {
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    onShowToast(action, false)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ForgeIcon(ico, ForgeColors.BlenderOrange, 13.dp)
                        Text(lbl, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 2. Surface Shading
        Text("Surface Shading", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF171B24))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAP)
                        NativeEngine.setSmoothShading(true)
                        onRenderAndRefresh()
                        onShowToast("Shade Smooth applied", false)
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Shade Smooth", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF171B24))
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAP)
                        NativeEngine.setSmoothShading(false)
                        onRenderAndRefresh()
                        onShowToast("Shade Flat applied", false)
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Shade Flat", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // 3. Generators (Mirror, Array, Solidify — cleanly expandable)
        Text("Generators", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)

        // Mirror
        ExpandableToolCard(
            icon = ForgeIconType.MIRROR,
            title = "Mirror",
            expanded = expandedTool == "MIRROR",
            onToggle = {
                ForgeSoundEngine.play(UiSfx.TAP)
                expandedTool = if (expandedTool == "MIRROR") null else "MIRROR"
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                axisLabels.forEachIndexed { idx, lbl ->
                    val act = mirrorAxis == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (act) ForgeColors.BlenderOrange else Color(0xFF1B1F29))
                            .clickable { mirrorAxis = idx }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (act) Color.White else ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(ForgeColors.OrangeSoft)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        val ok = NativeEngine.applyMirrorModifier(mirrorAxis)
                        onRenderAndRefresh()
                        if (ok) onShowToast("Mirror ${axisLabels[mirrorAxis]} applied", false)
                        else onShowToast("500k triangle safety guard reached!", true)
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Mirror (${axisLabels[mirrorAxis]})", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Array
        ExpandableToolCard(
            icon = ForgeIconType.ARRAY,
            title = "Array",
            expanded = expandedTool == "ARRAY",
            onToggle = {
                ForgeSoundEngine.play(UiSfx.TAP)
                expandedTool = if (expandedTool == "ARRAY") null else "ARRAY"
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                axisLabels.forEachIndexed { idx, lbl ->
                    val act = arrayAxis == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (act) ForgeColors.BlenderOrange else Color(0xFF1B1F29))
                            .clickable { arrayAxis = idx }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (act) Color.White else ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Count $arrayCount", color = Color(0xFFD5DAE3), fontSize = 9.5.sp, modifier = Modifier.width(54.dp))
                Slider(
                    value = arrayCount.toFloat(),
                    onValueChange = { arrayCount = it.roundToInt().coerceIn(2, 16) },
                    valueRange = 2f..16f,
                    colors = SliderDefaults.colors(thumbColor = ForgeColors.BlenderOrange, activeTrackColor = ForgeColors.BlenderOrange),
                    modifier = Modifier.weight(1f).height(20.dp)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Gap ${String.format("%.1f", arrayOffset)}", color = Color(0xFFD5DAE3), fontSize = 9.5.sp, modifier = Modifier.width(54.dp))
                Slider(
                    value = arrayOffset,
                    onValueChange = { arrayOffset = it },
                    valueRange = 0.2f..5.0f,
                    colors = SliderDefaults.colors(thumbColor = ForgeColors.BlenderOrange, activeTrackColor = ForgeColors.BlenderOrange),
                    modifier = Modifier.weight(1f).height(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(ForgeColors.OrangeSoft)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        val ok = NativeEngine.applyArrayModifier(arrayAxis, arrayCount, arrayOffset)
                        onRenderAndRefresh()
                        if (ok) onShowToast("Array x$arrayCount (${axisLabels[arrayAxis]}) applied", false)
                        else onShowToast("500k triangle safety guard reached!", true)
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Array", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Solidify
        ExpandableToolCard(
            icon = ForgeIconType.SOLIDIFY,
            title = "Solidify",
            expanded = expandedTool == "SOLIDIFY",
            onToggle = {
                ForgeSoundEngine.play(UiSfx.TAP)
                expandedTool = if (expandedTool == "SOLIDIFY") null else "SOLIDIFY"
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Thick ${String.format("%.2f", solidifyThickness)}", color = Color(0xFFD5DAE3), fontSize = 9.5.sp, modifier = Modifier.width(62.dp))
                Slider(
                    value = solidifyThickness,
                    onValueChange = { solidifyThickness = it },
                    valueRange = 0.02f..0.60f,
                    colors = SliderDefaults.colors(thumbColor = ForgeColors.BlenderOrange, activeTrackColor = ForgeColors.BlenderOrange),
                    modifier = Modifier.weight(1f).height(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(ForgeColors.OrangeSoft)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                        val ok = NativeEngine.applySolidifyModifier(solidifyThickness)
                        onRenderAndRefresh()
                        if (ok) onShowToast("Solidify applied", false)
                        else onShowToast("500k triangle safety guard reached!", true)
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Apply Solidify", color = ForgeColors.BlenderOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ExpandableToolCard(
    icon: ForgeIconType,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF151821))
            .border(
                1.dp,
                if (expanded) ForgeColors.BlenderOrange.copy(alpha = 0.5f) else ForgeColors.PanelBorder,
                RoundedCornerShape(8.dp)
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ForgeIcon(icon, ForgeColors.BlenderOrange, 13.dp)
                Text(title, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            }
            ForgeIcon(
                if (expanded) ForgeIconType.CHEVRON_UP else ForgeIconType.CHEVRON_DOWN,
                ForgeColors.TextSecondary,
                13.dp
            )
        }
        if (expanded) {
            content()
        }
    }
}
