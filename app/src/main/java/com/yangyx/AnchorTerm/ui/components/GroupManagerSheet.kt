package com.yangyx.AnchorTerm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.GroupRepository
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupManagerSheet(
    groups: List<SessionGroup>,
    deviceCountByGroup: Map<String, Int>,
    shortcutProfiles: List<ShortcutProfile> = emptyList(),
    onDismiss: () -> Unit,
    onCreateGroup: (name: String, notes: String, shortcutProfileId: String?) -> Unit,
    onUpdateGroup: (group: SessionGroup, newName: String, newNotes: String, shortcutProfileId: String?) -> Unit,
    onDeleteGroup: (group: SessionGroup) -> Unit,
    onReorderGroups: (List<String>) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<SessionGroup?>(null) }
    var pendingDeleteGroup by remember { mutableStateOf<SessionGroup?>(null) }
    var reorderMode by remember { mutableStateOf(false) }
    val dragController = rememberVerticalDragReorderController()
    val groupIds = remember(groups) { groups.map { it.id } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.groups_manage_title),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (groups.size > 1) {
                        TextButton(
                            onClick = { reorderMode = !reorderMode },
                            modifier = Modifier.testTag("groups_reorder_toggle")
                        ) {
                            Icon(
                                if (reorderMode) Icons.Filled.Check else Icons.Filled.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(
                                    if (reorderMode) R.string.reorder_done else R.string.reorder_groups_action
                                )
                            )
                        }
                    }
                    if (!reorderMode) {
                        Button(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.testTag("groups_add_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.groups_new))
                        }
                    }
                }
            }
            if (reorderMode && groups.size > 1) {
                Text(
                    text = stringResource(R.string.reorder_groups_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (groups.isEmpty()) {
                Text(
                    text = stringResource(R.string.groups_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((groups.size * 76).coerceIn(80, 380).dp)
                ) {
                    itemsIndexed(groups, key = { _, g -> g.id }) { index, group ->
                        val count = deviceCountByGroup[group.name] ?: 0
                        val isOnlyGroup = groups.size <= 1
                        val isDefault = group.name == GroupRepository.DEFAULT_GROUP_NAME
                        val canDrag = reorderMode && groups.size > 1
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .longPressVerticalDraggable(
                                    key = group.id,
                                    currentKeys = groupIds,
                                    controller = dragController,
                                    enabled = canDrag,
                                    scope = "groups",
                                    itemSpacing = 8.dp,
                                    onCommit = onReorderGroups
                                )
                                .testTag("group_item_${group.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = if (canDrag) 6.dp else 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (canDrag) {
                                    Icon(
                                        Icons.Filled.DragIndicator,
                                        contentDescription = stringResource(R.string.reorder_drag_handle),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .padding(end = 2.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val allSchemes = remember(shortcutProfiles) {
                                        ShortcutPresets.mergedSchemes(shortcutProfiles)
                                    }
                                    val boundScheme = group.shortcutProfileId?.let { sid ->
                                        allSchemes.firstOrNull { it.id == sid }
                                    }
                                    val boundLabel = boundScheme?.let { profileDisplayName(it) }
                                    val deviceCountStr = stringResource(R.string.groups_device_count, count)
                                    val sub = buildString {
                                        append(deviceCountStr)
                                        if (!boundLabel.isNullOrBlank()) {
                                            append(" · ")
                                            append(boundLabel)
                                        }
                                        if (group.notes.isNotBlank()) {
                                            append(" · ")
                                            append(group.notes)
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (reorderMode && groups.size > 1) {
                                    IconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val ids = groups.map { it.id }.toMutableList()
                                                val tmp = ids[index - 1]
                                                ids[index - 1] = ids[index]
                                                ids[index] = tmp
                                                onReorderGroups(ids)
                                            }
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.testTag("group_up_${group.name}")
                                    ) {
                                        Icon(
                                            Icons.Filled.KeyboardArrowUp,
                                            contentDescription = stringResource(R.string.reorder_move_up)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (index < groups.lastIndex) {
                                                val ids = groups.map { it.id }.toMutableList()
                                                val tmp = ids[index + 1]
                                                ids[index + 1] = ids[index]
                                                ids[index] = tmp
                                                onReorderGroups(ids)
                                            }
                                        },
                                        enabled = index < groups.lastIndex,
                                        modifier = Modifier.testTag("group_down_${group.name}")
                                    ) {
                                        Icon(
                                            Icons.Filled.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.reorder_move_down)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { editingGroup = group },
                                        modifier = Modifier.testTag("group_edit_${group.name}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.action_edit)
                                        )
                                    }
                                    if (!isOnlyGroup && !isDefault) {
                                        IconButton(
                                            onClick = { pendingDeleteGroup = group },
                                            modifier = Modifier.testTag("group_delete_${group.name}")
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = stringResource(R.string.action_delete),
                                                tint = MaterialTheme.colorScheme.error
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
    }

    if (showCreateDialog) {
        GroupEditorDialog(
            initial = null,
            existingNames = groups.map { it.name },
            shortcutProfiles = shortcutProfiles,
            onDismiss = { showCreateDialog = false },
            onSave = { name, notes, shortcutId ->
                onCreateGroup(name, notes, shortcutId)
                showCreateDialog = false
            }
        )
    }

    editingGroup?.let { group ->
        GroupEditorDialog(
            initial = group,
            existingNames = groups.filter { it.id != group.id }.map { it.name },
            shortcutProfiles = shortcutProfiles,
            onDismiss = { editingGroup = null },
            onSave = { newName, newNotes, shortcutId ->
                onUpdateGroup(group, newName, newNotes, shortcutId)
                editingGroup = null
            }
        )
    }

    pendingDeleteGroup?.let { group ->
        val count = deviceCountByGroup[group.name] ?: 0
        AlertDialog(
            onDismissRequest = { pendingDeleteGroup = null },
            title = { Text(stringResource(R.string.groups_delete_title)) },
            text = {
                Text(
                    if (count > 0) {
                        stringResource(R.string.groups_delete_body_with_devices, group.name, count, GroupRepository.DEFAULT_GROUP_NAME)
                    } else {
                        stringResource(R.string.groups_delete_body, group.name)
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDeleteGroup(group)
                    pendingDeleteGroup = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGroup = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupEditorDialog(
    initial: SessionGroup?,
    existingNames: List<String>,
    shortcutProfiles: List<ShortcutProfile> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (name: String, notes: String, shortcutProfileId: String?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var selectedShortcutId by remember { mutableStateOf(initial?.shortcutProfileId) }
    var shortcutMenuExpanded by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val allSchemes = remember(shortcutProfiles) { ShortcutPresets.mergedSchemes(shortcutProfiles) }
    val pureCustomSchemes = remember(shortcutProfiles) {
        ShortcutPresets.customComboSchemes(shortcutProfiles)
    }
    val selectedScheme = selectedShortcutId?.let { id -> allSchemes.firstOrNull { it.id == id } }

    val errEmpty = stringResource(R.string.groups_err_empty)
    val errDup = stringResource(R.string.groups_err_duplicate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) stringResource(R.string.groups_new_title)
                else stringResource(R.string.groups_edit_title)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text(stringResource(R.string.groups_name_label)) },
                    placeholder = { Text(stringResource(R.string.groups_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_name_input")
                )
                ExposedDropdownMenuBox(
                    expanded = shortcutMenuExpanded,
                    onExpandedChange = { shortcutMenuExpanded = !shortcutMenuExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val schemeDisplay = if (selectedScheme != null) {
                        profileDisplayName(selectedScheme)
                    } else {
                        stringResource(R.string.shortcuts_group_default)
                    }
                    OutlinedTextField(
                        value = schemeDisplay,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.shortcuts_binding_label)) },
                        leadingIcon = { Icon(Icons.Filled.Keyboard, contentDescription = null) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = shortcutMenuExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .testTag("group_shortcut_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = shortcutMenuExpanded,
                        onDismissRequest = { shortcutMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.shortcuts_group_default)) },
                            onClick = {
                                selectedShortcutId = null
                                shortcutMenuExpanded = false
                            }
                        )
                        if (pureCustomSchemes.isNotEmpty()) {
                            HorizontalDivider()
                            pureCustomSchemes.forEach { profile ->
                                DropdownMenuItem(
                                    text = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        selectedShortcutId = profile.id
                                        shortcutMenuExpanded = false
                                    }
                                )
                            }
                        }
                        HorizontalDivider()
                        ShortcutPresets.builtIns.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text(profileDisplayName(preset)) },
                                onClick = {
                                    selectedShortcutId = preset.id
                                    shortcutMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.editor_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = errEmpty
                        return@Button
                    }
                    if (existingNames.any { it.equals(trimmed, ignoreCase = false) }) {
                        errorMsg = errDup
                        return@Button
                    }
                    onSave(trimmed, notes.trim(), selectedShortcutId)
                },
                modifier = Modifier.testTag("group_save_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
