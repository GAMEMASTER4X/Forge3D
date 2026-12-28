package com.gamemaster4x.forge3d.ui

import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamemaster4x.forge3d.data.AssetCatalog
import com.gamemaster4x.forge3d.data.AssetCategory
import com.gamemaster4x.forge3d.data.ForgeProject
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HomeTab(val label: String) {
    PROJECTS("Projects"),
    TEMPLATES("Templates"),
    BACKUPS("Backups")
}

private data class QuickTemplate(
    val title: String,
    val subtitle: String,
    val starterTypeId: Int,
    val icon: ForgeIconType
)

private val kQuickTemplates = listOf(
    QuickTemplate("Default Cube Studio", "Classic Blender-style starter cube", 0, ForgeIconType.OBJECT_PROPS),
    QuickTemplate("Sports Car Studio", "Sleek aerodynamic low-poly sports car", 14, ForgeIconType.ASSET_CAR),
    QuickTemplate("Suburban House", "Modern house with porch & chimney", 16, ForgeIconType.ASSET_HOUSE),
    QuickTemplate("Humanoid Robot", "Articulated robot with 5-finger hands", 19, ForgeIconType.ASSET_HUMAN),
    QuickTemplate("Sci-Fi Rocket", "Low-poly space rocket with 3 fins", 17, ForgeIconType.ASSET_ROCKET),
    QuickTemplate("Empty 3D Grid", "Blank scene ready for custom import", -1, ForgeIconType.WIREFRAME)
)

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
    onRequestRestoreBackup: () -> Unit
) {
    var activeTab by remember { mutableStateOf(HomeTab.PROJECTS) }
    var showCreateModal by remember { mutableStateOf(false) }
    var renamingProject by remember { mutableStateOf<ForgeProject?>(null) }
    var renameText by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF17181C), Color(0xFF1E1F24), Color(0xFF141518))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Bar (Window 1 Header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ForgeColors.PanelDark)
                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = com.gamemaster4x.forge3d.R.drawable.forge3d_topbar_logo),
                        contentDescription = "Forge3D",
                        modifier = Modifier.size(30.dp).clip(CircleShape)
                    )
                    Column {
                        Text(
                            "Forge3D",
                            color = ForgeColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Mobile 3D Studio · Phase 1.13.5",
                            color = ForgeColors.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF18191D))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HomeTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) ForgeColors.OrangeSoft else Color.Transparent)
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    tab.label,
                                    color = if (selected) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF23252C))
                            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp))
                            .clickable { onRequestRestoreBackup() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ForgeIcon(ForgeIconType.IMPORT, ForgeColors.TextPrimary, 15.dp)
                        Text("Import / Restore", color = ForgeColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ForgeColors.BlenderOrange)
                            .clickable { showCreateModal = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ForgeIcon(ForgeIconType.ADD, Color.White, 16.dp)
                        Text("New Project", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Main Content Area
            when (activeTab) {
                HomeTab.PROJECTS -> {
                    if (projects.isEmpty()) {
                        ModernSciFiHeroCard(
                            onCreateFirst = { showCreateModal = true },
                            onImportModel = { onRequestRestoreBackup() },
                            onQuickBlankScene = { onCreateProject(onRefreshSuggestedName(), -1) },
                            onQuickPrimitives = { showCreateModal = true }
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 158.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(projects, key = { it.id }) { proj ->
                                ProjectCard(
                                    project = proj,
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
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 220.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(kQuickTemplates) { tpl ->
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ForgeColors.PanelDark)
                                    .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        onCreateProject(onRefreshSuggestedName(), tpl.starterTypeId)
                                    }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1E2027))
                                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (tpl.starterTypeId >= 0) {
                                        AssetPreview3D(typeId = tpl.starterTypeId, size = 40.dp)
                                    } else {
                                        ForgeIcon(tpl.icon, ForgeColors.BlenderOrange, 22.dp)
                                    }
                                }
                                Text(tpl.title, color = ForgeColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(tpl.subtitle, color = ForgeColors.TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }

                HomeTab.BACKUPS -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF21242B))
                                .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                ForgeIcon(ForgeIconType.SHIELD_CHECK, ForgeColors.BlenderOrange, 26.dp)
                                Column {
                                    Text(
                                        "Clear-Data-Safe External Backups (.F3D)",
                                        color = ForgeColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Save any project to your phone storage as .F3D so even Android Clear Data or reinstall never deletes your 3D work.",
                                        color = ForgeColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ForgeColors.BlenderOrange)
                                    .clickable { onRequestRestoreBackup() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ForgeIcon(ForgeIconType.FOLDER_OPEN, Color.White, 15.dp)
                                Text("Restore .F3D", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 260.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(projects, key = { it.id }) { proj ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ForgeColors.PanelDark)
                                        .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(proj.name, color = ForgeColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val status = if (proj.lastBackupAt > 0L) "Backed up ${formatDateShort(proj.lastBackupAt)}" else "Local only — tap Backup"
                                        Text(status, color = if (proj.lastBackupAt > 0L) ForgeColors.AxisGreen else ForgeColors.TextSecondary, fontSize = 11.sp)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ForgeColors.OrangeSoft)
                                            .clickable { onBackupProjectF3d(proj) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        ForgeIcon(ForgeIconType.SAVE, ForgeColors.BlenderOrange, 14.dp)
                                        Text("Backup", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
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
                    .background(Color.Black.copy(alpha = 0.65f))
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
                            .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = renameText,
                            onValueChange = { if (it.length <= 40) renameText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = ForgeColors.TextPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(ForgeColors.BlenderOrange),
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
                                .background(ForgeColors.BlenderOrange)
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

@Composable
private fun ProjectCard(
    project: ForgeProject,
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

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ForgeColors.PanelDark)
            .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(14.dp))
            .clickable { onOpen() }
    ) {
        // Real 3D Last-Scene Snapshot Thumbnail (or 3D Shaded Starter Preview fallback)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF23262E), Color(0xFF1A1C22))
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
                // Subtle bottom vignette for crisp badge readability
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x44000000), Color.Transparent, Color(0x55000000))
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
                    tint = ForgeColors.BlenderOrange.copy(alpha = 0.85f),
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
                        .background(Color(0xCC1E3326))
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
                        .background(Color(0xBB18191D))
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    ForgeIcon(ForgeIconType.MORE_VERT, ForgeColors.TextPrimary, 16.dp)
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
                        text = { Text("Save Backup (.F3D)", color = ForgeColors.BlenderOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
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
                        onClick = { menuOpen = false; onDelete() }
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
                color = ForgeColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${project.objectCount} obj · ${project.triCount} tris · ${formatDateShort(project.updatedAt)}",
                color = ForgeColors.TextSecondary,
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
                        cursorBrush = SolidColor(ForgeColors.BlenderOrange),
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
                                .background(if (active) ForgeColors.BlenderOrange else Color(0xFF23252C))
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
                            .background(if (selectedStarterId == -1) ForgeColors.BlenderOrange else Color(0xFF23252C))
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
                        .border(1.dp, ForgeColors.BlenderOrange.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable { onImportExternal(projectName.trim().ifEmpty { initialName }) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ForgeIcon(ForgeIconType.IMPORT, ForgeColors.BlenderOrange, 13.dp)
                    Text("Import .OBJ/.STL/.F3D", color = ForgeColors.BlenderOrange, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                                if (picked) ForgeColors.BlenderOrange else ForgeColors.PanelBorder,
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
                        .clickable { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Cancel", color = ForgeColors.TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(ForgeColors.BlenderOrange)
                        .clickable {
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


@Composable
private fun ModernSciFiHeroCard(
    onCreateFirst: () -> Unit,
    onImportModel: () -> Unit,
    onQuickBlankScene: () -> Unit,
    onQuickPrimitives: () -> Unit
) {
    val context = LocalContext.current
    var sfxEnabled by remember { mutableStateOf(true) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    // Entrance animation for hero title & buttons
    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(1f, animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing))
    }

    // Continuous real glowing light & scanline animation
    val infinite = rememberInfiniteTransition(label = "sciFiHeroGlow")
    val glowPulse by infinite.animateFloat(
        initialValue = 0.62f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val scanPos by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanPos"
    )
    val eqWave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "eqWave"
    )

    // Sync SFX ON/OFF toggle directly with MediaPlayer play/pause + audio volume
    LaunchedEffect(sfxEnabled, mediaPlayerRef) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        try {
            if (sfxEnabled) {
                mp.setVolume(0.85f, 0.85f)
                if (!mp.isPlaying) mp.start()
            } else {
                mp.setVolume(0f, 0f)
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Throwable) {}
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                mediaPlayerRef?.stop()
                mediaPlayerRef?.release()
            } catch (_: Throwable) {}
            mediaPlayerRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0C0E13))
    ) {
        // 1. Full-Bleed CenterCrop Looping 3D Hero Video (fits every screen ratio cleanly)
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private fun applyCenterCrop(viewW: Int, viewH: Int, videoW: Int, videoH: Int) {
                            if (viewW <= 0 || viewH <= 0 || videoW <= 0 || videoH <= 0) return
                            val viewRatio = viewW.toFloat() / viewH.toFloat()
                            val videoRatio = videoW.toFloat() / videoH.toFloat()
                            val scaleX: Float
                            val scaleY: Float
                            if (videoRatio > viewRatio) {
                                scaleX = videoRatio / viewRatio
                                scaleY = 1f
                            } else {
                                scaleX = 1f
                                scaleY = viewRatio / videoRatio
                            }
                            val m = Matrix()
                            m.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
                            setTransform(m)
                        }

                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            try {
                                val mp = MediaPlayer()
                                val uri = Uri.parse("android.resource://${ctx.packageName}/${com.gamemaster4x.forge3d.R.raw.home_hero_loop}")
                                mp.setDataSource(ctx, uri)
                                mp.setSurface(Surface(st))
                                mp.isLooping = true
                                mp.setOnVideoSizeChangedListener { _, vw, vh ->
                                    applyCenterCrop(width, height, vw, vh)
                                }
                                mp.setOnPreparedListener { player ->
                                    applyCenterCrop(width, height, player.videoWidth, player.videoHeight)
                                    if (sfxEnabled) {
                                        player.setVolume(0.85f, 0.85f)
                                        player.start()
                                    } else {
                                        player.setVolume(0f, 0f)
                                        player.seekTo(1200)
                                    }
                                }
                                mp.prepareAsync()
                                mediaPlayerRef = mp
                            } catch (_: Throwable) {}
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            mediaPlayerRef?.let { mp ->
                                applyCenterCrop(w, h, mp.videoWidth, mp.videoHeight)
                            }
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            try {
                                mediaPlayerRef?.stop()
                                mediaPlayerRef?.release()
                            } catch (_: Throwable) {}
                            mediaPlayerRef = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Smooth Left-Side Dark Gradient Scrim for Razor-Sharp UI Legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xF00B0D12),
                        0.34f to Color(0xD80C0E14),
                        0.58f to Color(0x550C0E14),
                        1.0f to Color(0x180C0E14)
                    )
                )
        )

        // 3. Real Multi-Layered Glowing Sci-Fi Frame (Zero tiny ruler lines!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val ch = 18.dp.toPx()
            val inset = 6.dp.toPx()
            val arm = 36.dp.toPx()
            val orange = Color(0xFFFF8C2E)
            val glowAlpha = if (sfxEnabled) glowPulse else 0.35f

            // Clean chamfered outer frame path
            val framePath = Path().apply {
                moveTo(inset + ch, inset)
                lineTo(w - inset - ch, inset)
                lineTo(w - inset, inset + ch)
                lineTo(w - inset, h - inset - ch)
                lineTo(w - inset - ch, h - inset)
                lineTo(inset + ch, h - inset)
                lineTo(inset, h - inset - ch)
                lineTo(inset, inset + ch)
                close()
            }
            // Subtle outer titanium glow + crisp border
            drawPath(framePath, orange.copy(alpha = 0.08f * glowAlpha), style = Stroke(width = 7.dp.toPx(), join = StrokeJoin.Miter))
            drawPath(framePath, Color(0x55FFFFFF), style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Miter))

            // 4 Real Glowing Chamfered Corner Brackets (multi-pass bloom glow!)
            val corners = listOf(
                Path().apply {
                    moveTo(inset, inset + ch + arm)
                    lineTo(inset, inset + ch)
                    lineTo(inset + ch, inset)
                    lineTo(inset + ch + arm, inset)
                },
                Path().apply {
                    moveTo(w - inset - ch - arm, inset)
                    lineTo(w - inset - ch, inset)
                    lineTo(w - inset, inset + ch)
                    lineTo(w - inset, inset + ch + arm)
                },
                Path().apply {
                    moveTo(inset, h - inset - ch - arm)
                    lineTo(inset, h - inset - ch)
                    lineTo(inset + ch, h - inset)
                    lineTo(inset + ch + arm, h - inset)
                },
                Path().apply {
                    moveTo(w - inset - ch - arm, h - inset)
                    lineTo(w - inset - ch, h - inset)
                    lineTo(w - inset, h - inset - ch)
                    lineTo(w - inset, h - inset - ch - arm)
                }
            )
            corners.forEach { p ->
                drawPath(p, orange.copy(alpha = 0.14f * glowAlpha), style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, orange.copy(alpha = 0.30f * glowAlpha), style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, orange.copy(alpha = 0.96f * glowAlpha), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // Smooth gliding glowing orange scanline along bottom rail
            if (sfxEnabled) {
                val railStart = inset + ch + 20.dp.toPx()
                val railEnd = w * 0.62f
                val segW = 72.dp.toPx()
                val cx = railStart + (railEnd - railStart) * scanPos
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, orange.copy(alpha = 0.35f), orange, Color.Transparent),
                        startX = cx - segW,
                        endX = cx + segW
                    ),
                    start = Offset((cx - segW).coerceAtLeast(railStart), h - inset),
                    end = Offset((cx + segW).coerceAtMost(railEnd), h - inset),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // 4. Clean Animated Left-Side Foreground UI (Zero junk text!)
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.56f)
                .padding(start = 28.dp, end = 16.dp, top = 18.dp, bottom = 18.dp)
                .alpha(enterAnim.value)
                .offset(y = ((1f - enterAnim.value) * 14f).dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Create your first 3D world.",
                color = Color.White,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Model, shade, and animate in real time — or import .GLB, .OBJ, .STL, .ZIP & .F3D.",
                color = Color(0xFFC2C8D4),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Animated Glowing Primary CTA Button
                val ctaScale = 0.99f + 0.015f * glowPulse
                Row(
                    modifier = Modifier
                        .scale(if (sfxEnabled) ctaScale else 1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFF8C2E), Color(0xFFFF6E1A))
                            )
                        )
                        .border(
                            width = 1.2.dp,
                            color = Color(0xFFFFC178).copy(alpha = 0.55f * glowPulse),
                            shape = RoundedCornerShape(11.dp)
                        )
                        .clickable { onCreateFirst() }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ForgeIcon(ForgeIconType.ADD, Color.White, 16.dp)
                    Text(
                        "Create First Project",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Secondary Sleek Glass Import Button
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xCC1B1E27))
                        .border(
                            width = 1.dp,
                            color = Color(0x55FFFFFF),
                            shape = RoundedCornerShape(11.dp)
                        )
                        .clickable { onImportModel() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ForgeIcon(ForgeIconType.IMPORT, Color.White, 15.dp)
                    Text(
                        "Import 3D Model",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Compact Quick-Start Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeroQuickChip("Blank Scene", ForgeIconType.WIREFRAME, onQuickBlankScene)
                HeroQuickChip("3D Primitives", ForgeIconType.OBJECT_PROPS, onQuickPrimitives)
                HeroQuickChip("Import .GLB / .ZIP", ForgeIconType.IMPORT, onImportModel)
            }
        }

        // 5. Bottom-Right Angled Sci-Fi Dock — Workable SFX ON / OFF Toggle (Starts/Pauses Video + Audio)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 12.dp))
                .background(Color(0xE810131A))
                .border(
                    width = 1.2.dp,
                    color = if (sfxEnabled) ForgeColors.BlenderOrange.copy(alpha = 0.85f * glowPulse) else Color(0x5598A2B3),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 12.dp)
                )
                .clickable { sfxEnabled = !sfxEnabled }
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Live animated equalizer bars when SFX ON
                Canvas(modifier = Modifier.size(width = 18.dp, height = 14.dp)) {
                    val bars = 4
                    val bw = 2.5.dp.toPx()
                    val gap = (size.width - bars * bw) / (bars - 1)
                    val col = if (sfxEnabled) Color(0xFFFF8C2E) else Color(0xFF6B7280)
                    for (i in 0 until bars) {
                        val frac = if (sfxEnabled) {
                            (0.28f + 0.72f * (0.5f + 0.5f * kotlin.math.sin(eqWave + i * 1.35f).toFloat()))
                        } else {
                            0.22f
                        }
                        val bh = size.height * frac
                        val x = i * (bw + gap)
                        val y = (size.height - bh) / 2f
                        drawLine(col, Offset(x + bw / 2f, y), Offset(x + bw / 2f, y + bh), bw, StrokeCap.Round)
                    }
                }
                Text(
                    text = if (sfxEnabled) "SFX ON" else "SFX OFF",
                    color = if (sfxEnabled) ForgeColors.BlenderOrange else ForgeColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun HeroQuickChip(
    label: String,
    icon: ForgeIconType,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xB8171A22))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        ForgeIcon(icon, Color(0xFFD0D6E2), 13.dp)
        Text(
            text = label,
            color = Color(0xFFD0D6E2),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}
