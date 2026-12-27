package com.gamemaster4x.forge3d.ui

import android.graphics.BitmapFactory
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
                            "Mobile 3D Studio · Phase 1.13.4",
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
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ForgeColors.PanelDark.copy(alpha = 0.6f))
                                .border(1.dp, ForgeColors.PanelBorder, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AssetPreview3D(typeId = 0, size = 60.dp)
                                Text(
                                    "No 3D Projects Yet",
                                    color = ForgeColors.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Create a new project or restore an existing .F3D / .OBJ / .STL file.",
                                    color = ForgeColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ForgeColors.BlenderOrange)
                                            .clickable { showCreateModal = true }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ForgeIcon(ForgeIconType.ADD, Color.White, 16.dp)
                                        Text("Create First Project", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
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
