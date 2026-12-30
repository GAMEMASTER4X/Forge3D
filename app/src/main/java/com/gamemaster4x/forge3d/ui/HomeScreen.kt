package com.gamemaster4x.forge3d.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamemaster4x.forge3d.audio.ForgeSoundEngine
import com.gamemaster4x.forge3d.audio.UiSfx
import com.gamemaster4x.forge3d.data.AssetCatalog
import com.gamemaster4x.forge3d.data.AssetCategory
import com.gamemaster4x.forge3d.data.ForgeProject
import com.gamemaster4x.forge3d.data.InstalledPlugin
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.modules.PluginsManagerTab
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeTab(val label: String) {
    PROJECTS("Projects"),
    TEMPLATES("Templates"),
    BACKUPS("Backups"),
    PLUGINS("Plugins")
}

private enum class TemplateFilter(val label: String) {
    ALL("All"),
    VEHICLES("Vehicles"),
    ARCH("Arch"),
    CHARACTERS("Characters")
}

private data class QuickTemplate(
    val title: String,
    val subtitle: String,
    val starterTypeId: Int,
    val icon: ForgeIconType,
    val filter: TemplateFilter,
    val badge: String
)

private val kQuickTemplates = listOf(
    QuickTemplate("Default Cube Studio", "Classic Blender-style starter cube", 0, ForgeIconType.OBJECT_PROPS, TemplateFilter.ALL, "Studio"),
    QuickTemplate("Sports Car Studio", "Sleek aerodynamic low-poly sports car", 14, ForgeIconType.ASSET_CAR, TemplateFilter.VEHICLES, "Vehicles"),
    QuickTemplate("Suburban House", "Modern house with porch & chimney", 16, ForgeIconType.ASSET_HOUSE, TemplateFilter.ARCH, "Arch"),
    QuickTemplate("Humanoid Robot", "Articulated robot with 5-finger hands", 19, ForgeIconType.ASSET_HUMAN, TemplateFilter.CHARACTERS, "Characters"),
    QuickTemplate("Sci-Fi Rocket", "Low-poly space rocket with 3 fins", 17, ForgeIconType.ASSET_ROCKET, TemplateFilter.VEHICLES, "Vehicles"),
    QuickTemplate("Empty 3D Grid", "Blank scene ready for custom import", -1, ForgeIconType.WIREFRAME, TemplateFilter.ALL, "Blank")
)

private val ElectricOrange = Color(0xFFFF8C2E)
private val ElectricOrangeDeep = Color(0xFFE86600)
private val ElectricOrangeCore = Color(0xFFFFD4A8)
private val ObsidianTop = Color(0xFF0A0C10)
private val ObsidianMid = Color(0xFF10131A)
private val ObsidianDeep = Color(0xFF07090D)
private val GlassCardBg = Color(0xD613161E)
private val GlassBorder = Color(0x28FFFFFF)

@Composable
fun HomeScreen(
    projects: List<ForgeProject>,
    suggestedProjectName: String,
    onRefreshSuggestedName: () -> String,
    onCreateProject: (name: String, starterTypeId: Int) -> Unit,
    onOpenProject: (ForgeProject) -> Unit,
    onRenameProject: (ForgeProject, String) -> Unit,
    onDuplicateProject: (ForgeProject) -> Unit,
    onDeleteProject: (ForgeProject) -> Unit,
    onBackupProjectF3d: (ForgeProject) -> Unit,
    onExportProjectObj: (ForgeProject) -> Unit,
    onRequestImportFile: (projectName: String) -> Unit,
    onRequestRestoreBackup: () -> Unit,
    plugins: List<InstalledPlugin> = emptyList(),
    onRequestInstallPlugin: () -> Unit = {},
    onTogglePlugin: (String, Boolean) -> Unit = { _, _ -> },
    onUpdatePluginSetting: (String, String, Float) -> Unit = { _, _, _ -> },
    onUninstallPlugin: (String) -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(HomeTab.PROJECTS) }
    var templateFilter by remember { mutableStateOf(TemplateFilter.ALL) }
    var showCreateModal by remember { mutableStateOf(false) }
    var renamingProject by remember { mutableStateOf<ForgeProject?>(null) }
    var renameText by remember { mutableStateOf("") }

    val isEmptyHero = activeTab == HomeTab.PROJECTS && projects.isEmpty()

    // Lightweight 60 FPS GPU-accelerated studio animations (zero video decoding lag!)
    val infinite = rememberInfiniteTransition(label = "concept3StudioAnim")
    val glowPulse by infinite.animateFloat(
        initialValue = 0.68f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val slashTravel by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slashTravel"
    )
    val kenBurnsScale by infinite.animateFloat(
        initialValue = 1.00f,
        targetValue = 1.048f,
        animationSpec = infiniteRepeatable(
            animation = tween(9500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "kenBurnsScale"
    )
    val kenBurnsShift by infinite.animateFloat(
        initialValue = -8f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(9500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "kenBurnsShift"
    )
    val emberDrift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "emberDrift"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(ObsidianTop, ObsidianMid, ObsidianDeep)
                )
            )
    ) {
        // 1. Background Studio Layer
        if (isEmptyHero) {
            Concept3HeroBackdrop(
                glowPulse = glowPulse,
                slashTravel = slashTravel,
                kenBurnsScale = kenBurnsScale,
                kenBurnsShift = kenBurnsShift,
                emberDrift = emberDrift
            )
        } else {
            Concept3AmbientBackdrop(
                glowPulse = glowPulse,
                slashTravel = slashTravel,
                emberDrift = emberDrift
            )
        }

        // 2. Foreground Unified Layout (No boxed top bar, zero duplicate buttons!)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Unified Inline Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Brand Logo + Divider + Inline Tabs
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                            contentDescription = "Forge3D",
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                        )
                        Text(
                            text = "Forge3D",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        )
                    }

                    // Clean vertical divider
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(18.dp)
                            .background(Color.White.copy(alpha = 0.20f))
                    )

                    // Inline Tabs with Glowing Orange Underline
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        HomeTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.TAB)
                                        activeTab = tab
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) ElectricOrange else Color(0xFF9AA1AF),
                                    fontSize = 13.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (selected) 46.dp else 0.dp)
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (selected) {
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        ElectricOrange.copy(alpha = 0.55f),
                                                        ElectricOrangeCore,
                                                        ElectricOrange.copy(alpha = 0.55f)
                                                    )
                                                )
                                            } else {
                                                SolidColor(Color.Transparent)
                                            }
                                        )
                                )
                            }
                        }

                        // Subtle Sound SFX ON/OFF Lucide Toggle
                        val sfxOn = ForgeSoundEngine.isEnabled
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sfxOn) ElectricOrange.copy(alpha = 0.14f) else Color(0x88161A22))
                                .border(
                                    1.dp,
                                    if (sfxOn) ElectricOrange.copy(alpha = 0.42f) else GlassBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { ForgeSoundEngine.toggleEnabled() },
                            contentAlignment = Alignment.Center
                        ) {
                            ForgeIcon(
                                type = if (sfxOn) ForgeIconType.VOLUME_ON else ForgeIconType.VOLUME_OFF,
                                tint = if (sfxOn) ElectricOrange else Color(0xFF7B8290),
                                size = 14.dp
                            )
                        }
                    }
                }

                // Right: Contextual Actions ONLY (hidden on 0-Project Hero to avoid duplicates!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        activeTab == HomeTab.PROJECTS && projects.isNotEmpty() -> {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xB8181C24))
                                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.TAP)
                                        onRequestRestoreBackup()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ForgeIcon(ForgeIconType.IMPORT, Color.White, 14.dp)
                                Text("Import", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.horizontalGradient(listOf(ElectricOrange, ElectricOrangeDeep))
                                    )
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.MODAL)
                                        showCreateModal = true
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                ForgeIcon(ForgeIconType.ADD, Color.White, 15.dp)
                                Text("New Project", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        activeTab == HomeTab.TEMPLATES -> {
                            TemplateFilter.entries.forEach { f ->
                                val active = templateFilter == f
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(
                                            if (active) ElectricOrange.copy(alpha = 0.22f) else Color(0xA6161A22)
                                        )
                                        .border(
                                            1.dp,
                                            if (active) ElectricOrange.copy(alpha = 0.85f) else GlassBorder,
                                            RoundedCornerShape(20.dp)
                                        )
                                        .clickable {
                                            ForgeSoundEngine.play(UiSfx.TAB)
                                            templateFilter = f
                                        }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = f.label,
                                        color = if (active) ElectricOrangeCore else Color(0xFFB3BAC6),
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        activeTab == HomeTab.BACKUPS -> {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.horizontalGradient(listOf(ElectricOrange, ElectricOrangeDeep))
                                    )
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.TAP)
                                        onRequestRestoreBackup()
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ForgeIcon(ForgeIconType.FOLDER_OPEN, Color.White, 14.dp)
                                Text("Restore Backup", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        activeTab == HomeTab.PLUGINS -> {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.horizontalGradient(listOf(ElectricOrange, ElectricOrangeDeep))
                                    )
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                                        onRequestInstallPlugin()
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                ForgeIcon(ForgeIconType.ADD, Color.White, 15.dp)
                                Text("Install .F3P", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Main Content Area
            when (activeTab) {
                HomeTab.PROJECTS -> {
                    if (projects.isEmpty()) {
                        Concept3HeroContent(
                            onCreateFirst = {
                                ForgeSoundEngine.play(UiSfx.MODAL)
                                showCreateModal = true
                            },
                            onImportModel = {
                                ForgeSoundEngine.play(UiSfx.TAP)
                                onRequestRestoreBackup()
                            }
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 166.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            itemsIndexed(projects, key = { _, p -> p.id }) { idx, proj ->
                                ProjectCard(
                                    project = proj,
                                    isFeatured = idx == 0,
                                    glowPulse = glowPulse,
                                    onOpen = { onOpenProject(proj) },
                                    onRename = {
                                        renamingProject = proj
                                        renameText = proj.name
                                    },
                                    onBackupF3d = { onBackupProjectF3d(proj) },
                                    onExportObj = { onExportProjectObj(proj) },
                                    onDuplicate = { onDuplicateProject(proj) },
                                    onDelete = { onDeleteProject(proj) }
                                )
                            }
                        }
                    }
                }

                HomeTab.TEMPLATES -> {
                    val filteredTemplates = remember(templateFilter) {
                        if (templateFilter == TemplateFilter.ALL) {
                            kQuickTemplates
                        } else {
                            kQuickTemplates.filter { it.filter == templateFilter }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 215.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(filteredTemplates) { tpl ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GlassCardBg)
                                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                                        onCreateProject(onRefreshSuggestedName(), tpl.starterTypeId)
                                    }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF1A1E28))
                                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (tpl.starterTypeId >= 0) {
                                            AssetPreview3D(typeId = tpl.starterTypeId, size = 44.dp)
                                        } else {
                                            ForgeIcon(tpl.icon, ElectricOrange, 24.dp)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ElectricOrange.copy(alpha = 0.16f))
                                            .border(1.dp, ElectricOrange.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = tpl.badge,
                                            color = ElectricOrange,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = tpl.title,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tpl.subtitle,
                                        color = Color(0xFF9AA1AF),
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                HomeTab.BACKUPS -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Dashed Quick-Import & Restore Banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xB8151922))
                                .clickable {
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    onRequestRestoreBackup()
                                }
                        ) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val strokePx = 1.4.dp.toPx()
                                val radiusPx = 14.dp.toPx()
                                drawRoundRect(
                                    color = ElectricOrange.copy(alpha = 0.65f * glowPulse),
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
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ElectricOrange.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ForgeIcon(ForgeIconType.SHIELD_CHECK, ElectricOrange, 22.dp)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Tap to Import .F3D / .GLB / .OBJ / .STL / .ZIP Bundle",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Clear-Data-Safe external backups — save .F3D files to phone storage so reinstall never loses your 3D work.",
                                            color = Color(0xFF9AA1AF),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                ForgeIcon(ForgeIconType.IMPORT, ElectricOrange, 18.dp)
                            }
                        }

                        if (projects.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GlassCardBg)
                                    .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No local projects yet — create a project or tap above to restore an .F3D backup.",
                                    color = Color(0xFF9AA1AF),
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 270.dp),
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                items(projects, key = { it.id }) { proj ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(GlassCardBg)
                                            .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = proj.name,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val status = if (proj.lastBackupAt > 0L) {
                                                "Backed up ${formatDateShort(proj.lastBackupAt)}"
                                            } else {
                                                "Local only · ${proj.objectCount} obj"
                                            }
                                            Text(
                                                text = status,
                                                color = if (proj.lastBackupAt > 0L) ForgeColors.AxisGreen else Color(0xFF8F96A4),
                                                fontSize = 10.5.sp
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF1E222D))
                                                    .border(1.dp, GlassBorder, RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        ForgeSoundEngine.play(UiSfx.TAP)
                                                        onExportProjectObj(proj)
                                                    }
                                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                            ) {
                                                Text(".OBJ", color = Color(0xFFD0D5DF), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(ElectricOrange.copy(alpha = 0.18f))
                                                    .border(1.dp, ElectricOrange.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        ForgeSoundEngine.play(UiSfx.PRIMARY)
                                                        onBackupProjectF3d(proj)
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                ForgeIcon(ForgeIconType.SAVE, ElectricOrange, 13.dp)
                                                Text("Backup", color = ElectricOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HomeTab.PLUGINS -> {
                    PluginsManagerTab(
                        plugins = plugins,
                        glowPulse = glowPulse,
                        onRequestInstallPlugin = onRequestInstallPlugin,
                        onTogglePlugin = onTogglePlugin,
                        onUpdatePluginSetting = onUpdatePluginSetting,
                        onUninstallPlugin = onUninstallPlugin
                    )
                }
            }
        }

        // Window 2: Create New Project Modal
        if (showCreateModal) {
            CreateNewProjectModal(
                initialName = suggestedProjectName,
                onGenerateFreshName = onRefreshSuggestedName,
                onDismiss = { showCreateModal = false },
                onCreate = { name, starterType ->
                    showCreateModal = false
                    onCreateProject(name, starterType)
                },
                onImportExternal = { name ->
                    showCreateModal = false
                    onRequestImportFile(name)
                }
            )
        }

        // Quick Rename Dialog for Home Screen
        val target = renamingProject
        if (target != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .clickable { renamingProject = null },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(340.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ForgeColors.PanelElevated)
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                        .clickable(enabled = false) {}
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Rename Project", color = ForgeColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF18191D))
                            .border(1.dp, ElectricOrange.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = renameText,
                            onValueChange = { if (it.length <= 40) renameText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(ElectricOrange),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { renamingProject = null }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text("Cancel", color = ForgeColors.TextSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ElectricOrange)
                                .clickable {
                                    if (renameText.isNotBlank()) onRenameProject(target, renameText)
                                    renamingProject = null
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text("Save", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Concept 3 Diagonal-Split Hero Backdrop:
 * - Right side: Watermark-free 2K WebP supercar artwork with 60 FPS GPU Ken Burns drift
 * - Left side: Deep matte obsidian + subtle giant "3D" editorial watermark
 * - Center diagonal: Animated multi-layered glowing electric-orange slash beam + floating embers
 */
@Composable
private fun Concept3HeroBackdrop(
    glowPulse: Float,
    slashTravel: Float,
    kenBurnsScale: Float,
    kenBurnsShift: Float,
    emberDrift: Float
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Right-side 2K Supercar Artwork (Watermark-free WebP, 60 FPS Ken Burns)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.64f)
                .align(Alignment.CenterEnd)
        ) {
            Image(
                painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.home_hero_car),
                contentDescription = "Forge3D Studio Showcase",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = kenBurnsScale
                        scaleY = kenBurnsScale
                        translationX = kenBurnsShift
                    }
            )
            // Subtle top & edge vignette for crisp header contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0x99080A0E),
                            0.24f to Color(0x18080A0E),
                            0.82f to Color(0x14080A0E),
                            1.0f to Color(0x88080A0E)
                        )
                    )
            )
        }

        // 2. Left Diagonal Obsidian Mask + Subtle Giant "3D" Watermark + Glowing Slash Beams
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topX = w * 0.54f
            val botX = w * 0.43f

            // Fill left polygon cleanly with deep obsidian studio gradient
            val leftMask = Path().apply {
                moveTo(0f, 0f)
                lineTo(topX, 0f)
                lineTo(botX, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = leftMask,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0A0C10), Color(0xFF0F1218), Color(0xFF0B0D12)),
                    start = Offset(0f, 0f),
                    end = Offset(topX, h)
                )
            )

            // Soft warm ambient bleed right across the diagonal edge
            drawLine(
                brush = Brush.linearGradient(
                    listOf(
                        ElectricOrange.copy(alpha = 0.0f),
                        ElectricOrange.copy(alpha = 0.24f * glowPulse),
                        ElectricOrange.copy(alpha = 0.06f)
                    ),
                    start = Offset(topX, 0f),
                    end = Offset(botX, h)
                ),
                start = Offset(topX, 0f),
                end = Offset(botX, h),
                strokeWidth = 34.dp.toPx(),
                cap = StrokeCap.Butt
            )

            // Mid neon orange glow beam
            drawLine(
                brush = Brush.linearGradient(
                    listOf(
                        ElectricOrange.copy(alpha = 0.25f),
                        ElectricOrange.copy(alpha = 0.85f * glowPulse),
                        ElectricOrange.copy(alpha = 0.45f)
                    ),
                    start = Offset(topX, 0f),
                    end = Offset(botX, h)
                ),
                start = Offset(topX, 0f),
                end = Offset(botX, h),
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Butt
            )

            // Razor-sharp core light beam
            drawLine(
                brush = Brush.linearGradient(
                    listOf(
                        ElectricOrange.copy(alpha = 0.7f),
                        ElectricOrangeCore,
                        ElectricOrange
                    ),
                    start = Offset(topX, 0f),
                    end = Offset(botX, h)
                ),
                start = Offset(topX, 0f),
                end = Offset(botX, h),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Butt
            )

            // Secondary parallel accent slash (offset right by 10dp)
            val off = 10.dp.toPx()
            drawLine(
                color = ElectricOrange.copy(alpha = 0.35f * glowPulse),
                start = Offset(topX + off, h * 0.08f),
                end = Offset(botX + off, h * 0.78f),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Animated traveling bright energy pulse along the diagonal slash
            val t0 = (slashTravel - 0.14f).coerceIn(0f, 1f)
            val t1 = slashTravel.coerceIn(0f, 1f)
            if (t1 > t0) {
                val p0 = Offset(topX + (botX - topX) * t0, h * t0)
                val p1 = Offset(topX + (botX - topX) * t1, h * t1)
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(Color.Transparent, ElectricOrangeCore, Color.Transparent),
                        start = p0,
                        end = p1
                    ),
                    start = p0,
                    end = p1,
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Subtle 60 FPS floating orange studio embers on right side
            val emberSeeds = floatArrayOf(0.52f, 0.58f, 0.64f, 0.71f, 0.78f, 0.85f, 0.91f, 0.61f, 0.74f, 0.88f)
            for (i in emberSeeds.indices) {
                val phase = (emberDrift + i * 0.113f) % 1f
                val ex = w * emberSeeds[i] + (phase - 0.5f) * 28f
                val ey = h * (1.05f - phase * 1.1f)
                val fade = (1f - kotlin.math.abs(phase - 0.5f) * 2f).coerceIn(0f, 1f)
                val r = (1.6f + (i % 3) * 0.9f).dp.toPx()
                drawCircle(
                    color = ElectricOrange.copy(alpha = 0.42f * fade * glowPulse),
                    radius = r * 2.2f,
                    center = Offset(ex, ey)
                )
                drawCircle(
                    color = ElectricOrangeCore.copy(alpha = 0.75f * fade),
                    radius = r * 0.75f,
                    center = Offset(ex, ey)
                )
            }
        }

        // 3. Subtle Giant "3D" Editorial Watermark on Left Side (Zero image watermark!)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.48f)
                .align(Alignment.CenterStart),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "3D",
                color = Color.White.copy(alpha = 0.032f),
                fontSize = 185.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-8).sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = (-8).dp, y = 12.dp)
            )
        }
    }
}

/**
 * 100% Procedural Watermark-Free Dark Obsidian Studio Backdrop for 1+ Projects, Templates & Backups.
 */
@Composable
private fun Concept3AmbientBackdrop(
    glowPulse: Float,
    slashTravel: Float,
    emberDrift: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Subtle warm studio rim glow in top-right corner
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ElectricOrange.copy(alpha = 0.12f * glowPulse),
                    ElectricOrange.copy(alpha = 0.03f),
                    Color.Transparent
                ),
                center = Offset(w * 0.88f, h * 0.12f),
                radius = w * 0.42f
            ),
            radius = w * 0.42f,
            center = Offset(w * 0.88f, h * 0.12f)
        )

        // Subtle diagonal architectural accent beam on far right
        val topX = w * 0.92f
        val botX = w * 0.76f
        drawLine(
            brush = Brush.linearGradient(
                listOf(
                    ElectricOrange.copy(alpha = 0.22f * glowPulse),
                    ElectricOrange.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                start = Offset(topX, 0f),
                end = Offset(botX, h)
            ),
            start = Offset(topX, 0f),
            end = Offset(botX, h),
            strokeWidth = 2.dp.toPx()
        )
        drawLine(
            color = ElectricOrange.copy(alpha = 0.08f * glowPulse),
            start = Offset(topX + 12.dp.toPx(), 0f),
            end = Offset(botX + 12.dp.toPx(), h),
            strokeWidth = 1.dp.toPx()
        )

        // Traveling pulse on accent beam
        val t0 = (slashTravel - 0.16f).coerceIn(0f, 1f)
        val t1 = slashTravel.coerceIn(0f, 1f)
        if (t1 > t0) {
            val p0 = Offset(topX + (botX - topX) * t0, h * t0)
            val p1 = Offset(topX + (botX - topX) * t1, h * t1)
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, ElectricOrange.copy(alpha = 0.45f), Color.Transparent),
                    start = p0,
                    end = p1
                ),
                start = p0,
                end = p1,
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Minimal floating micro-embers (keeps grid cards razor-sharp)
        val seeds = floatArrayOf(0.15f, 0.42f, 0.73f, 0.86f, 0.94f)
        for (i in seeds.indices) {
            val phase = (emberDrift + i * 0.21f) % 1f
            val ex = w * seeds[i]
            val ey = h * (1.05f - phase * 1.1f)
            val fade = (1f - kotlin.math.abs(phase - 0.5f) * 2f).coerceIn(0f, 1f)
            drawCircle(
                color = ElectricOrange.copy(alpha = 0.24f * fade * glowPulse),
                radius = 2.dp.toPx(),
                center = Offset(ex, ey)
            )
        }
    }
}

@Composable
private fun Concept3HeroContent(
    onCreateFirst: () -> Unit,
    onImportModel: () -> Unit
) {
    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.49f)
                .padding(start = 8.dp)
                .alpha(enterAnim.value)
                .graphicsLayer {
                    translationY = (1f - enterAnim.value) * 16f
                },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "CREATE.\nSHADE.\nRENDER.",
                color = Color.White,
                fontSize = 35.sp,
                lineHeight = 37.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.6).sp
            )

            Text(
                text = "Mobile 3D Studio · .GLB, .OBJ, .STL, .ZIP & .F3D",
                color = Color(0xFFA0A7B4),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.horizontalGradient(listOf(ElectricOrange, ElectricOrangeDeep))
                        )
                        .border(1.dp, ElectricOrangeCore.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                        .clickable { onCreateFirst() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ForgeIcon(ForgeIconType.ADD, Color.White, 16.dp)
                    Text("New Project", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xCC161A22))
                        .border(1.dp, Color(0x38FFFFFF), RoundedCornerShape(11.dp))
                        .clickable { onImportModel() }
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ForgeIcon(ForgeIconType.IMPORT, Color.White, 15.dp)
                    Text("Import Model", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: ForgeProject,
    isFeatured: Boolean,
    glowPulse: Float,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onBackupF3d: () -> Unit,
    onExportObj: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    // Live Last-Scene 3D Viewport Thumbnail (auto-captured on Save / Exit)
    val thumbBitmap = remember(project.thumbnailPath, project.updatedAt) {
        val path = project.thumbnailPath
        if (!path.isNullOrBlank() && File(path).exists()) {
            try {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    val cardBorderModifier = if (isFeatured) {
        Modifier.border(
            width = 1.25.dp,
            brush = Brush.linearGradient(
                listOf(
                    ElectricOrange.copy(alpha = 0.92f * glowPulse),
                    ElectricOrange.copy(alpha = 0.35f),
                    Color(0x33FFFFFF)
                )
            ),
            shape = RoundedCornerShape(14.dp)
        )
    } else {
        Modifier.border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(GlassCardBg)
            .then(cardBorderModifier)
            .clickable {
                ForgeSoundEngine.play(UiSfx.PRIMARY)
                onOpen()
            }
    ) {
        // Real 3D Last-Scene Snapshot Thumbnail (or 3D Shaded Starter Preview fallback)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1F232C), Color(0xFF14171E))
                    )
                )
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap,
                    contentDescription = project.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x44000000), Color.Transparent, Color(0x5A000000))
                            )
                        )
                )
            } else if (project.starterTypeId >= 0) {
                AssetPreview3D(
                    typeId = project.starterTypeId,
                    size = 64.dp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                ForgeIcon(
                    type = ForgeIconType.WIREFRAME,
                    tint = ElectricOrange.copy(alpha = 0.85f),
                    size = 38.dp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (project.lastBackupAt > 0L) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC1B3124))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ForgeIcon(ForgeIconType.SHIELD_CHECK, ForgeColors.AxisGreen, 11.dp)
                    Text("Backed up", color = ForgeColors.AxisGreen, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                }
            }

            Box(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xC012151C))
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.MODAL)
                            menuOpen = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.MORE_VERT, Color.White, 16.dp)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.background(ForgeColors.PanelElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Open in Studio", color = ForgeColors.TextPrimary, fontSize = 12.sp) },
                        onClick = { menuOpen = false; onOpen() }
                    )
                    DropdownMenuItem(
                        text = { Text("Save Backup (.F3D)", color = ElectricOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        onClick = { menuOpen = false; onBackupF3d() }
                    )
                    DropdownMenuItem(
                        text = { Text("Export .OBJ", color = ForgeColors.TextPrimary, fontSize = 12.sp) },
                        onClick = { menuOpen = false; onExportObj() }
                    )
                    DropdownMenuItem(
                        text = { Text("Rename", color = ForgeColors.TextPrimary, fontSize = 12.sp) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate", color = ForgeColors.TextPrimary, fontSize = 12.sp) },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = ForgeColors.AxisRed, fontSize = 12.sp) },
                        onClick = { menuOpen = false; ForgeSoundEngine.play(UiSfx.DELETE); onDelete() }
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                project.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${project.objectCount} obj · ${project.triCount} tris · ${formatDateShort(project.updatedAt)}",
                color = Color(0xFF939AA8),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CreateNewProjectModal(
    initialName: String,
    onGenerateFreshName: () -> String,
    onDismiss: () -> Unit,
    onCreate: (name: String, starterTypeId: Int) -> Unit,
    onImportExternal: (name: String) -> Unit
) {
    var projectName by remember { mutableStateOf(initialName) }
    var selectedCategory by remember { mutableStateOf(AssetCategory.SHAPES_3D) }
    var selectedStarterId by remember { mutableIntStateOf(0) } // 0 = Cube, -1 = Empty
    val starterCategories = remember {
        listOf(AssetCategory.SHAPES_3D, AssetCategory.SHAPES_2D, AssetCategory.LOW_POLY)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 500.dp, max = 620.dp)
                .heightIn(max = 380.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ForgeColors.PanelElevated)
                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(18.dp))
                .clickable(enabled = false) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Create New Project", color = ForgeColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 18.dp, Modifier.clickable { onDismiss() })
            }

            // Project Name Input (10-digit unique auto-name)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF17181C))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    BasicTextField(
                        value = projectName,
                        onValueChange = { if (it.length <= 40) projectName = it },
                        singleLine = true,
                        textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(ElectricOrange),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF23252C))
                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                        .clickable { projectName = onGenerateFreshName() }
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                ) {
                    Text("New ID", color = ForgeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Category Tabs + Import Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    starterCategories.forEach { cat ->
                        val active = selectedCategory == cat && selectedStarterId != -1
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) ElectricOrange else Color(0xFF23252C))
                                .clickable {
                                    selectedCategory = cat
                                    if (selectedStarterId == -1) {
                                        selectedStarterId = AssetCatalog.byCategory(cat).first().typeId
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                cat.title,
                                color = if (active) Color.White else ForgeColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selectedStarterId == -1) ElectricOrange else Color(0xFF23252C))
                            .clickable { selectedStarterId = -1 }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "Empty",
                            color = if (selectedStarterId == -1) Color.White else ForgeColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForgeColors.OrangeSoft)
                        .border(1.dp, ElectricOrange.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable { onImportExternal(projectName.trim().ifEmpty { initialName }) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ForgeIcon(ForgeIconType.IMPORT, ElectricOrange, 13.dp)
                    Text("Import .GLB/.OBJ/.STL/.F3D", color = ElectricOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Real 3D Shaded Asset Grid
            val items = AssetCatalog.byCategory(selectedCategory)
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items) { item ->
                    val picked = selectedStarterId == item.typeId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (picked) ForgeColors.OrangeSoft else Color(0xFF202228))
                            .border(
                                1.dp,
                                if (picked) ElectricOrange else ForgeColors.PanelBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedStarterId = item.typeId }
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AssetPreview3D(typeId = item.typeId, size = 38.dp)
                        Text(item.name, color = ForgeColors.TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Footer Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF23252C))
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.CLOSE)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Cancel", color = ForgeColors.TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(ElectricOrange)
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.PRIMARY)
                            onCreate(projectName.trim().ifEmpty { initialName }, selectedStarterId)
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Create & Open", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun formatDateShort(epochMs: Long): String {
    return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(epochMs))
}
