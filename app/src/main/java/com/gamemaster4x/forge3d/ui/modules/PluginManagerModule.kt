package com.gamemaster4x.forge3d.ui.modules

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamemaster4x.forge3d.audio.ForgeSoundEngine
import com.gamemaster4x.forge3d.audio.UiSfx
import com.gamemaster4x.forge3d.data.InstalledPlugin
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import java.io.File
import kotlin.math.roundToInt

private val PluginCardBg = Color(0xD613161E)
private val PluginBorder = Color(0x28FFFFFF)
private val PluginOrange = Color(0xFFFF8C2E)
private val DangerCrimson = Color(0xFFEE4D2B)

/**
 * Modular Home Screen Plugins Manager (Phase 1.13.6 Part 3 Polish):
 * - Smart Settings gear: shown ONLY when plugin actually defines settings in manifest.json
 * - Auto-collapses settings & disables card when toggled OFF
 * - Tap-outside empty area auto-closes any open settings sub-box
 * - Call of Duty-style Full-Width Tactical Sci-Fi Delete Confirmation Strip
 */
@Composable
fun PluginsManagerTab(
    plugins: List<InstalledPlugin>,
    glowPulse: Float,
    onRequestInstallPlugin: () -> Unit,
    onTogglePlugin: (String, Boolean) -> Unit,
    onUpdatePluginSetting: (String, String, Float) -> Unit,
    onUninstallPlugin: (String) -> Unit
) {
    var expandedSettingsIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeletePlugin by remember { mutableStateOf<InstalledPlugin?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (expandedSettingsIds.isNotEmpty()) {
                    expandedSettingsIds = emptySet()
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Plugins Manager",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB8181C24))
                        .border(1.dp, PluginBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${plugins.size} Installed",
                        color = Color(0xFFA0A7B4),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (plugins.isEmpty()) {
                // Dashed Install Banner when no plugins installed yet
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xB8151922))
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.TAP)
                            onRequestInstallPlugin()
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val strokePx = 1.4.dp.toPx()
                        val radiusPx = 14.dp.toPx()
                        drawRoundRect(
                            color = PluginOrange.copy(alpha = 0.65f * glowPulse),
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                            style = Stroke(
                                width = strokePx,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                            )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(PluginOrange.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                ForgeIcon(ForgeIconType.PUZZLE, PluginOrange, 24.dp)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Install Your First Forge3D Plugin (.F3P / .ZIP)",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Drop any .f3p pack with icon.png & manifest.json to extend Forge3D offline.",
                                    color = Color(0xFF9AA1AF),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        ForgeIcon(ForgeIconType.IMPORT, PluginOrange, 18.dp)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 310.dp),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 14.dp)
                ) {
                    items(plugins, key = { it.id }) { plugin ->
                        val settingsOpen = plugin.enabled && plugin.settings.isNotEmpty() && expandedSettingsIds.contains(plugin.id)
                        PluginCard(
                            plugin = plugin,
                            settingsExpanded = settingsOpen,
                            onToggleEnabled = { next ->
                                ForgeSoundEngine.play(UiSfx.TAB)
                                if (!next) expandedSettingsIds = expandedSettingsIds - plugin.id
                                onTogglePlugin(plugin.id, next)
                            },
                            onToggleSettings = {
                                if (plugin.enabled && plugin.settings.isNotEmpty()) {
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    expandedSettingsIds = if (settingsOpen) {
                                        expandedSettingsIds - plugin.id
                                    } else {
                                        setOf(plugin.id)
                                    }
                                }
                            },
                            onUpdateSetting = { key, value ->
                                onUpdatePluginSetting(plugin.id, key, value)
                            },
                            onRequestDelete = {
                                ForgeSoundEngine.play(UiSfx.MODAL)
                                expandedSettingsIds = emptySet()
                                pendingDeletePlugin = plugin
                            }
                        )
                    }
                }
            }
        }

        // Call of Duty-Style Full-Width Sci-Fi Delete Confirmation Strip
        val delTarget = pendingDeletePlugin
        if (delTarget != null) {
            TacticalDeleteConfirmStrip(
                plugin = delTarget,
                onDismiss = {
                    ForgeSoundEngine.play(UiSfx.CLOSE)
                    pendingDeletePlugin = null
                },
                onConfirmDelete = {
                    ForgeSoundEngine.play(UiSfx.DELETE)
                    pendingDeletePlugin = null
                    onUninstallPlugin(delTarget.id)
                }
            )
        }
    }
}

@Composable
private fun TacticalDeleteConfirmStrip(
    plugin: InstalledPlugin,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val logoBitmap = remember(plugin.iconPath) {
        val p = plugin.iconPath
        if (!p.isNullOrBlank() && File(p).exists()) {
            try { BitmapFactory.decodeFile(p)?.asImageBitmap() } catch (_: Throwable) { null }
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC205070B))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xF511151E), Color(0xFA0C0F16), Color(0xF511151E))
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            // Glowing Orange Sci-Fi Top & Bottom Tactical Edge Bars + Tech Accents
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, PluginOrange.copy(alpha = 0.85f), Color(0xFFFFD4A8), PluginOrange.copy(alpha = 0.85f), Color.Transparent)
                    ),
                    start = Offset(0f, 1.5f),
                    end = Offset(w, 1.5f),
                    strokeWidth = 3f
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, PluginOrange.copy(alpha = 0.85f), Color(0xFFFFD4A8), PluginOrange.copy(alpha = 0.85f), Color.Transparent)
                    ),
                    start = Offset(0f, h - 1.5f),
                    end = Offset(w, h - 1.5f),
                    strokeWidth = 3f
                )
                // Subtle diagonal sci-fi corner accents
                val notch = 26f
                drawLine(PluginOrange.copy(alpha = 0.35f), Offset(notch, 0f), Offset(0f, notch), 2f)
                drawLine(PluginOrange.copy(alpha = 0.35f), Offset(w - notch, 0f), Offset(w, notch), 2f)
                drawLine(PluginOrange.copy(alpha = 0.35f), Offset(0f, h - notch), Offset(notch, h), 2f)
                drawLine(PluginOrange.copy(alpha = 0.35f), Offset(w, h - notch), Offset(w - notch, h), 2f)
            }

            // Top-Right Square 'X' Close Button
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 16.dp)
                    .size(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF171C27))
                    .border(1.dp, PluginOrange.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(ForgeIconType.CLOSE, PluginOrange, 16.dp)
            }

            // Center Content: Icon + Title + Subtitle + Tactical Buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1A1F2B))
                            .border(1.dp, PluginOrange.copy(alpha = 0.6f), RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap,
                                contentDescription = plugin.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            ForgeIcon(ForgeIconType.PUZZLE, PluginOrange, 17.dp)
                        }
                    }
                    Text(
                        text = "UNINSTALL PLUGIN?",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    )
                }

                Text(
                    text = "Remove \"${plugin.name}\" from Forge3D? This action cannot be undone.",
                    color = Color(0xFFB5BCC9),
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Tactical Dark Steel CANCEL Button
                    Box(
                        modifier = Modifier
                            .width(126.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1A1F2B))
                            .border(1.dp, Color(0x55A0A7B4), RoundedCornerShape(7.dp))
                            .clickable { onDismiss() }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CANCEL",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }

                    // Glowing Danger DELETE Button
                    Row(
                        modifier = Modifier
                            .width(126.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                Brush.horizontalGradient(listOf(DangerCrimson, Color(0xFFD9381E)))
                            )
                            .border(1.dp, Color(0xFFFF8F75), RoundedCornerShape(7.dp))
                            .clickable { onConfirmDelete() }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        ForgeIcon(ForgeIconType.TRASH, Color.White, 14.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "DELETE",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginCard(
    plugin: InstalledPlugin,
    settingsExpanded: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleSettings: () -> Unit,
    onUpdateSetting: (String, Float) -> Unit,
    onRequestDelete: () -> Unit
) {
    val logoBitmap = remember(plugin.iconPath) {
        val p = plugin.iconPath
        if (!p.isNullOrBlank() && File(p).exists()) {
            try { BitmapFactory.decodeFile(p)?.asImageBitmap() } catch (_: Throwable) { null }
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PluginCardBg)
            .border(
                1.dp,
                if (plugin.enabled && settingsExpanded) PluginOrange.copy(alpha = 0.55f) else PluginBorder,
                RoundedCornerShape(14.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Plugin PNG Logo
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .alpha(if (plugin.enabled) 1f else 0.45f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1C202B))
                    .border(1.dp, PluginBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (logoBitmap != null) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = plugin.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ForgeIcon(ForgeIconType.PUZZLE, PluginOrange, 22.dp)
                }
            }

            // Center: Plugin Name + Version & Author underneath
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = plugin.name,
                    color = if (plugin.enabled) Color.White else Color(0xFF7E8594),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (plugin.enabled) "v${plugin.version} · by ${plugin.author}" else "Disabled · v${plugin.version}",
                    color = Color(0xFF8F96A4),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: ON/OFF Switch + Smart Settings Gear (ONLY when plugin has settings!) + Trash
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(22.dp)
                        .clip(CircleShape)
                        .background(if (plugin.enabled) PluginOrange else Color(0xFF2D323E))
                        .clickable { onToggleEnabled(!plugin.enabled) }
                        .padding(3.dp),
                    contentAlignment = if (plugin.enabled) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }

                if (plugin.settings.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .alpha(if (plugin.enabled) 1f else 0.35f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (settingsExpanded) PluginOrange.copy(alpha = 0.2f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (settingsExpanded) PluginOrange.copy(alpha = 0.65f) else Color.Transparent,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable(enabled = plugin.enabled) { onToggleSettings() },
                        contentAlignment = Alignment.Center
                    ) {
                        ForgeIcon(
                            type = ForgeIconType.SETTINGS,
                            tint = if (settingsExpanded) PluginOrange else Color(0xFF9AA1AF),
                            size = 16.dp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onRequestDelete() },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.TRASH, Color(0xFF9AA1AF), 15.dp)
                }
            }
        }

        // Expandable Plugin Settings Sub-Box
        if (settingsExpanded && plugin.enabled && plugin.settings.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0C0F15))
                    .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (plugin.description.isNotBlank()) {
                    Text(
                        text = plugin.description,
                        color = Color(0xFF9AA1AF),
                        fontSize = 11.sp
                    )
                }
                plugin.settings.forEach { s ->
                    if (s.type == "toggle") {
                        val isOn = s.value >= 0.5f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.label, color = Color(0xFFD5DAE3), fontSize = 11.5.sp)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isOn) PluginOrange.copy(alpha = 0.22f) else Color(0xFF20242E))
                                    .border(1.dp, if (isOn) PluginOrange else PluginBorder, RoundedCornerShape(6.dp))
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.TAP)
                                        onUpdateSetting(s.key, if (isOn) 0f else 1f)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (isOn) "ON" else "OFF",
                                    color = if (isOn) PluginOrange else Color(0xFF8F96A4),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = s.label,
                                color = Color(0xFFD5DAE3),
                                fontSize = 11.5.sp,
                                modifier = Modifier.widthIn(min = 76.dp, max = 110.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Slider(
                                value = s.value.coerceIn(s.min, s.max),
                                onValueChange = { onUpdateSetting(s.key, it) },
                                valueRange = s.min..s.max,
                                colors = SliderDefaults.colors(
                                    thumbColor = PluginOrange,
                                    activeTrackColor = PluginOrange,
                                    inactiveTrackColor = Color(0xFF2A2F3B)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                            )
                            Text(
                                text = "${s.value.roundToInt()}${s.unit}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.widthIn(min = 38.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
