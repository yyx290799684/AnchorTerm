package com.yangyx.AnchorTerm.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.TransferRecordEntity
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.ConnectionState
import com.yangyx.AnchorTerm.model.RemoteFile
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.TransferDirection
import com.yangyx.AnchorTerm.model.TransferStatus
import com.yangyx.AnchorTerm.ui.FileBrowserState
import com.yangyx.AnchorTerm.ui.FileSortMode
import com.yangyx.AnchorTerm.ui.FileTab
import com.yangyx.AnchorTerm.ui.UploadConflictPrompt
import com.yangyx.AnchorTerm.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun FilesScreen(
    browserState: FileBrowserState,
    tabs: List<FileTab>,
    activeTabId: String?,
    fileCapableSessions: List<SessionConfig>,
    transfers: List<TransferRecordEntity>,
    conflictPolicy: ConflictPolicy,
    conflictPrompt: UploadConflictPrompt?,
    onConnectSession: (SessionConfig) -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onReconnectTab: (String) -> Unit,
    runningTransferCountForTab: (String) -> Int,
    findOpenTabId: (SessionConfig) -> String?,
    onNavigateDir: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onToggleHidden: () -> Unit,
    onSetSortMode: (FileSortMode) -> Unit,
    onChangeConflictPolicy: (ConflictPolicy) -> Unit,
    onResolveConflict: (String, ConflictPolicy?) -> Unit,
    onCreateDir: (String) -> Unit,
    onRenameFile: (RemoteFile, String) -> Unit,
    onDeleteFile: (RemoteFile) -> Unit,
    onUploadUri: (Uri) -> Unit,
    onDownloadToUri: (RemoteFile, Uri) -> Unit,
    onCancelTransfer: (String) -> Unit,
    onClearFinishedTransfers: () -> Unit
) {
    var serverMenuOpen by remember { mutableStateOf(false) }
    var showMkdirDialog by remember { mutableStateOf(false) }
    var mkdirName by remember { mutableStateOf("") }
    var pendingRename by remember { mutableStateOf<RemoteFile?>(null) }
    var renameText by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<RemoteFile?>(null) }
    var pendingDownloadTarget by remember { mutableStateOf<RemoteFile?>(null) }
    var pendingCloseTab by remember { mutableStateOf<FileTab?>(null) }

    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onUploadUri(uri)
    }

    val downloadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val file = pendingDownloadTarget
        pendingDownloadTarget = null
        if (uri != null && file != null) {
            onDownloadToUri(file, uri)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                RemotePane(
                    browserState = browserState,
                    tabs = tabs,
                    activeTabId = activeTabId,
                    fileCapableSessions = fileCapableSessions,
                    conflictPolicy = conflictPolicy,
                    serverMenuOpen = serverMenuOpen,
                    onServerMenuChange = { serverMenuOpen = it },
                    onConnectSession = onConnectSession,
                    onSelectTab = onSelectTab,
                    onRequestCloseTab = { tab ->
                        if (runningTransferCountForTab(tab.tabId) > 0) {
                            pendingCloseTab = tab
                        } else {
                            onCloseTab(tab.tabId)
                        }
                    },
                    onReconnectTab = onReconnectTab,
                    runningTransferCountForTab = runningTransferCountForTab,
                    findOpenTabId = findOpenTabId,
                    onNavigateDir = onNavigateDir,
                    onNavigateUp = onNavigateUp,
                    onRefresh = onRefresh,
                    onToggleHidden = onToggleHidden,
                    onSetSortMode = onSetSortMode,
                    onChangeConflictPolicy = onChangeConflictPolicy,
                    onShowMkdir = { mkdirName = ""; showMkdirDialog = true },
                    onUploadClick = { uploadLauncher.launch(arrayOf("*/*")) },
                    onDownloadClick = { file ->
                        pendingDownloadTarget = file
                        downloadLauncher.launch(file.name)
                    },
                    onRenameClick = { file ->
                        renameText = file.name
                        pendingRename = file
                    },
                    onDeleteClick = { pendingDelete = it },
                    modifier = Modifier.weight(1.3f).fillMaxSize()
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(0.9f).fillMaxSize()
                ) {
                    TransferQueuePane(
                        transfers = transfers,
                        onCancel = onCancelTransfer,
                        onClearFinished = onClearFinishedTransfers
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                RemotePane(
                    browserState = browserState,
                    tabs = tabs,
                    activeTabId = activeTabId,
                    fileCapableSessions = fileCapableSessions,
                    conflictPolicy = conflictPolicy,
                    serverMenuOpen = serverMenuOpen,
                    onServerMenuChange = { serverMenuOpen = it },
                    onConnectSession = onConnectSession,
                    onSelectTab = onSelectTab,
                    onRequestCloseTab = { tab ->
                        if (runningTransferCountForTab(tab.tabId) > 0) {
                            pendingCloseTab = tab
                        } else {
                            onCloseTab(tab.tabId)
                        }
                    },
                    onReconnectTab = onReconnectTab,
                    runningTransferCountForTab = runningTransferCountForTab,
                    findOpenTabId = findOpenTabId,
                    onNavigateDir = onNavigateDir,
                    onNavigateUp = onNavigateUp,
                    onRefresh = onRefresh,
                    onToggleHidden = onToggleHidden,
                    onSetSortMode = onSetSortMode,
                    onChangeConflictPolicy = onChangeConflictPolicy,
                    onShowMkdir = { mkdirName = ""; showMkdirDialog = true },
                    onUploadClick = { uploadLauncher.launch(arrayOf("*/*")) },
                    onDownloadClick = { file ->
                        pendingDownloadTarget = file
                        downloadLauncher.launch(file.name)
                    },
                    onRenameClick = { file ->
                        renameText = file.name
                        pendingRename = file
                    },
                    onDeleteClick = { pendingDelete = it },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                if (transfers.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth().height(210.dp)
                    ) {
                        TransferQueuePane(
                            transfers = transfers,
                            onCancel = onCancelTransfer,
                            onClearFinished = onClearFinishedTransfers
                        )
                    }
                }
            }
        }
    }

    if (showMkdirDialog) {
        AlertDialog(
            onDismissRequest = { showMkdirDialog = false },
            title = { Text(stringResource(R.string.files_mkdir_title)) },
            text = {
                OutlinedTextField(
                    value = mkdirName,
                    onValueChange = { mkdirName = it },
                    label = { Text(stringResource(R.string.files_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateDir(mkdirName)
                        showMkdirDialog = false
                    },
                    enabled = mkdirName.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMkdirDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    pendingRename?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text(stringResource(R.string.files_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(stringResource(R.string.files_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameFile(target, renameText)
                        pendingRename = null
                    },
                    enabled = renameText.isNotBlank() && renameText != target.name
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.files_delete_title)) },
            text = { Text(stringResource(R.string.files_delete_body, target.name)) },
            confirmButton = {
                Button(onClick = {
                    onDeleteFile(target)
                    pendingDelete = null
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    pendingCloseTab?.let { targetTab ->
        val activeCount = runningTransferCountForTab(targetTab.tabId)
        val tabLabel = targetTab.state.activeSession?.let { s ->
            s.name.ifBlank { "${s.host}:${s.port}" }
        }.orEmpty()
        AlertDialog(
            onDismissRequest = { pendingCloseTab = null },
            title = { Text(stringResource(R.string.files_close_tab_title)) },
            text = { Text(stringResource(R.string.files_close_tab_body, tabLabel, activeCount)) },
            confirmButton = {
                Button(
                    onClick = {
                        onCloseTab(targetTab.tabId)
                        pendingCloseTab = null
                    },
                    modifier = Modifier.testTag("files_close_tab_confirm_button")
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCloseTab = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    conflictPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { onResolveConflict(prompt.id, null) },
            title = { Text(stringResource(R.string.files_conflict_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.files_conflict_body, prompt.fileName, prompt.remoteDir),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = { onResolveConflict(prompt.id, ConflictPolicy.OVERWRITE) },
                        modifier = Modifier.fillMaxWidth().testTag("files_conflict_overwrite_button")
                    ) {
                        Text(stringResource(R.string.files_policy_overwrite))
                    }
                    FilledTonalButton(
                        onClick = { onResolveConflict(prompt.id, ConflictPolicy.RENAME) },
                        modifier = Modifier.fillMaxWidth().testTag("files_conflict_rename_button")
                    ) {
                        Text(stringResource(R.string.files_policy_rename))
                    }
                    OutlinedButton(
                        onClick = { onResolveConflict(prompt.id, ConflictPolicy.SKIP) },
                        modifier = Modifier.fillMaxWidth().testTag("files_conflict_skip_button")
                    ) {
                        Text(stringResource(R.string.files_policy_skip))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { onResolveConflict(prompt.id, null) },
                    modifier = Modifier.testTag("files_conflict_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun RemotePane(
    browserState: FileBrowserState,
    tabs: List<FileTab>,
    activeTabId: String?,
    fileCapableSessions: List<SessionConfig>,
    conflictPolicy: ConflictPolicy,
    serverMenuOpen: Boolean,
    onServerMenuChange: (Boolean) -> Unit,
    onConnectSession: (SessionConfig) -> Unit,
    onSelectTab: (String) -> Unit,
    onRequestCloseTab: (FileTab) -> Unit,
    onReconnectTab: (String) -> Unit,
    runningTransferCountForTab: (String) -> Int,
    findOpenTabId: (SessionConfig) -> String?,
    onNavigateDir: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onToggleHidden: () -> Unit,
    onSetSortMode: (FileSortMode) -> Unit,
    onChangeConflictPolicy: (ConflictPolicy) -> Unit,
    onShowMkdir: () -> Unit,
    onUploadClick: () -> Unit,
    onDownloadClick: (RemoteFile) -> Unit,
    onRenameClick: (RemoteFile) -> Unit,
    onDeleteClick: (RemoteFile) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.files_title),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Box {
                OutlinedButton(
                    onClick = { onServerMenuChange(true) },
                    modifier = Modifier.testTag("files_select_server_button")
                ) {
                    if (tabs.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = stringResource(
                            if (tabs.isEmpty()) R.string.files_select_server else R.string.files_add_tab
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(expanded = serverMenuOpen, onDismissRequest = { onServerMenuChange(false) }) {
                    if (fileCapableSessions.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.files_no_sessions)) },
                            onClick = { onServerMenuChange(false) }
                        )
                    } else {
                        fileCapableSessions.forEach { s ->
                            val openTabId = findOpenTabId(s)
                            val openTab = if (openTabId != null) tabs.firstOrNull { it.tabId == openTabId } else null
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${s.name.ifBlank { "${s.host}:${s.port}" }} (${s.protocol.displayName})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = if (openTab != null) {
                                    {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(connectionDotColor(openTab.state.connectionState))
                                            )
                                            Text(
                                                text = stringResource(R.string.files_tab_open_hint),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else null,
                                onClick = {
                                    onServerMenuChange(false)
                                    onConnectSession(s)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (tabs.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FileTabStrip(
                tabs = tabs,
                activeTabId = activeTabId,
                runningTransferCountForTab = runningTransferCountForTab,
                onSelectTab = onSelectTab,
                onRequestCloseTab = onRequestCloseTab
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.files_saf_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        // Path & Toolbar
        if (browserState.connectionState == ConnectionState.CONNECTED) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Parent directory")
                    }
                    Text(
                        text = browserState.currentPath,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onToggleHidden) {
                        Icon(
                            if (browserState.showHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(R.string.files_hidden)
                        )
                    }
                    IconButton(onClick = onShowMkdir) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = stringResource(R.string.files_mkdir))
                    }
                    IconButton(onClick = onUploadClick, modifier = Modifier.testTag("files_upload_button")) {
                        Icon(Icons.Filled.Upload, contentDescription = stringResource(R.string.files_upload), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ConflictPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = conflictPolicy == policy,
                            onClick = { onChangeConflictPolicy(policy) },
                            label = {
                                Text(
                                    text = policy.label(),
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("files_policy_${policy.name.lowercase()}")
                        )
                    }
                }
                TextButton(onClick = {
                    val next = when (browserState.sortMode) {
                        FileSortMode.NAME -> FileSortMode.SIZE
                        FileSortMode.SIZE -> FileSortMode.DATE
                        FileSortMode.DATE -> FileSortMode.NAME
                    }
                    onSetSortMode(next)
                }) {
                    Text(browserState.sortMode.name)
                }
            }
        }

        browserState.error?.let { err ->
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "[${err.code.code}] ${err.message}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = err.actionHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            browserState.isLoading -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            browserState.activeSession != null &&
                (browserState.connectionState == ConnectionState.ERROR ||
                    browserState.connectionState == ConnectionState.DISCONNECTED) -> {
                val hostLabel = browserState.activeSession.name.ifBlank {
                    "${browserState.activeSession.host}:${browserState.activeSession.port}"
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.files_tab_disconnected, hostLabel),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (activeTabId != null) {
                            Button(
                                onClick = { onReconnectTab(activeTabId) },
                                modifier = Modifier.testTag("files_reconnect_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_reconnect))
                            }
                        }
                    }
                }
            }
            browserState.activeSession == null || browserState.connectionState != ConnectionState.CONNECTED -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.files_empty_server),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            browserState.files.isEmpty() -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.files_empty_dir),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(browserState.files, key = { it.fullPath }) { file ->
                        RemoteFileRow(
                            file = file,
                            onOpen = { if (file.isDirectory) onNavigateDir(file.fullPath) else onDownloadClick(file) },
                            onDownload = { onDownloadClick(file) },
                            onRename = { onRenameClick(file) },
                            onDelete = { onDeleteClick(file) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun connectionDotColor(state: ConnectionState) = when (state) {
    ConnectionState.CONNECTED -> MaterialTheme.colorScheme.secondary
    ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> MaterialTheme.colorScheme.tertiary
    ConnectionState.ERROR -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun FileTabStrip(
    tabs: List<FileTab>,
    activeTabId: String?,
    runningTransferCountForTab: (String) -> Int,
    onSelectTab: (String) -> Unit,
    onRequestCloseTab: (FileTab) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(tabs, key = { it.tabId }) { tab ->
                val selected = tab.tabId == activeTabId
                val dotColor = connectionDotColor(tab.state.connectionState)
                val label = tab.state.activeSession?.let { s ->
                    s.name.ifBlank { "${s.host}:${s.port}" }
                }.orEmpty()
                val hasActiveTransfer = runningTransferCountForTab(tab.tabId) > 0
                Surface(
                    onClick = { onSelectTab(tab.tabId) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier.testTag("files_tab_${tab.tabId}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 140.dp)
                        )
                        if (hasActiveTransfer && !selected) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        IconButton(
                            onClick = { onRequestCloseTab(tab) },
                            modifier = Modifier.testTag("files_tab_close_${tab.tabId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteFileRow(
    file: RemoteFile,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (file.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                contentDescription = null,
                tint = if (file.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.permissions} · ${if (file.isDirectory) "DIR" else formatBytes(file.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!file.isDirectory) {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Filled.Download, contentDescription = stringResource(R.string.files_download))
                }
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = stringResource(R.string.files_rename))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun TransferQueuePane(
    transfers: List<TransferRecordEntity>,
    onCancel: (String) -> Unit,
    onClearFinished: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.files_queue), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClearFinished) {
                Text(stringResource(R.string.files_clear_finished))
            }
        }
        if (transfers.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No active or recent transfers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(transfers, key = { it.id }) { item ->
                    val status = runCatching { TransferStatus.valueOf(item.status) }.getOrDefault(TransferStatus.QUEUED)
                    val progress = if (item.totalBytes > 0L) (item.transferredBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f
                    val etaText = if (status == TransferStatus.RUNNING && item.speedBytesPerSec > 0 && item.totalBytes > item.transferredBytes) {
                        val remSec = (item.totalBytes - item.transferredBytes) / item.speedBytesPerSec
                        " · ETA ${remSec}s"
                    } else ""
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (item.direction == TransferDirection.UPLOAD.name) Icons.Filled.Upload else Icons.Filled.Download,
                                    contentDescription = item.direction,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = item.localName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (status == TransferStatus.RUNNING) {
                                    IconButton(onClick = { onCancel(item.id) }) {
                                        Icon(Icons.Filled.Cancel, contentDescription = stringResource(R.string.action_cancel), modifier = Modifier.size(18.dp))
                                    }
                                } else {
                                    Text(status.name, style = MaterialTheme.typography.labelSmall, color = when (status) {
                                        TransferStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                                        TransferStatus.FAILED -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    })
                                }
                            }
                            if (status == TransferStatus.RUNNING) {
                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)))
                                Text(
                                    text = "${(progress * 100).roundToInt()}% · ${formatBytes(item.speedBytesPerSec)}/s$etaText",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            } else if (status == TransferStatus.FAILED && !item.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "${item.errorCode.orEmpty()} ${item.errorMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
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
private fun ConflictPolicy.label(): String = when (this) {
    ConflictPolicy.ASK -> stringResource(R.string.files_policy_ask)
    ConflictPolicy.OVERWRITE -> stringResource(R.string.files_policy_overwrite)
    ConflictPolicy.SKIP -> stringResource(R.string.files_policy_skip)
    ConflictPolicy.RENAME -> stringResource(R.string.files_policy_rename)
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}
