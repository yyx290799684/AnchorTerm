package com.yangyx.AnchorTerm.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.model.ConnectionState
import com.yangyx.AnchorTerm.model.PeerType
import com.yangyx.AnchorTerm.model.PeerVendor
import com.yangyx.AnchorTerm.model.PortForwardRule
import com.yangyx.AnchorTerm.model.PortForwardState
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.ShortcutItemType
import com.yangyx.AnchorTerm.model.ShortcutKeyCode
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import com.yangyx.AnchorTerm.protocol.NetworkStatus
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.terminal.TerminalCanvasView
import com.yangyx.AnchorTerm.terminal.TerminalImageRenderer
import com.yangyx.AnchorTerm.terminal.TerminalKeyEncoder
import com.yangyx.AnchorTerm.terminal.TerminalSelection
import com.yangyx.AnchorTerm.ui.TerminalTab
import com.yangyx.AnchorTerm.ui.components.PortForwardSheet
import com.yangyx.AnchorTerm.ui.components.ShortcutProfileManagerSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TerminalScreen(
    tabs: List<TerminalTab>,
    activeTabId: String?,
    colorScheme: TerminalColorScheme,
    fontSizeSp: Float,
    showExtraKeys: Boolean,
    confirmPaste: Boolean,
    networkStatus: NetworkStatus,
    groups: List<SessionGroup> = emptyList(),
    shortcutProfiles: List<ShortcutProfile> = emptyList(),
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onReconnect: (String) -> Unit,
    onSendInput: (String, ByteArray) -> Unit,
    onResize: (String, Int, Int) -> Unit,
    onClearBuffer: (String) -> Unit,
    onToggleLogging: (String) -> Unit,
    onToggleCtrl: (String) -> Unit,
    onToggleAlt: (String) -> Unit,
    onConsumeModifiers: (String) -> Unit,
    onSearchChange: (String, String) -> Unit,
    onSearchNext: (String) -> Unit,
    onSearchPrev: (String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onCopyBuffer: (String) -> Unit,
    onCopySelection: (String) -> Unit = {},
    onShareError: (String) -> Unit = {},
    onReadClipboard: () -> String,
    onOpenFilesForSession: (SessionConfig) -> Unit,
    onAckNetworkSwitch: () -> Unit,
    onSetPeerTypeOverride: (String, PeerType?) -> Unit = { _, _ -> },
    onToggleWordWrap: (String) -> Unit = {},
    onSetSessionShortcutProfile: (String, String?) -> Unit = { _, _ -> },
    onSaveShortcutProfile: (ShortcutProfile) -> Unit = {},
    onDeleteShortcutProfile: (String) -> Unit = {},
    keywordSchemes: List<KeywordHighlightScheme> = emptyList(),
    activeKeywordSchemeId: String = "",
    onSelectKeywordScheme: (String) -> Unit = {},
    onOpenLogs: () -> Unit = {},
    onUpsertPortForward: (String, PortForwardRule) -> Unit = { _, _ -> },
    onDeletePortForward: (String, String) -> Unit = { _, _ -> },
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onGoToSessions: () -> Unit
) {
    val activeTab = tabs.firstOrNull { it.tabId == activeTabId } ?: tabs.firstOrNull()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var toolbarExpanded by remember(isLandscape) { mutableStateOf(!isLandscape) }
    val toggleArrowRotation by animateFloatAsState(
        targetValue = if (toolbarExpanded) 0f else 180f,
        animationSpec = tween(durationMillis = 200),
        label = "toolbarToggleRotation"
    )
    val scope = rememberCoroutineScope()
    val activeKeywordScheme = remember(keywordSchemes, activeKeywordSchemeId) {
        if (activeKeywordSchemeId.isBlank()) null
        else keywordSchemes.firstOrNull { it.id == activeKeywordSchemeId }
    }
    var showSearch by remember { mutableStateOf(false) }
    var keyboardToggleSignal by remember { mutableIntStateOf(0) }
    var peerMenuExpanded by remember { mutableStateOf(false) }
    var highlightMenuExpanded by remember { mutableStateOf(false) }
    var showShortcutManager by remember { mutableStateOf(false) }
    var shortcutManagerInitialTab by remember { mutableIntStateOf(0) }
    var showPortForwardSheet by remember { mutableStateOf(false) }
    var pendingPasteText by remember { mutableStateOf<String?>(null) }
    var pendingCloseTab by remember { mutableStateOf<TerminalTab?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<TerminalSelection?>(null) }
    var isSharingImage by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab?.tabId) {
        selection = null
        selectionMode = false
    }

    BackHandler(enabled = selection != null || selectionMode) {
        selection = null
        selectionMode = false
    }

    BackHandler(enabled = isFullscreen && selection == null && !selectionMode) {
        onToggleFullscreen()
    }

    if (activeTab == null) {
        Box(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Text(stringResource(R.string.terminal_empty_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.terminal_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Button(onClick = onGoToSessions, modifier = Modifier.testTag("terminal_go_sessions_button")) {
                    Text(stringResource(R.string.nav_sessions))
                }
            }
        }
        return
    }

    val effectivePeer = activeTab.effectivePeerType()
    val groupProfileId = remember(groups, activeTab.config.groupName) {
        groups.firstOrNull { it.name == activeTab.config.groupName }?.shortcutProfileId
    }
    val resolvedBar = remember(
        activeTab.config.shortcutProfileId,
        groupProfileId,
        shortcutProfiles,
        effectivePeer
    ) {
        ShortcutPresets.resolveCombo(
            sessionProfileId = activeTab.config.shortcutProfileId,
            groupProfileId = groupProfileId,
            customProfiles = shortcutProfiles,
            effectivePeerType = effectivePeer
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                val encoded = TerminalKeyEncoder.encodeHardwareKey(ev)
                if (encoded != null) {
                    onSendInput(activeTab.tabId, encoded)
                    true
                } else {
                    false
                }
            }
    ) {
        // Multi-tab bar with fixed toolbar collapse/expand button at leading edge
        if (!isFullscreen) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = {
                        if (toolbarExpanded) {
                            peerMenuExpanded = false
                            highlightMenuExpanded = false
                        }
                        toolbarExpanded = !toolbarExpanded
                    },
                    modifier = Modifier.testTag("term_toolbar_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(
                            if (toolbarExpanded) R.string.terminal_toolbar_collapse
                            else R.string.terminal_toolbar_expand
                        ),
                        tint = if (toolbarExpanded) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(toggleArrowRotation)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                )
                LazyRow(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                items(tabs, key = { it.tabId }) { tab ->
                    val selected = tab.tabId == activeTab.tabId
                    val dotColor = when (tab.state) {
                        ConnectionState.CONNECTED -> MaterialTheme.colorScheme.secondary
                        ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> MaterialTheme.colorScheme.tertiary
                        ConnectionState.ERROR -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        onClick = { onSelectTab(tab.tabId) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.testTag("terminal_tab_${tab.tabId}")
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
                                text = tab.config.name.ifBlank { "${tab.config.host}:${tab.config.port}" },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp)
                            )
                            if (tab.unreadOutput && !selected) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (tab.isActiveConnection) {
                                        pendingCloseTab = tab
                                    } else {
                                        onCloseTab(tab.tabId)
                                    }
                                },
                                modifier = Modifier.testTag("terminal_tab_close_${tab.tabId}")
                            ) {
                                Icon(
                                    Icons.Filled.Close,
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
        }

        // Toolbar actions (collapsible; expanded by default in portrait, collapsed in landscape)
        AnimatedVisibility(
            visible = !isFullscreen && toolbarExpanded,
            enter = expandVertically(expandFrom = Alignment.Top, animationSpec = tween(180)) +
                fadeIn(animationSpec = tween(150)),
            exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = tween(180)) +
                fadeOut(animationSpec = tween(120))
        ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { keyboardToggleSignal++ },
                    modifier = Modifier.testTag("term_keyboard_toggle")
                ) {
                    Icon(
                        Icons.Filled.Keyboard,
                        contentDescription = stringResource(R.string.terminal_keyboard_toggle)
                    )
                }
                IconButton(onClick = { showSearch = !showSearch }, modifier = Modifier.testTag("term_search_toggle")) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.action_search))
                }
                IconButton(
                    onClick = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selection = null
                    },
                    modifier = Modifier.testTag("term_select_mode")
                ) {
                    Icon(
                        Icons.Filled.SelectAll,
                        contentDescription = stringResource(R.string.terminal_select_mode),
                        tint = if (selectionMode || selection != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = { onCopyBuffer(activeTab.tabId) }, modifier = Modifier.testTag("term_copy_all")) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.action_copy))
                }
                IconButton(
                    onClick = {
                        val clip = onReadClipboard()
                        if (clip.isNotEmpty()) {
                            if (confirmPaste) pendingPasteText = clip
                            else onSendInput(activeTab.tabId, clip.toByteArray(Charsets.UTF_8))
                        }
                    },
                    modifier = Modifier.testTag("term_paste")
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = stringResource(R.string.action_paste))
                }
                IconButton(
                    onClick = { onToggleLogging(activeTab.tabId) },
                    modifier = Modifier.testTag("term_log_toggle")
                ) {
                    Icon(
                        Icons.Filled.FiberManualRecord,
                        contentDescription = stringResource(R.string.logs_toggle_cd),
                        tint = if (activeTab.loggingEnabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenLogs,
                    modifier = Modifier.testTag("term_logs_manager")
                ) {
                    Icon(
                        Icons.Filled.Description,
                        contentDescription = stringResource(R.string.logs_manage_button)
                    )
                }
                IconButton(onClick = { onClearBuffer(activeTab.tabId) }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = stringResource(R.string.action_clear))
                }
                if (activeTab.config.protocol == ProtocolType.SSH) {
                    IconButton(onClick = { onOpenFilesForSession(activeTab.config) }) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = stringResource(R.string.sessions_open_files))
                    }
                    val hasActiveForward = activeTab.portForwardStatuses.values.any {
                        it.state == PortForwardState.ACTIVE
                    }
                    IconButton(
                        onClick = { showPortForwardSheet = true },
                        modifier = Modifier.testTag("term_port_forward")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AltRoute,
                            contentDescription = stringResource(R.string.pf_toolbar_cd),
                            tint = if (hasActiveForward) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                IconButton(onClick = { onReconnect(activeTab.tabId) }, modifier = Modifier.testTag("term_reconnect")) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_reconnect))
                }

                // Peer type badge (Auto / Server / Router + vendor) with manual override menu
                Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                    val peerLabel = peerBadgeLabel(
                        effectivePeer = effectivePeer,
                        vendor = activeTab.peerInfo.vendor,
                        isOverride = activeTab.peerTypeOverride != null
                    )
                    val peerBg = when (effectivePeer) {
                        PeerType.ROUTER -> MaterialTheme.colorScheme.tertiaryContainer
                        PeerType.SERVER -> MaterialTheme.colorScheme.secondaryContainer
                        PeerType.UNKNOWN -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val peerFg = when (effectivePeer) {
                        PeerType.ROUTER -> MaterialTheme.colorScheme.onTertiaryContainer
                        PeerType.SERVER -> MaterialTheme.colorScheme.onSecondaryContainer
                        PeerType.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = peerBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { peerMenuExpanded = true }
                            .testTag("term_peer_badge")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (effectivePeer == PeerType.ROUTER) Icons.Filled.Router else Icons.Filled.Dns,
                                contentDescription = stringResource(R.string.peer_mode_title),
                                tint = peerFg,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = peerLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = peerFg,
                                maxLines = 1
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = peerMenuExpanded,
                        onDismissRequest = { peerMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.peer_auto)) },
                            trailingIcon = if (activeTab.peerTypeOverride == null) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                peerMenuExpanded = false
                                onSetPeerTypeOverride(activeTab.tabId, null)
                            },
                            modifier = Modifier.testTag("peer_mode_auto")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.peer_server)) },
                            leadingIcon = { Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            trailingIcon = if (activeTab.peerTypeOverride == PeerType.SERVER) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                peerMenuExpanded = false
                                onSetPeerTypeOverride(activeTab.tabId, PeerType.SERVER)
                            },
                            modifier = Modifier.testTag("peer_mode_server")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.peer_router)) },
                            leadingIcon = { Icon(Icons.Filled.Router, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            trailingIcon = if (activeTab.peerTypeOverride == PeerType.ROUTER) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                peerMenuExpanded = false
                                onSetPeerTypeOverride(activeTab.tabId, PeerType.ROUTER)
                            },
                            modifier = Modifier.testTag("peer_mode_router")
                        )
                    }
                }

                IconButton(
                    onClick = {
                        shortcutManagerInitialTab = 0
                        showShortcutManager = true
                    },
                    modifier = Modifier.testTag("term_shortcut_manager")
                ) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.shortcuts_manage_title)
                    )
                }

                Box {
                    IconButton(
                        onClick = { highlightMenuExpanded = true },
                        modifier = Modifier.testTag("term_highlight_toggle")
                    ) {
                        Icon(
                            Icons.Filled.Palette,
                            contentDescription = stringResource(R.string.keyword_highlight_toolbar),
                            tint = if (activeKeywordScheme != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    DropdownMenu(
                        expanded = highlightMenuExpanded,
                        onDismissRequest = { highlightMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.keyword_highlight_off)) },
                            trailingIcon = if (activeKeywordScheme == null) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                highlightMenuExpanded = false
                                onSelectKeywordScheme("")
                            }
                        )
                        keywordSchemes.forEach { scheme ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = scheme.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = if (activeKeywordScheme?.id == scheme.id) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    highlightMenuExpanded = false
                                    onSelectKeywordScheme(scheme.id)
                                }
                            )
                        }
                    }
                }

                // Word wrap toggle pill
                val wrapBg = if (activeTab.wordWrap) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val wrapFg = if (activeTab.wordWrap) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    color = wrapBg,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .minimumInteractiveComponentSize()
                        .clickable { onToggleWordWrap(activeTab.tabId) }
                        .testTag("term_wrap_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.WrapText,
                            contentDescription = stringResource(
                                if (activeTab.wordWrap) R.string.terminal_wrap_on else R.string.terminal_wrap_off
                            ),
                            tint = wrapFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(
                                if (activeTab.wordWrap) R.string.terminal_wrap_on else R.string.terminal_wrap_off
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = wrapFg,
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.terminal_font_size, fontSizeSp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
        }

        // Network switch banner (FR-006)
        AnimatedVisibility(visible = !isFullscreen && (networkStatus.switchedNotice || !networkStatus.isConnected)) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.terminal_network_switched, networkStatus.transportType),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        onAckNetworkSwitch()
                        onReconnect(activeTab.tabId)
                    }) {
                        Text(stringResource(R.string.action_reconnect))
                    }
                }
            }
        }

        // Search bar
        AnimatedVisibility(visible = !isFullscreen && showSearch) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = activeTab.searchQuery,
                        onValueChange = { onSearchChange(activeTab.tabId, it) },
                        placeholder = { Text(stringResource(R.string.terminal_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeTab.searchMatches.isNotEmpty()) {
                        Text(
                            text = "${activeTab.activeSearchIndex + 1}/${activeTab.searchMatches.size}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                    IconButton(onClick = { onSearchPrev(activeTab.tabId) }) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { onSearchNext(activeTab.tabId) }) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
                    }
                    IconButton(onClick = {
                        showSearch = false
                        onSearchChange(activeTab.tabId, "")
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
            }
        }

        // Direct in-shell Terminal Canvas (tap anywhere to open keyboard and type into the shell)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            TerminalCanvasView(
                snapshot = activeTab.snapshot,
                colorScheme = colorScheme,
                fontSizeSp = fontSizeSp,
                searchMatches = activeTab.searchMatches,
                activeSearchIndex = activeTab.activeSearchIndex,
                onFontSizeChange = onFontSizeChange,
                onGridResized = { cols, rows -> onResize(activeTab.tabId, cols, rows) },
                wordWrap = activeTab.wordWrap,
                ctrlSticky = activeTab.ctrlSticky,
                altSticky = activeTab.altSticky,
                keyboardToggleSignal = keyboardToggleSignal,
                highlightScheme = activeKeywordScheme,
                selection = selection,
                selectionMode = selectionMode,
                onSelectionChange = { next ->
                    selection = next
                    if (next == null && selectionMode) {
                        // Keep explicit selection mode active until user cancels or copies.
                    }
                },
                onSendInput = { bytes -> onSendInput(activeTab.tabId, bytes) },
                onConsumeModifiers = { onConsumeModifiers(activeTab.tabId) },
                modifier = Modifier.fillMaxSize()
            )

            // Floating fullscreen toggle button in top-right corner of terminal output area
            if (selection == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isFullscreen) 0.55f else 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .testTag("term_fullscreen_toggle")
                ) {
                    IconButton(onClick = onToggleFullscreen) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = stringResource(
                                if (isFullscreen) R.string.terminal_exit_fullscreen else R.string.terminal_fullscreen
                            ),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Floating selection mode hint when mode is active before dragging
            androidx.compose.animation.AnimatedVisibility(
                visible = selectionMode && selection == null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.testTag("term_selection_hint")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.terminal_select_drag_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(onClick = {
                            selection = TerminalSelection.activeScreen(activeTab.snapshot)
                        }) {
                            Text(stringResource(R.string.terminal_select_screen))
                        }
                        IconButton(onClick = { selectionMode = false }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Floating selection action bar (Copy / Share as Image / Select Screen / Close)
            androidx.compose.animation.AnimatedVisibility(
                visible = selection != null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                val shareTitle = activeTab.config.name.ifBlank { "${activeTab.config.host}:${activeTab.config.port}" }
                val shareFailMsg = stringResource(R.string.terminal_share_image_failed)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f),
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("term_selection_bar")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        TextButton(
                            onClick = {
                                val text = selection?.extractText(activeTab.snapshot).orEmpty()
                                if (text.isNotEmpty()) {
                                    onCopySelection(text)
                                }
                                selection = null
                                selectionMode = false
                            },
                            modifier = Modifier.testTag("term_sel_copy")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_copy), maxLines = 1)
                        }
                        TextButton(
                            enabled = !isSharingImage,
                            onClick = {
                                val curSel = selection ?: return@TextButton
                                val snap = activeTab.snapshot
                                isSharingImage = true
                                scope.launch {
                                    val result = withContext(Dispatchers.Default) {
                                        runCatching {
                                            val bmp = TerminalImageRenderer.renderSelectionBitmap(
                                                context = context,
                                                snapshot = snap,
                                                selection = curSel,
                                                colorScheme = colorScheme,
                                                highlightScheme = activeKeywordScheme,
                                                sessionTitle = shareTitle
                                            )
                                            TerminalImageRenderer.saveAndShareBitmap(
                                                context = context,
                                                bitmap = bmp,
                                                title = shareTitle
                                            ).getOrThrow()
                                        }
                                    }
                                    isSharingImage = false
                                    if (result.isFailure) {
                                        onShareError(result.exceptionOrNull()?.message ?: shareFailMsg)
                                    } else {
                                        selection = null
                                        selectionMode = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("term_sel_share_image")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.terminal_share_image), maxLines = 1)
                        }
                        IconButton(
                            onClick = {
                                selection = TerminalSelection.activeScreen(activeTab.snapshot)
                            },
                            modifier = Modifier.testTag("term_sel_all")
                        ) {
                            Icon(
                                Icons.Filled.SelectAll,
                                contentDescription = stringResource(R.string.terminal_select_screen),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                selection = null
                                selectionMode = false
                            },
                            modifier = Modifier.testTag("term_sel_close")
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (activeTab.state == ConnectionState.DISCONNECTED || activeTab.state == ConnectionState.ERROR) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = activeTab.error?.code?.code?.let { "[$it] " }.orEmpty() +
                                (activeTab.statusMessage.ifBlank { "Disconnected" }),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        OutlinedButton(onClick = { onReconnect(activeTab.tabId) }) {
                            Text(stringResource(R.string.action_reconnect))
                        }
                    }
                }
            }
        }

        // Toggleable 2-Row Soft Keyboard Extra-Key Bar:
        // Row 1 = Special Keys set, Row 2 = Custom Phrase group
        if (!isFullscreen && showExtraKeys) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Row 1: Special Keys
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp, vertical = 0.dp)
                            .testTag("term_extra_keys_row1"),
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        resolvedBar.keys.forEach { item ->
                            val code = ShortcutKeyCode.fromName(item.value)
                            if (code != null) {
                                val active = when (code) {
                                    ShortcutKeyCode.CTRL -> activeTab.ctrlSticky
                                    ShortcutKeyCode.ALT -> activeTab.altSticky
                                    else -> false
                                }
                                ExtraKey(
                                    label = item.label.ifBlank { code.defaultLabel },
                                    active = active,
                                    isPhrase = false,
                                    tagId = item.id
                                ) {
                                    when (code) {
                                        ShortcutKeyCode.CTRL -> onToggleCtrl(activeTab.tabId)
                                        ShortcutKeyCode.ALT -> onToggleAlt(activeTab.tabId)
                                        else -> {
                                            val bytes = TerminalKeyEncoder.encodeShortcutKey(
                                                code = code,
                                                ctrlActive = activeTab.ctrlSticky,
                                                altActive = activeTab.altSticky
                                            )
                                            if (bytes != null) {
                                                onSendInput(activeTab.tabId, bytes)
                                                if (activeTab.ctrlSticky || activeTab.altSticky) {
                                                    onConsumeModifiers(activeTab.tabId)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (item.type == ShortcutItemType.PHRASE) {
                                ExtraKey(
                                    label = item.label.ifBlank { item.value },
                                    active = false,
                                    isPhrase = true,
                                    tagId = item.id
                                ) {
                                    val payload = item.value.toByteArray(Charsets.UTF_8) +
                                        if (item.appendEnter) TerminalKeyEncoder.ENTER else ByteArray(0)
                                    onSendInput(activeTab.tabId, payload)
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )

                    // Row 2: Custom Phrase Group
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp, vertical = 0.dp)
                            .testTag("term_extra_keys_row2"),
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (resolvedBar.phrases.isEmpty()) {
                            ExtraKey(
                                label = stringResource(R.string.shortcuts_empty_phrase_row),
                                active = false,
                                isPhrase = true,
                                tagId = "add_phrase_quick"
                            ) {
                                shortcutManagerInitialTab = 2
                                showShortcutManager = true
                            }
                        } else {
                            resolvedBar.phrases.forEach { item ->
                                ExtraKey(
                                    label = item.label.ifBlank { item.value },
                                    active = false,
                                    isPhrase = true,
                                    tagId = item.id
                                ) {
                                    val payload = item.value.toByteArray(Charsets.UTF_8) +
                                        if (item.appendEnter) TerminalKeyEncoder.ENTER else ByteArray(0)
                                    onSendInput(activeTab.tabId, payload)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPortForwardSheet && activeTab.config.protocol == ProtocolType.SSH) {
        PortForwardSheet(
            title = stringResource(R.string.pf_title),
            rules = activeTab.config.portForwards,
            statuses = activeTab.portForwardStatuses,
            isLiveSession = true,
            onUpsertRule = { rule -> onUpsertPortForward(activeTab.tabId, rule) },
            onDeleteRule = { ruleId -> onDeletePortForward(activeTab.tabId, ruleId) },
            onDismiss = { showPortForwardSheet = false }
        )
    }

    if (showShortcutManager) {
        ShortcutProfileManagerSheet(
            customProfiles = shortcutProfiles,
            activeProfileId = activeTab.config.shortcutProfileId,
            initialTab = shortcutManagerInitialTab,
            onSelectForActiveSession = { profileId ->
                onSetSessionShortcutProfile(activeTab.tabId, profileId)
            },
            onSaveProfile = onSaveShortcutProfile,
            onDeleteProfile = onDeleteShortcutProfile,
            onDismiss = { showShortcutManager = false }
        )
    }

    pendingPasteText?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingPasteText = null },
            title = { Text(stringResource(R.string.terminal_paste_confirm_title)) },
            text = { Text(stringResource(R.string.terminal_paste_confirm_body, text.length)) },
            confirmButton = {
                Button(onClick = {
                    onSendInput(activeTab.tabId, text.toByteArray(Charsets.UTF_8))
                    pendingPasteText = null
                }) {
                    Text(stringResource(R.string.action_paste))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPasteText = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    pendingCloseTab?.let { tabToClose ->
        val tabLabel = tabToClose.config.name.ifBlank { "${tabToClose.config.host}:${tabToClose.config.port}" }
        AlertDialog(
            onDismissRequest = { pendingCloseTab = null },
            title = { Text(stringResource(R.string.terminal_close_confirm_title)) },
            text = { Text(stringResource(R.string.terminal_close_confirm_body, tabLabel)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCloseTab = null
                        onCloseTab(tabToClose.tabId)
                    },
                    modifier = Modifier.testTag("terminal_close_confirm_button")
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
}

@Composable
private fun peerBadgeLabel(
    effectivePeer: PeerType,
    vendor: PeerVendor,
    isOverride: Boolean
): String {
    val base = when (effectivePeer) {
        PeerType.SERVER -> stringResource(R.string.peer_server)
        PeerType.ROUTER -> stringResource(R.string.peer_router)
        PeerType.UNKNOWN -> stringResource(R.string.peer_auto)
    }
    if (isOverride || effectivePeer == PeerType.UNKNOWN) return base
    val vendorTag = when (vendor) {
        PeerVendor.HUAWEI_H3C -> "VRP"
        PeerVendor.ZTE -> "ZTE"
        PeerVendor.CISCO -> "IOS"
        PeerVendor.JUNIPER -> "JunOS"
        PeerVendor.LINUX_UNIX -> "Linux"
        else -> null
    }
    return if (vendorTag != null) "$base · $vendorTag" else base
}

@Composable
private fun ExtraKey(
    label: String,
    active: Boolean,
    isPhrase: Boolean = false,
    tagId: String = label.lowercase(),
    onClick: () -> Unit
) {
    val bgColor = when {
        active -> MaterialTheme.colorScheme.primary
        isPhrase -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fgColor = when {
        active -> MaterialTheme.colorScheme.onPrimary
        isPhrase -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 7.dp)
            .testTag("extrakey_$tagId")
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (active) 0f else 0.45f)
            ),
            modifier = Modifier
                .widthIn(min = 44.dp)
                .height(34.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 9.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = fgColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
