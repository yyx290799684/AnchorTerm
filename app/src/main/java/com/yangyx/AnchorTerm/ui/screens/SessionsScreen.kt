package com.yangyx.AnchorTerm.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.res.Configuration
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.MacroEntry
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.SessionViewMode
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.server.LanServerStatus
import com.yangyx.AnchorTerm.ui.components.GridDragReorderController
import com.yangyx.AnchorTerm.ui.components.GroupManagerSheet
import com.yangyx.AnchorTerm.ui.components.LanImportSheet
import com.yangyx.AnchorTerm.ui.components.MacroManagerSheet
import com.yangyx.AnchorTerm.ui.components.ShortcutProfileManagerSheet
import com.yangyx.AnchorTerm.ui.components.longPressVerticalDraggable
import com.yangyx.AnchorTerm.ui.components.profileDisplayName
import com.yangyx.AnchorTerm.ui.components.rememberGridDragReorderController
import com.yangyx.AnchorTerm.ui.components.rememberVerticalDragReorderController
import com.yangyx.AnchorTerm.ui.theme.BadgeFtp
import com.yangyx.AnchorTerm.ui.theme.BadgeFtps
import com.yangyx.AnchorTerm.ui.theme.BadgeSftp
import com.yangyx.AnchorTerm.ui.theme.BadgeSsh
import com.yangyx.AnchorTerm.ui.theme.BadgeTelnet
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SessionsScreen(
    sessions: List<SessionConfig>,
    groups: List<SessionGroup>,
    listState: LazyListState = rememberLazyListState(),
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    selectedGroup: String? = null,
    onSelectedGroupChange: (String?) -> Unit = {},
    credentials: List<CredentialProfile>,
    shortcutProfiles: List<ShortcutProfile> = emptyList(),
    macros: List<MacroEntry> = emptyList(),
    onGetMacroValue: (String) -> String? = { null },
    onSaveMacro: (MacroEntry, String?, Boolean) -> Unit = { _, _, _ -> },
    onDeleteMacro: (String) -> Unit = {},
    activeTabCount: Int,
    viewMode: SessionViewMode = SessionViewMode.LIST,
    onToggleViewMode: () -> Unit = {},
    onConnect: (SessionConfig) -> Unit,
    onOpenFiles: (SessionConfig) -> Unit,
    onNewSession: () -> Unit,
    onQuickConnect: () -> Unit,
    onEditSession: (SessionConfig) -> Unit,
    onDuplicateSession: (SessionConfig) -> Unit,
    onDeleteSession: (String) -> Unit,
    onToggleFavorite: (SessionConfig) -> Unit,
    onCreateGroup: (name: String, notes: String, shortcutProfileId: String?) -> Unit,
    onUpdateGroup: (group: SessionGroup, newName: String, newNotes: String, shortcutProfileId: String?) -> Unit,
    onDeleteGroup: (SessionGroup) -> Unit,
    onReorderGroups: (List<String>) -> Unit = {},
    onReorderSessions: (List<String>) -> Unit = {},
    onSaveShortcutProfile: (ShortcutProfile) -> Unit = {},
    onDeleteShortcutProfile: (String) -> Unit = {},
    lanServerStatus: LanServerStatus = LanServerStatus(),
    onStartLanServer: (Int) -> Unit = {},
    onStopLanServer: () -> Unit = {},
    onRefreshLanPin: () -> Unit = {},
    onCopyText: (String, String) -> Unit = { _, _ -> },
    onDeleteSessionsBatch: (List<String>) -> Unit = {},
    onMoveSessionsToGroupBatch: (List<String>, String) -> Unit = { _, _ -> },
    onBindCredentialBatch: (List<String>, String?) -> Unit = { _, _ -> },
    onSetShortcutProfileBatch: (List<String>, String?) -> Unit = { _, _ -> },
    onExportSessions: (android.net.Uri, Boolean, String) -> Unit,
    onImportSessions: (android.net.Uri, String) -> Unit
) {
    // Auto-switch layout by orientation: Portrait -> List, Landscape -> Tile/Grid.
    // Users can still temporarily override inside the current orientation.
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var viewModeOverride by remember(isLandscape) { mutableStateOf<SessionViewMode?>(null) }
    val effectiveViewMode = viewModeOverride ?: if (isLandscape) SessionViewMode.GRID else SessionViewMode.LIST

    var showGroupManager by remember { mutableStateOf(false) }
    var showShortcutManager by remember { mutableStateOf(false) }
    var showMacroManager by remember { mutableStateOf(false) }
    var showLanImport by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var reorderMode by remember { mutableStateOf(false) }
    val verticalDragController = rememberVerticalDragReorderController()
    val gridDragController = rememberGridDragReorderController()
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showBatchGroupDialog by remember { mutableStateOf(false) }
    var showBatchCredDialog by remember { mutableStateOf(false) }
    var showBatchShortcutDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SessionConfig?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportIncludeSecrets by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importPassphrase by remember { mutableStateOf("") }

    BackHandler(enabled = multiSelectMode || reorderMode) {
        if (multiSelectMode) {
            multiSelectMode = false
            selectedIds = emptySet()
        } else {
            reorderMode = false
        }
    }

    LaunchedEffect(sessions) {
        val valid = sessions.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(valid)
        if (sessions.isEmpty()) {
            multiSelectMode = false
            reorderMode = false
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportSessions(uri, exportIncludeSecrets, exportPassphrase)
            exportPassphrase = ""
            exportIncludeSecrets = false
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportSessions(uri, importPassphrase)
            importPassphrase = ""
        }
    }

    val credentialsById = remember(credentials) {
        credentials.associateBy { it.id }
    }

    val groupNames = remember(groups, sessions) {
        (groups.map { it.name } + sessions.map { it.groupName })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val deviceCountByGroup = remember(sessions) {
        sessions.groupingBy { it.groupName }.eachCount()
    }

    LaunchedEffect(groupNames) {
        if (selectedGroup != null && selectedGroup !in groupNames) {
            onSelectedGroupChange(null)
        }
    }

    val sessionOrderComparator = remember {
        compareBy<SessionConfig> { it.sortOrder }
            .thenByDescending { it.isFavorite }
            .thenByDescending { it.lastConnectedAt }
            .thenBy { it.name.lowercase() }
    }

    val groupRank = remember(groupNames) {
        groupNames.withIndex().associate { it.value to it.index }
    }

    val filtered = remember(sessions, searchQuery, selectedGroup, reorderMode, credentialsById, groupRank) {
        val q = if (reorderMode) "" else searchQuery.trim().lowercase()
        sessions.filter { s ->
            val groupMatch = selectedGroup == null || s.groupName == selectedGroup
            val linked = s.credentialId?.let { credentialsById[it] }
            val textMatch = q.isEmpty() ||
                s.name.lowercase().contains(q) ||
                s.host.lowercase().contains(q) ||
                s.groupName.lowercase().contains(q) ||
                s.username.lowercase().contains(q) ||
                linked?.label?.lowercase()?.contains(q) == true ||
                linked?.username?.lowercase()?.contains(q) == true ||
                s.protocol.displayName.lowercase().contains(q)
            groupMatch && textMatch
        }.sortedWith(
            compareBy<SessionConfig> { groupRank[it.groupName] ?: Int.MAX_VALUE }
                .then(sessionOrderComparator)
        )
    }

    val groupSections = remember(filtered, groupNames, selectedGroup, searchQuery, reorderMode) {
        val showGrouped = selectedGroup == null && (searchQuery.isBlank() || reorderMode)
        if (!showGrouped) {
            if (filtered.isEmpty()) emptyList()
            else listOf((selectedGroup ?: "") to filtered)
        } else {
            val byGroup = filtered.groupBy { it.groupName }
            val orderedKeys = (groupNames + byGroup.keys).distinct()
            orderedKeys.mapNotNull { gName ->
                val list = byGroup[gName]
                if (list.isNullOrEmpty()) null else gName to list
            }
        }
    }

    val moveInGroup: (String, String, Int) -> Unit = { groupName, sessionId, delta ->
        val groupSessions = sessions
            .filter { it.groupName == groupName }
            .sortedWith(sessionOrderComparator)
        val idx = groupSessions.indexOfFirst { it.id == sessionId }
        val targetIdx = idx + delta
        if (idx in groupSessions.indices && targetIdx in groupSessions.indices) {
            val ids = groupSessions.map { it.id }.toMutableList()
            val tmp = ids[targetIdx]
            ids[targetIdx] = ids[idx]
            ids[idx] = tmp
            onReorderSessions(ids)
        }
    }

    val favorites = remember(sessions, groupRank) {
        sessions.filter { it.isFavorite }.sortedWith(
            compareBy<SessionConfig> { groupRank[it.groupName] ?: Int.MAX_VALUE }
                .then(sessionOrderComparator)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gridColumns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 520.dp -> 3
            else -> 2
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sessions_title),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeTabCount > 0) {
                                Text(
                                    text = "$activeTabCount active session(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    viewModeOverride = if (effectiveViewMode == SessionViewMode.LIST) {
                                        SessionViewMode.GRID
                                    } else {
                                        SessionViewMode.LIST
                                    }
                                    onToggleViewMode()
                                },
                                modifier = Modifier.testTag("sessions_view_mode_toggle")
                            ) {
                                Icon(
                                    imageVector = if (effectiveViewMode == SessionViewMode.LIST) {
                                        Icons.Filled.GridView
                                    } else {
                                        Icons.AutoMirrored.Filled.ViewList
                                    },
                                    contentDescription = stringResource(
                                        if (effectiveViewMode == SessionViewMode.LIST) R.string.view_mode_grid
                                        else R.string.view_mode_list
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showLanImport = true },
                                modifier = Modifier.testTag("sessions_lan_import_button")
                            ) {
                                Box {
                                    Icon(
                                        Icons.Filled.Wifi,
                                        contentDescription = stringResource(R.string.lan_import_title),
                                        tint = if (lanServerStatus.running) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (lanServerStatus.running) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.secondary)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onQuickConnect,
                                modifier = Modifier.testTag("sessions_quick_connect_button")
                            ) {
                                Icon(
                                    Icons.Filled.Bolt,
                                    contentDescription = stringResource(R.string.sessions_quick_connect),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Active LAN import status strip
                    if (lanServerStatus.running) {
                        Surface(
                            onClick = { showLanImport = true },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("sessions_lan_active_banner")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Wifi,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.lan_import_banner_active,
                                        lanServerStatus.url,
                                        lanServerStatus.accessPin
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Secondary management actions strip (keeps header spacious on compact phones)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            AssistChip(
                                onClick = {
                                    reorderMode = !reorderMode
                                    if (reorderMode) {
                                        multiSelectMode = false
                                        selectedIds = emptySet()
                                    }
                                },
                                enabled = sessions.isNotEmpty(),
                                leadingIcon = {
                                    Icon(
                                        if (reorderMode) Icons.Filled.Check else Icons.Filled.SwapVert,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (reorderMode) R.string.reorder_done else R.string.reorder_action
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("sessions_reorder_button")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = {
                                    multiSelectMode = !multiSelectMode
                                    if (multiSelectMode) {
                                        reorderMode = false
                                    } else {
                                        selectedIds = emptySet()
                                    }
                                },
                                enabled = sessions.isNotEmpty(),
                                leadingIcon = {
                                    Icon(Icons.Filled.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(R.string.multiselect_action)) },
                                modifier = Modifier.testTag("sessions_multiselect_button")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showShortcutManager = true },
                                leadingIcon = {
                                    Icon(Icons.Filled.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(R.string.shortcuts_manage)) },
                                modifier = Modifier.testTag("sessions_manage_shortcuts_button")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showGroupManager = true },
                                leadingIcon = {
                                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(R.string.groups_manage)) },
                                modifier = Modifier.testTag("sessions_manage_groups_button")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showMacroManager = true },
                                leadingIcon = {
                                    Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(R.string.macro_manage)) },
                                modifier = Modifier.testTag("sessions_manage_macros_button")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showImportDialog = true },
                                leadingIcon = {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(R.string.action_import)) },
                                modifier = Modifier.testTag("sessions_import_button")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showExportDialog = true },
                                enabled = sessions.isNotEmpty(),
                                leadingIcon = {
                                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(stringResource(R.string.action_export)) },
                                modifier = Modifier.testTag("sessions_export_button")
                            )
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.sessions_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sessions_search_input")
                )
            }

            // Group chips + manage action
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = selectedGroup == null,
                            onClick = { onSelectedGroupChange(null) },
                            label = { Text(stringResource(R.string.sessions_all_groups)) }
                        )
                    }
                    items(groupNames, key = { "gchip_$it" }) { g ->
                        val count = deviceCountByGroup[g] ?: 0
                        FilterChip(
                            selected = selectedGroup == g,
                            onClick = { onSelectedGroupChange(if (selectedGroup == g) null else g) },
                            label = { Text(if (count > 0) "$g ($count)" else g) }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showGroupManager = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(stringResource(R.string.groups_manage)) },
                            modifier = Modifier.testTag("sessions_groups_chip")
                        )
                    }
                }
            }

            // Empty state hero
            if (sessions.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(172.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.hero_terminal_empty_1798111228934),
                                    contentDescription = "Encrypted terminal network illustration",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                )
                                            )
                                        )
                                )
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sessions_empty_title),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = stringResource(R.string.sessions_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onNewSession,
                                        modifier = Modifier.weight(1f).testTag("empty_new_session_button")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.sessions_new))
                                    }
                                    OutlinedButton(
                                        onClick = onQuickConnect,
                                        modifier = Modifier.weight(1f).testTag("empty_quick_connect_button")
                                    ) {
                                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.sessions_quick_connect))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (favorites.isNotEmpty() && searchQuery.isBlank() && selectedGroup == null && !reorderMode) {
                    item {
                        Text(
                            text = stringResource(R.string.sessions_favorites),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(favorites, key = { "fav_${it.id}" }) { fav ->
                                Surface(
                                    onClick = { onConnect(fav) },
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.width(164.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            ProtocolBadge(fav.protocol)
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = fav.name.ifBlank { "${fav.host}:${fav.port}" },
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${fav.host}:${fav.port}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val showSectionHeaders = selectedGroup == null && (searchQuery.isBlank() || reorderMode) && (groupSections.size > 1 || reorderMode)
                groupSections.forEach { (sectionGroupName, sectionItems) ->
                    if (showSectionHeaders && sectionGroupName.isNotBlank()) {
                        item(key = "header_$sectionGroupName") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = sectionGroupName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "(${sectionItems.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val sectionIds = sectionItems.map { it.id }
                    val canDragInSection = reorderMode && sectionItems.size > 1
                    if (effectiveViewMode == SessionViewMode.GRID) {
                        val rows = sectionItems.chunked(gridColumns)
                        itemsIndexed(
                            items = rows,
                            key = { rIdx, row ->
                                if (reorderMode) "grid_${sectionGroupName}_$rIdx"
                                else "grid_${sectionGroupName}_${rIdx}_${row.firstOrNull()?.id.orEmpty()}"
                            }
                        ) { rowIdx, rowItems ->
                            val rowKeys = rowItems.map { it.id }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (gridDragController.isRowDragging(sectionGroupName, rowKeys)) 4f else 0f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEachIndexed { colIdx, session ->
                                    val idxInSection = rowIdx * gridColumns + colIdx
                                    val isSelected = session.id in selectedIds
                                    SessionTileCard(
                                        session = session,
                                        linkedAccount = session.credentialId?.let { credentialsById[it] },
                                        multiSelectMode = multiSelectMode,
                                        selected = isSelected,
                                        reorderMode = reorderMode,
                                        canDrag = canDragInSection,
                                        groupKey = sectionGroupName,
                                        groupIds = sectionIds,
                                        gridColumns = gridColumns,
                                        dragController = gridDragController,
                                        onCommitReorder = onReorderSessions,
                                        canMovePrev = idxInSection > 0,
                                        canMoveNext = idxInSection < sectionItems.lastIndex,
                                        onMovePrev = { moveInGroup(session.groupName, session.id, -1) },
                                        onMoveNext = { moveInGroup(session.groupName, session.id, +1) },
                                        onConnect = {
                                            if (reorderMode) return@SessionTileCard
                                            if (multiSelectMode) {
                                                selectedIds = if (isSelected) selectedIds - session.id else selectedIds + session.id
                                            } else {
                                                onConnect(session)
                                            }
                                        },
                                        onLongPress = {
                                            if (reorderMode) return@SessionTileCard
                                            multiSelectMode = true
                                            selectedIds = selectedIds + session.id
                                        },
                                        onOpenFiles = { onOpenFiles(session) },
                                        onToggleFavorite = { onToggleFavorite(session) },
                                        onEdit = { onEditSession(session) },
                                        onDuplicate = { onDuplicateSession(session) },
                                        onDelete = { pendingDelete = session },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(gridColumns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = sectionItems,
                            key = { _, s -> s.id }
                        ) { idxInSection, session ->
                            val isSelected = session.id in selectedIds
                            SessionCard(
                                session = session,
                                linkedAccount = session.credentialId?.let { credentialsById[it] },
                                multiSelectMode = multiSelectMode,
                                selected = isSelected,
                                reorderMode = reorderMode,
                                canMoveUp = idxInSection > 0,
                                canMoveDown = idxInSection < sectionItems.lastIndex,
                                onMoveUp = { moveInGroup(session.groupName, session.id, -1) },
                                onMoveDown = { moveInGroup(session.groupName, session.id, +1) },
                                onConnect = {
                                    if (reorderMode) return@SessionCard
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - session.id else selectedIds + session.id
                                    } else {
                                        onConnect(session)
                                    }
                                },
                                onLongPress = {
                                    if (reorderMode) return@SessionCard
                                    multiSelectMode = true
                                    selectedIds = selectedIds + session.id
                                },
                                onOpenFiles = { onOpenFiles(session) },
                                onToggleFavorite = { onToggleFavorite(session) },
                                onEdit = { onEditSession(session) },
                                onDuplicate = { onDuplicateSession(session) },
                                onDelete = { pendingDelete = session },
                                modifier = Modifier.longPressVerticalDraggable(
                                    key = session.id,
                                    currentKeys = sectionIds,
                                    controller = verticalDragController,
                                    enabled = canDragInSection,
                                    scope = "sessions_$sectionGroupName",
                                    itemSpacing = 10.dp,
                                    onCommit = onReorderSessions
                                )
                            )
                        }
                    }
                }
            }
        }

        if (multiSelectMode) {
            val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .testTag("sessions_batch_bar")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.multiselect_count, selectedIds.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        TextButton(
                            onClick = {
                                selectedIds = if (allFilteredSelected) {
                                    selectedIds - filtered.map { it.id }.toSet()
                                } else {
                                    selectedIds + filtered.map { it.id }.toSet()
                                }
                            },
                            modifier = Modifier.testTag("sessions_batch_select_all")
                        ) {
                            Text(
                                stringResource(
                                    if (allFilteredSelected) R.string.multiselect_deselect_all
                                    else R.string.multiselect_select_all
                                )
                            )
                        }
                        IconButton(
                            onClick = {
                                multiSelectMode = false
                                selectedIds = emptySet()
                            },
                            modifier = Modifier.testTag("sessions_batch_close")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            AssistChip(
                                onClick = { showBatchGroupDialog = true },
                                enabled = selectedIds.isNotEmpty(),
                                leadingIcon = { Icon(Icons.Filled.Folder, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.multiselect_move_group)) },
                                modifier = Modifier.testTag("sessions_batch_move_group")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showBatchCredDialog = true },
                                enabled = selectedIds.isNotEmpty(),
                                leadingIcon = { Icon(Icons.Filled.Person, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.multiselect_bind_credential)) },
                                modifier = Modifier.testTag("sessions_batch_bind_cred")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showBatchShortcutDialog = true },
                                enabled = selectedIds.isNotEmpty(),
                                leadingIcon = { Icon(Icons.Filled.Keyboard, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.multiselect_shortcut)) },
                                modifier = Modifier.testTag("sessions_batch_shortcut")
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { showBatchDeleteDialog = true },
                                enabled = selectedIds.isNotEmpty(),
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        null,
                                        tint = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        color = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier.testTag("sessions_batch_delete")
                            )
                        }
                    }
                }
            }
        } else if (reorderMode) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .testTag("sessions_reorder_bar")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(
                        Icons.Filled.SwapVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.reorder_hint_devices),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { reorderMode = false },
                        modifier = Modifier.testTag("sessions_reorder_done")
                    ) {
                        Text(stringResource(R.string.reorder_done))
                    }
                }
            }
        } else {
            ExtendedFloatingActionButton(
                onClick = onNewSession,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.sessions_new)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("sessions_fab_new")
            )
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.sessions_delete_title)) },
            text = { Text(stringResource(R.string.sessions_delete_body, target.name.ifBlank { "${target.host}:${target.port}" })) },
            confirmButton = {
                Button(onClick = {
                    onDeleteSession(target.id)
                    pendingDelete = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(stringResource(R.string.sessions_export_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.sessions_export_warning), style = MaterialTheme.typography.bodySmall)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { exportIncludeSecrets = !exportIncludeSecrets }
                    ) {
                        Checkbox(checked = exportIncludeSecrets, onCheckedChange = { exportIncludeSecrets = it })
                        Text(stringResource(R.string.sessions_export_include_secrets), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (exportIncludeSecrets) {
                        OutlinedTextField(
                            value = exportPassphrase,
                            onValueChange = { exportPassphrase = it },
                            label = { Text(stringResource(R.string.sessions_export_passphrase)) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        exportLauncher.launch("anchorterm_sessions.json")
                    },
                    enabled = !exportIncludeSecrets || exportPassphrase.length >= 4
                ) {
                    Text(stringResource(R.string.action_export))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(R.string.action_import)) },
            text = {
                OutlinedTextField(
                    value = importPassphrase,
                    onValueChange = { importPassphrase = it },
                    label = { Text(stringResource(R.string.sessions_export_passphrase) + " (if encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showImportDialog = false
                    importLauncher.launch(arrayOf("application/json", "text/*"))
                }) {
                    Text(stringResource(R.string.action_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    if (showGroupManager) {
        GroupManagerSheet(
            groups = groups,
            deviceCountByGroup = deviceCountByGroup,
            shortcutProfiles = shortcutProfiles,
            onDismiss = { showGroupManager = false },
            onCreateGroup = onCreateGroup,
            onUpdateGroup = onUpdateGroup,
            onDeleteGroup = onDeleteGroup,
            onReorderGroups = onReorderGroups
        )
    }
    if (showShortcutManager) {
        ShortcutProfileManagerSheet(
            customProfiles = shortcutProfiles,
            onSaveProfile = onSaveShortcutProfile,
            onDeleteProfile = onDeleteShortcutProfile,
            onDismiss = { showShortcutManager = false }
        )
    }
    if (showMacroManager) {
        MacroManagerSheet(
            macros = macros,
            onGetMacroValue = onGetMacroValue,
            onSaveMacro = onSaveMacro,
            onDeleteMacro = onDeleteMacro,
            onCopyPlaceholder = { placeholder -> onCopyText("macro_placeholder", placeholder) },
            onDismiss = { showMacroManager = false }
        )
    }
    if (showLanImport) {
        LanImportSheet(
            status = lanServerStatus,
            onStart = onStartLanServer,
            onStop = onStopLanServer,
            onRefreshPin = onRefreshLanPin,
            onCopyText = onCopyText,
            onDismiss = { showLanImport = false }
        )
    }
    if (showBatchDeleteDialog) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text(stringResource(R.string.multiselect_delete_title, count)) },
            text = { Text(stringResource(R.string.multiselect_delete_body, count)) },
            confirmButton = {
                Button(onClick = {
                    onDeleteSessionsBatch(selectedIds.toList())
                    selectedIds = emptySet()
                    multiSelectMode = false
                    showBatchDeleteDialog = false
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    if (showBatchGroupDialog) {
        AlertDialog(
            onDismissRequest = { showBatchGroupDialog = false },
            title = { Text(stringResource(R.string.multiselect_move_group)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    groupNames.forEach { g ->
                        Surface(
                            onClick = {
                                onMoveSessionsToGroupBatch(selectedIds.toList(), g)
                                showBatchGroupDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.Folder, null, modifier = Modifier.size(18.dp))
                                Text(g, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchGroupDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    if (showBatchCredDialog) {
        AlertDialog(
            onDismissRequest = { showBatchCredDialog = false },
            title = { Text(stringResource(R.string.multiselect_bind_credential)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = {
                            onBindCredentialBatch(selectedIds.toList(), null)
                            showBatchCredDialog = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(R.string.multiselect_unbind_credential),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                    credentials.forEach { c ->
                        Surface(
                            onClick = {
                                onBindCredentialBatch(selectedIds.toList(), c.id)
                                showBatchCredDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.Person, null, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(c.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        c.username,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchCredDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
    if (showBatchShortcutDialog) {
        val schemes = remember(shortcutProfiles) { ShortcutPresets.mergedSchemes(shortcutProfiles) }
        AlertDialog(
            onDismissRequest = { showBatchShortcutDialog = false },
            title = { Text(stringResource(R.string.multiselect_shortcut)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = {
                            onSetShortcutProfileBatch(selectedIds.toList(), null)
                            showBatchShortcutDialog = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(R.string.shortcuts_follow_group),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                    schemes.forEach { p ->
                        Surface(
                            onClick = {
                                onSetShortcutProfileBatch(selectedIds.toList(), p.id)
                                showBatchShortcutDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                profileDisplayName(p),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchShortcutDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionCard(
    session: SessionConfig,
    linkedAccount: CredentialProfile?,
    multiSelectMode: Boolean,
    selected: Boolean,
    reorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onConnect: () -> Unit,
    onLongPress: () -> Unit,
    onOpenFiles: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (reorderMode) Modifier
                else Modifier.combinedClickable(
                    onClick = onConnect,
                    onLongClick = onLongPress
                )
            )
            .testTag("session_card_${session.id}")
    ) {
        Row(
            modifier = Modifier.padding(start = if (multiSelectMode || reorderMode) 6.dp else 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (reorderMode) {
                Icon(
                    Icons.Filled.DragIndicator,
                    contentDescription = stringResource(R.string.reorder_drag_handle),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .padding(end = 4.dp)
                )
            } else if (multiSelectMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onConnect() },
                    modifier = Modifier.testTag("session_check_${session.id}")
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(protocolColor(session.protocol).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (session.protocol.supportsTerminal) Icons.Filled.Terminal else Icons.Filled.FolderOpen,
                    contentDescription = session.protocol.displayName,
                    tint = protocolColor(session.protocol),
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = session.name.ifBlank { "${session.host}:${session.port}" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ProtocolBadge(session.protocol)
                }
                val displayUser = linkedAccount?.username?.takeIf { it.isNotBlank() } ?: session.username
                val targetLine = buildString {
                    if (displayUser.isNotBlank()) append("$displayUser@")
                    append("${session.host}:${session.port}")
                }
                Text(
                    text = targetLine,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                SessionMetadataRow(
                    session = session,
                    linkedAccount = linkedAccount
                )
            }
            if (reorderMode) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.testTag("session_up_${session.id}")
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.reorder_move_up)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.testTag("session_down_${session.id}")
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.reorder_move_down)
                    )
                }
            } else {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (session.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (session.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_connect)) },
                            leadingIcon = { Icon(Icons.Filled.Terminal, null) },
                            onClick = { menuExpanded = false; onConnect() }
                        )
                        if (session.protocol.supportsFiles) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sessions_open_files)) },
                                leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                                onClick = { menuExpanded = false; onOpenFiles() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menuExpanded = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_duplicate)) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                            onClick = { menuExpanded = false; onDuplicate() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionTileCard(
    session: SessionConfig,
    linkedAccount: CredentialProfile?,
    multiSelectMode: Boolean,
    selected: Boolean,
    reorderMode: Boolean,
    canDrag: Boolean,
    groupKey: String,
    groupIds: List<String>,
    gridColumns: Int,
    dragController: GridDragReorderController,
    onCommitReorder: (List<String>) -> Unit,
    canMovePrev: Boolean,
    canMoveNext: Boolean,
    onMovePrev: () -> Unit,
    onMoveNext: () -> Unit,
    onConnect: () -> Unit,
    onLongPress: () -> Unit,
    onOpenFiles: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val spacingPx = with(density) { 10.dp.toPx() }
    val isDragging = dragController.isDragging(groupKey, session.id)
    val latestGroupIds by rememberUpdatedState(groupIds)
    val latestCols by rememberUpdatedState(gridColumns)
    val latestOnCommit by rememberUpdatedState(onCommitReorder)
    val (dispX, dispY) = dragController.displacementFor(groupKey, session.id, gridColumns, spacingPx, spacingPx)
    val animX by animateFloatAsState(
        targetValue = if (isDragging) 0f else dispX,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.85f),
        label = "gridSiblingX"
    )
    val animY by animateFloatAsState(
        targetValue = if (isDragging) 0f else dispY,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.85f),
        label = "gridSiblingY"
    )
    val displayUser = linkedAccount?.username?.takeIf { it.isNotBlank() } ?: session.username
    val targetLine = buildString {
        if (displayUser.isNotBlank()) append("$displayUser@")
        append("${session.host}:${session.port}")
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .zIndex(if (isDragging) 4f else 0f)
            .onSizeChanged { dragController.recordSize(session.id, it.width.toFloat(), it.height.toFloat()) }
            .graphicsLayer {
                if (isDragging) {
                    translationX = dragController.dragOffsetX
                    translationY = dragController.dragOffsetY
                    scaleX = 1.03f
                    scaleY = 1.03f
                    shadowElevation = 20f
                } else if (dragController.isGroupDragging(groupKey)) {
                    translationX = animX
                    translationY = animY
                }
            }
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (canDrag) {
                    Modifier.pointerInput(groupKey, session.id, canDrag) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragController.startDrag(groupKey, session.id, latestGroupIds, latestCols)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val shifted = dragController.onDragBy(dragAmount.x, dragAmount.y, latestCols, spacingPx, spacingPx)
                                if (shifted) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = { dragController.endDrag(latestOnCommit) },
                            onDragCancel = { dragController.cancelDrag() }
                        )
                    }
                } else if (reorderMode) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        onClick = onConnect,
                        onLongClick = onLongPress
                    )
                }
            )
            .testTag("session_card_${session.id}")
    ) {
        val accent = protocolColor(session.protocol)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = if (reorderMode) 12.dp else 0.dp,
                    top = if (reorderMode) 10.dp else 0.dp,
                    bottom = if (reorderMode) 2.dp else 10.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canDrag) {
                    Icon(
                        Icons.Filled.DragIndicator,
                        contentDescription = stringResource(R.string.reorder_drag_handle),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(16.dp)
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = session.name.ifBlank { "${session.host}:${session.port}" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ProtocolBadge(session.protocol)
                }
                if (session.isFavorite) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.sessions_favorites),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (multiSelectMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onConnect() },
                        modifier = Modifier.testTag("session_check_${session.id}")
                    )
                } else if (!reorderMode) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_connect)) },
                                leadingIcon = { Icon(Icons.Filled.Terminal, null) },
                                onClick = { menuExpanded = false; onConnect() }
                            )
                            if (session.protocol.supportsFiles) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sessions_open_files)) },
                                    leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                                    onClick = { menuExpanded = false; onOpenFiles() }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sessions_favorites)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (session.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = null,
                                        tint = if (session.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = { menuExpanded = false; onToggleFavorite() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_edit)) },
                                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                onClick = { menuExpanded = false; onEdit() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_duplicate)) },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                onClick = { menuExpanded = false; onDuplicate() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = if (reorderMode) 0.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = targetLine,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                SessionMetadataRow(
                    session = session,
                    linkedAccount = linkedAccount
                )
            }

            if (reorderMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onMovePrev,
                        enabled = canMovePrev,
                        modifier = Modifier.testTag("session_up_${session.id}")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.reorder_move_prev)
                        )
                    }
                    IconButton(
                        onClick = onMoveNext,
                        enabled = canMoveNext,
                        modifier = Modifier.testTag("session_down_${session.id}")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.reorder_move_next)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionMetadataRow(
    session: SessionConfig,
    linkedAccount: CredentialProfile?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Text(
                text = session.groupName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
        if (linkedAccount != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = linkedAccount.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (session.portForwards.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AltRoute,
                        contentDescription = stringResource(R.string.pf_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "${session.portForwards.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
        if (session.logonActions.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = stringResource(R.string.logon_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "${session.logonActions.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun ProtocolBadge(protocol: ProtocolType) {
    val accent = protocolColor(protocol)
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = protocol.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

fun protocolColor(protocol: ProtocolType): Color = when (protocol) {
    ProtocolType.SSH -> BadgeSsh
    ProtocolType.SFTP -> BadgeSftp
    ProtocolType.FTPS -> BadgeFtps
    ProtocolType.TELNET -> BadgeTelnet
    ProtocolType.FTP -> BadgeFtp
}
