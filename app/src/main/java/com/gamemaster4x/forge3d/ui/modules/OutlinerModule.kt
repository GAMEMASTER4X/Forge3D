package com.gamemaster4x.forge3d.ui.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gamemaster4x.forge3d.NativeEngine
import com.gamemaster4x.forge3d.SceneObjectInfo
import com.gamemaster4x.forge3d.SceneSnapshot
import com.gamemaster4x.forge3d.audio.ForgeSoundEngine
import com.gamemaster4x.forge3d.audio.UiSfx
import com.gamemaster4x.forge3d.ui.icons.ForgeIcon
import com.gamemaster4x.forge3d.ui.icons.ForgeIconType
import com.gamemaster4x.forge3d.ui.theme.ForgeColors

private enum class OutlinerFilter(val label: String) {
    ALL("All"),
    MESH("Mesh"),
    LIGHT("Light"),
    CAM("Cam")
}

private val LayerCardBg = Color(0xFF1A1E28)
private val LayerCardSelectedBg = Color(0xFF2B2017)
private val FolderSubWindowBg = Color(0xFF0A0D12)
private val LayerBorderSubtle = Color(0x22FFFFFF)
private val ElectricOrange = Color(0xFFFF8C2E)

/**
 * Modular Layers / Scene Outliner Tool Module (Phase 1.13.6 Part 1).
 * Features: Search, Type Filters, Multi-Select Toggle, Collapsible Folder Groups with
 * recessed dark sub-window, Folder Lock + Manual Per-Object Lock, and 4 bottom actions.
 */
@Composable
fun ColumnScope.OutlinerPanel(
    snapshot: SceneSnapshot,
    joinIds: Set<Int>,
    onUpdateJoinIds: (Set<Int>) -> Unit,
    onRefresh: () -> Unit,
    onRequestRender: () -> Unit,
    onShowToast: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(OutlinerFilter.ALL) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var expandedFolders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showGroupInput by remember { mutableStateOf(false) }
    var groupInputName by remember { mutableStateOf("Group 1") }
    var renamingObjectId by remember { mutableIntStateOf(-1) }
    var renamingObjectText by remember { mutableStateOf("") }

    val validCheckedIds = remember(joinIds, snapshot.objects) {
        joinIds.filter { id -> snapshot.objects.any { it.id == id } }
    }
    val showCheckboxes = multiSelectMode || validCheckedIds.isNotEmpty()

    val filteredObjects = remember(snapshot.objects, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        snapshot.objects.filter { obj ->
            val typeOk = when (activeFilter) {
                OutlinerFilter.ALL -> true
                OutlinerFilter.MESH -> obj.type == 0 || obj.type == 3 || obj.type == 4
                OutlinerFilter.LIGHT -> obj.type == 2
                OutlinerFilter.CAM -> obj.type == 1
            }
            val queryOk = q.isEmpty() ||
                obj.name.lowercase().contains(q) ||
                obj.groupName.lowercase().contains(q)
            typeOk && queryOk
        }
    }

    val groupedMap = remember(filteredObjects) {
        filteredObjects.filter { it.groupName.isNotBlank() }.groupBy { it.groupName }
    }
    val ungroupedList = remember(filteredObjects) {
        filteredObjects.filter { it.groupName.isBlank() }
    }

    val targetIds = remember(validCheckedIds, snapshot.selectedId) {
        if (validCheckedIds.isNotEmpty()) validCheckedIds else listOfNotNull(snapshot.selectedObject?.id)
    }

    // 1. Header: Layers · N | [Multi-Select] [+ Group] [X]
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "Layers",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = "· ${snapshot.objects.size}",
                color = ForgeColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Multi-Select Toggle Button
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (showCheckboxes) ElectricOrange.copy(alpha = 0.22f) else Color(0xFF20242E))
                    .border(
                        1.dp,
                        if (showCheckboxes) ElectricOrange.copy(alpha = 0.85f) else LayerBorderSubtle,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAB)
                        if (showCheckboxes) {
                            multiSelectMode = false
                            onUpdateJoinIds(emptySet())
                        } else {
                            multiSelectMode = true
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                ForgeIcon(
                    type = ForgeIconType.LIST_CHECKS,
                    tint = if (showCheckboxes) ElectricOrange else ForgeColors.TextSecondary,
                    size = 13.dp
                )
            }

            // + Group Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ElectricOrange.copy(alpha = 0.16f))
                    .border(1.dp, ElectricOrange.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .clickable {
                        if (targetIds.isEmpty()) {
                            onShowToast("Select 1+ objects to group", true)
                        } else {
                            ForgeSoundEngine.play(UiSfx.MODAL)
                            val existingGroups = snapshot.objects.map { it.groupName }.filter { it.isNotBlank() }.toSet()
                            var idx = existingGroups.size + 1
                            while (existingGroups.contains("Group $idx")) idx++
                            groupInputName = "Group $idx"
                            showGroupInput = !showGroupInput
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ForgeIcon(ForgeIconType.ADD, ElectricOrange, 11.dp)
                Text("Group", color = ElectricOrange, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }

            // Close Panel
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
                ForgeIcon(ForgeIconType.CLOSE, ForgeColors.TextSecondary, 13.dp)
            }
        }
    }

    // Optional Inline Group Name Input Strip
    if (showGroupInput) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF141820))
                .border(1.dp, ElectricOrange.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BasicTextField(
                value = groupInputName,
                onValueChange = { if (it.length <= 24) groupInputName = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 11.sp),
                cursorBrush = SolidColor(ElectricOrange),
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(ElectricOrange)
                    .clickable {
                        val gName = groupInputName.trim()
                        if (gName.isNotEmpty() && targetIds.isNotEmpty()) {
                            ForgeSoundEngine.play(UiSfx.PRIMARY)
                            targetIds.forEach { tid -> NativeEngine.setObjectGroup(tid, gName) }
                            expandedFolders = expandedFolders + gName
                            onUpdateJoinIds(emptySet())
                            showGroupInput = false
                            onRefresh()
                            onShowToast("Grouped into \"$gName\"", false)
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text("OK", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // 2. Search Bar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF12151C))
            .border(1.dp, LayerBorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ForgeIcon(ForgeIconType.SEARCH, ForgeColors.TextSecondary, 12.dp)
        Box(modifier = Modifier.weight(1f)) {
            if (searchQuery.isEmpty()) {
                Text(
                    text = "Search scene objects...",
                    color = ForgeColors.TextSecondary.copy(alpha = 0.65f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = searchQuery,
                onValueChange = { if (it.length <= 28) searchQuery = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 10.5.sp),
                cursorBrush = SolidColor(ElectricOrange),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (searchQuery.isNotEmpty()) {
            ForgeIcon(
                type = ForgeIconType.CLOSE,
                tint = ForgeColors.TextSecondary,
                size = 11.dp,
                modifier = Modifier.clickable { searchQuery = "" }
            )
        }
    }

    // 3. Type Filter Pills (All | Mesh | Light | Cam) + Multi-Select Quick Bar
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinerFilter.entries.forEach { f ->
            val active = activeFilter == f
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) ElectricOrange.copy(alpha = 0.2f) else Color(0xFF181C24))
                    .border(
                        1.dp,
                        if (active) ElectricOrange.copy(alpha = 0.85f) else LayerBorderSubtle,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable {
                        ForgeSoundEngine.play(UiSfx.TAB)
                        activeFilter = f
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = f.label,
                    color = if (active) ElectricOrange else ForgeColors.TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }

    // Multi-Select Quick Actions Strip (visible when Multi-Select is active)
    if (showCheckboxes && snapshot.objects.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${validCheckedIds.size} selected",
                color = ElectricOrange,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF20242E))
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.TAP)
                            onUpdateJoinIds(filteredObjects.map { it.id }.toSet())
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("All", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF20242E))
                        .clickable {
                            ForgeSoundEngine.play(UiSfx.TAP)
                            onUpdateJoinIds(emptySet())
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("Clear", color = ForgeColors.TextSecondary, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // 4. Scrollable Layers List (Collapsible Folders with Dark Sub-Window + Separated Cards)
    LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Folder Groups First
        groupedMap.entries.forEach { (folderName, children) ->
            item(key = "folder_$folderName") {
                val isExpanded = expandedFolders.contains(folderName)
                val allLocked = children.isNotEmpty() && children.all { it.locked }
                val allHidden = children.isNotEmpty() && children.all { !it.visible }
                val allChecked = children.isNotEmpty() && children.all { joinIds.contains(it.id) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(LayerCardBg)
                        .border(
                            1.dp,
                            if (allLocked) ElectricOrange.copy(alpha = 0.45f) else LayerBorderSubtle,
                            RoundedCornerShape(9.dp)
                        )
                ) {
                    // Folder Header Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ForgeSoundEngine.play(UiSfx.TAB)
                                expandedFolders = if (isExpanded) expandedFolders - folderName else expandedFolders + folderName
                            }
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (showCheckboxes) {
                            OutlinerCheckbox(
                                checked = allChecked,
                                onToggle = {
                                    ForgeSoundEngine.play(UiSfx.TAP)
                                    val ids = children.map { it.id }.toSet()
                                    onUpdateJoinIds(if (allChecked) joinIds - ids else joinIds + ids)
                                }
                            )
                        }
                        ForgeIcon(
                            type = if (isExpanded) ForgeIconType.CHEVRON_DOWN else ForgeIconType.CHEVRON_RIGHT,
                            tint = if (isExpanded) ElectricOrange else ForgeColors.TextSecondary,
                            size = 12.dp
                        )
                        ForgeIcon(ForgeIconType.FOLDER, ElectricOrange, 13.dp)
                        Text(
                            text = folderName,
                            color = if (allHidden) ForgeColors.TextSecondary.copy(alpha = 0.45f) else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${children.size}",
                            color = ForgeColors.TextSecondary,
                            fontSize = 9.sp
                        )
                        // Folder Lock (locks/unlocks ALL children in this folder!)
                        ForgeIcon(
                            type = if (allLocked) ForgeIconType.LOCK else ForgeIconType.UNLOCK,
                            tint = if (allLocked) ElectricOrange else ForgeColors.TextSecondary.copy(alpha = 0.7f),
                            size = 12.5.dp,
                            modifier = Modifier.clickable {
                                ForgeSoundEngine.play(UiSfx.TAP)
                                val nextLock = !allLocked
                                children.forEach { c -> NativeEngine.setObjectLocked(c.id, nextLock) }
                                onRequestRender()
                                onRefresh()
                                onShowToast(
                                    if (nextLock) "Locked folder \"$folderName\"" else "Unlocked folder \"$folderName\"",
                                    false
                                )
                            }
                        )
                        // Folder Visibility
                        ForgeIcon(
                            type = if (allHidden) ForgeIconType.EYE_OFF else ForgeIconType.EYE,
                            tint = if (allHidden) ForgeColors.TextSecondary.copy(alpha = 0.35f) else Color.White,
                            size = 12.5.dp,
                            modifier = Modifier.clickable {
                                ForgeSoundEngine.play(UiSfx.TAP)
                                val makeVisible = allHidden
                                children.forEach { c ->
                                    if (c.visible != makeVisible) NativeEngine.toggleObjectVisibility(c.id)
                                }
                                onRequestRender()
                                onRefresh()
                            }
                        )
                    }

                    // Recessed Darker Sub-Window when Expanded!
                    if (isExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(FolderSubWindowBg)
                                .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(7.dp))
                                .padding(vertical = 4.dp, horizontal = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            children.forEach { child ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Subtle tree guide line
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(1.dp))
                                            .background(ElectricOrange.copy(alpha = if (child.id == snapshot.selectedId) 0.85f else 0.25f))
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinerObjectRow(
                                            obj = child,
                                            isSelected = child.id == snapshot.selectedId,
                                            isChecked = joinIds.contains(child.id),
                                            showCheckbox = showCheckboxes,
                                            inSubWindow = true,
                                            isRenaming = renamingObjectId == child.id,
                                            renamingText = renamingObjectText,
                                            onRenamingTextChange = { renamingObjectText = it },
                                            onStartRename = {
                                                renamingObjectId = child.id
                                                renamingObjectText = child.name
                                            },
                                            onCommitRename = {
                                                if (renamingObjectText.isNotBlank()) {
                                                    NativeEngine.renameObject(child.id, renamingObjectText.trim())
                                                    onRefresh()
                                                }
                                                renamingObjectId = -1
                                            },
                                            onSelect = {
                                                ForgeSoundEngine.play(UiSfx.TAP)
                                                NativeEngine.selectObjectById(if (child.id == snapshot.selectedId) -1 else child.id)
                                                onRequestRender()
                                                onRefresh()
                                            },
                                            onToggleCheck = {
                                                ForgeSoundEngine.play(UiSfx.TAP)
                                                val checked = joinIds.contains(child.id)
                                                onUpdateJoinIds(if (checked) joinIds - child.id else joinIds + child.id)
                                            },
                                            onToggleLock = {
                                                ForgeSoundEngine.play(UiSfx.TAP)
                                                NativeEngine.setObjectLocked(child.id, !child.locked)
                                                onRequestRender()
                                                onRefresh()
                                            },
                                            onToggleVisibility = {
                                                ForgeSoundEngine.play(UiSfx.TAP)
                                                NativeEngine.toggleObjectVisibility(child.id)
                                                onRequestRender()
                                                onRefresh()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Ungrouped Top-Level Objects (each in its own clean dark card)
        items(ungroupedList, key = { it.id }) { obj ->
            OutlinerObjectRow(
                obj = obj,
                isSelected = obj.id == snapshot.selectedId,
                isChecked = joinIds.contains(obj.id),
                showCheckbox = showCheckboxes,
                inSubWindow = false,
                isRenaming = renamingObjectId == obj.id,
                renamingText = renamingObjectText,
                onRenamingTextChange = { renamingObjectText = it },
                onStartRename = {
                    renamingObjectId = obj.id
                    renamingObjectText = obj.name
                },
                onCommitRename = {
                    if (renamingObjectText.isNotBlank()) {
                        NativeEngine.renameObject(obj.id, renamingObjectText.trim())
                        onRefresh()
                    }
                    renamingObjectId = -1
                },
                onSelect = {
                    ForgeSoundEngine.play(UiSfx.TAP)
                    NativeEngine.selectObjectById(if (obj.id == snapshot.selectedId) -1 else obj.id)
                    onRequestRender()
                    onRefresh()
                },
                onToggleCheck = {
                    ForgeSoundEngine.play(UiSfx.TAP)
                    val checked = joinIds.contains(obj.id)
                    onUpdateJoinIds(if (checked) joinIds - obj.id else joinIds + obj.id)
                },
                onToggleLock = {
                    ForgeSoundEngine.play(UiSfx.TAP)
                    NativeEngine.setObjectLocked(obj.id, !obj.locked)
                    onRequestRender()
                    onRefresh()
                },
                onToggleVisibility = {
                    ForgeSoundEngine.play(UiSfx.TAP)
                    NativeEngine.toggleObjectVisibility(obj.id)
                    onRequestRender()
                    onRefresh()
                }
            )
        }
    }

    // 5. Bottom 4 Working Action Buttons: Join | Group | Duplicate | Delete
    val validJoinMeshIds = validCheckedIds.filter { id -> snapshot.objects.any { it.id == id && it.type == 0 } }
    val selectedObjects = targetIds.mapNotNull { id -> snapshot.objects.firstOrNull { it.id == id } }
    val allInGroup = selectedObjects.isNotEmpty() && selectedObjects.all { it.groupName.isNotBlank() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Join
        OutlinerActionBtn(
            label = "Join",
            icon = ForgeIconType.JOIN_COMBINE,
            tint = if (validJoinMeshIds.size >= 2) ElectricOrange else ForgeColors.TextSecondary,
            bgColor = if (validJoinMeshIds.size >= 2) ElectricOrange.copy(alpha = 0.18f) else Color(0xFF1D212B),
            modifier = Modifier.weight(1f)
        ) {
            if (validJoinMeshIds.size < 2) {
                onShowToast("Check 2+ meshes to Join", true)
            } else {
                ForgeSoundEngine.play(UiSfx.PRIMARY)
                val ok = NativeEngine.joinObjects(validJoinMeshIds.toIntArray())
                onUpdateJoinIds(emptySet())
                onRequestRender()
                onRefresh()
                onShowToast(if (ok) "Joined ${validJoinMeshIds.size} meshes!" else "Join exceeded tris limit", !ok)
            }
        }

        // Group / Ungroup
        OutlinerActionBtn(
            label = if (allInGroup) "Ungrp" else "Group",
            icon = ForgeIconType.FOLDER_PLUS,
            tint = if (targetIds.isNotEmpty()) Color.White else ForgeColors.TextSecondary,
            bgColor = Color(0xFF1D212B),
            modifier = Modifier.weight(1f)
        ) {
            if (targetIds.isEmpty()) {
                onShowToast("Select 1+ objects to group", true)
            } else if (allInGroup) {
                ForgeSoundEngine.play(UiSfx.TAP)
                targetIds.forEach { tid -> NativeEngine.setObjectGroup(tid, "") }
                onUpdateJoinIds(emptySet())
                onRefresh()
                onShowToast("Ungrouped objects", false)
            } else {
                ForgeSoundEngine.play(UiSfx.MODAL)
                val existingGroups = snapshot.objects.map { it.groupName }.filter { it.isNotBlank() }.toSet()
                var idx = existingGroups.size + 1
                while (existingGroups.contains("Group $idx")) idx++
                groupInputName = "Group $idx"
                showGroupInput = true
            }
        }

        // Duplicate
        OutlinerActionBtn(
            label = "Copy",
            icon = ForgeIconType.DUPLICATE,
            tint = if (targetIds.isNotEmpty()) Color.White else ForgeColors.TextSecondary,
            bgColor = Color(0xFF1D212B),
            modifier = Modifier.weight(1f)
        ) {
            if (targetIds.isEmpty()) {
                onShowToast("Select an object first", true)
            } else {
                ForgeSoundEngine.play(UiSfx.PRIMARY)
                targetIds.forEach { tid ->
                    NativeEngine.selectObjectById(tid)
                    NativeEngine.duplicateSelected()
                }
                onUpdateJoinIds(emptySet())
                onRequestRender()
                onRefresh()
                onShowToast(if (targetIds.size > 1) "${targetIds.size} objects duplicated" else "Object duplicated", false)
            }
        }

        // Delete (respects Lock!)
        OutlinerActionBtn(
            label = "Del",
            icon = ForgeIconType.TRASH,
            tint = ForgeColors.AxisRed,
            bgColor = Color(0xFF2D1B1F),
            modifier = Modifier.weight(0.9f)
        ) {
            if (targetIds.isEmpty()) {
                onShowToast("Select an object first", true)
            } else {
                val unlocked = selectedObjects.filter { !it.locked }
                if (unlocked.isEmpty()) {
                    onShowToast("Locked! Unlock object before deleting", true)
                } else {
                    ForgeSoundEngine.play(UiSfx.DELETE)
                    unlocked.forEach { obj ->
                        NativeEngine.selectObjectById(obj.id)
                        NativeEngine.deleteSelected()
                    }
                    onUpdateJoinIds(emptySet())
                    onRequestRender()
                    onRefresh()
                    val skipped = selectedObjects.size - unlocked.size
                    onShowToast(
                        if (skipped > 0) "Deleted ${unlocked.size} ($skipped locked skipped)"
                        else if (unlocked.size > 1) "${unlocked.size} objects deleted"
                        else "Object deleted",
                        false
                    )
                }
            }
        }
    }
}

@Composable
private fun OutlinerCheckbox(checked: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(15.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) ElectricOrange else Color(0xFF262A34))
            .border(1.dp, if (checked) ElectricOrange else Color(0x38FFFFFF), RoundedCornerShape(4.dp))
            .clickable { onToggle() },
        contentAlignment = Alignment.Center
    ) {
        if (checked) ForgeIcon(ForgeIconType.CHECK, Color.White, 9.5.dp)
    }
}

@Composable
private fun OutlinerObjectRow(
    obj: SceneObjectInfo,
    isSelected: Boolean,
    isChecked: Boolean,
    showCheckbox: Boolean,
    inSubWindow: Boolean,
    isRenaming: Boolean,
    renamingText: String,
    onRenamingTextChange: (String) -> Unit,
    onStartRename: () -> Unit,
    onCommitRename: () -> Unit,
    onSelect: () -> Unit,
    onToggleCheck: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleVisibility: () -> Unit
) {
    val highlighted = isSelected || isChecked
    val typeIcon = when (obj.type) {
        1 -> ForgeIconType.SCENE_CAMERA
        2 -> ForgeIconType.SCENE_LIGHT
        3 -> ForgeIconType.IMAGE_REF
        4 -> ForgeIconType.GRAPH_SHEET
        else -> ForgeIconType.OBJECT_PROPS
    }
    val rowBg = when {
        highlighted -> LayerCardSelectedBg
        inSubWindow -> Color(0xFF12161E)
        else -> LayerCardBg
    }
    val rowBorder = when {
        highlighted -> ElectricOrange.copy(alpha = 0.8f)
        obj.locked -> ElectricOrange.copy(alpha = 0.28f)
        inSubWindow -> Color.Transparent
        else -> LayerBorderSubtle
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (inSubWindow) 6.dp else 9.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(if (inSubWindow) 6.dp else 9.dp))
            .clickable { onSelect() }
            .padding(horizontal = 7.dp, vertical = if (inSubWindow) 5.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showCheckbox) {
            OutlinerCheckbox(checked = isChecked, onToggle = onToggleCheck)
        }
        ForgeIcon(
            type = typeIcon,
            tint = if (highlighted) ElectricOrange else ForgeColors.TextSecondary,
            size = 12.5.dp
        )
        if (isRenaming) {
            BasicTextField(
                value = renamingText,
                onValueChange = { if (it.length <= 28) onRenamingTextChange(it) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 10.5.sp),
                cursorBrush = SolidColor(ElectricOrange),
                modifier = Modifier.weight(1f)
            )
            ForgeIcon(
                type = ForgeIconType.CHECK,
                tint = ForgeColors.AxisGreen,
                size = 13.dp,
                modifier = Modifier.clickable { onCommitRename() }
            )
        } else {
            Text(
                text = obj.name,
                color = if (obj.visible) Color.White else ForgeColors.TextSecondary.copy(alpha = 0.42f),
                fontSize = 10.5.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            ForgeIcon(
                type = ForgeIconType.PENCIL,
                tint = ForgeColors.TextSecondary.copy(alpha = 0.7f),
                size = 11.dp,
                modifier = Modifier.clickable { onStartRename() }
            )
            // Manual Per-Object Lock Toggle
            ForgeIcon(
                type = if (obj.locked) ForgeIconType.LOCK else ForgeIconType.UNLOCK,
                tint = if (obj.locked) ElectricOrange else ForgeColors.TextSecondary.copy(alpha = 0.55f),
                size = 12.dp,
                modifier = Modifier.clickable { onToggleLock() }
            )
            // Visibility Toggle
            ForgeIcon(
                type = if (obj.visible) ForgeIconType.EYE else ForgeIconType.EYE_OFF,
                tint = if (obj.visible) Color.White else ForgeColors.TextSecondary.copy(alpha = 0.35f),
                size = 12.dp,
                modifier = Modifier.clickable { onToggleVisibility() }
            )
        }
    }
}

@Composable
private fun OutlinerActionBtn(
    label: String,
    icon: ForgeIconType,
    tint: Color,
    bgColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .border(1.dp, LayerBorderSubtle, RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(vertical = 5.dp, horizontal = 3.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForgeIcon(icon, tint, 11.dp)
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 8.8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
