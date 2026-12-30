package com.gamemaster4x.forge3d.ui.modules

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import java.io.File
import kotlin.math.roundToInt

private val PluginCardBg = Color(0xD613161E)
private val PluginBorder = Color(0x28FFFFFF)
private val PluginOrange = Color(0xFFFF8C2E)

/**
 * Modular Home Screen Plugins Manager (Phase 1.13.6 Part 2).
 * Displays plugin icon.png logo on left, name + version/author underneath,
 * ON/OFF switch, expandable Settings gear (sliders/toggles), and Uninstall icon.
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
                    val settingsOpen = expandedSettingsIds.contains(plugin.id)
                    PluginCard(
                        plugin = plugin,
                        settingsExpanded = settingsOpen,
                        onToggleEnabled = { next ->
                            ForgeSoundEngine.play(UiSfx.TAB)
                            onTogglePlugin(plugin.id, next)
                        },
                        onToggleSettings = {
                            ForgeSoundEngine.play(UiSfx.TAP)
                            expandedSettingsIds = if (settingsOpen) {
                                expandedSettingsIds - plugin.id
                            } else {
                                expandedSettingsIds + plugin.id
                            }
                        },
                        onUpdateSetting = { key, value ->
                            onUpdatePluginSetting(plugin.id, key, value)
                        },
                        onUninstall = {
                            ForgeSoundEngine.play(UiSfx.DELETE)
                            expandedSettingsIds = expandedSettingsIds - plugin.id
                            onUninstallPlugin(plugin.id)
                        }
                    )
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
    onUninstall: () -> Unit
) {
    val logoBitmap = remember(plugin.iconPath) {
        val p = plugin.iconPath
        if (!p.isNullOrBlank() && File(p).exists()) {
            try {
                BitmapFactory.decodeFile(p)?.asImageBitmap()
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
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
                    color = if (plugin.enabled) Color.White else Color(0xFF9AA1AF),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "v${plugin.version} · by ${plugin.author}",
                    color = Color(0xFF8F96A4),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: ON/OFF Switch + Settings Gear + Trash
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Sleek Custom Orange Pill Toggle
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

                // Settings Gear (only highlights if plugin has settings or expanded)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (settingsExpanded) PluginOrange.copy(alpha = 0.2f) else Color.Transparent
                        )
                        .border(
                            1.dp,
                            if (settingsExpanded) PluginOrange.copy(alpha = 0.65f) else Color.Transparent,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onToggleSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(
                        type = ForgeIconType.SETTINGS,
                        tint = if (settingsExpanded) PluginOrange else Color(0xFF9AA1AF),
                        size = 16.dp
                    )
                }

                // Uninstall Trash
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onUninstall() },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.TRASH, Color(0xFF9AA1AF), 15.dp)
                }
            }
        }

        // Expandable Plugin Settings Sub-Box
        if (settingsExpanded) {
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
                if (plugin.settings.isEmpty()) {
                    Text(
                        text = "No configurable settings for this plugin.",
                        color = Color(0xFF777E8C),
                        fontSize = 11.sp
                    )
                } else {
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
                                        .border(
                                            1.dp,
                                            if (isOn) PluginOrange else PluginBorder,
                                            RoundedCornerShape(6.dp)
                                        )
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
}
