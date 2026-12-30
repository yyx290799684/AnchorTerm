package com.yangyx.AnchorTerm.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yangyx.AnchorTerm.MobileTermApp
import com.yangyx.AnchorTerm.R
import com.yangyx.AnchorTerm.data.KnownHostEntity
import com.yangyx.AnchorTerm.data.SshKeyEntity
import com.yangyx.AnchorTerm.data.TransferRecordEntity
import com.yangyx.AnchorTerm.data.UserSettings
import com.yangyx.AnchorTerm.model.AppLockMode
import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.ConnectionState
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.KeyAlgorithm
import com.yangyx.AnchorTerm.model.LogonActionRule
import com.yangyx.AnchorTerm.model.MacroEntry
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.RemoteFile
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.SessionViewMode
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.protocol.NetworkStatus
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.protocol.SessionCredentials
import com.yangyx.AnchorTerm.security.PinVerifyResult
import com.yangyx.AnchorTerm.security.SessionExporter
import com.yangyx.AnchorTerm.security.SessionLogEntry
import com.yangyx.AnchorTerm.security.SshKeyManager
import com.yangyx.AnchorTerm.server.LanConsoleDelegate
import com.yangyx.AnchorTerm.server.LanServerStatus
import com.yangyx.AnchorTerm.server.LanSessionDraft
import com.yangyx.AnchorTerm.server.LanWebConsoleServer
import com.yangyx.AnchorTerm.service.DeviceNotificationItem
import com.yangyx.AnchorTerm.service.SessionForegroundService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class NavDestination {
    SESSIONS,
    TERMINAL,
    FILES,
    KEYS,
    SETTINGS
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MobileTermApp
    private val container = app.container

    val sessions: StateFlow<List<SessionConfig>> = container.sessionRepository.sessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val credentials: StateFlow<List<CredentialProfile>> = container.credentialRepository.credentialsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val groups: StateFlow<List<SessionGroup>> = container.groupRepository.groupsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcutProfiles: StateFlow<List<ShortcutProfile>> = container.shortcutProfileRepository.profilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val macros: StateFlow<List<MacroEntry>> = container.macroRepository.macrosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val knownHosts: StateFlow<List<KnownHostEntity>> = container.securityRepository.knownHostsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sshKeys: StateFlow<List<SshKeyEntity>> = container.securityRepository.sshKeysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transfers: StateFlow<List<TransferRecordEntity>> = container.transferRepository.recordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = container.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val keywordSchemes: StateFlow<List<KeywordHighlightScheme>> = container.keywordSchemeStore.schemesFlow

    val networkStatus: StateFlow<NetworkStatus> = container.networkMonitor.status

    private val _currentNav = MutableStateFlow(NavDestination.SESSIONS)
    val currentNav: StateFlow<NavDestination> = _currentNav.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _plaintextPromptSession = MutableStateFlow<Pair<SessionConfig, SessionCredentials>?>(null)
    val plaintextPromptSession: StateFlow<Pair<SessionConfig, SessionCredentials>?> = _plaintextPromptSession.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _keyGenInProgress = MutableStateFlow(false)
    val keyGenInProgress: StateFlow<Boolean> = _keyGenInProgress.asStateFlow()

    private val _fileHostKeyChallenge = MutableStateFlow<HostKeyChallenge?>(null)
    private var fileHostKeyDeferred: CompletableDeferred<Boolean>? = null
    private val _fileAuthChallenge = MutableStateFlow<AuthPromptChallenge?>(null)
    private var fileAuthDeferred: CompletableDeferred<List<String>?>? = null

    private var lastBackgroundedAt: Long = 0L
    private var initialLockEvaluated: Boolean = false
    private var isSystemAuthShowing: Boolean = false
    private var clipboardClearJob: Job? = null
    private var disconnectBannerText: String = ""
    private var disconnectBannerJob: Job? = null

    val terminalManager = TerminalSessionManager(
        scope = viewModelScope,
        securityRepository = container.securityRepository,
        sessionLogger = container.sessionLogger,
        onActiveCountChanged = { syncForegroundService() },
        onConnectionLostNotify = { name, reason ->
            showDisconnectLiveBanner(name)
            if (settings.value.notifyDisconnect) {
                SessionForegroundService.notifyEvent(
                    app,
                    SessionForegroundService.CHANNEL_ALERTS,
                    2001,
                    "Connection Closed",
                    "$name: $reason"
                )
            }
        },
        resolveCredentials = { cfg -> resolveConfigAndCredentials(cfg) },
        onAutoNameDetected = { sessionId, sysname ->
            viewModelScope.launch {
                container.sessionRepository.updateSessionName(sessionId, sysname)
            }
        },
        onPasswordUpdated = { cfg, newPassword ->
            viewModelScope.launch {
                if (cfg.credentialId != null) {
                    container.secretVault.saveCredentialPassword(cfg.credentialId, newPassword)
                } else {
                    container.secretVault.saveSessionPassword(cfg.id, newPassword)
                }
            }
        },
        onPortForwardsChanged = { sessionId, rules ->
            viewModelScope.launch {
                val existing = sessions.value.firstOrNull { it.id == sessionId } ?: return@launch
                container.sessionRepository.saveSession(existing.copy(portForwards = rules), null)
            }
        },
        resolveMacroSnapshot = { container.macroRepository.getMacroSnapshot() }
    )

    val fileController = FileTransferController(
        context = app,
        scope = viewModelScope,
        securityRepository = container.securityRepository,
        transferRepository = container.transferRepository,
        sessionLogger = container.sessionLogger,
        onHostKeyChallenge = { ch ->
            val deferred = CompletableDeferred<Boolean>()
            fileHostKeyDeferred = deferred
            _fileHostKeyChallenge.value = ch
            deferred.await()
        },
        onAuthPrompt = { ch ->
            val deferred = CompletableDeferred<List<String>?>()
            fileAuthDeferred = deferred
            _fileAuthChallenge.value = ch
            deferred.await()
        },
        onTransferCountChanged = { syncForegroundService() },
        onTransferFinishedNotify = { fileName, success ->
            if (settings.value.notifyTransferDone) {
                SessionForegroundService.notifyEvent(
                    app,
                    SessionForegroundService.CHANNEL_TRANSFERS,
                    3001,
                    if (success) "Transfer Complete" else "Transfer Failed",
                    fileName
                )
            }
        }
    )

    private val lanServer = LanWebConsoleServer(
        scope = viewModelScope,
        delegate = object : LanConsoleDelegate {
            // Read directly from Room flows so the web console never gets stale data while backgrounded.
            override suspend fun currentSessions(): List<SessionConfig> =
                container.sessionRepository.sessionsFlow.first()

            override suspend fun currentGroups(): List<SessionGroup> =
                container.groupRepository.groupsFlow.first()

            override suspend fun currentCredentials(): List<CredentialProfile> =
                container.credentialRepository.credentialsFlow.first()

            override suspend fun currentShortcutSchemes(): List<ShortcutProfile> =
                container.shortcutProfileRepository.profilesFlow.first()

            override suspend fun localizeShortcutPresetName(id: String, fallback: String): String {
                val resId = when (id) {
                    com.yangyx.AnchorTerm.model.ShortcutPresets.BUILTIN_SERVER_ID -> R.string.shortcuts_preset_server
                    com.yangyx.AnchorTerm.model.ShortcutPresets.BUILTIN_ROUTER_ID -> R.string.shortcuts_preset_router
                    com.yangyx.AnchorTerm.model.ShortcutPresets.BUILTIN_KEYS_SERVER_ID -> R.string.shortcuts_preset_keys_server
                    com.yangyx.AnchorTerm.model.ShortcutPresets.BUILTIN_KEYS_ROUTER_ID -> R.string.shortcuts_preset_keys_router
                    com.yangyx.AnchorTerm.model.ShortcutPresets.BUILTIN_PHRASES_SERVER_ID -> R.string.shortcuts_preset_phrases_server
                    com.yangyx.AnchorTerm.model.ShortcutPresets.BUILTIN_PHRASES_ROUTER_ID -> R.string.shortcuts_preset_phrases_router
                    else -> return fallback
                }
                val lang = container.preferences.settingsFlow.first().language
                val ctx = if (lang == com.yangyx.AnchorTerm.model.AppLanguage.SYSTEM) {
                    app
                } else {
                    val config = android.content.res.Configuration(app.resources.configuration)
                    config.setLocale(java.util.Locale.forLanguageTag(lang.tag))
                    app.createConfigurationContext(config)
                }
                return ctx.getString(resId)
            }

            override suspend fun saveSession(config: SessionConfig, password: String?) {
                container.groupRepository.ensureGroupExists(config.groupName)
                container.sessionRepository.saveSession(config, password)
            }

            override suspend fun deleteSession(id: String) {
                container.sessionRepository.deleteSession(id)
            }

            override suspend fun deleteSessions(ids: List<String>) {
                container.sessionRepository.deleteSessions(ids)
            }

            override suspend fun moveSessionsToGroup(ids: List<String>, groupName: String) {
                container.groupRepository.ensureGroupExists(groupName)
                container.sessionRepository.moveSessionsToGroup(ids, groupName)
            }

            override suspend fun bindCredentialToSessions(ids: List<String>, credential: CredentialProfile) {
                container.sessionRepository.bindCredentialToSessions(ids, credential)
            }

            override suspend fun unbindCredentialFromSessions(ids: List<String>) {
                container.sessionRepository.unbindCredentialFromSessions(ids)
            }

            override suspend fun setShortcutProfileForSessions(ids: List<String>, shortcutProfileId: String?) {
                container.sessionRepository.setShortcutProfileForSessions(ids, shortcutProfileId)
            }

            override suspend fun importSessions(items: List<LanSessionDraft>): Int {
                items.forEach { draft ->
                    container.groupRepository.ensureGroupExists(draft.config.groupName)
                    container.sessionRepository.saveSession(draft.config, draft.password)
                }
                return items.size
            }

            override suspend fun createGroup(
                name: String,
                notes: String,
                shortcutProfileId: String?
            ): Result<SessionGroup> = container.groupRepository.createGroup(name, notes, shortcutProfileId)

            override suspend fun updateGroup(
                group: SessionGroup,
                newName: String,
                newNotes: String,
                shortcutProfileId: String?
            ): Result<SessionGroup> = container.groupRepository.updateGroup(group, newName, newNotes, shortcutProfileId)

            override suspend fun deleteGroup(group: SessionGroup) {
                container.groupRepository.deleteGroup(group, null)
            }

            override suspend fun reorderGroups(orderedIds: List<String>) {
                container.groupRepository.reorderGroups(orderedIds)
            }

            override suspend fun reorderSessions(orderedIds: List<String>) {
                container.sessionRepository.reorderSessions(orderedIds)
            }

            override suspend fun saveShortcutProfile(profile: ShortcutProfile) {
                container.shortcutProfileRepository.saveProfile(profile)
            }

            override suspend fun deleteShortcutProfile(id: String) {
                val isBuiltInReset = com.yangyx.AnchorTerm.model.ShortcutPresets.isBuiltInId(id)
                container.shortcutProfileRepository.deleteProfile(id)
                if (!isBuiltInReset) {
                    terminalManager.clearShortcutProfile(id)
                }
            }

            override suspend fun currentKeywordSchemes(): List<KeywordHighlightScheme> =
                container.keywordSchemeStore.schemesFlow.value

            override suspend fun saveKeywordScheme(scheme: KeywordHighlightScheme): Result<KeywordHighlightScheme> =
                container.keywordSchemeStore.saveScheme(scheme)

            override suspend fun resetKeywordScheme(id: String): Boolean =
                container.keywordSchemeStore.resetBuiltIn(id)

            override suspend fun deleteKeywordScheme(id: String): Boolean {
                val removed = container.keywordSchemeStore.deleteScheme(id)
                if (removed && container.preferences.settingsFlow.first().activeKeywordSchemeId == id) {
                    container.preferences.update { it.copy(activeKeywordSchemeId = "") }
                }
                return removed
            }

            override suspend fun importKeywordIni(name: String, rawText: String): Result<KeywordHighlightScheme> =
                container.keywordSchemeStore.importIniText(rawText, name).onSuccess { scheme ->
                    container.preferences.update { it.copy(activeKeywordSchemeId = scheme.id) }
                }

            override suspend fun currentTerminalThemeId(): String =
                container.preferences.settingsFlow.first().terminalThemeId

            override suspend fun currentActiveKeywordSchemeId(): String =
                container.preferences.settingsFlow.first().activeKeywordSchemeId

            override suspend fun setTerminalThemeId(id: String) {
                container.preferences.update { it.copy(terminalThemeId = id) }
            }

            override suspend fun setActiveKeywordSchemeId(id: String) {
                container.preferences.update { it.copy(activeKeywordSchemeId = id) }
            }

            override suspend fun currentSessionLogs(): List<SessionLogEntry> =
                container.sessionLogger.listLogEntries()

            override suspend fun readSessionLogText(fileName: String): String =
                container.sessionLogger.readDecryptedLogByName(fileName)

            override suspend fun deleteSessionLogFile(fileName: String): Boolean =
                container.sessionLogger.deleteLog(fileName)

            override suspend fun currentMacros(): List<MacroEntry> =
                container.macroRepository.macrosFlow.first()

            override suspend fun saveMacro(
                entry: MacroEntry,
                newValue: String?,
                clearValue: Boolean
            ): Result<MacroEntry> = container.macroRepository.saveMacro(entry, newValue, clearValue)

            override suspend fun deleteMacro(id: String) {
                container.macroRepository.deleteMacro(id)
            }

            override suspend fun getMacroValue(id: String): String? =
                container.macroRepository.getValue(id)
        }
    )

    val lanServerStatus: StateFlow<LanServerStatus> = lanServer.status

    fun startLanServer(port: Int) {
        lanServer.start(port)
    }

    fun stopLanServer() {
        lanServer.stop()
        showToast("LAN console stopped")
    }

    fun refreshLanPin() {
        lanServer.refreshPin()
        showToast("LAN access PIN refreshed")
    }

    fun refreshLanIp() {
        lanServer.refreshIp()
    }

    fun deleteSessionsBatch(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.sessionRepository.deleteSessions(ids)
            showToast("Deleted ${ids.size} session(s)")
        }
    }

    fun moveSessionsToGroupBatch(ids: List<String>, groupName: String) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.groupRepository.ensureGroupExists(groupName)
            container.sessionRepository.moveSessionsToGroup(ids, groupName)
            showToast("Moved ${ids.size} session(s) to $groupName")
        }
    }

    fun bindCredentialBatch(ids: List<String>, credentialId: String?) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            if (credentialId == null) {
                container.sessionRepository.unbindCredentialFromSessions(ids)
                showToast("Unbound account from ${ids.size} session(s)")
            } else {
                val cred = container.credentialRepository.credentialsFlow.first()
                    .firstOrNull { it.id == credentialId } ?: return@launch
                container.sessionRepository.bindCredentialToSessions(ids, cred)
                showToast("Bound ${cred.label} to ${ids.size} session(s)")
            }
        }
    }

    fun setShortcutProfileBatch(ids: List<String>, shortcutProfileId: String?) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.sessionRepository.setShortcutProfileForSessions(ids, shortcutProfileId)
            showToast("Updated shortcut scheme on ${ids.size} session(s)")
        }
    }

    override fun onCleared() {
        lanServer.stop()
        super.onCleared()
    }

    init {
        SessionForegroundService.onDisconnectAllRequested = {
            terminalManager.disconnectAll()
            fileController.disconnect()
        }
        viewModelScope.launch {
            container.groupRepository.ensureSeeded()
        }
        viewModelScope.launch {
            val loaded = container.preferences.settingsFlow.first()
            if (!initialLockEvaluated) {
                initialLockEvaluated = true
                if (loaded.appLockEnabled && canUseAppLock()) {
                    _isLocked.value = true
                }
            }
        }
        viewModelScope.launch {
            lanServer.status
                .map { it.running to it.port }
                .distinctUntilChanged()
                .collect {
                    syncForegroundService()
                }
        }
    }

    fun activeHostKeyChallenge(): StateFlow<HostKeyChallenge?> =
        if (terminalManager.hostKeyChallenge.value != null) {
            terminalManager.hostKeyChallenge
        } else {
            _fileHostKeyChallenge
        }

    fun getFileHostKeyChallenge(): StateFlow<HostKeyChallenge?> = _fileHostKeyChallenge.asStateFlow()
    fun getFileAuthChallenge(): StateFlow<AuthPromptChallenge?> = _fileAuthChallenge.asStateFlow()

    fun resolveHostKey(accepted: Boolean) {
        if (terminalManager.hostKeyChallenge.value != null) {
            terminalManager.resolveHostKey(accepted)
        } else {
            val d = fileHostKeyDeferred
            fileHostKeyDeferred = null
            _fileHostKeyChallenge.value = null
            d?.complete(accepted)
        }
    }

    fun resolveAuthPrompt(responses: List<String>?) {
        if (terminalManager.authPromptChallenge.value != null) {
            terminalManager.resolveAuthPrompt(responses)
        } else {
            val d = fileAuthDeferred
            fileAuthDeferred = null
            _fileAuthChallenge.value = null
            d?.complete(responses)
        }
    }

    fun navigateTo(dest: NavDestination) {
        _currentNav.value = dest
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun setSystemAuthShowing(showing: Boolean) {
        isSystemAuthShowing = showing
    }

    fun onAppBackgrounded() {
        if (!isSystemAuthShowing) {
            lastBackgroundedAt = System.currentTimeMillis()
        }
        // Immediately refresh live status notification when moving to background.
        syncForegroundService()
    }

    fun onAppForegrounded() {
        val s = settings.value
        if (!isSystemAuthShowing &&
            s.appLockEnabled &&
            s.appLockMode == AppLockMode.ON_BACKGROUND &&
            canUseAppLock() &&
            lastBackgroundedAt > 0L
        ) {
            val elapsedSec = (System.currentTimeMillis() - lastBackgroundedAt) / 1000L
            if (elapsedSec >= s.appLockTimeoutSec) {
                _isLocked.value = true
            }
        }
    }

    fun unlockApp() {
        isSystemAuthShowing = false
        lastBackgroundedAt = 0L
        _isLocked.value = false
    }

    fun canUseAppLock(): Boolean = isDeviceAuthAvailable() || hasPin()

    fun isDeviceAuthAvailable(): Boolean = container.biometricLockManager.isDeviceAuthAvailable()

    fun hasPin(): Boolean = container.secretVault.hasPin()

    fun setAppLockEnabled(enabled: Boolean) {
        updateSettings { it.copy(appLockEnabled = enabled) }
        if (!enabled) {
            _isLocked.value = false
        }
    }

    fun setPin(pin: String) {
        container.secretVault.setPin(pin)
        updateSettings { it.copy(appLockEnabled = true) }
        showToast("App lock PIN saved")
    }

    fun clearPinAndDisableLock() {
        container.secretVault.clearPin()
        updateSettings { it.copy(appLockEnabled = false) }
        _isLocked.value = false
    }

    fun verifyPin(pin: String): PinVerifyResult {
        val res = container.secretVault.verifyPin(pin)
        if (res is PinVerifyResult.Success) {
            unlockApp()
        }
        return res
    }

    fun isBiometricAvailable(): Boolean = container.biometricLockManager.isBiometricAvailable()
    fun getBiometricManager() = container.biometricLockManager

    fun saveSession(config: SessionConfig, password: String?) {
        viewModelScope.launch {
            container.groupRepository.ensureGroupExists(config.groupName)
            container.sessionRepository.saveSession(config, password)
            showToast("Session saved")
        }
    }

    fun saveCredential(profile: CredentialProfile, newPassword: String?, clearPassword: Boolean = false) {
        viewModelScope.launch {
            container.credentialRepository.saveCredential(profile, newPassword, clearPassword)
            showToast("Account saved")
        }
    }

    suspend fun saveCredentialAndReturn(
        profile: CredentialProfile,
        newPassword: String?,
        clearPassword: Boolean = false
    ): CredentialProfile {
        val saved = container.credentialRepository.saveCredential(profile, newPassword, clearPassword)
        showToast("Account saved")
        return saved
    }

    fun deleteCredential(id: String) {
        viewModelScope.launch {
            container.credentialRepository.deleteCredential(id)
            showToast("Account deleted")
        }
    }

    fun hasCredentialPassword(credentialId: String): Boolean =
        container.credentialRepository.hasPassword(credentialId)

    fun createGroup(name: String, notes: String = "", shortcutProfileId: String? = null) {
        viewModelScope.launch {
            container.groupRepository.createGroup(name, notes, shortcutProfileId)
                .onSuccess { showToast("Group created") }
                .onFailure { showToast(it.message ?: "Failed to create group") }
        }
    }

    suspend fun createGroupAndReturn(
        name: String,
        notes: String = "",
        shortcutProfileId: String? = null
    ): Result<SessionGroup> {
        return container.groupRepository.createGroup(name, notes, shortcutProfileId)
    }

    fun updateGroup(
        group: SessionGroup,
        newName: String,
        newNotes: String,
        shortcutProfileId: String? = group.shortcutProfileId
    ) {
        viewModelScope.launch {
            container.groupRepository.updateGroup(group, newName, newNotes, shortcutProfileId)
                .onSuccess { showToast("Group updated") }
                .onFailure { showToast(it.message ?: "Failed to update group") }
        }
    }

    fun deleteGroup(group: SessionGroup, fallbackGroupName: String? = null) {
        viewModelScope.launch {
            container.groupRepository.deleteGroup(group, fallbackGroupName)
            showToast("Group deleted")
        }
    }

    fun reorderGroups(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        viewModelScope.launch {
            container.groupRepository.reorderGroups(orderedIds)
        }
    }

    fun reorderSessions(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        viewModelScope.launch {
            container.sessionRepository.reorderSessions(orderedIds)
        }
    }

    fun setSessionViewMode(mode: SessionViewMode) {
        updateSettings { it.copy(sessionViewMode = mode) }
    }

    fun setActiveKeywordScheme(id: String) {
        updateSettings { it.copy(activeKeywordSchemeId = id) }
    }

    fun importKeywordSchemeFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = runCatching {
                app.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull().orEmpty().ifBlank { "securecrt.ini" }

            val bytes = runCatching {
                app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()

            if (bytes == null || bytes.isEmpty()) {
                showToast("Could not read keyword file")
                return@launch
            }
            container.keywordSchemeStore.importIniBytes(bytes, fileName)
                .onSuccess { scheme ->
                    updateSettings { it.copy(activeKeywordSchemeId = scheme.id) }
                    showToast("Imported ${scheme.name} (${scheme.rules.size} rules)")
                }
                .onFailure {
                    showToast("Import failed: ${it.message}")
                }
        }
    }

    fun saveKeywordScheme(scheme: KeywordHighlightScheme) {
        viewModelScope.launch(Dispatchers.IO) {
            container.keywordSchemeStore.saveScheme(scheme)
                .onSuccess { saved ->
                    if (scheme.id.isBlank()) {
                        updateSettings { it.copy(activeKeywordSchemeId = saved.id) }
                    }
                    showToast("Saved ${saved.name} (${saved.rules.size} rules)")
                }
                .onFailure {
                    showToast("Save failed: ${it.message}")
                }
        }
    }

    fun resetKeywordScheme(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val reset = container.keywordSchemeStore.resetBuiltIn(id)
            if (reset) {
                showToast("Preset reset to default")
            }
        }
    }

    fun deleteKeywordScheme(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = container.keywordSchemeStore.deleteScheme(id)
            if (removed) {
                if (settings.value.activeKeywordSchemeId == id) {
                    updateSettings { it.copy(activeKeywordSchemeId = "") }
                }
                showToast("Keyword scheme removed")
            }
        }
    }

    fun saveShortcutProfile(profile: ShortcutProfile) {
        viewModelScope.launch {
            container.shortcutProfileRepository.saveProfile(profile)
            showToast("Shortcut scheme saved")
        }
    }

    fun deleteShortcutProfile(id: String) {
        viewModelScope.launch {
            val isBuiltInReset = com.yangyx.AnchorTerm.model.ShortcutPresets.isBuiltInId(id)
            container.shortcutProfileRepository.deleteProfile(id)
            if (!isBuiltInReset) {
                terminalManager.clearShortcutProfile(id)
            }
            showToast(if (isBuiltInReset) "Preset reset to default" else "Shortcut scheme deleted")
        }
    }

    fun getMacroValue(id: String): String? = container.macroRepository.getValue(id)

    fun saveMacro(entry: MacroEntry, newValue: String?, clearValue: Boolean = false) {
        viewModelScope.launch {
            container.macroRepository.saveMacro(entry, newValue, clearValue)
                .onSuccess { showToast("Macro {${it.name}} saved") }
                .onFailure { showToast(it.message ?: "Failed to save macro") }
        }
    }

    fun deleteMacro(id: String) {
        viewModelScope.launch {
            container.macroRepository.deleteMacro(id)
            showToast("Macro deleted")
        }
    }

    fun setSessionShortcutProfileForTab(tabId: String, profileId: String?) {
        val tab = terminalManager.tabs.value.firstOrNull { it.tabId == tabId } ?: return
        terminalManager.setSessionShortcutProfile(tabId, profileId)
        if (!tab.config.isEphemeral) {
            terminalManager.syncSessionShortcutProfile(tab.config.id, profileId)
            viewModelScope.launch {
                val updated = tab.config.copy(shortcutProfileId = profileId)
                container.sessionRepository.saveSession(updated, null)
            }
        }
    }

    fun toggleWordWrap(tabId: String) {
        val enabled = terminalManager.toggleWordWrap(tabId)
        updateSettings { it.copy(wordWrapEnabled = enabled) }
    }

    fun duplicateSession(config: SessionConfig) {
        viewModelScope.launch {
            container.sessionRepository.duplicateSession(config)
            showToast("Session duplicated")
        }
    }

    fun deleteSession(id: String) {
        viewModelScope.launch {
            container.sessionRepository.deleteSession(id)
            showToast("Session deleted")
        }
    }

    fun toggleFavorite(config: SessionConfig) {
        viewModelScope.launch {
            container.sessionRepository.toggleFavorite(config.id, config.isFavorite)
        }
    }

    fun getSavedPassword(sessionId: String): String =
        container.sessionRepository.getPassword(sessionId).orEmpty()

    private fun resolveConfigAndCredentials(
        config: SessionConfig,
        transientPassword: String? = null
    ): Pair<SessionConfig, SessionCredentials> {
        val linkedProfile = config.credentialId?.let { id ->
            credentials.value.firstOrNull { it.id == id }
        }
        val effectiveConfig = if (linkedProfile != null) {
            config.copy(
                username = linkedProfile.username,
                authType = linkedProfile.authType,
                keyId = linkedProfile.keyId
            )
        } else {
            config
        }
        val password = when {
            transientPassword != null -> transientPassword
            effectiveConfig.authType != AuthType.PASSWORD -> null
            linkedProfile != null -> container.credentialRepository.getPassword(linkedProfile.id)
            effectiveConfig.isEphemeral -> null
            else -> container.sessionRepository.getPassword(effectiveConfig.id)
        }
        val privPem = if (effectiveConfig.authType == AuthType.PRIVATE_KEY) {
            effectiveConfig.keyId?.let { container.securityRepository.getPrivateKey(it) }
        } else null
        val keyPass = if (effectiveConfig.authType == AuthType.PRIVATE_KEY) {
            effectiveConfig.keyId?.let { container.securityRepository.getKeyPassphrase(it) }
        } else null
        return effectiveConfig to SessionCredentials(password, privPem, keyPass)
    }

    fun connectSession(config: SessionConfig, transientPassword: String? = null) {
        val (resolvedCfg, creds) = resolveConfigAndCredentials(config, transientPassword)

        if (resolvedCfg.protocol.isPlaintext && resolvedCfg.plaintextRiskAckAt == 0L) {
            _plaintextPromptSession.value = resolvedCfg to creds
            return
        }
        launchSession(resolvedCfg, creds)
    }

    fun confirmPlaintextRisk() {
        val (config, creds) = _plaintextPromptSession.value ?: return
        _plaintextPromptSession.value = null
        val updated = config.copy(plaintextRiskAckAt = System.currentTimeMillis())
        if (!config.isEphemeral) {
            viewModelScope.launch { container.sessionRepository.acknowledgePlaintextRisk(config.id) }
        }
        launchSession(updated, creds)
    }

    fun dismissPlaintextRisk() {
        _plaintextPromptSession.value = null
    }

    private fun launchSession(config: SessionConfig, credentials: SessionCredentials) {
        if (!config.isEphemeral) {
            viewModelScope.launch { container.sessionRepository.markConnected(config.id) }
        }
        if (config.protocol.supportsTerminal) {
            terminalManager.openTab(
                config = config,
                credentials = credentials,
                defaultScrollback = settings.value.scrollbackLines,
                defaultLogging = settings.value.sessionLoggingEnabled,
                defaultWordWrap = settings.value.wordWrapEnabled
            )
            _currentNav.value = NavDestination.TERMINAL
        } else {
            fileController.connect(config, credentials, settings.value.showHiddenFiles)
            _currentNav.value = NavDestination.FILES
        }
    }

    fun openFilesForSession(config: SessionConfig) {
        val (resolvedCfg, creds) = resolveConfigAndCredentials(config)
        if (resolvedCfg.protocol.isPlaintext && resolvedCfg.plaintextRiskAckAt == 0L) {
            _plaintextPromptSession.value = resolvedCfg to creds
            return
        }
        fileController.connect(resolvedCfg, creds, settings.value.showHiddenFiles)
        _currentNav.value = NavDestination.FILES
    }

    fun generateSshKey(name: String, algorithm: KeyAlgorithm, passphrase: String) {
        viewModelScope.launch {
            _keyGenInProgress.value = true
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    SshKeyManager.generateKeyPair(
                        algorithm = algorithm,
                        comment = name.ifBlank { "anchorterm@android" },
                        passphrase = passphrase
                    )
                }
            }
            _keyGenInProgress.value = false
            result.onSuccess { kp ->
                val entity = SshKeyEntity(
                    id = UUID.randomUUID().toString(),
                    name = name.ifBlank { "${algorithm.label} Key" },
                    algorithm = algorithm.label,
                    bitSize = kp.bitSize,
                    fingerprintSha256 = kp.fingerprintSha256,
                    publicKeyOpenSsh = kp.publicKeyOpenSsh,
                    hasPassphrase = kp.hasPassphrase,
                    createdAt = System.currentTimeMillis()
                )
                container.securityRepository.saveKey(entity, kp.privateKeyOpenSsh, passphrase)
                showToast("SSH key generated")
            }.onFailure {
                showToast("Key generation failed: ${it.message}")
            }
        }
    }

    fun importSshKey(name: String, privateKeyPem: String, passphrase: String): Boolean {
        val result = SshKeyManager.inspectImportedPrivateKey(privateKeyPem, passphrase.ifEmpty { null })
        return result.fold(
            onSuccess = { info ->
                if (info.isEncrypted && passphrase.isEmpty()) {
                    showToast("This key is encrypted. Enter its passphrase to import.")
                    return false
                }
                viewModelScope.launch {
                    val entity = SshKeyEntity(
                        id = UUID.randomUUID().toString(),
                        name = name.ifBlank { "Imported ${info.algorithm}" },
                        algorithm = info.algorithm,
                        bitSize = info.bitSize,
                        fingerprintSha256 = info.fingerprintSha256,
                        publicKeyOpenSsh = info.publicKeyOpenSsh,
                        hasPassphrase = info.isEncrypted,
                        createdAt = System.currentTimeMillis()
                    )
                    container.securityRepository.saveKey(entity, privateKeyPem.trim(), passphrase)
                    showToast("SSH key imported")
                }
                true
            },
            onFailure = {
                showToast(it.message ?: "Failed to parse private key")
                false
            }
        )
    }

    fun deleteSshKey(id: String) {
        viewModelScope.launch {
            container.securityRepository.deleteKey(id)
            showToast("SSH key deleted")
        }
    }

    fun deleteKnownHost(id: String) {
        viewModelScope.launch {
            container.securityRepository.deleteKnownHost(id)
            showToast("Known host removed")
        }
    }

    fun copySensitiveToClipboard(label: String, text: String) {
        val cm = app.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        val clearSec = settings.value.clipboardClearSec
        clipboardClearJob?.cancel()
        if (clearSec > 0) {
            clipboardClearJob = viewModelScope.launch {
                delay(clearSec * 1000L)
                runCatching {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
            showToast("Copied (auto-clears in ${clearSec}s)")
        } else {
            showToast("Copied")
        }
    }

    fun readClipboardText(): String {
        val cm = app.getSystemService(ClipboardManager::class.java) ?: return ""
        return cm.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString().orEmpty()
    }

    fun exportSessionsToUri(uri: Uri, includeEncryptedSecrets: Boolean, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val all = sessions.value
                val pwdMap = if (includeEncryptedSecrets && passphrase.isNotEmpty()) {
                    all.associate { s ->
                        val pwd = s.credentialId?.let { container.credentialRepository.getPassword(it) }
                            ?: container.sessionRepository.getPassword(s.id)
                        s.id to pwd.orEmpty()
                    }
                } else {
                    emptyMap()
                }
                val json = SessionExporter.exportToJson(all, pwdMap, includeEncryptedSecrets, passphrase)
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot open destination URI")
            }.onSuccess {
                showToast("Sessions exported")
            }.onFailure {
                showToast("Export failed: ${it.message}")
            }
        }
    }

    fun importSessionsFromUri(uri: Uri, passphrase: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Cannot read file")
                val imported = SessionExporter.importFromJson(json, passphrase).getOrThrow()
                val drafts = imported.map { LanSessionDraft(it.config, it.decryptedPassword) }
                val existing = container.sessionRepository.sessionsFlow.first()
                val creds = container.credentialRepository.credentialsFlow.first()
                val (unique, skipped) = LanWebConsoleServer.deduplicateDrafts(drafts, existing, creds)
                unique.forEach { item ->
                    container.groupRepository.ensureGroupExists(item.config.groupName)
                    container.sessionRepository.saveSession(item.config, item.password)
                }
                unique.size to skipped.size
            }.onSuccess { (importedCount, skippedCount) ->
                if (skippedCount > 0) {
                    showToast("Imported $importedCount, skipped $skippedCount duplicate(s)")
                } else {
                    showToast("Imported $importedCount sessions")
                }
            }.onFailure {
                showToast("Import failed: ${it.message}")
            }
        }
    }

    fun exportDiagnosticsToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val lines = container.sessionLogger.readDecryptedDiagnosticLog(500)
                val body = buildString {
                    appendLine("AnchorTerm Diagnostics (Redacted)")
                    appendLine("Known Hosts: ${knownHosts.value.size}")
                    appendLine("Saved Sessions: ${sessions.value.size}")
                    appendLine("Active Tabs: ${terminalManager.tabs.value.size}")
                    appendLine("Network: ${networkStatus.value.transportType} (connected=${networkStatus.value.isConnected})")
                    appendLine("---")
                    lines.forEach { appendLine(it) }
                }
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                showToast("Diagnostics exported")
            }.onFailure {
                showToast("Export failed: ${it.message}")
            }
        }
    }

    fun listSessionLogs(): List<SessionLogEntry> =
        container.sessionLogger.listLogEntries()

    fun readSessionLog(fileName: String): String =
        container.sessionLogger.readDecryptedLogByName(fileName)

    fun exportSessionLogToUri(fileName: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val text = container.sessionLogger.readDecryptedLogByName(
                    fileName,
                    maxLines = com.yangyx.AnchorTerm.security.SessionLogger.MAX_KEPT_LINES_ON_TRIM
                )
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                showToast("Session log exported")
            }.onFailure {
                showToast("Export failed: ${it.message}")
            }
        }
    }

    fun shareSessionLog(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.sessionLogger.sharePlainLog(fileName).onFailure {
                showToast("Share failed: ${it.message}")
            }
        }
    }

    fun deleteSessionLog(fileName: String): Boolean {
        val deleted = container.sessionLogger.deleteLog(fileName)
        if (deleted) showToast("Log deleted")
        return deleted
    }

    fun clearLogs() {
        container.sessionLogger.clearAllLogs()
        showToast("Encrypted logs cleared")
    }

    fun clearFinishedTransfers() {
        viewModelScope.launch { container.transferRepository.clearFinished() }
    }

    fun deleteTransfer(id: String) {
        viewModelScope.launch { container.transferRepository.delete(id) }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val wasAutoLog = settings.value.sessionLoggingEnabled
        viewModelScope.launch {
            container.preferences.update(transform)
            val isAutoLog = container.preferences.settingsFlow.first().sessionLoggingEnabled
            if (!wasAutoLog && isAutoLog) {
                terminalManager.enableLoggingForAllTabs()
            }
            syncForegroundService()
        }
    }

    fun acknowledgeNetworkSwitch() {
        container.networkMonitor.acknowledgeSwitch()
    }

    fun readSafText(uri: Uri): String? = runCatching {
        app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull()

    fun defaultConflictPolicy(): ConflictPolicy = settings.value.defaultConflictPolicy

    private fun showDisconnectLiveBanner(deviceName: String) {
        if (!settings.value.foregroundServiceEnabled) return
        val label = deviceName.ifBlank { "?" }
        disconnectBannerText = app.getString(R.string.fgs_disconnected_banner, label)
        disconnectBannerJob?.cancel()
        disconnectBannerJob = viewModelScope.launch {
            kotlinx.coroutines.delay(3000L)
            disconnectBannerText = ""
            syncForegroundService()
        }
    }

    private fun syncForegroundService() {
        val liveDevices = terminalManager.tabs.value
            .filter {
                it.state == ConnectionState.CONNECTED ||
                    it.state == ConnectionState.CONNECTING ||
                    it.state == ConnectionState.RECONNECTING ||
                    it.state == ConnectionState.AWAITING_HOST_KEY ||
                    it.state == ConnectionState.AWAITING_AUTH_INPUT
            }
            .map { tab ->
                DeviceNotificationItem(
                    tabId = tab.tabId,
                    displayName = tab.config.name.ifBlank { "${tab.config.host}:${tab.config.port}" },
                    hostPort = "${tab.config.host}:${tab.config.port}",
                    protocol = tab.config.protocol.displayName,
                    state = tab.state,
                    connectedAtMs = tab.connectedAtMs
                )
            }
        val activeTransfers = fileController.getRunningTransferCount()
        val lanPort = lanServer.status.value.let { if (it.running && it.port > 0) it.port else 0 }
        val banner = if (settings.value.foregroundServiceEnabled) disconnectBannerText else ""
        val keepForSessions = settings.value.foregroundServiceEnabled &&
            (liveDevices.isNotEmpty() || activeTransfers > 0 || banner.isNotBlank())
        if (keepForSessions || lanPort > 0) {
            SessionForegroundService.startOrUpdate(
                context = app,
                sessions = liveDevices.size,
                transfers = activeTransfers,
                devices = liveDevices,
                transientBanner = banner,
                lanServerPort = lanPort
            )
        } else {
            SessionForegroundService.stop(app)
        }
    }
}
