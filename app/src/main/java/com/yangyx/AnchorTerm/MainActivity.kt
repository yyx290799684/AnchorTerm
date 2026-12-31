package com.yangyx.AnchorTerm

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.yangyx.AnchorTerm.model.AppLanguage
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionViewMode
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import com.yangyx.AnchorTerm.service.SessionForegroundService
import com.yangyx.AnchorTerm.ui.MainViewModel
import com.yangyx.AnchorTerm.ui.NavDestination
import com.yangyx.AnchorTerm.ui.components.AppLockOverlay
import com.yangyx.AnchorTerm.ui.components.AuthPromptDialog
import com.yangyx.AnchorTerm.ui.components.HostKeyDialog
import com.yangyx.AnchorTerm.ui.components.PasswordRetryDialog
import com.yangyx.AnchorTerm.ui.components.PlaintextRiskDialog
import com.yangyx.AnchorTerm.ui.components.SessionEditorSheet
import com.yangyx.AnchorTerm.ui.components.SessionLogsSheet
import com.yangyx.AnchorTerm.ui.components.ShortcutProfileManagerSheet
import com.yangyx.AnchorTerm.ui.screens.FilesScreen
import com.yangyx.AnchorTerm.ui.screens.KeysScreen
import com.yangyx.AnchorTerm.ui.screens.SessionsScreen
import com.yangyx.AnchorTerm.ui.screens.SettingsScreen
import com.yangyx.AnchorTerm.ui.screens.TerminalScreen
import com.yangyx.AnchorTerm.ui.theme.MobileTermTheme
import java.util.Locale

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.flagSecure) {
                if (settings.flagSecure) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val localizedConfig = remember(baseConfig, settings.language) {
                if (settings.language == AppLanguage.SYSTEM) {
                    baseConfig
                } else {
                    Configuration(baseConfig).apply {
                        setLocale(Locale.forLanguageTag(settings.language.tag))
                    }
                }
            }
            val localizedContext = remember(baseContext, settings.language) {
                wrapLocale(baseContext, settings.language)
            }

            // Preserve all Activity-scoped Compose locals when overriding locale Context so
            // rememberLauncherForActivityResult / BackHandler / ViewModels never lose owners.
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalActivityResultRegistryOwner provides this,
                LocalOnBackPressedDispatcherOwner provides this,
                LocalViewModelStoreOwner provides this,
                LocalLifecycleOwner provides this
            ) {
                MobileTermTheme(themeMode = settings.themeMode) {
                    MobileTermRoot(
                        activity = this,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(SessionForegroundService.EXTRA_OPEN_TERMINAL, false) == true) {
            viewModel.navigateTo(NavDestination.TERMINAL)
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    private fun wrapLocale(context: Context, language: AppLanguage): Context {
        if (language == AppLanguage.SYSTEM) return context
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        val configContext = context.createConfigurationContext(config)
        return object : ContextWrapper(context) {
            override fun getResources() = configContext.resources
            override fun getAssets() = configContext.assets
        }
    }
}

private data class NavItemSpec(
    val dest: NavDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavItemSpec(NavDestination.SESSIONS, R.string.nav_sessions, Icons.Filled.Storage, Icons.Outlined.Storage, "nav_sessions"),
    NavItemSpec(NavDestination.TERMINAL, R.string.nav_terminal, Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_terminal"),
    NavItemSpec(NavDestination.FILES, R.string.nav_files, Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen, "nav_files"),
    NavItemSpec(NavDestination.KEYS, R.string.nav_keys, Icons.Filled.Key, Icons.Outlined.Key, "nav_keys"),
    NavItemSpec(NavDestination.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
private fun MobileTermRoot(
    activity: FragmentActivity,
    viewModel: MainViewModel
) {
    val currentNav by viewModel.currentNav.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val shortcutProfiles by viewModel.shortcutProfiles.collectAsStateWithLifecycle()
    val sshKeys by viewModel.sshKeys.collectAsStateWithLifecycle()
    val knownHosts by viewModel.knownHosts.collectAsStateWithLifecycle()
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val keywordSchemes by viewModel.keywordSchemes.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val lanServerStatus by viewModel.lanServerStatus.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val macros by viewModel.macros.collectAsStateWithLifecycle()

    val linkedDeviceCountByCredential = remember(sessions) {
        sessions.mapNotNull { it.credentialId }.groupingBy { it }.eachCount()
    }
    val tabs by viewModel.terminalManager.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.terminalManager.activeTabId.collectAsStateWithLifecycle()
    val termHostKey by viewModel.terminalManager.hostKeyChallenge.collectAsStateWithLifecycle()
    val fileHostKey by viewModel.getFileHostKeyChallenge().collectAsStateWithLifecycle()
    val termAuthPrompt by viewModel.terminalManager.authPromptChallenge.collectAsStateWithLifecycle()
    val fileAuthPrompt by viewModel.getFileAuthChallenge().collectAsStateWithLifecycle()
    val passwordRetry by viewModel.terminalManager.passwordRetryRequest.collectAsStateWithLifecycle()
    val plaintextPrompt by viewModel.plaintextPromptSession.collectAsStateWithLifecycle()
    val fileBrowserState by viewModel.fileController.browserState.collectAsStateWithLifecycle()
    val fileTabs by viewModel.fileController.tabs.collectAsStateWithLifecycle()
    val activeFileTabId by viewModel.fileController.activeTabId.collectAsStateWithLifecycle()
    val fileConflictPrompt by viewModel.fileController.activeConflictPrompt.collectAsStateWithLifecycle()
    val keyGenInProgress by viewModel.keyGenInProgress.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val sessionsListState = rememberLazyListState()
    var sessionsSearchQuery by remember { mutableStateOf("") }
    var sessionsSelectedGroup by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toastMsg) {
        val msg = toastMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    var editorVisible by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<SessionConfig?>(null) }
    var editingPasswordOverride by remember { mutableStateOf<String?>(null) }
    var editorIsQuick by remember { mutableStateOf(false) }
    var showShortcutManagerFromEditor by remember { mutableStateOf(false) }
    var showMacroManagerFromEditor by remember { mutableStateOf(false) }
    var showSessionLogsSheet by remember { mutableStateOf(false) }
    var terminalFullscreen by remember { mutableStateOf(false) }
    val isTerminalFullscreen = terminalFullscreen && currentNav == NavDestination.TERMINAL && tabs.isNotEmpty()

    LaunchedEffect(currentNav, tabs.isEmpty()) {
        if (currentNav != NavDestination.TERMINAL || tabs.isEmpty()) {
            terminalFullscreen = false
        }
    }

    LaunchedEffect(isTerminalFullscreen) {
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (isTerminalFullscreen) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    val context = LocalContext.current
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    LaunchedEffect(activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
            if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }

    if (currentNav != NavDestination.SESSIONS && !isLocked) {
        BackHandler {
            viewModel.navigateTo(NavDestination.SESSIONS)
        }
    }

    val biometricTitle = stringResource(R.string.lock_title)
    val biometricSubtitle = stringResource(R.string.lock_subtitle)
    val biometricNeg = stringResource(R.string.lock_use_pin)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (isLocked) {
            AppLockOverlay(
                biometricAvailable = viewModel.isDeviceAuthAvailable(),
                hasPin = viewModel.hasPin(),
                onRequestBiometric = {
                    viewModel.setSystemAuthShowing(true)
                    viewModel.getBiometricManager().authenticate(
                        activity = activity,
                        title = biometricTitle,
                        subtitle = biometricSubtitle,
                        negativeButtonText = biometricNeg,
                        onSuccess = {
                            viewModel.setSystemAuthShowing(false)
                            viewModel.unlockApp()
                        },
                        onError = { msg, cancelled ->
                            viewModel.setSystemAuthShowing(false)
                            if (!cancelled && msg.isNotBlank()) viewModel.showToast(msg)
                        }
                    )
                },
                onVerifyPin = { pin -> viewModel.verifyPin(pin) }
            )
            return@Surface
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val imeInsets = WindowInsets.ime
            val navBarsInsets = WindowInsets.navigationBars
            val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            var navBarHeightPx by remember { mutableIntStateOf(0) }

            Box(modifier = Modifier.fillMaxSize()) {
                // Keep NavigationBar mounted behind the IME on compact screens so closing the
                // keyboard lets the shortcut bar settle smoothly right onto it without jumping.
                if (!useRail && !isTerminalFullscreen) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .onSizeChanged { navBarHeightPx = it.height }
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentNav == item.dest
                            val badgeCount = if (item.dest == NavDestination.TERMINAL) tabs.size else 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.dest) },
                                icon = {
                                    BadgedBox(badge = {
                                        if (badgeCount > 0) Badge { Text("$badgeCount") }
                                    }) {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                // Pure layout-phase bottom inset: max(imeBottom, navBarHeight).
                // Zero recompositions per frame during keyboard open/close animations.
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            if (isTerminalFullscreen) {
                                WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            } else {
                                safeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            }
                        )
                        .layout { measurable, constraints ->
                            val imeBottom = imeInsets.getBottom(this)
                            val navBottom = navBarsInsets.getBottom(this)
                            val bottomPad = if (useRail || isTerminalFullscreen) {
                                maxOf(imeBottom, navBottom)
                            } else {
                                val barPx = if (navBarHeightPx > 0) navBarHeightPx else navBottom
                                maxOf(imeBottom, barPx)
                            }
                            val h = (constraints.maxHeight - bottomPad).coerceAtLeast(0)
                            val placeable = measurable.measure(
                                constraints.copy(minHeight = h, maxHeight = h)
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                ) {
                    if (useRail && !isTerminalFullscreen) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 80.dp)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .testTag("nav_rail_logo"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_launcher_background),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Image(
                                        painter = painterResource(R.drawable.anchorterm_launcher_fg),
                                        contentDescription = stringResource(R.string.app_name),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(0.85f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(
                                    modifier = Modifier.width(32.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                NAV_ITEMS.forEach { item ->
                                    val selected = currentNav == item.dest
                                    val badgeCount = if (item.dest == NavDestination.TERMINAL) tabs.size else 0
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(item.dest) },
                                        icon = {
                                            BadgedBox(badge = {
                                                if (badgeCount > 0) Badge { Text("$badgeCount") }
                                            }) {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = stringResource(item.labelRes)
                                                )
                                            }
                                        },
                                        label = { Text(stringResource(item.labelRes)) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (currentNav) {
                            NavDestination.SESSIONS -> SessionsScreen(
                                sessions = sessions,
                                groups = groups,
                                listState = sessionsListState,
                                searchQuery = sessionsSearchQuery,
                                onSearchQueryChange = { sessionsSearchQuery = it },
                                selectedGroup = sessionsSelectedGroup,
                                onSelectedGroupChange = { sessionsSelectedGroup = it },
                                credentials = credentials,
                                shortcutProfiles = shortcutProfiles,
                                macros = macros,
                                onGetMacroValue = { id -> viewModel.getMacroValue(id) },
                                onSaveMacro = { entry, newVal, clearVal ->
                                    viewModel.saveMacro(entry, newVal, clearVal)
                                },
                                onDeleteMacro = { id -> viewModel.deleteMacro(id) },
                                activeTabCount = tabs.size,
                                viewMode = settings.sessionViewMode,
                                onToggleViewMode = {
                                    val next = if (settings.sessionViewMode == SessionViewMode.LIST) {
                                        SessionViewMode.GRID
                                    } else {
                                        SessionViewMode.LIST
                                    }
                                    viewModel.setSessionViewMode(next)
                                },
                                onConnect = { viewModel.connectSession(it) },
                                onOpenFiles = { viewModel.openFilesForSession(it) },
                                onNewSession = {
                                    editingSession = null
                                    editingPasswordOverride = null
                                    editorIsQuick = false
                                    editorVisible = true
                                },
                                onQuickConnect = {
                                    editingSession = null
                                    editingPasswordOverride = null
                                    editorIsQuick = true
                                    editorVisible = true
                                },
                                onEditSession = {
                                    editingSession = it
                                    editingPasswordOverride = null
                                    editorIsQuick = false
                                    editorVisible = true
                                },
                                onDuplicateSession = { source ->
                                    val baseName = source.name.ifBlank { "${source.host}:${source.port}" }
                                    val copiedPwd = if (source.credentialId == null) {
                                        viewModel.getSavedPassword(source.id)
                                    } else {
                                        ""
                                    }
                                    editingSession = source.copy(
                                        id = java.util.UUID.randomUUID().toString(),
                                        name = "$baseName (Copy)",
                                        isFavorite = false,
                                        lastConnectedAt = 0L
                                    )
                                    editingPasswordOverride = copiedPwd
                                    editorIsQuick = false
                                    editorVisible = true
                                },
                                onDeleteSession = { viewModel.deleteSession(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onCreateGroup = { name, notes, shortcutId ->
                                    viewModel.createGroup(name, notes, shortcutId)
                                },
                                onUpdateGroup = { group, newName, newNotes, shortcutId ->
                                    viewModel.updateGroup(group, newName, newNotes, shortcutId)
                                },
                                onDeleteGroup = { group -> viewModel.deleteGroup(group) },
                                onReorderGroups = { ids -> viewModel.reorderGroups(ids) },
                                onReorderSessions = { ids -> viewModel.reorderSessions(ids) },
                                onSaveShortcutProfile = { viewModel.saveShortcutProfile(it) },
                                onDeleteShortcutProfile = { viewModel.deleteShortcutProfile(it) },
                                lanServerStatus = lanServerStatus,
                                onStartLanServer = { port -> viewModel.startLanServer(port) },
                                onStopLanServer = { viewModel.stopLanServer() },
                                onRefreshLanPin = { viewModel.refreshLanPin() },
                                onCopyText = { label, text -> viewModel.copySensitiveToClipboard(label, text) },
                                onDeleteSessionsBatch = { ids -> viewModel.deleteSessionsBatch(ids) },
                                onMoveSessionsToGroupBatch = { ids, group -> viewModel.moveSessionsToGroupBatch(ids, group) },
                                onBindCredentialBatch = { ids, credId -> viewModel.bindCredentialBatch(ids, credId) },
                                onSetShortcutProfileBatch = { ids, profileId -> viewModel.setShortcutProfileBatch(ids, profileId) },
                                onExportSessions = { uri, enc, pass ->
                                    viewModel.exportSessionsToUri(uri, enc, pass)
                                },
                                onImportSessions = { uri, pass ->
                                    viewModel.importSessionsFromUri(uri, pass)
                                }
                            )

                            NavDestination.TERMINAL -> TerminalScreen(
                                tabs = tabs,
                                activeTabId = activeTabId,
                                colorScheme = TerminalColorScheme.fromId(settings.terminalThemeId),
                                fontSizeSp = settings.defaultFontSizeSp,
                                showExtraKeys = settings.showExtraKeys,
                                confirmPaste = settings.confirmPaste,
                                networkStatus = networkStatus,
                                groups = groups,
                                shortcutProfiles = shortcutProfiles,
                                onSelectTab = { viewModel.terminalManager.selectTab(it) },
                                onCloseTab = { viewModel.terminalManager.closeTab(it) },
                                onReconnect = { viewModel.terminalManager.reconnectTab(it) },
                                onSendInput = { id, bytes -> viewModel.terminalManager.sendInput(id, bytes) },
                                onResize = { id, c, r -> viewModel.terminalManager.resizeTab(id, c, r) },
                                onClearBuffer = { viewModel.terminalManager.clearBuffer(it) },
                                onToggleLogging = { id ->
                                    viewModel.terminalManager.toggleLogging(id)
                                },
                                onToggleCtrl = { viewModel.terminalManager.toggleCtrl(it) },
                                onToggleAlt = { viewModel.terminalManager.toggleAlt(it) },
                                onConsumeModifiers = { viewModel.terminalManager.consumeModifiers(it) },
                                onSearchChange = { id, q -> viewModel.terminalManager.updateSearch(id, q) },
                                onSearchNext = { viewModel.terminalManager.nextSearchMatch(it) },
                                onSearchPrev = { viewModel.terminalManager.prevSearchMatch(it) },
                                onFontSizeChange = { size -> viewModel.updateSettings { it.copy(defaultFontSizeSp = size) } },
                                onCopyBuffer = { id ->
                                    val text = viewModel.terminalManager.getBufferText(id)
                                    if (text.isNotEmpty()) viewModel.copySensitiveToClipboard("terminal", text)
                                },
                                onCopySelection = { text ->
                                    if (text.isNotEmpty()) viewModel.copySensitiveToClipboard("terminal_selection", text)
                                },
                                onShareError = { msg -> viewModel.showToast(msg) },
                                onReadClipboard = { viewModel.readClipboardText() },
                                onOpenFilesForSession = { viewModel.openFilesForSession(it) },
                                onAckNetworkSwitch = { viewModel.acknowledgeNetworkSwitch() },
                                onSetPeerTypeOverride = { id, type -> viewModel.terminalManager.setPeerTypeOverride(id, type) },
                                onToggleWordWrap = { id -> viewModel.toggleWordWrap(id) },
                                onSetSessionShortcutProfile = { tabId, profileId ->
                                    viewModel.setSessionShortcutProfileForTab(tabId, profileId)
                                },
                                onSaveShortcutProfile = { viewModel.saveShortcutProfile(it) },
                                onDeleteShortcutProfile = { viewModel.deleteShortcutProfile(it) },
                                keywordSchemes = keywordSchemes,
                                activeKeywordSchemeId = settings.activeKeywordSchemeId,
                                onSelectKeywordScheme = { viewModel.setActiveKeywordScheme(it) },
                                onOpenLogs = { showSessionLogsSheet = true },
                                onUpsertPortForward = { tabId, rule ->
                                    viewModel.terminalManager.upsertPortForward(tabId, rule)
                                },
                                onDeletePortForward = { tabId, ruleId ->
                                    viewModel.terminalManager.removePortForward(tabId, ruleId)
                                },
                                isFullscreen = isTerminalFullscreen,
                                onToggleFullscreen = { terminalFullscreen = !terminalFullscreen },
                                onGoToSessions = { viewModel.navigateTo(NavDestination.SESSIONS) }
                            )

                            NavDestination.FILES -> FilesScreen(
                                browserState = fileBrowserState,
                                tabs = fileTabs,
                                activeTabId = activeFileTabId,
                                fileCapableSessions = sessions.filter { it.protocol.supportsFiles },
                                transfers = transfers,
                                conflictPolicy = settings.defaultConflictPolicy,
                                conflictPrompt = fileConflictPrompt,
                                onConnectSession = { viewModel.openFilesForSession(it) },
                                onSelectTab = { viewModel.fileController.selectTab(it) },
                                onCloseTab = { viewModel.fileController.closeTab(it) },
                                onReconnectTab = { viewModel.fileController.reconnectTab(it) },
                                runningTransferCountForTab = { viewModel.fileController.runningTransferCountForTab(it) },
                                findOpenTabId = { viewModel.fileController.findTabIdForSession(it) },
                                onNavigateDir = { viewModel.fileController.loadDir(it) },
                                onNavigateUp = { viewModel.fileController.navigateUp() },
                                onRefresh = { viewModel.fileController.loadDir(fileBrowserState.currentPath) },
                                onToggleHidden = {
                                    val next = !fileBrowserState.showHidden
                                    viewModel.updateSettings { it.copy(showHiddenFiles = next) }
                                    viewModel.fileController.setShowHidden(next)
                                },
                                onSetSortMode = { viewModel.fileController.setSortMode(it) },
                                onChangeConflictPolicy = { p ->
                                    viewModel.updateSettings { it.copy(defaultConflictPolicy = p) }
                                },
                                onResolveConflict = { id, policy ->
                                    viewModel.fileController.resolveUploadConflict(id, policy)
                                },
                                onCreateDir = { viewModel.fileController.createDirectory(it) },
                                onRenameFile = { f, name -> viewModel.fileController.renameFile(f, name) },
                                onDeleteFile = { viewModel.fileController.deleteFile(it) },
                                onUploadUri = { uri ->
                                    viewModel.fileController.enqueueUpload(uri, settings.defaultConflictPolicy)
                                },
                                onDownloadToUri = { file, uri ->
                                    viewModel.fileController.enqueueDownload(file, uri)
                                },
                                onCancelTransfer = { viewModel.fileController.cancelTransfer(it) },
                                onClearFinishedTransfers = { viewModel.clearFinishedTransfers() }
                            )

                            NavDestination.KEYS -> KeysScreen(
                                credentials = credentials,
                                linkedDeviceCountByCredential = linkedDeviceCountByCredential,
                                hasCredentialPassword = { id -> viewModel.hasCredentialPassword(id) },
                                sshKeys = sshKeys,
                                knownHosts = knownHosts,
                                keyGenInProgress = keyGenInProgress,
                                onSaveCredential = { profile, newPwd, clearPwd ->
                                    viewModel.saveCredential(profile, newPwd, clearPwd)
                                },
                                onDeleteCredential = { id -> viewModel.deleteCredential(id) },
                                onGenerateKey = { n, a, p -> viewModel.generateSshKey(n, a, p) },
                                onImportKey = { n, pem, p -> viewModel.importSshKey(n, pem, p) },
                                onDeleteKey = { viewModel.deleteSshKey(it) },
                                onCopyPublicKey = { pub -> viewModel.copySensitiveToClipboard("ssh_pubkey", pub) },
                                onDeleteKnownHost = { viewModel.deleteKnownHost(it) },
                                onReadSafText = { viewModel.readSafText(it) }
                            )

                            NavDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                hasPin = viewModel.hasPin(),
                                deviceAuthAvailable = viewModel.isDeviceAuthAvailable(),
                                notifPermissionGranted = notifGranted,
                                keywordSchemes = keywordSchemes,
                                onRequestNotifPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onImportKeywordScheme = { viewModel.importKeywordSchemeFromUri(it) },
                                onSaveKeywordScheme = { viewModel.saveKeywordScheme(it) },
                                onResetKeywordScheme = { viewModel.resetKeywordScheme(it) },
                                onDeleteKeywordScheme = { viewModel.deleteKeywordScheme(it) },
                                onSetAppLockEnabled = { viewModel.setAppLockEnabled(it) },
                                onSetPin = { viewModel.setPin(it) },
                                onDisableLock = { viewModel.clearPinAndDisableLock() },
                                onExportDiagnostics = { viewModel.exportDiagnosticsToUri(it) },
                                onOpenSessionLogs = { showSessionLogsSheet = true },
                                onClearLogs = { viewModel.clearLogs() }
                            )
                        }
                    }
                }

                // SnackbarHost sits cleanly above max(imeBottom, navBarHeight).
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(safeInsets.only(WindowInsetsSides.Horizontal))
                        .layout { measurable, constraints ->
                            val imeBottom = imeInsets.getBottom(this)
                            val navBottom = navBarsInsets.getBottom(this)
                            val bottomOffset = if (useRail || isTerminalFullscreen) {
                                maxOf(imeBottom, navBottom)
                            } else {
                                val barPx = if (navBarHeightPx > 0) navBarHeightPx else navBottom
                                maxOf(imeBottom, barPx)
                            }
                            val placeable = measurable.measure(constraints.copy(minHeight = 0))
                            layout(constraints.maxWidth, placeable.height + bottomOffset) {
                                placeable.placeRelative((constraints.maxWidth - placeable.width) / 2, 0)
                            }
                        }
                )
            }
        }
    }

    if (editorVisible) {
        SessionEditorSheet(
            initial = editingSession,
            initialPassword = editingPasswordOverride ?: editingSession?.takeIf { it.credentialId == null }
                ?.let { viewModel.getSavedPassword(it.id) }.orEmpty(),
            isQuickConnect = editorIsQuick,
            groups = groups,
            credentials = credentials,
            existingSessions = sessions,
            shortcutProfiles = shortcutProfiles,
            macros = macros,
            sshKeys = sshKeys,
            hasCredentialPassword = { id -> viewModel.hasCredentialPassword(id) },
            linkedDeviceCountByCredential = linkedDeviceCountByCredential,
            defaultTimeoutSec = settings.defaultTimeoutSec,
            defaultKeepaliveSec = settings.defaultKeepaliveSec,
            onCreateGroup = { name, notes, shortcutId ->
                viewModel.createGroupAndReturn(name, notes, shortcutId)
            },
            onSaveCredential = { profile, newPwd, clearPwd ->
                viewModel.saveCredentialAndReturn(profile, newPwd, clearPwd)
            },
            onOpenShortcutManager = { showShortcutManagerFromEditor = true },
            onOpenMacroManager = { showMacroManagerFromEditor = true },
            onDismiss = { editorVisible = false },
            onSubmit = { cfg, pwd ->
                editorVisible = false
                if (editorIsQuick) {
                    viewModel.connectSession(cfg, pwd)
                } else {
                    viewModel.saveSession(cfg, pwd)
                }
            }
        )
    }

    if (showShortcutManagerFromEditor) {
        ShortcutProfileManagerSheet(
            customProfiles = shortcutProfiles,
            onSaveProfile = { viewModel.saveShortcutProfile(it) },
            onDeleteProfile = { viewModel.deleteShortcutProfile(it) },
            onDismiss = { showShortcutManagerFromEditor = false }
        )
    }

    if (showMacroManagerFromEditor) {
        com.yangyx.AnchorTerm.ui.components.MacroManagerSheet(
            macros = macros,
            onGetMacroValue = { id -> viewModel.getMacroValue(id) },
            onSaveMacro = { entry, newVal, clearVal ->
                viewModel.saveMacro(entry, newVal, clearVal)
            },
            onDeleteMacro = { id -> viewModel.deleteMacro(id) },
            onCopyPlaceholder = { placeholder -> viewModel.copySensitiveToClipboard("macro_placeholder", placeholder) },
            onDismiss = { showMacroManagerFromEditor = false }
        )
    }

    if (showSessionLogsSheet) {
        SessionLogsSheet(
            onListLogs = { viewModel.listSessionLogs() },
            onReadLog = { fileName -> viewModel.readSessionLog(fileName) },
            onExportLogToUri = { fileName, uri -> viewModel.exportSessionLogToUri(fileName, uri) },
            onShareLog = { fileName -> viewModel.shareSessionLog(fileName) },
            onDeleteLog = { fileName -> viewModel.deleteSessionLog(fileName) },
            onClearAllLogs = { viewModel.clearLogs() },
            onCopyText = { text -> viewModel.copySensitiveToClipboard("session_log", text) },
            keywordSchemes = keywordSchemes,
            defaultKeywordSchemeId = settings.activeKeywordSchemeId,
            defaultFontSizeSp = settings.defaultFontSizeSp,
            onDismiss = { showSessionLogsSheet = false }
        )
    }

    (termHostKey ?: fileHostKey)?.let { challenge ->
        HostKeyDialog(
            challenge = challenge,
            onAccept = { viewModel.resolveHostKey(true) },
            onReject = { viewModel.resolveHostKey(false) }
        )
    }

    (termAuthPrompt ?: fileAuthPrompt)?.let { challenge ->
        AuthPromptDialog(
            challenge = challenge,
            onSubmit = { viewModel.resolveAuthPrompt(it) },
            onCancel = { viewModel.resolveAuthPrompt(null) }
        )
    }

    passwordRetry?.let { req ->
        PasswordRetryDialog(
            request = req,
            onSubmit = { pwd, save ->
                viewModel.terminalManager.submitRetryPassword(req.tabId, pwd, save)
            },
            onCancel = { viewModel.terminalManager.dismissPasswordRetry() }
        )
    }

    plaintextPrompt?.let { (cfg, _) ->
        PlaintextRiskDialog(
            protocol = cfg.protocol,
            onConfirm = { viewModel.confirmPlaintextRisk() },
            onCancel = { viewModel.dismissPlaintextRisk() }
        )
    }
}
