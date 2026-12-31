package com.yangyx.AnchorTerm.ui

import com.yangyx.AnchorTerm.data.SecurityRepository
import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.ConnectionState
import com.yangyx.AnchorTerm.model.ErrorCode
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.PasswordPromptReason
import com.yangyx.AnchorTerm.model.PasswordRetryRequest
import com.yangyx.AnchorTerm.model.PeerInfo
import com.yangyx.AnchorTerm.model.PeerType
import com.yangyx.AnchorTerm.model.PortForwardRule
import com.yangyx.AnchorTerm.model.PortForwardStatus
import com.yangyx.AnchorTerm.model.ProtocolError
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.protocol.LogonActionRunner
import com.yangyx.AnchorTerm.protocol.MacroSnapshot
import com.yangyx.AnchorTerm.protocol.PeerDetector
import com.yangyx.AnchorTerm.protocol.ProtocolErrorMapper
import com.yangyx.AnchorTerm.protocol.SessionCredentials
import com.yangyx.AnchorTerm.protocol.SshTerminalConnection
import com.yangyx.AnchorTerm.protocol.TelnetTerminalConnection
import com.yangyx.AnchorTerm.protocol.TerminalCallbacks
import com.yangyx.AnchorTerm.protocol.TerminalConnection
import com.yangyx.AnchorTerm.security.SessionLogger
import com.yangyx.AnchorTerm.terminal.SearchMatch
import com.yangyx.AnchorTerm.terminal.TerminalEmulator
import com.yangyx.AnchorTerm.terminal.TerminalSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class TerminalTab(
    val tabId: String,
    val config: SessionConfig,
    val state: ConnectionState = ConnectionState.IDLE,
    val error: ProtocolError? = null,
    val statusMessage: String = "",
    val unreadOutput: Boolean = false,
    val loggingEnabled: Boolean = false,
    val ctrlSticky: Boolean = false,
    val altSticky: Boolean = false,
    val searchQuery: String = "",
    val searchMatches: List<SearchMatch> = emptyList(),
    val activeSearchIndex: Int = 0,
    val peerInfo: PeerInfo = PeerInfo(),
    val peerTypeOverride: PeerType? = null,
    val sysnameApplied: Boolean = false,
    val wordWrap: Boolean = true,
    val connectedAtMs: Long = 0L,
    val snapshotVersion: Int = 0,
    val snapshot: TerminalSnapshot,
    val portForwardStatuses: Map<String, PortForwardStatus> = emptyMap()
) {
    fun effectivePeerType(): PeerType = peerTypeOverride ?: peerInfo.type

    val isActiveConnection: Boolean
        get() = state == ConnectionState.CONNECTED ||
            state == ConnectionState.CONNECTING ||
            state == ConnectionState.AWAITING_HOST_KEY ||
            state == ConnectionState.AWAITING_AUTH_INPUT ||
            state == ConnectionState.RECONNECTING
}

class TerminalSessionManager(
    private val scope: CoroutineScope,
    private val securityRepository: SecurityRepository,
    private val sessionLogger: SessionLogger,
    private val onActiveCountChanged: (Int) -> Unit,
    private val onConnectionLostNotify: (String, String) -> Unit,
    private val resolveCredentials: ((SessionConfig) -> Pair<SessionConfig, SessionCredentials>)? = null,
    private val onAutoNameDetected: ((sessionId: String, sysname: String) -> Unit)? = null,
    private val onPasswordUpdated: ((config: SessionConfig, newPassword: String) -> Unit)? = null,
    private val onPortForwardsChanged: ((sessionId: String, rules: List<PortForwardRule>) -> Unit)? = null,
    private val resolveMacroSnapshot: (suspend () -> MacroSnapshot)? = null
) {
    private val emulators = mutableMapOf<String, TerminalEmulator>()
    private val connections = mutableMapOf<String, TerminalConnection>()
    private val savedCredentials = mutableMapOf<String, SessionCredentials>()
    private val logonRunners = java.util.concurrent.ConcurrentHashMap<String, LogonActionRunner>()

    private val _tabs = MutableStateFlow<List<TerminalTab>>(emptyList())
    val tabs: StateFlow<List<TerminalTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _hostKeyChallenge = MutableStateFlow<HostKeyChallenge?>(null)
    val hostKeyChallenge: StateFlow<HostKeyChallenge?> = _hostKeyChallenge.asStateFlow()
    private var hostKeyDeferred: CompletableDeferred<Boolean>? = null

    private val _authPromptChallenge = MutableStateFlow<AuthPromptChallenge?>(null)
    val authPromptChallenge: StateFlow<AuthPromptChallenge?> = _authPromptChallenge.asStateFlow()
    private var authPromptDeferred: CompletableDeferred<List<String>?>? = null

    private val _passwordRetryRequest = MutableStateFlow<PasswordRetryRequest?>(null)
    val passwordRetryRequest: StateFlow<PasswordRetryRequest?> = _passwordRetryRequest.asStateFlow()

    fun openTab(
        config: SessionConfig,
        credentials: SessionCredentials,
        defaultScrollback: Int,
        defaultLogging: Boolean,
        defaultWordWrap: Boolean = true
    ): String {
        val tabId = UUID.randomUUID().toString()
        val emulator = TerminalEmulator(
            initialCols = 80,
            initialRows = 24,
            maxScrollback = defaultScrollback,
            onLineCommitted = { line ->
                val tab = _tabs.value.firstOrNull { it.tabId == tabId }
                if (tab?.loggingEnabled == true) {
                    sessionLogger.appendLine(tabId, config.name.ifBlank { config.host }, line)
                }
            }
        )
        emulators[tabId] = emulator
        // Keep ephemeral credentials only in RAM for active tab reconnect; clear on close.
        savedCredentials[tabId] = credentials

        if (defaultLogging) {
            sessionLogger.startNewSessionLog(tabId, config.name.ifBlank { config.host })
        }

        val initialTab = TerminalTab(
            tabId = tabId,
            config = config,
            state = ConnectionState.CONNECTING,
            loggingEnabled = defaultLogging,
            wordWrap = defaultWordWrap,
            snapshot = emulator.snapshot(wrapMode = defaultWordWrap)
        )
        _tabs.update { it + initialTab }
        _activeTabId.value = tabId
        connectTab(tabId)
        emitActiveCount()
        return tabId
    }

    fun selectTab(tabId: String) {
        _activeTabId.value = tabId
        _tabs.update { list ->
            list.map { if (it.tabId == tabId) it.copy(unreadOutput = false) else it }
        }
    }

    fun reconnectTab(tabId: String) {
        val existing = _tabs.value.firstOrNull { it.tabId == tabId } ?: return
        connections.remove(tabId)?.disconnect()
        val refreshed = if (!existing.config.isEphemeral && resolveCredentials != null) {
            resolveCredentials.invoke(existing.config)
        } else {
            null
        }
        if (refreshed != null) {
            savedCredentials[tabId] = refreshed.second
        }
        updateTab(tabId) {
            it.copy(
                config = refreshed?.first ?: it.config,
                state = ConnectionState.RECONNECTING,
                error = null,
                statusMessage = "",
                peerInfo = PeerInfo()
            )
        }
        connectTab(tabId)
        emulators[tabId]?.writeText("\r\n\u001b[36m[AnchorTerm] Reconnecting to ${existing.config.host}:${existing.config.port}...\u001b[0m\r\n")
        refreshSnapshot(tabId)
        emitActiveCount()
    }

    fun closeTab(tabId: String) {
        emulators[tabId]?.flushPendingLogLine()
        sessionLogger.stopSessionLog(tabId)
        connections.remove(tabId)?.disconnect()
        emulators.remove(tabId)
        savedCredentials.remove(tabId)
        logonRunners.remove(tabId)
        _tabs.update { list -> list.filterNot { it.tabId == tabId } }
        if (_activeTabId.value == tabId) {
            _activeTabId.value = _tabs.value.lastOrNull()?.tabId
        }
        emitActiveCount()
    }

    fun disconnectAll() {
        val ids = _tabs.value.map { it.tabId }
        ids.forEach { id ->
            connections.remove(id)?.disconnect()
            savedCredentials.remove(id)
            updateTab(id) { it.copy(state = ConnectionState.DISCONNECTED, statusMessage = "Disconnected") }
        }
        emitActiveCount()
    }

    fun sendInput(tabId: String, bytes: ByteArray) {
        connections[tabId]?.sendInput(bytes)
    }

    fun resizeTab(tabId: String, cols: Int, rows: Int) {
        val emulator = emulators[tabId] ?: return
        if (emulator.cols == cols && emulator.rows == rows) return
        emulator.resize(cols, rows)
        connections[tabId]?.resize(cols, rows)
        refreshSnapshot(tabId)
    }

    fun clearBuffer(tabId: String) {
        emulators[tabId]?.clearAll()
        refreshSnapshot(tabId)
    }

    fun toggleLogging(tabId: String): String? {
        var createdFileName: String? = null
        var turningOn = false
        var label = "session"
        updateTab(tabId) { cur ->
            val next = !cur.loggingEnabled
            turningOn = next
            label = cur.config.name.ifBlank { cur.config.host }
            cur.copy(loggingEnabled = next)
        }
        if (turningOn) {
            emulators[tabId]?.clearPendingLogLine()
            createdFileName = sessionLogger.startNewSessionLog(tabId, label)?.name
        } else {
            emulators[tabId]?.flushPendingLogLine()
            sessionLogger.stopSessionLog(tabId)
        }
        return createdFileName
    }

    fun enableLoggingForAllTabs() {
        val toStart = mutableListOf<Pair<String, String>>()
        _tabs.update { list ->
            list.map { cur ->
                if (!cur.loggingEnabled) {
                    val label = cur.config.name.ifBlank { cur.config.host }
                    toStart += cur.tabId to label
                    cur.copy(loggingEnabled = true)
                } else {
                    cur
                }
            }
        }
        toStart.forEach { (tabId, label) ->
            emulators[tabId]?.clearPendingLogLine()
            sessionLogger.startNewSessionLog(tabId, label)
        }
    }

    fun toggleCtrl(tabId: String) {
        updateTab(tabId) { it.copy(ctrlSticky = !it.ctrlSticky) }
    }

    fun toggleAlt(tabId: String) {
        updateTab(tabId) { it.copy(altSticky = !it.altSticky) }
    }

    fun consumeModifiers(tabId: String) {
        updateTab(tabId) { it.copy(ctrlSticky = false, altSticky = false) }
    }

    fun setPeerTypeOverride(tabId: String, type: PeerType?) {
        updateTab(tabId) { it.copy(peerTypeOverride = type) }
    }

    fun toggleWordWrap(tabId: String): Boolean {
        var newValue = true
        updateTab(tabId) { cur ->
            newValue = !cur.wordWrap
            cur.copy(wordWrap = newValue)
        }
        refreshSnapshot(tabId)
        return newValue
    }

    fun setSessionShortcutProfile(tabId: String, profileId: String?) {
        updateTab(tabId) { cur ->
            cur.copy(config = cur.config.copy(shortcutProfileId = profileId))
        }
    }

    fun syncSessionShortcutProfile(sessionId: String, profileId: String?) {
        _tabs.update { list ->
            list.map { tab ->
                if (tab.config.id == sessionId) {
                    tab.copy(config = tab.config.copy(shortcutProfileId = profileId))
                } else {
                    tab
                }
            }
        }
    }

    fun clearShortcutProfile(profileId: String) {
        _tabs.update { list ->
            list.map { tab ->
                if (tab.config.shortcutProfileId == profileId) {
                    tab.copy(config = tab.config.copy(shortcutProfileId = null))
                } else {
                    tab
                }
            }
        }
    }

    fun getBufferText(tabId: String): String = emulators[tabId]?.getAllText().orEmpty()

    fun updateSearch(tabId: String, query: String) {
        val tab = _tabs.value.firstOrNull { it.tabId == tabId }
        val matches = if (query.isEmpty() || tab == null) {
            emptyList()
        } else {
            TerminalEmulator.searchInLines(tab.snapshot.lines, query)
        }
        updateTab(tabId) {
            it.copy(searchQuery = query, searchMatches = matches, activeSearchIndex = 0)
        }
    }

    fun nextSearchMatch(tabId: String) {
        updateTab(tabId) { tab ->
            if (tab.searchMatches.isEmpty()) tab
            else tab.copy(activeSearchIndex = (tab.activeSearchIndex + 1) % tab.searchMatches.size)
        }
    }

    fun prevSearchMatch(tabId: String) {
        updateTab(tabId) { tab ->
            if (tab.searchMatches.isEmpty()) tab
            else tab.copy(activeSearchIndex = (tab.activeSearchIndex - 1 + tab.searchMatches.size) % tab.searchMatches.size)
        }
    }

    fun resolveHostKey(accepted: Boolean) {
        val deferred = hostKeyDeferred
        hostKeyDeferred = null
        _hostKeyChallenge.value = null
        deferred?.complete(accepted)
    }

    fun resolveAuthPrompt(responses: List<String>?) {
        val deferred = authPromptDeferred
        authPromptDeferred = null
        _authPromptChallenge.value = null
        deferred?.complete(responses)
    }

    fun submitRetryPassword(tabId: String, newPassword: String, savePassword: Boolean) {
        val req = _passwordRetryRequest.value
        _passwordRetryRequest.value = null
        val tab = _tabs.value.firstOrNull { it.tabId == tabId } ?: return
        val existingCreds = savedCredentials[tabId] ?: SessionCredentials()
        savedCredentials[tabId] = existingCreds.copy(password = newPassword)
        if (savePassword && !tab.config.isEphemeral && newPassword.isNotEmpty()) {
            onPasswordUpdated?.invoke(tab.config, newPassword)
        }
        val targetCfg = req?.config ?: tab.config
        connections.remove(tabId)?.disconnect()
        updateTab(tabId) {
            it.copy(
                config = targetCfg,
                state = ConnectionState.CONNECTING,
                error = null,
                statusMessage = ""
            )
        }
        connectTab(tabId)
        emitActiveCount()
    }

    fun dismissPasswordRetry() {
        val req = _passwordRetryRequest.value ?: return
        _passwordRetryRequest.value = null
        updateTab(req.tabId) { cur ->
            if (cur.state == ConnectionState.AWAITING_AUTH_INPUT) {
                cur.copy(state = ConnectionState.DISCONNECTED, statusMessage = "Password entry cancelled")
            } else cur
        }
        emitActiveCount()
    }

    fun upsertPortForward(tabId: String, rule: PortForwardRule) {
        var updatedRules: List<PortForwardRule> = emptyList()
        var sessionConfig: SessionConfig? = null
        updateTab(tabId) { cur ->
            val list = cur.config.portForwards.toMutableList()
            val idx = list.indexOfFirst { it.id == rule.id }
            if (idx >= 0) list[idx] = rule else list.add(rule)
            updatedRules = list.toList()
            sessionConfig = cur.config
            cur.copy(config = cur.config.copy(portForwards = updatedRules))
        }
        val cfg = sessionConfig
        if (cfg != null && !cfg.isEphemeral) {
            onPortForwardsChanged?.invoke(cfg.id, updatedRules)
        }
        (connections[tabId] as? SshTerminalConnection)?.applyPortForward(rule)
    }

    fun removePortForward(tabId: String, ruleId: String) {
        var updatedRules: List<PortForwardRule> = emptyList()
        var sessionConfig: SessionConfig? = null
        updateTab(tabId) { cur ->
            updatedRules = cur.config.portForwards.filterNot { it.id == ruleId }
            sessionConfig = cur.config
            cur.copy(
                config = cur.config.copy(portForwards = updatedRules),
                portForwardStatuses = cur.portForwardStatuses - ruleId
            )
        }
        val cfg = sessionConfig
        if (cfg != null && !cfg.isEphemeral) {
            onPortForwardsChanged?.invoke(cfg.id, updatedRules)
        }
        (connections[tabId] as? SshTerminalConnection)?.removePortForward(ruleId)
    }

    private fun connectTab(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.tabId == tabId } ?: return
        val emulator = emulators[tabId] ?: return
        val credentials = savedCredentials[tabId] ?: SessionCredentials()

        // If password auth is selected and no password is available yet, prompt immediately before failing.
        if (tab.config.protocol == ProtocolType.SSH &&
            tab.config.authType == AuthType.PASSWORD &&
            credentials.password.isNullOrEmpty()
        ) {
            updateTab(tabId) { it.copy(state = ConnectionState.AWAITING_AUTH_INPUT, statusMessage = "Password required") }
            _passwordRetryRequest.value = PasswordRetryRequest(
                tabId = tabId,
                config = tab.config,
                reason = PasswordPromptReason.MISSING
            )
            return
        }

        val banner = "\u001b[36m[AnchorTerm]\u001b[0m Connecting to \u001b[1m${tab.config.host}:${tab.config.port}\u001b[0m (${tab.config.protocol.displayName})...\r\n"
        emulator.writeText(banner)
        refreshSnapshot(tabId)

        val callbacks = object : TerminalCallbacks {
            override fun onPeerDetected(peerInfo: PeerInfo) {
                updateTab(tabId) { it.copy(peerInfo = peerInfo) }
            }

            override fun onOutput(bytes: ByteArray, length: Int) {
                emulator.write(bytes, length)
                val runner = logonRunners[tabId]
                if (runner != null && !runner.isDone && length > 0) {
                    val decoded = runCatching {
                        String(bytes, 0, length, Charsets.UTF_8)
                    }.getOrDefault("")
                    val triggers = runner.onOutput(decoded)
                    if (triggers.isNotEmpty()) {
                        scope.launch(Dispatchers.IO) {
                            triggers.forEach { trigger ->
                                trigger.resolvedSecrets.forEach { secret ->
                                    sessionLogger.registerTransientSecret(tabId, secret)
                                }
                                if (trigger.missingMacros.isNotEmpty()) {
                                    sessionLogger.appendDiagnostic(
                                        "LogonAction missing macro(s) on ${tab.config.host}: ${trigger.missingMacros.joinToString()}"
                                    )
                                }
                                delay(120L)
                                connections[tabId]?.sendInput(trigger.payloadBytes())
                            }
                        }
                    }
                }
                val currentTab = _tabs.value.firstOrNull { it.tabId == tabId }
                if (currentTab != null && (
                        currentTab.peerInfo.type == PeerType.UNKNOWN ||
                        currentTab.peerInfo.sysname == null ||
                        (!currentTab.sysnameApplied && PeerDetector.isAutoNameCandidate(currentTab.config))
                    )
                ) {
                    val updatedPeer = PeerDetector.detectFromOutput(
                        emulator.getTailLines(16),
                        currentTab.peerInfo
                    )
                    val detectedSysname = updatedPeer.sysname
                    val shouldAutoRename = !currentTab.sysnameApplied &&
                        !detectedSysname.isNullOrBlank() &&
                        PeerDetector.isAutoNameCandidate(currentTab.config)
                    if (updatedPeer != currentTab.peerInfo || shouldAutoRename) {
                        var didRename = false
                        updateTab(tabId) { cur ->
                            val applyName = shouldAutoRename &&
                                !cur.sysnameApplied &&
                                PeerDetector.isAutoNameCandidate(cur.config)
                            if (applyName) didRename = true
                            cur.copy(
                                peerInfo = updatedPeer,
                                config = if (applyName) cur.config.copy(name = detectedSysname!!) else cur.config,
                                sysnameApplied = cur.sysnameApplied || applyName
                            )
                        }
                        if (didRename && !currentTab.config.isEphemeral) {
                            onAutoNameDetected?.invoke(currentTab.config.id, detectedSysname!!)
                        }
                        if (didRename) {
                            emitActiveCount()
                        }
                    }
                }
                val isBackground = _activeTabId.value != tabId
                refreshSnapshot(tabId, markUnread = isBackground)
            }

            override fun onConnected() {
                val now = System.currentTimeMillis()
                sessionLogger.appendDiagnostic("Connected ${tab.config.protocol.displayName} ${tab.config.host}:${tab.config.port}")
                updateTab(tabId) {
                    it.copy(
                        state = ConnectionState.CONNECTED,
                        error = null,
                        statusMessage = "Connected",
                        connectedAtMs = if (it.connectedAtMs > 0L) it.connectedAtMs else now
                    )
                }
                emitActiveCount()
            }

            override fun onDisconnected(reason: String?) {
                val msg = reason ?: "Disconnected"
                sessionLogger.appendDiagnostic("Disconnected ${tab.config.host}:${tab.config.port} ($msg)")
                emulator.writeText("\r\n\u001b[33m[AnchorTerm] $msg\u001b[0m\r\n")
                emulator.flushPendingLogLine()
                updateTab(tabId) {
                    it.copy(state = ConnectionState.DISCONNECTED, statusMessage = msg)
                }
                refreshSnapshot(tabId)
                onConnectionLostNotify(tab.config.name.ifBlank { tab.config.host }, msg)
                emitActiveCount()
            }

            override fun onError(error: ProtocolError) {
                sessionLogger.appendDiagnostic("Error ${error.code.code} on ${tab.config.host}:${tab.config.port}: ${error.message}")
                emulator.writeText("\r\n\u001b[31m[${error.code.code}] ${error.message}\u001b[0m\r\n\u001b[33mHint: ${error.actionHint}\u001b[0m\r\n")
                emulator.flushPendingLogLine()
                updateTab(tabId) {
                    it.copy(state = ConnectionState.ERROR, error = error, statusMessage = error.message)
                }
                refreshSnapshot(tabId)
                emitActiveCount()
                if (error.code == ErrorCode.AUTH_FAILED &&
                    tab.config.protocol == ProtocolType.SSH &&
                    tab.config.authType == AuthType.PASSWORD &&
                    !error.message.contains("auth cancel", ignoreCase = true)
                ) {
                    _passwordRetryRequest.value = PasswordRetryRequest(
                        tabId = tabId,
                        config = tab.config,
                        reason = PasswordPromptReason.WRONG_PASSWORD,
                        detailMessage = error.message
                    )
                }
            }

            override suspend fun onHostKeyChallenge(challenge: HostKeyChallenge): Boolean {
                val deferred = CompletableDeferred<Boolean>()
                hostKeyDeferred = deferred
                updateTab(tabId) { it.copy(state = ConnectionState.AWAITING_HOST_KEY) }
                _hostKeyChallenge.value = challenge
                val result = deferred.await()
                return result
            }

            override suspend fun onAuthPrompt(challenge: AuthPromptChallenge): List<String>? {
                val deferred = CompletableDeferred<List<String>?>()
                authPromptDeferred = deferred
                updateTab(tabId) { it.copy(state = ConnectionState.AWAITING_AUTH_INPUT) }
                _authPromptChallenge.value = challenge
                return deferred.await()
            }
        }

        val connection: TerminalConnection = when (tab.config.protocol) {
            ProtocolType.TELNET -> TelnetTerminalConnection(tabId, tab.config, callbacks)
            else -> SshTerminalConnection(
                tabId = tabId,
                config = tab.config,
                credentials = credentials,
                securityRepository = securityRepository,
                callbacks = callbacks,
                onForwardStatusesChanged = { statuses ->
                    updateTab(tabId) { it.copy(portForwardStatuses = statuses) }
                }
            )
        }
        connections[tabId] = connection

        val activeLogonRules = tab.config.logonActions.filter { it.enabled && it.expect.isNotEmpty() }
        if (activeLogonRules.isEmpty()) {
            logonRunners.remove(tabId)
        }

        scope.launch(Dispatchers.IO) {
            if (activeLogonRules.isNotEmpty()) {
                val snap = runCatching { resolveMacroSnapshot?.invoke() }.getOrNull() ?: MacroSnapshot()
                logonRunners[tabId] = LogonActionRunner(
                    rules = activeLogonRules,
                    macroValues = snap.values,
                    secretMacroNames = snap.secretNames
                )
            }
            try {
                connection.connect(emulator.cols, emulator.rows)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                callbacks.onError(ProtocolErrorMapper.map(t))
            }
        }
    }

    private fun refreshSnapshot(tabId: String, markUnread: Boolean = false) {
        val emulator = emulators[tabId] ?: return
        val existing = _tabs.value.firstOrNull { it.tabId == tabId }
        val wrap = existing?.wordWrap ?: true
        val snap = emulator.snapshot(wrapMode = wrap)
        val activeQuery = existing?.searchQuery.orEmpty()
        val updatedMatches = if (activeQuery.isNotEmpty()) {
            TerminalEmulator.searchInLines(snap.lines, activeQuery)
        } else {
            null
        }
        updateTab(tabId) { cur ->
            val nextMatches = updatedMatches ?: cur.searchMatches
            val nextIdx = if (nextMatches.isEmpty()) 0 else cur.activeSearchIndex.coerceIn(0, nextMatches.lastIndex)
            cur.copy(
                snapshot = snap,
                snapshotVersion = snap.version,
                searchMatches = if (updatedMatches != null && updatedMatches == cur.searchMatches) cur.searchMatches else nextMatches,
                activeSearchIndex = nextIdx,
                unreadOutput = cur.unreadOutput || markUnread
            )
        }
    }

    private fun updateTab(tabId: String, transform: (TerminalTab) -> TerminalTab) {
        _tabs.update { list ->
            list.map { if (it.tabId == tabId) transform(it) else it }
        }
    }

    private fun emitActiveCount() {
        val active = _tabs.value.count {
            it.state == ConnectionState.CONNECTED || it.state == ConnectionState.CONNECTING
        }
        onActiveCountChanged(active)
    }

    fun getActiveConnectionCount(): Int = _tabs.value.count {
        it.state == ConnectionState.CONNECTED || it.state == ConnectionState.CONNECTING
    }
}
