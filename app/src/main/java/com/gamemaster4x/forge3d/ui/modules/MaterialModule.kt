package com.gamemaster4x.forge3d.ui.modules

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class MaterialCategory(val label: String) {
    COLOR("Color"),
    SURFACE("Surface"),
    PBR_MAPS("PBR Maps"),
    PRESETS("Presets")
}

private enum class CustomColorTab(val label: String) {
    WHEEL("Wheel"),
    RGB("RGB"),
    HEX("HEX")
}

private data class PbrPresetDef(
    val name: String,
    val r: Float, val g: Float, val b: Float,
    val metallic: Float, val roughness: Float,
    val clearcoat: Float, val sheen: Float, val ior: Float,
    val emission: Float = 0f, val opacity: Float = 1f, val alphaMode: Int = 0
)

private val kStudioBaseSwatches = listOf(
    Color(0xFF22C55E), // Bright Green
    Color(0xFF15803D), // Forest Green
    Color(0xFF84CC16), // Lime Green
    Color(0xFF10B981), // Emerald
    Color(0xFFEF4444), // Red
    Color(0xFF991B1B), // Crimson
    Color(0xFF3B82F6), // Blue
    Color(0xFF06B6D4), // Cyan
    Color(0xFFFACC15), // Yellow
    Color(0xFFFF8C2E), // Forge Orange
    Color(0xFFA855F7), // Purple
    Color(0xFFEC4899), // Pink
    Color(0xFFA6784B), // Wood Brown
    Color(0xFFFFFFFF), // White
    Color(0xFF9CA3AF), // Silver Grey
    Color(0xFF4B5563), // Slate Grey
    Color(0xFF1F242D), // Charcoal
    Color(0xFF0A0C10)  // Jet Black
)

private val kRealPbrPresets = listOf(
    PbrPresetDef("Brushed Steel", 0.76f, 0.79f, 0.84f, 0.92f, 0.28f, 0.0f, 0.0f, 1.50f),
    PbrPresetDef("24K Gold", 0.96f, 0.76f, 0.26f, 0.98f, 0.18f, 0.10f, 0.0f, 1.50f),
    PbrPresetDef("Copper", 0.92f, 0.48f, 0.34f, 0.94f, 0.24f, 0.05f, 0.0f, 1.50f),
    PbrPresetDef("Mirror Chrome", 0.92f, 0.94f, 0.97f, 1.00f, 0.06f, 0.20f, 0.0f, 1.50f),
    PbrPresetDef("Car Paint", 0.10f, 0.62f, 0.30f, 0.55f, 0.16f, 0.95f, 0.0f, 1.55f),
    PbrPresetDef("Matte Plastic", 0.86f, 0.32f, 0.14f, 0.00f, 0.58f, 0.05f, 0.0f, 1.46f),
    PbrPresetDef("Rubber Tire", 0.14f, 0.15f, 0.17f, 0.00f, 0.88f, 0.00f, 0.15f, 1.52f),
    PbrPresetDef("Clear Glass", 0.86f, 0.95f, 0.99f, 0.05f, 0.06f, 0.85f, 0.0f, 1.52f, 0f, 0.28f, 2),
    PbrPresetDef("Velvet Cloth", 0.55f, 0.12f, 0.26f, 0.00f, 0.85f, 0.00f, 0.92f, 1.35f),
    PbrPresetDef("Ceramic Glaze", 0.95f, 0.94f, 0.91f, 0.02f, 0.14f, 0.72f, 0.0f, 1.54f),
    PbrPresetDef("Oak Wood", 0.56f, 0.36f, 0.20f, 0.00f, 0.68f, 0.12f, 0.08f, 1.48f),
    PbrPresetDef("Neon Glow", 0.18f, 0.95f, 0.55f, 0.05f, 0.22f, 0.20f, 0.0f, 1.50f, 1.45f)
)

/**
 * Modular Material Studio Panel (Phase 1.13.6 Part 3).
 * Logo-free header, 4 logical scrollable categories (Color, Surface, PBR Maps, Presets),
 * and a 3-mode Custom Color Picker Sub-Window (Wheel Circle, RGB Sliders, HEX Input) on '+'.
 */
@Composable
fun MaterialModulePanel(
    sel: SceneObjectInfo?,
    pbrThumbnails: Map<String, Bitmap>,
    onRequestPickPbrMap: (Int, Int, Int) -> Unit,
    onClearPbrMapThumb: (String) -> Unit,
    onRenderAndRefresh: () -> Unit,
    onShowToast: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    var activeCat by remember { mutableStateOf(MaterialCategory.COLOR) }
    var slotDropdownOpen by remember { mutableStateOf(false) }
    var showCustomColorWindow by remember { mutableStateOf(false) }
    var customTab by remember { mutableStateOf(CustomColorTab.WHEEL) }

    val customSavedColors = remember {
        mutableStateListOf(
            Color(0xFF22C55E),
            Color(0xFFFF8C2E),
            Color(0xFF38BDF8),
            Color(0xFFE11D48)
        )
    }

    // Custom Color Picker live HSV/RGB state
    var pickerHue by remember { mutableFloatStateOf(142f) }
    var pickerSat by remember { mutableFloatStateOf(0.82f) }
    var pickerVal by remember { mutableFloatStateOf(0.78f) }
    var hexInput by remember { mutableStateOf("#22C55E") }

    val pickerColor = remember(pickerHue, pickerSat, pickerVal) {
        hsvToColor(pickerHue, pickerSat, pickerVal)
    }

    // Header (Logo-Free: Clean Title + Slot Selector + Add Slot + Close)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Material Studio",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (sel != null && sel.type == 0) {
                val slots = sel.materials
                val activeSlotIdx = sel.activeMaterialSlot.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
                val activeSlotName = slots.getOrNull(activeSlotIdx)?.name ?: "Slot 1"

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1C2029))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAP)
                                slotDropdownOpen = true
                            }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = activeSlotName,
                            color = Color(0xFFD5DAE3),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 58.dp)
                        )
                        ForgeIcon(ForgeIconType.CHEVRON_DOWN, ForgeColors.TextSecondary, 11.dp)
                    }
                    DropdownMenu(
                        expanded = slotDropdownOpen,
                        onDismissRequest = { slotDropdownOpen = false },
                        containerColor = Color(0xFF171A22)
                    ) {
                        val count = slots.size.coerceAtLeast(1)
                        for (i in 0 until count) {
                            val nm = slots.getOrNull(i)?.name ?: "Material ${i + 1}"
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        nm,
                                        color = if (i == activeSlotIdx) ForgeColors.BlenderOrange else Color.White,
                                        fontSize = 11.sp
                                    )
                                },
                                onClick = {
                                    slotDropdownOpen = false
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    NativeEngine.selectMaterialSlot(i)
                                    onRenderAndRefresh()
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1C2029))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.PRIMARY)
                            val nextIdx = NativeEngine.addMaterialSlot("Material ${(sel.materials.size) + 1}")
                            NativeEngine.selectMaterialSlot(nextIdx)
                            onRenderAndRefresh()
                            onShowToast("Added Material Slot ${nextIdx + 1}", false)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.ADD, ForgeColors.TextPrimary, 12.dp)
                }
            }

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
    }

    if (sel == null || sel.type != 0) {
        Text(
            text = "Select any 3D mesh in the viewport to edit its PBR material.",
            color = ForgeColors.TextSecondary,
            fontSize = 11.sp
        )
        return
    }

    val mat = sel.activeMaterial
    val activeSlotIdx = sel.activeMaterialSlot.coerceAtLeast(0)

    fun pushCore(
        r: Float = mat.r, g: Float = mat.g, b: Float = mat.b,
        metallic: Float = mat.metallic, roughness: Float = mat.roughness,
        emission: Float = mat.emission, opacity: Float = mat.opacity,
        alphaMode: Int = mat.alphaMode, doubleSided: Boolean = mat.doubleSided,
        normalStrength: Float = mat.normalStrength,
        uvSX: Float = mat.uvScaleX, uvSY: Float = mat.uvScaleY,
        uvOX: Float = mat.uvOffsetX, uvOY: Float = mat.uvOffsetY
    ) {
        NativeEngine.setMaterialSlotParams(
            activeSlotIdx, r, g, b, metallic, roughness, emission, opacity,
            alphaMode, doubleSided, normalStrength, uvSX, uvSY, uvOX, uvOY
        )
        onRenderAndRefresh()
    }

    fun pushAdvanced(
        clearcoat: Float = mat.clearcoat,
        sheen: Float = mat.sheen,
        ior: Float = mat.ior
    ) {
        NativeEngine.setMaterialSlotAdvanced(activeSlotIdx, clearcoat, sheen, ior)
        onRenderAndRefresh()
    }

    // 4 Logical Categories Tab Bar (Color | Surface | PBR Maps | Presets)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF14171F))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        MaterialCategory.entries.forEach { cat ->
            val selected = activeCat == cat
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) ForgeColors.OrangeSoft else Color.Transparent)
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAB)
                        activeCat = cat
                        if (cat != MaterialCategory.COLOR) showCustomColorWindow = false
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cat.label,
                    color = if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    // Scrollable Content Area
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (activeCat) {
            MaterialCategory.COLOR -> {
                if (showCustomColorWindow) {
                    // Sub-Window opened via '+' with 3 modes: Wheel (Circle), RGB, HEX
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF12151D))
                            .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(pickerColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                )
                                Text("Custom Color", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = "Done",
                                color = ForgeColors.BlenderOrange,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                                        if (customSavedColors.none { it == pickerColor }) {
                                            customSavedColors.add(0, pickerColor)
                                            if (customSavedColors.size > 12) customSavedColors.removeAt(customSavedColors.lastIndex)
                                        }
                                        pushCore(r = pickerColor.red, g = pickerColor.green, b = pickerColor.blue)
                                        showCustomColorWindow = false
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // 3 Sub-Tabs: Wheel | RGB | HEX
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF1A1E28))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            CustomColorTab.entries.forEach { t ->
                                val act = customTab == t
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (act) ForgeColors.BlenderOrange else Color.Transparent)
                                        .clickable {
                                            ForgeSoundEngine.play(UiSfx.TAB)
                                            customTab = t
                                            if (t == CustomColorTab.HEX) {
                                                hexInput = colorToHex(pickerColor)
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        t.label,
                                        color = if (act) Color.White else ForgeColors.TextSecondary,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        when (customTab) {
                            CustomColorTab.WHEEL -> {
                                // Interactive Color Circle (Hue + Saturation)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(118.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ColorWheelCircle(
                                        hue = pickerHue,
                                        sat = pickerSat,
                                        value = pickerVal,
                                        modifier = Modifier.size(112.dp),
                                        onPick = { h, s ->
                                            pickerHue = h
                                            pickerSat = s
                                            val c = hsvToColor(h, s, pickerVal)
                                            hexInput = colorToHex(c)
                                            pushCore(r = c.red, g = c.green, b = c.blue)
                                        }
                                    )
                                }
                                CompactPbrSlider(
                                    label = "Brightness",
                                    value = pickerVal,
                                    range = 0.02f..1f,
                                    display = "${(pickerVal * 100).roundToInt()}%"
                                ) { v ->
                                    pickerVal = v
                                    val c = hsvToColor(pickerHue, pickerSat, v)
                                    hexInput = colorToHex(c)
                                    pushCore(r = c.red, g = c.green, b = c.blue)
                                }
                            }

                            CustomColorTab.RGB -> {
                                val r255 = (pickerColor.red * 255f).roundToInt()
                                val g255 = (pickerColor.green * 255f).roundToInt()
                                val b255 = (pickerColor.blue * 255f).roundToInt()

                                fun applyRgb(nr: Float, ng: Float, nb: Float) {
                                    val hsv = rgbToHsv(nr, ng, nb)
                                    pickerHue = hsv[0]; pickerSat = hsv[1]; pickerVal = hsv[2]
                                    hexInput = colorToHex(Color(nr, ng, nb, 1f))
                                    pushCore(r = nr, g = ng, b = nb)
                                }
                                CompactPbrSlider("Red", pickerColor.red, 0f..1f, "$r255") { applyRgb(it, pickerColor.green, pickerColor.blue) }
                                CompactPbrSlider("Green", pickerColor.green, 0f..1f, "$g255") { applyRgb(pickerColor.red, it, pickerColor.blue) }
                                CompactPbrSlider("Blue", pickerColor.blue, 0f..1f, "$b255") { applyRgb(pickerColor.red, pickerColor.green, it) }
                            }

                            CustomColorTab.HEX -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BasicTextField(
                                        value = hexInput,
                                        onValueChange = { raw ->
                                            val cleaned = raw.uppercase().take(7)
                                            hexInput = cleaned
                                            parseHexColor(cleaned)?.let { parsed ->
                                                val hsv = rgbToHsv(parsed.red, parsed.green, parsed.blue)
                                                pickerHue = hsv[0]; pickerSat = hsv[1]; pickerVal = hsv[2]
                                                pushCore(r = parsed.red, g = parsed.green, b = parsed.blue)
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        cursorBrush = SolidColor(ForgeColors.BlenderOrange),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Color(0xFF1A1E28))
                                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(7.dp))
                                            .padding(horizontal = 9.dp, vertical = 7.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(ForgeColors.BlenderOrange)
                                            .clickable {
                                                val parsed = parseHexColor(hexInput)
                                                if (parsed != null) {
                                                    ForgeSoundEngine.play(UiSfx.PRIMARY)
                                                    val hsv = rgbToHsv(parsed.red, parsed.green, parsed.blue)
                                                    pickerHue = hsv[0]; pickerSat = hsv[1]; pickerVal = hsv[2]
                                                    pushCore(r = parsed.red, g = parsed.green, b = parsed.blue)
                                                } else {
                                                    onShowToast("Use #RRGGBB format (e.g. #22C55E)", true)
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        Text("Apply", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text("Type any 6-digit hex code like #22C55E or #FF8C2E", color = ForgeColors.TextSecondary, fontSize = 9.5.sp)
                            }
                        }
                    }
                } else {
                    // Main Clean Color Grid (No bottom raw RGB/HEX clutter; '+' opens 3-mode Custom Color Sub-Window)
                    Text("Studio Palette", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    val allSwatches = kStudioBaseSwatches
                    allSwatches.chunked(6).forEach { rowColors ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowColors.forEach { c ->
                                val isSelected = hypot((mat.r - c.red).toDouble(), (mat.g - c.green).toDouble()) < 0.08 &&
                                    kotlin.math.abs(mat.b - c.blue) < 0.08f
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) ForgeColors.BlenderOrange else Color.White.copy(alpha = 0.22f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            ForgeSoundEngine.play(UiSfx.TAP)
                                            pushCore(r = c.red, g = c.green, b = c.blue)
                                        }
                                )
                            }
                        }
                    }

                    // Custom Colors Row + '+' Launcher Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Custom Colors", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ForgeColors.OrangeSoft)
                                .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                .clickable {
                                    ForgeSoundEngine.play(UiSfx.MODAL)
                                    val hsv = rgbToHsv(mat.r, mat.g, mat.b)
                                    pickerHue = hsv[0]; pickerSat = hsv[1]; pickerVal = hsv[2]
                                    hexInput = colorToHex(Color(mat.r, mat.g, mat.b, 1f))
                                    showCustomColorWindow = true
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            ForgeIcon(ForgeIconType.ADD, ForgeColors.BlenderOrange, 11.dp)
                            Text("Picker", color = ForgeColors.BlenderOrange, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        customSavedColors.take(5).forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.TAP)
                                        pushCore(r = c.red, g = c.green, b = c.blue)
                                    }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1D212B))
                                .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.75f), CircleShape)
                                .clickable {
                                    ForgeSoundEngine.play(UiSfx.MODAL)
                                    val hsv = rgbToHsv(mat.r, mat.g, mat.b)
                                    pickerHue = hsv[0]; pickerSat = hsv[1]; pickerVal = hsv[2]
                                    hexInput = colorToHex(Color(mat.r, mat.g, mat.b, 1f))
                                    showCustomColorWindow = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            ForgeIcon(ForgeIconType.ADD, ForgeColors.BlenderOrange, 13.dp)
                        }
                    }
                }
            }

            MaterialCategory.SURFACE -> {
                CompactPbrSlider("Metallic", mat.metallic, 0f..1f, "${(mat.metallic * 100).roundToInt()}%") {
                    pushCore(metallic = it)
                }
                CompactPbrSlider("Roughness", mat.roughness, 0.05f..1f, "${(mat.roughness * 100).roundToInt()}%") {
                    pushCore(roughness = it)
                }
                CompactPbrSlider("Clearcoat", mat.clearcoat, 0f..1f, "${(mat.clearcoat * 100).roundToInt()}%") {
                    pushAdvanced(clearcoat = it)
                }
                CompactPbrSlider("Sheen", mat.sheen, 0f..1f, "${(mat.sheen * 100).roundToInt()}%") {
                    pushAdvanced(sheen = it)
                }
                CompactPbrSlider("IOR", mat.ior, 1.0f..2.5f, String.format("%.2f", mat.ior)) {
                    pushAdvanced(ior = it)
                }
                CompactPbrSlider("Emission", mat.emission, 0f..2f, String.format("%.2f", mat.emission)) {
                    pushCore(emission = it)
                }
                CompactPbrSlider("Opacity", mat.opacity, 0.05f..1f, "${(mat.opacity * 100).roundToInt()}%") {
                    pushCore(opacity = it, alphaMode = if (it < 0.99f && mat.alphaMode == 0) 2 else mat.alphaMode)
                }

                // Alpha Mode & Double-Sided
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Opaque", "Mask", "Blend").forEachIndexed { idx, lbl ->
                        val active = mat.alphaMode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) ForgeColors.OrangeSoft else Color(0xFF1A1E28))
                                .border(
                                    1.dp,
                                    if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    pushCore(alphaMode = idx)
                                }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Double-Sided Faces", color = Color(0xFFD5DAE3), fontSize = 10.5.sp)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (mat.doubleSided) ForgeColors.OrangeSoft else Color(0xFF1A1E28))
                            .border(1.dp, if (mat.doubleSided) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAP)
                                pushCore(doubleSided = !mat.doubleSided)
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            if (mat.doubleSided) "ON" else "OFF",
                            color = if (mat.doubleSided) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Procedural Pattern Strip
                Text("Procedural Pattern", color = ForgeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("None", "Checker", "Grid", "Noise").forEachIndexed { idx, lbl ->
                        val active = sel.procTexture == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) ForgeColors.OrangeSoft else Color(0xFF1A1E28))
                                .border(1.dp, if (active) ForgeColors.BlenderOrange else ForgeColors.PanelBorder, RoundedCornerShape(6.dp))
                                .clickable {
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    NativeEngine.setSelectedProcTexture(idx)
                                    onRenderAndRefresh()
                                }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (active) ForgeColors.BlenderOrange else ForgeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            MaterialCategory.PBR_MAPS -> {
                val mapLabels = listOf(
                    0 to "Albedo",
                    1 to "Normal",
                    2 to "Roughness",
                    3 to "Metallic",
                    4 to "AO",
                    5 to "Emission"
                )
                mapLabels.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { (mapType, label) ->
                            val hasMap = (mat.mapMask and (1 shl mapType)) != 0
                            val thumbKey = "${sel.id}_${activeSlotIdx}_$mapType"
                            val thumb = pbrThumbnails[thumbKey]

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF161A23))
                                    .border(
                                        1.dp,
                                        if (hasMap) ForgeColors.BlenderOrange.copy(alpha = 0.65f) else ForgeColors.PanelBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.TAP)
                                        onRequestPickPbrMap(sel.id, activeSlotIdx, mapType)
                                    }
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF0E1117)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumb != null) {
                                        Image(
                                            bitmap = thumb.asImageBitmap(),
                                            contentDescription = label,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        ForgeIcon(
                                            if (hasMap) ForgeIconType.CHECK else ForgeIconType.ADD,
                                            if (hasMap) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                            13.dp
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(if (hasMap) "Loaded" else "Upload", color = ForgeColors.TextSecondary, fontSize = 8.5.sp, maxLines = 1)
                                }
                                if (hasMap) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                ForgeSoundEngine.play(UiSfx.DELETE)
                                                NativeEngine.clearMaterialSlotTexture(activeSlotIdx, mapType)
                                                onClearPbrMapThumb(thumbKey)
                                                onRenderAndRefresh()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ForgeIcon(ForgeIconType.CLOSE, Color(0xFFEF4444), 11.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                CompactPbrSlider("Normal Str", mat.normalStrength, 0f..2.5f, String.format("%.2f", mat.normalStrength)) {
                    pushCore(normalStrength = it)
                }
                CompactPbrSlider("UV Scale", mat.uvScaleX, 0.2f..10f, String.format("%.1fx", mat.uvScaleX)) {
                    pushCore(uvSX = it, uvSY = it)
                }
                CompactPbrSlider("UV Offset X", mat.uvOffsetX, -2f..2f, String.format("%.2f", mat.uvOffsetX)) {
                    pushCore(uvOX = it)
                }
                CompactPbrSlider("UV Offset Y", mat.uvOffsetY, -2f..2f, String.format("%.2f", mat.uvOffsetY)) {
                    pushCore(uvOY = it)
                }
            }

            MaterialCategory.PRESETS -> {
                kRealPbrPresets.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF161A23))
                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                                        pushCore(
                                            r = preset.r, g = preset.g, b = preset.b,
                                            metallic = preset.metallic, roughness = preset.roughness,
                                            emission = preset.emission, opacity = preset.opacity,
                                            alphaMode = preset.alphaMode
                                        )
                                        pushAdvanced(
                                            clearcoat = preset.clearcoat,
                                            sheen = preset.sheen,
                                            ior = preset.ior
                                        )
                                        onShowToast("Applied ${preset.name}", false)
                                    }
                                    .padding(horizontal = 7.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.r, preset.g, preset.b, 1f))
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                )
                                Text(
                                    text = preset.name,
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPbrSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = Color(0xFFCFD4DF),
            fontSize = 10.sp,
            modifier = Modifier.width(62.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ForgeColors.BlenderOrange,
                activeTrackColor = ForgeColors.BlenderOrange,
                inactiveTrackColor = Color(0xFF282D39)
            ),
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        )
        Text(
            text = display,
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(34.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun ColorWheelCircle(
    hue: Float,
    sat: Float,
    value: Float,
    modifier: Modifier = Modifier,
    onPick: (Float, Float) -> Unit
) {
    val hueBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
            )
        )
    }
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val r = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    val s = (dist / r).coerceIn(0f, 1f)
                    var h = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                    if (h < 0f) h += 360f
                    onPick(h, s)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val pos = change.position
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val r = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    val s = (dist / r).coerceIn(0f, 1f)
                    var h = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
                    if (h < 0f) h += 360f
                    onPick(h, s)
                }
            }
    ) {
        val radius = size.minDimension * 0.5f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(brush = hueBrush, radius = radius, center = center)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        if (value < 0.99f) {
            drawCircle(color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 0.85f)), radius = radius, center = center)
        }
        drawCircle(color = Color.White.copy(alpha = 0.25f), radius = radius - 1f, center = center, style = Stroke(width = 2f))

        val rad = hue * PI / 180.0
        val px = center.x + (cos(rad) * sat * (radius - 6f)).toFloat()
        val py = center.y + (sin(rad) * sat * (radius - 6f)).toFloat()
        drawCircle(color = Color.White, radius = 6.5f, center = Offset(px, py), style = Stroke(width = 2.5f))
        drawCircle(color = hsvToColor(hue, sat, value), radius = 4.5f, center = Offset(px, py))
    }
}

private fun hsvToColor(h: Float, s: Float, v: Float): Color {
    val c = v * s
    val x = c * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color((r1 + m).coerceIn(0f, 1f), (g1 + m).coerceIn(0f, 1f), (b1 + m).coerceIn(0f, 1f), 1f)
}

private fun rgbToHsv(r: Float, g: Float, b: Float): FloatArray {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val h = when {
        delta < 1e-5f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val s = if (max < 1e-5f) 0f else delta / max
    return floatArrayOf(h, s, max)
}

private fun colorToHex(c: Color): String {
    val r = (c.red * 255f).roundToInt().coerceIn(0, 255)
    val g = (c.green * 255f).roundToInt().coerceIn(0, 255)
    val b = (c.blue * 255f).roundToInt().coerceIn(0, 255)
    return String.format("#%02X%02X%02X", r, g, b)
}

private fun parseHexColor(input: String): Color? {
    val clean = input.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toIntOrNull(16) ?: return null
    val r = ((rgb shr 16) and 0xFF) / 255f
    val g = ((rgb shr 8) and 0xFF) / 255f
    val b = (rgb and 0xFF) / 255f
    return Color(r, g, b, 1f)
}
