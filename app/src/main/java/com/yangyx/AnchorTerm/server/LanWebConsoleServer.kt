package com.yangyx.AnchorTerm.server

import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.CredentialProfile
import com.yangyx.AnchorTerm.model.LogonActionRule
import com.yangyx.AnchorTerm.model.MacroEngine
import com.yangyx.AnchorTerm.model.MacroEntry
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.SessionGroup
import com.yangyx.AnchorTerm.model.ShortcutItem
import com.yangyx.AnchorTerm.model.ShortcutItemType
import com.yangyx.AnchorTerm.model.ShortcutKind
import com.yangyx.AnchorTerm.model.ShortcutPresets
import com.yangyx.AnchorTerm.model.ShortcutProfile
import com.yangyx.AnchorTerm.model.TerminalColorScheme
import com.yangyx.AnchorTerm.security.SessionLogEntry
import com.yangyx.AnchorTerm.security.SessionLogger
import com.yangyx.AnchorTerm.terminal.KeywordHighlightScheme
import com.yangyx.AnchorTerm.terminal.SecureCrtKeywordHighlighter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.UUID

data class LanServerStatus(
    val running: Boolean = false,
    val port: Int = LanWebConsoleServer.DEFAULT_PORT,
    val lanIp: String = "",
    val accessPin: String = "",
    val requestCount: Int = 0,
    val lastActivity: String = "",
    val error: String? = null
) {
    val url: String
        get() = if (lanIp.isNotBlank()) "http://$lanIp:$port" else "http://127.0.0.1:$port"
}

data class LanSessionDraft(
    val config: SessionConfig,
    val password: String?,
    val credentialLabelHint: String? = null
)

data class LanImportResult(
    val importedCount: Int,
    val skippedCount: Int,
    val skippedItems: List<String> = emptyList()
)

interface LanConsoleDelegate {
    suspend fun currentSessions(): List<SessionConfig>
    suspend fun currentGroups(): List<SessionGroup>
    suspend fun currentCredentials(): List<CredentialProfile>
    suspend fun currentShortcutSchemes(): List<ShortcutProfile>
    suspend fun localizeShortcutPresetName(id: String, fallback: String): String = fallback
    suspend fun saveSession(config: SessionConfig, password: String?)
    suspend fun deleteSession(id: String)
    suspend fun deleteSessions(ids: List<String>)
    suspend fun moveSessionsToGroup(ids: List<String>, groupName: String)
    suspend fun bindCredentialToSessions(ids: List<String>, credential: CredentialProfile)
    suspend fun unbindCredentialFromSessions(ids: List<String>)
    suspend fun setShortcutProfileForSessions(ids: List<String>, shortcutProfileId: String?)
    suspend fun importSessions(items: List<LanSessionDraft>): Int
    suspend fun createGroup(name: String, notes: String, shortcutProfileId: String?): Result<SessionGroup>
    suspend fun updateGroup(group: SessionGroup, newName: String, newNotes: String, shortcutProfileId: String?): Result<SessionGroup>
    suspend fun deleteGroup(group: SessionGroup)
    suspend fun reorderGroups(orderedIds: List<String>) {}
    suspend fun reorderSessions(orderedIds: List<String>) {}
    suspend fun saveShortcutProfile(profile: ShortcutProfile) {}
    suspend fun deleteShortcutProfile(id: String) {}
    suspend fun currentKeywordSchemes(): List<KeywordHighlightScheme> = emptyList()
    suspend fun saveKeywordScheme(scheme: KeywordHighlightScheme): Result<KeywordHighlightScheme> =
        Result.failure(UnsupportedOperationException("Not supported"))
    suspend fun resetKeywordScheme(id: String): Boolean = false
    suspend fun deleteKeywordScheme(id: String): Boolean = false
    suspend fun importKeywordIni(name: String, rawText: String): Result<KeywordHighlightScheme> =
        Result.failure(UnsupportedOperationException("Not supported"))
    suspend fun currentTerminalThemeId(): String = TerminalColorScheme.OBSIDIAN.id
    suspend fun currentActiveKeywordSchemeId(): String = ""
    suspend fun setTerminalThemeId(id: String) {}
    suspend fun setActiveKeywordSchemeId(id: String) {}
    suspend fun currentSessionLogs(): List<SessionLogEntry> = emptyList()
    suspend fun readSessionLogText(fileName: String): String = ""
    suspend fun deleteSessionLogFile(fileName: String): Boolean = false
    suspend fun currentMacros(): List<MacroEntry> = emptyList()
    suspend fun saveMacro(entry: MacroEntry, newValue: String?, clearValue: Boolean = false): Result<MacroEntry> =
        Result.failure(UnsupportedOperationException("Not supported"))
    suspend fun deleteMacro(id: String) {}
    suspend fun getMacroValue(id: String): String? = null
}

/**
 * Lightweight, zero-dependency embedded HTTP/1.1 server for managing and batch-importing
 * sessions and groups from any computer on the same LAN.
 *
 * Security & reliability design:
 * - Off by default; only listens when explicitly enabled by the user.
 * - Protected by a random 6-digit access PIN required on every /api/ request.
 * - Never returns saved passwords or private keys in any HTTP response.
 * - All socket I/O runs on Dispatchers.IO with strict error isolation so browser keep-alive
 *   timeouts, reset connections, or malformed HTTP never crash the Android process.
 */
class LanWebConsoleServer(
    private val scope: CoroutineScope,
    private val delegate: LanConsoleDelegate
) {
    private val _status = MutableStateFlow(LanServerStatus(accessPin = generatePin()))
    val status: StateFlow<LanServerStatus> = _status.asStateFlow()

    private val lifecycleLock = Any()
    private val clientSemaphore = Semaphore(MAX_CONCURRENT_CLIENTS)
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            _status.update { it.copy(error = throwable.message ?: "Server error") }
        }
    }

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    /**
     * Starts listening asynchronously on Dispatchers.IO to avoid NetworkOnMainThreadException.
     * For tests requiring synchronous bind, pass [bindSynchronously] = true.
     */
    fun start(port: Int = DEFAULT_PORT, regeneratePin: Boolean = false, bindSynchronously: Boolean = false) {
        stop()
        val safePort = port.coerceIn(0, 65535)
        val pin = if (regeneratePin || _status.value.accessPin.isBlank()) {
            generatePin()
        } else {
            _status.value.accessPin
        }

        if (bindSynchronously) {
            bindAndLaunch(safePort, pin)
        } else {
            synchronized(lifecycleLock) {
                acceptJob = scope.launch(Dispatchers.IO + exceptionHandler) {
                    bindAndRunLoop(safePort, pin)
                }
            }
        }
    }

    private fun bindAndLaunch(safePort: Int, pin: String) {
        val ip = detectLanIpv4()
        try {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", safePort), 32)
            }
            val boundPort = ss.localPort
            synchronized(lifecycleLock) {
                serverSocket = ss
                _status.value = LanServerStatus(
                    running = true,
                    port = boundPort,
                    lanIp = ip,
                    accessPin = pin,
                    requestCount = 0,
                    lastActivity = "",
                    error = null
                )
                acceptJob = scope.launch(Dispatchers.IO + exceptionHandler) {
                    runAcceptLoop(ss)
                }
            }
        } catch (e: Exception) {
            _status.update {
                it.copy(
                    running = false,
                    error = e.message ?: "Failed to bind port $safePort"
                )
            }
        }
    }

    private suspend fun bindAndRunLoop(safePort: Int, pin: String) {
        val ip = detectLanIpv4()
        val ss = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", safePort), 32)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _status.update {
                it.copy(
                    running = false,
                    error = e.message ?: "Failed to bind port $safePort"
                )
            }
            return
        }
        synchronized(lifecycleLock) {
            serverSocket = ss
        }
        _status.value = LanServerStatus(
            running = true,
            port = ss.localPort,
            lanIp = ip,
            accessPin = pin,
            requestCount = 0,
            lastActivity = "",
            error = null
        )
        runAcceptLoop(ss)
    }

    private suspend fun runAcceptLoop(ss: ServerSocket) {
        try {
            while (scope.isActive && !ss.isClosed) {
                val client = try {
                    ss.accept()
                } catch (_: Throwable) {
                    break
                }
                scope.launch(Dispatchers.IO + exceptionHandler) {
                    clientSemaphore.withPermit {
                        handleClient(client)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Swallow unexpected socket loop errors so the Android process stays alive.
        } finally {
            runCatching { ss.close() }
            synchronized(lifecycleLock) {
                if (serverSocket === ss) {
                    serverSocket = null
                    _status.update { it.copy(running = false) }
                }
            }
        }
    }

    fun stop() {
        val ss: ServerSocket?
        val job: Job?
        synchronized(lifecycleLock) {
            job = acceptJob
            acceptJob = null
            ss = serverSocket
            serverSocket = null
        }
        job?.cancel()
        runCatching { ss?.close() }
        _status.update { it.copy(running = false) }
    }

    fun refreshPin(): String {
        val next = generatePin()
        _status.update { it.copy(accessPin = next) }
        return next
    }

    fun refreshIp() {
        scope.launch(Dispatchers.IO + exceptionHandler) {
            _status.update { it.copy(lanIp = detectLanIpv4()) }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = CLIENT_SOCKET_TIMEOUT_MS
                s.tcpNoDelay = true
                val input = BufferedInputStream(s.getInputStream())
                val output = s.getOutputStream()

                val request = readHttpRequest(input) ?: return
                val path = request.path
                val method = request.method.uppercase()

                if (method == "OPTIONS") {
                    sendResponse(output, 204, "text/plain", ByteArray(0))
                    return
                }

                if (method == "GET" && (path == "/" || path == "/index.html")) {
                    sendResponse(output, 200, "text/html; charset=utf-8", LanWebConsoleHtml.PAGE_HTML.toByteArray(Charsets.UTF_8))
                    return
                }

                if (path.startsWith("/api/")) {
                    val suppliedPin = request.headers["x-access-pin"]
                        ?: request.queryParams["pin"]
                        ?: ""
                    val expectedPin = _status.value.accessPin
                    if (!constantTimeEquals(suppliedPin.trim(), expectedPin)) {
                        sendJsonError(output, 401, "Invalid or missing access PIN")
                        return
                    }
                    routeApi(method, path, request.queryParams, request.body, output)
                    return
                }

                sendJsonError(output, 404, "Not found")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Browser keep-alive timeouts, broken pipes, resets, and malformed requests
            // are normal LAN events and must never crash the app.
        }
    }

    private suspend fun routeApi(
        method: String,
        path: String,
        queryParams: Map<String, String>,
        body: String,
        output: OutputStream
    ) {
        try {
            when {
                method == "GET" && path == "/api/state" -> {
                    recordActivity("GET state")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildStateJson().toString().toByteArray(Charsets.UTF_8))
                }
                method == "POST" && path == "/api/sessions" -> {
                    val obj = JSONObject(body)
                    val credentials = delegate.currentCredentials()
                    val existingSessions = delegate.currentSessions()
                    val rawDraft = parseSingleSessionJson(obj)
                    val existingMatch = existingSessions.firstOrNull { it.id == rawDraft.config.id }
                    val mergedConfig = if (existingMatch != null) {
                        rawDraft.config.copy(
                            sortOrder = existingMatch.sortOrder,
                            isFavorite = if (obj.has("isFavorite")) rawDraft.config.isFavorite else existingMatch.isFavorite,
                            lastConnectedAt = existingMatch.lastConnectedAt,
                            plaintextRiskAckAt = existingMatch.plaintextRiskAckAt,
                            portForwards = existingMatch.portForwards,
                            logonActions = if (obj.has("logonActions")) rawDraft.config.logonActions else existingMatch.logonActions
                        )
                    } else {
                        rawDraft.config
                    }
                    val resolvedDraft = applyCredentialBinding(
                        rawDraft.copy(config = mergedConfig),
                        credentials,
                        fallbackCredentialId = null
                    )

                    // Warn-only duplicate check: (name, host, port, effective username), excluding self when editing.
                    val allowDuplicate = obj.optBoolean("allowDuplicate", false)
                    val conflict = SessionConfig.findDuplicate(
                        candidate = resolvedDraft.config,
                        existingSessions = existingSessions,
                        credentials = credentials
                    )
                    if (conflict != null && !allowDuplicate) {
                        val userText = SessionConfig.effectiveUsername(resolvedDraft.config, credentials).ifBlank { "空用户" }
                        val nameText = resolvedDraft.config.name.ifBlank { "(未命名)" }
                        val dupJson = JSONObject().apply {
                            put("ok", false)
                            put("duplicate", true)
                            put(
                                "error",
                                "已存在会话名、IP、端口和用户名完全相同的会话：$nameText（${resolvedDraft.config.host}:${resolvedDraft.config.port}，用户：$userText）"
                            )
                        }
                        sendResponse(
                            output,
                            409,
                            "application/json; charset=utf-8",
                            dupJson.toString().toByteArray(Charsets.UTF_8)
                        )
                        return
                    }

                    delegate.saveSession(resolvedDraft.config, resolvedDraft.password)
                    recordActivity("Saved ${resolvedDraft.config.host}")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Saved").toString().toByteArray(Charsets.UTF_8))
                }
                method == "POST" && path == "/api/sessions/batch" -> {
                    handleBatchAction(body, output)
                }
                method == "POST" && path == "/api/sessions/reorder" -> {
                    val obj = JSONObject(body)
                    val arr = obj.optJSONArray("ids") ?: JSONArray()
                    val ids = buildList {
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i, "").trim()
                            if (id.isNotEmpty()) add(id)
                        }
                    }.distinct()
                    if (ids.isEmpty()) {
                        sendJsonError(output, 400, "No session ids provided")
                        return
                    }
                    delegate.reorderSessions(ids)
                    recordActivity("Reordered ${ids.size} sessions")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Reordered").toString().toByteArray(Charsets.UTF_8))
                }
                method == "DELETE" && path.startsWith("/api/sessions/") -> {
                    val id = URLDecoder.decode(path.removePrefix("/api/sessions/"), "UTF-8").trim()
                    if (id.isEmpty()) {
                        sendJsonError(output, 400, "Missing session id")
                        return
                    }
                    delegate.deleteSession(id)
                    recordActivity("Deleted session")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Deleted").toString().toByteArray(Charsets.UTF_8))
                }
                method == "POST" && path == "/api/sessions/import" -> {
                    val (rawDrafts, defaultCredentialId) = parseBatchImportWithDefaults(body)
                    if (rawDrafts.isEmpty()) {
                        sendJsonError(output, 400, "No valid sessions found")
                        return
                    }
                    val credentials = delegate.currentCredentials()
                    val existing = delegate.currentSessions()
                    val (uniqueDrafts, skippedItems) = deduplicateDrafts(
                        drafts = rawDrafts,
                        existingSessions = existing,
                        credentials = credentials,
                        defaultCredentialId = defaultCredentialId
                    )
                    val importedCount = if (uniqueDrafts.isNotEmpty()) {
                        delegate.importSessions(uniqueDrafts)
                    } else {
                        0
                    }
                    recordActivity("Imported $importedCount, skipped ${skippedItems.size}")
                    val skippedArr = JSONArray().apply {
                        skippedItems.take(20).forEach { put(it) }
                    }
                    val resp = JSONObject().apply {
                        put("ok", true)
                        put("importedCount", importedCount)
                        put("skippedCount", skippedItems.size)
                        put("skippedItems", skippedArr)
                    }
                    sendResponse(output, 200, "application/json; charset=utf-8", resp.toString().toByteArray(Charsets.UTF_8))
                }
                method == "GET" && path == "/api/sessions/export" -> {
                    recordActivity("Exported sessions")
                    val json = buildExportJson().toString(2)
                    sendResponse(
                        output,
                        200,
                        "application/json; charset=utf-8",
                        json.toByteArray(Charsets.UTF_8),
                        extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"anchorterm_sessions.json\"")
                    )
                }
                method == "POST" && path == "/api/groups" -> {
                    val obj = JSONObject(body)
                    val name = obj.optString("name", "").trim()
                    val notes = obj.optString("notes", "").trim()
                    val shortcutId = obj.optString("shortcutProfileId", "").trim().ifEmpty { null }
                    val res = delegate.createGroup(name, notes, shortcutId)
                    res.fold(
                        onSuccess = { created ->
                            recordActivity("Created group ${created.name}")
                            val resp = JSONObject().apply {
                                put("ok", true)
                                put("id", created.id)
                                put("name", created.name)
                            }
                            sendResponse(output, 200, "application/json; charset=utf-8", resp.toString().toByteArray(Charsets.UTF_8))
                        },
                        onFailure = { err ->
                            sendJsonError(output, 400, err.message ?: "Failed to create group")
                        }
                    )
                }
                method == "PUT" && path.startsWith("/api/groups/") -> {
                    val id = URLDecoder.decode(path.removePrefix("/api/groups/"), "UTF-8").trim()
                    val existing = delegate.currentGroups().firstOrNull { it.id == id }
                    if (existing == null) {
                        sendJsonError(output, 404, "Group not found")
                        return
                    }
                    val obj = JSONObject(body)
                    val newName = obj.optString("name", existing.name).trim()
                    val newNotes = obj.optString("notes", existing.notes).trim()
                    val shortcutId = if (obj.has("shortcutProfileId")) {
                        obj.optString("shortcutProfileId", "").trim().ifEmpty { null }
                    } else {
                        existing.shortcutProfileId
                    }
                    val res = delegate.updateGroup(existing, newName, newNotes, shortcutId)
                    res.fold(
                        onSuccess = { updated ->
                            recordActivity("Updated group ${updated.name}")
                            sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Updated").toString().toByteArray(Charsets.UTF_8))
                        },
                        onFailure = { err ->
                            sendJsonError(output, 400, err.message ?: "Failed to update group")
                        }
                    )
                }
                method == "POST" && path == "/api/groups/reorder" -> {
                    val obj = JSONObject(body)
                    val arr = obj.optJSONArray("ids") ?: JSONArray()
                    val ids = buildList {
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i, "").trim()
                            if (id.isNotEmpty()) add(id)
                        }
                    }.distinct()
                    if (ids.isEmpty()) {
                        sendJsonError(output, 400, "No group ids provided")
                        return
                    }
                    delegate.reorderGroups(ids)
                    recordActivity("Reordered ${ids.size} groups")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Reordered").toString().toByteArray(Charsets.UTF_8))
                }
                method == "DELETE" && path.startsWith("/api/groups/") -> {
                    val id = URLDecoder.decode(path.removePrefix("/api/groups/"), "UTF-8").trim()
                    val existing = delegate.currentGroups().firstOrNull { it.id == id }
                    if (existing == null) {
                        sendJsonError(output, 404, "Group not found")
                        return
                    }
                    delegate.deleteGroup(existing)
                    recordActivity("Deleted group ${existing.name}")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Deleted").toString().toByteArray(Charsets.UTF_8))
                }
                method == "POST" && path == "/api/shortcuts" -> {
                    val obj = JSONObject(body)
                    val profile = parseShortcutProfileJson(obj)
                    delegate.saveShortcutProfile(profile)
                    recordActivity("Saved shortcut ${profile.name}")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Saved").toString().toByteArray(Charsets.UTF_8))
                }
                method == "DELETE" && path.startsWith("/api/shortcuts/") -> {
                    val id = URLDecoder.decode(path.removePrefix("/api/shortcuts/"), "UTF-8").trim()
                    if (id.isEmpty()) {
                        sendJsonError(output, 400, "Missing shortcut id")
                        return
                    }
                    delegate.deleteShortcutProfile(id)
                    recordActivity("Deleted shortcut")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Deleted").toString().toByteArray(Charsets.UTF_8))
                }
                method == "POST" && path == "/api/keyword-schemes/import" -> {
                    val obj = JSONObject(body)
                    val rawText = obj.optString("rawText", "")
                    val nameHint = obj.optString("name", "custom.ini").trim().ifEmpty { "custom.ini" }
                    if (rawText.isBlank()) {
                        sendJsonError(output, 400, "Empty keyword .ini content")
                        return
                    }
                    delegate.importKeywordIni(nameHint, rawText).fold(
                        onSuccess = { imported ->
                            recordActivity("Imported highlight ${imported.name}")
                            val resp = JSONObject().apply {
                                put("ok", true)
                                put("id", imported.id)
                                put("name", imported.name)
                            }
                            sendResponse(output, 200, "application/json; charset=utf-8", resp.toString().toByteArray(Charsets.UTF_8))
                        },
                        onFailure = { err -> sendJsonError(output, 400, err.message ?: "Import failed") }
                    )
                }
                method == "POST" && path == "/api/keyword-schemes" -> {
                    val obj = JSONObject(body)
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val matchCase = obj.optBoolean("matchCase", false)
                    val rulesArr = obj.optJSONArray("rules") ?: JSONArray()
                    val compiledRules = buildList {
                        for (i in 0 until rulesArr.length()) {
                            val rObj = rulesArr.optJSONObject(i) ?: continue
                            val pattern = rObj.optString("pattern", "")
                            if (pattern.isBlank()) continue
                            val colorHex = rObj.optString("color", "#34d399").trim().removePrefix("#")
                            val rgb = colorHex.toIntOrNull(16) ?: 0x34D399
                            val argb = (0xFF shl 24) or (rgb and 0x00FFFFFF)
                            val isRegex = rObj.optBoolean("isRegex", false)
                            val isBold = rObj.optBoolean("isBold", false)
                            val compiled = SecureCrtKeywordHighlighter.compileRule(
                                patternText = pattern,
                                isRegex = isRegex,
                                matchCase = matchCase,
                                argbColor = argb,
                                isBold = isBold
                            ).getOrElse { err ->
                                sendJsonError(output, 400, err.message ?: "Invalid rule: $pattern")
                                return
                            }
                            add(compiled)
                        }
                    }
                    if (compiledRules.isEmpty()) {
                        sendJsonError(output, 400, "At least one valid rule is required")
                        return
                    }
                    val scheme = KeywordHighlightScheme(
                        id = id,
                        name = name.ifBlank { "Custom" },
                        matchCase = matchCase,
                        regexLineMode = false,
                        rules = compiledRules,
                        isBuiltIn = id == "builtin_colorful_network"
                    )
                    delegate.saveKeywordScheme(scheme).fold(
                        onSuccess = { saved ->
                            recordActivity("Saved highlight ${saved.name}")
                            sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Saved").toString().toByteArray(Charsets.UTF_8))
                        },
                        onFailure = { err -> sendJsonError(output, 400, err.message ?: "Failed to save scheme") }
                    )
                }
                method == "POST" && path.startsWith("/api/keyword-schemes/") && path.endsWith("/reset") -> {
                    val id = URLDecoder.decode(
                        path.removePrefix("/api/keyword-schemes/").removeSuffix("/reset"),
                        "UTF-8"
                    ).trim()
                    delegate.resetKeywordScheme(id)
                    recordActivity("Reset highlight preset")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Reset").toString().toByteArray(Charsets.UTF_8))
                }
                method == "DELETE" && path.startsWith("/api/keyword-schemes/") -> {
                    val id = URLDecoder.decode(path.removePrefix("/api/keyword-schemes/"), "UTF-8").trim()
                    delegate.deleteKeywordScheme(id)
                    recordActivity("Deleted highlight scheme")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Deleted").toString().toByteArray(Charsets.UTF_8))
                }
                method == "PUT" && path == "/api/appearance" -> {
                    val obj = JSONObject(body)
                    if (obj.has("terminalThemeId")) {
                        val themeId = obj.optString("terminalThemeId", "").trim()
                        if (TerminalColorScheme.entries.any { it.id == themeId }) {
                            delegate.setTerminalThemeId(themeId)
                        }
                    }
                    if (obj.has("activeKeywordSchemeId")) {
                        delegate.setActiveKeywordSchemeId(obj.optString("activeKeywordSchemeId", "").trim())
                    }
                    recordActivity("Updated appearance")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Updated").toString().toByteArray(Charsets.UTF_8))
                }
                method == "GET" && path == "/api/logs" -> {
                    val entries = delegate.currentSessionLogs()
                    val arr = JSONArray()
                    entries.forEach { entry ->
                        arr.put(
                            JSONObject().apply {
                                put("fileName", entry.fileName)
                                put("displayLabel", entry.displayLabel)
                                put("sizeBytes", entry.sizeBytes)
                                put("lastModifiedMs", entry.lastModifiedMs)
                                put("isDiagnostic", entry.isDiagnostic)
                                put("downloadName", SessionLogger.plainLogFileName(entry.fileName))
                            }
                        )
                    }
                    val resp = JSONObject().apply {
                        put("ok", true)
                        put("logs", arr)
                    }
                    recordActivity("Listed ${entries.size} logs")
                    sendResponse(output, 200, "application/json; charset=utf-8", resp.toString().toByteArray(Charsets.UTF_8))
                }
                method == "GET" && path == "/api/logs/content" -> {
                    val name = queryParams["name"]?.trim().orEmpty()
                    if (!SessionLogger.isValidLogFileName(name)) {
                        sendJsonError(output, 400, "Invalid log file name")
                        return
                    }
                    val text = delegate.readSessionLogText(name)
                    val resp = JSONObject().apply {
                        put("ok", true)
                        put("fileName", name)
                        put("content", text)
                    }
                    recordActivity("Viewed log $name")
                    sendResponse(output, 200, "application/json; charset=utf-8", resp.toString().toByteArray(Charsets.UTF_8))
                }
                method == "GET" && path == "/api/logs/download" -> {
                    val name = queryParams["name"]?.trim().orEmpty()
                    if (!SessionLogger.isValidLogFileName(name)) {
                        sendJsonError(output, 400, "Invalid log file name")
                        return
                    }
                    val text = delegate.readSessionLogText(name)
                    val plainName = SessionLogger.plainLogFileName(name)
                    val asciiFallback = plainName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val utf8Encoded = java.net.URLEncoder.encode(plainName, "UTF-8").replace("+", "%20")
                    recordActivity("Downloaded log $name")
                    sendResponse(
                        output,
                        200,
                        "text/plain; charset=utf-8",
                        text.toByteArray(Charsets.UTF_8),
                        extraHeaders = mapOf(
                            "Content-Disposition" to "attachment; filename=\"$asciiFallback\"; filename*=UTF-8''$utf8Encoded"
                        )
                    )
                }
                method == "DELETE" && path.startsWith("/api/logs/") -> {
                    val name = URLDecoder.decode(path.removePrefix("/api/logs/"), "UTF-8").trim()
                    if (!SessionLogger.isValidLogFileName(name)) {
                        sendJsonError(output, 400, "Invalid log file name")
                        return
                    }
                    val deleted = delegate.deleteSessionLogFile(name)
                    if (!deleted) {
                        sendJsonError(output, 404, "Log not found")
                        return
                    }
                    recordActivity("Deleted log $name")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Deleted").toString().toByteArray(Charsets.UTF_8))
                }
                method == "POST" && path == "/api/macros" -> {
                    val obj = JSONObject(body)
                    val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
                    val rawName = obj.optString("name", "")
                    val normalizedName = MacroEngine.normalizeName(rawName)
                    if (!MacroEngine.isValidName(normalizedName)) {
                        sendJsonError(output, 400, "宏名称须为 1–40 位字母、数字、_、. 或 -")
                        return
                    }
                    val description = obj.optString("description", "").trim()
                    val isSecret = obj.optBoolean("isSecret", true)
                    val clearValue = obj.optBoolean("clearValue", false)
                    val hasValueField = obj.has("value") && !obj.isNull("value")
                    val submittedValue = if (hasValueField) obj.optString("value", "") else null
                    // Keep existing secret value when leaving input blank on edit.
                    val existing = delegate.currentMacros().firstOrNull { it.id == id }
                    if (existing != null && existing.isSecret && !isSecret && existing.hasValue && submittedValue.isNullOrEmpty() && !clearValue) {
                        sendJsonError(output, 400, "将敏感宏改为普通宏时请重新输入宏值")
                        return
                    }
                    val valueToSave = when {
                        clearValue -> null
                        submittedValue.isNullOrEmpty() && existing != null -> null
                        else -> submittedValue
                    }
                    val entry = MacroEntry(
                        id = id,
                        name = normalizedName,
                        description = description,
                        isSecret = isSecret,
                        hasValue = existing?.hasValue == true || !valueToSave.isNullOrEmpty(),
                        updatedAt = System.currentTimeMillis()
                    )
                    delegate.saveMacro(entry, valueToSave, clearValue).fold(
                        onSuccess = { saved ->
                            recordActivity("Saved macro {${saved.name}}")
                            sendResponse(
                                output,
                                200,
                                "application/json; charset=utf-8",
                                buildOkJson("Saved").toString().toByteArray(Charsets.UTF_8)
                            )
                        },
                        onFailure = { err ->
                            val code = if (err.message?.contains("already exists", ignoreCase = true) == true) 409 else 400
                            sendJsonError(output, code, err.message ?: "Failed to save macro")
                        }
                    )
                }
                method == "DELETE" && path.startsWith("/api/macros/") -> {
                    val id = URLDecoder.decode(path.removePrefix("/api/macros/"), "UTF-8").trim()
                    if (id.isEmpty()) {
                        sendJsonError(output, 400, "Missing macro id")
                        return
                    }
                    delegate.deleteMacro(id)
                    recordActivity("Deleted macro")
                    sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("Deleted").toString().toByteArray(Charsets.UTF_8))
                }
                else -> sendJsonError(output, 404, "Unknown API endpoint")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            sendJsonError(output, 400, e.message ?: "Bad request")
        }
    }

    private suspend fun handleBatchAction(body: String, output: OutputStream) {
        val obj = JSONObject(body)
        val action = obj.optString("action", "").trim()
        val idsArr = obj.optJSONArray("ids") ?: JSONArray()
        val ids = buildList {
            for (i in 0 until idsArr.length()) {
                val id = idsArr.optString(i, "").trim()
                if (id.isNotEmpty()) add(id)
            }
        }.distinct()
        if (ids.isEmpty()) {
            sendJsonError(output, 400, "No sessions selected")
            return
        }
        when (action) {
            "delete" -> {
                delegate.deleteSessions(ids)
                recordActivity("Batch deleted ${ids.size}")
                sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("已删除 ${ids.size} 个会话").toString().toByteArray(Charsets.UTF_8))
            }
            "moveGroup" -> {
                val groupName = obj.optString("groupName", "").trim().ifEmpty { "Default" }
                delegate.moveSessionsToGroup(ids, groupName)
                recordActivity("Moved ${ids.size} to $groupName")
                sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("已移动 ${ids.size} 个会话到 $groupName").toString().toByteArray(Charsets.UTF_8))
            }
            "bindCredential" -> {
                val credId = obj.optString("credentialId", "").trim()
                val cred = delegate.currentCredentials().firstOrNull { it.id == credId }
                if (cred == null) {
                    sendJsonError(output, 404, "所选凭据不存在")
                    return
                }
                delegate.bindCredentialToSessions(ids, cred)
                recordActivity("Bound ${cred.label} to ${ids.size}")
                sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("已绑定凭据到 ${ids.size} 个会话").toString().toByteArray(Charsets.UTF_8))
            }
            "unbindCredential" -> {
                delegate.unbindCredentialFromSessions(ids)
                recordActivity("Unbound credential from ${ids.size}")
                sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("已解除 ${ids.size} 个会话的凭据绑定").toString().toByteArray(Charsets.UTF_8))
            }
            "setShortcut" -> {
                val shortcutId = obj.optString("shortcutProfileId", "").trim().ifEmpty { null }
                delegate.setShortcutProfileForSessions(ids, shortcutId)
                recordActivity("Updated shortcut on ${ids.size}")
                sendResponse(output, 200, "application/json; charset=utf-8", buildOkJson("已更新 ${ids.size} 个会话的快捷方案").toString().toByteArray(Charsets.UTF_8))
            }
            else -> sendJsonError(output, 400, "Unknown batch action: $action")
        }
    }

    private fun recordActivity(label: String) {
        _status.update {
            it.copy(
                requestCount = it.requestCount + 1,
                lastActivity = label
            )
        }
    }

    private suspend fun buildStateJson(): JSONObject {
        val rawSessions = delegate.currentSessions()
        val groups = delegate.currentGroups()
        val groupRank = groups.map { it.name }.withIndex().associate { it.value to it.index }
        val sessions = rawSessions.sortedWith(
            compareBy<SessionConfig> { groupRank[it.groupName] ?: Int.MAX_VALUE }
                .thenBy { it.sortOrder }
                .thenByDescending { it.isFavorite }
                .thenByDescending { it.lastConnectedAt }
                .thenBy { it.name.lowercase() }
        )
        val credentials = delegate.currentCredentials()
        val credsById = credentials.associateBy { it.id }

        val sessionsArr = JSONArray()
        sessions.forEach { s ->
            val linked = s.credentialId?.let { credsById[it] }
            sessionsArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("groupName", s.groupName)
                    put("protocol", s.protocol.name)
                    put("host", s.host)
                    put("port", s.port)
                    put("username", linked?.username ?: s.username)
                    put("authType", (linked?.authType ?: s.authType).name)
                    put("credentialId", s.credentialId ?: JSONObject.NULL)
                    put("credentialLabel", linked?.label ?: JSONObject.NULL)
                    put("shortcutProfileId", s.shortcutProfileId ?: JSONObject.NULL)
                    put("notes", s.notes)
                    put("isFavorite", s.isFavorite)
                    put("logonActions", encodeLogonActionsJson(s.logonActions))
                }
            )
        }

        val groupsArr = JSONArray()
        val deviceCounts = sessions.groupingBy { it.groupName }.eachCount()
        groups.forEach { g ->
            groupsArr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("notes", g.notes)
                    put("shortcutProfileId", g.shortcutProfileId ?: JSONObject.NULL)
                    put("deviceCount", deviceCounts[g.name] ?: 0)
                }
            )
        }

        val credsArr = JSONArray()
        credentials.forEach { c ->
            credsArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("label", c.label)
                    put("username", c.username)
                    put("authType", c.authType.name)
                }
            )
        }

        val allShortcutProfiles = delegate.currentShortcutSchemes()
        val schemesArr = JSONArray()
        ShortcutPresets.mergedSchemes(allShortcutProfiles).forEach { p ->
            schemesArr.put(shortcutProfileToJson(p, delegate.localizeShortcutPresetName(p.id, p.name)))
        }
        val keySetsArr = JSONArray()
        ShortcutPresets.mergedKeySets(allShortcutProfiles).forEach { p ->
            keySetsArr.put(shortcutProfileToJson(p, delegate.localizeShortcutPresetName(p.id, p.name)))
        }
        val phraseSetsArr = JSONArray()
        ShortcutPresets.mergedPhraseSets(allShortcutProfiles).forEach { p ->
            phraseSetsArr.put(shortcutProfileToJson(p, delegate.localizeShortcutPresetName(p.id, p.name)))
        }

        val themesArr = JSONArray()
        TerminalColorScheme.entries.forEach { t ->
            themesArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("name", t.displayName)
                    put("bg", "#%06X".format(t.background and 0x00FFFFFFL))
                    put("fg", "#%06X".format(t.foreground and 0x00FFFFFFL))
                }
            )
        }

        val kwArr = JSONArray()
        delegate.currentKeywordSchemes().forEach { kw ->
            val previewColors = JSONArray().apply {
                kw.previewColors.forEach { argb -> put("#%06X".format(argb and 0x00FFFFFF)) }
            }
            val rulesArr = JSONArray().apply {
                kw.rules.forEach { r ->
                    put(
                        JSONObject().apply {
                            put("pattern", r.patternText)
                            put("color", "#%06X".format(r.argbColor and 0x00FFFFFF))
                            put("isRegex", r.isRegex)
                            put("isBold", r.isBold)
                        }
                    )
                }
            }
            kwArr.put(
                JSONObject().apply {
                    put("id", kw.id)
                    put("name", kw.name)
                    put("matchCase", kw.matchCase)
                    put("isBuiltIn", kw.isBuiltIn)
                    put("isCustomized", kw.isCustomized)
                    put("previewColors", previewColors)
                    put("rules", rulesArr)
                }
            )
        }

        val macrosArr = JSONArray()
        delegate.currentMacros().forEach { m ->
            // Security: NEVER return plaintext secret macro values over HTTP.
            val plainVal = if (!m.isSecret && m.hasValue) {
                delegate.getMacroValue(m.id).orEmpty()
            } else {
                ""
            }
            macrosArr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("description", m.description)
                    put("isSecret", m.isSecret)
                    put("hasValue", m.hasValue)
                    put("value", plainVal)
                }
            )
        }

        return JSONObject().apply {
            put("sessions", sessionsArr)
            put("groups", groupsArr)
            put("credentials", credsArr)
            put("shortcutSchemes", schemesArr)
            put("keySets", keySetsArr)
            put("phraseSets", phraseSetsArr)
            put("macros", macrosArr)
            put("terminalThemes", themesArr)
            put("keywordSchemes", kwArr)
            put("activeTerminalThemeId", delegate.currentTerminalThemeId())
            put("activeKeywordSchemeId", delegate.currentActiveKeywordSchemeId())
        }
    }

    private fun shortcutProfileToJson(p: ShortcutProfile, displayName: String = p.name): JSONObject {
        val itemsArr = JSONArray().apply {
            p.items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("label", item.label)
                        put("type", item.type.name)
                        put("value", item.value)
                        put("appendEnter", item.appendEnter)
                    }
                )
            }
        }
        return JSONObject().apply {
            put("id", p.id)
            put("name", displayName)
            put("kind", p.kind.name)
            put("isBuiltIn", ShortcutPresets.isBuiltInId(p.id))
            put("keyProfileId", p.keyProfileId ?: JSONObject.NULL)
            put("phraseProfileId", p.phraseProfileId ?: JSONObject.NULL)
            put("items", itemsArr)
        }
    }

    private fun parseShortcutProfileJson(obj: JSONObject): ShortcutProfile {
        val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
        val name = obj.optString("name", "").trim().ifEmpty { "Custom" }
        val kind = runCatching {
            ShortcutKind.valueOf(obj.optString("kind", ShortcutKind.COMBO.name).uppercase())
        }.getOrDefault(ShortcutKind.COMBO)
        val keyProfileId = obj.optString("keyProfileId", "").trim().ifEmpty { null }
            ?.takeUnless { it == "null" }
        val phraseProfileId = obj.optString("phraseProfileId", "").trim().ifEmpty { null }
            ?.takeUnless { it == "null" }
        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val items = buildList {
            for (i in 0 until itemsArr.length()) {
                val itObj = itemsArr.optJSONObject(i) ?: continue
                val type = runCatching {
                    ShortcutItemType.valueOf(itObj.optString("type", ShortcutItemType.KEY.name).uppercase())
                }.getOrDefault(ShortcutItemType.KEY)
                val value = itObj.optString("value", "")
                if (value.isBlank()) continue
                add(
                    ShortcutItem(
                        id = itObj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() },
                        label = itObj.optString("label", value).trim().ifEmpty { value },
                        type = type,
                        value = value,
                        appendEnter = itObj.optBoolean("appendEnter", false)
                    )
                )
            }
        }
        return ShortcutProfile(
            id = id,
            name = name,
            items = items,
            isBuiltIn = ShortcutPresets.isBuiltInId(id),
            kind = kind,
            keyProfileId = keyProfileId,
            phraseProfileId = phraseProfileId
        )
    }

    private suspend fun buildExportJson(): JSONObject {
        val arr = JSONArray()
        val credentials = delegate.currentCredentials()
        val credsById = credentials.associateBy { it.id }
        delegate.currentSessions().forEach { s ->
            val linked = s.credentialId?.let { credsById[it] }
            arr.put(
                JSONObject().apply {
                    put("name", s.name)
                    put("groupName", s.groupName)
                    put("protocol", s.protocol.name)
                    put("host", s.host)
                    put("port", s.port)
                    put("username", linked?.username ?: s.username)
                    put("authType", (linked?.authType ?: s.authType).name)
                    put("credentialId", s.credentialId ?: JSONObject.NULL)
                    put("credentialLabel", linked?.label ?: JSONObject.NULL)
                    put("notes", s.notes)
                    put("shortcutProfileId", s.shortcutProfileId ?: JSONObject.NULL)
                    put("logonActions", encodeLogonActionsJson(s.logonActions))
                }
            )
        }
        return JSONObject().apply {
            put("format", "mobileterm-sessions")
            put("version", 1)
            put("sessions", arr)
        }
    }

    private fun buildOkJson(message: String): JSONObject = JSONObject().apply {
        put("ok", true)
        put("message", message)
    }

    private fun sendJsonError(output: OutputStream, code: Int, message: String) {
        val json = JSONObject().apply {
            put("ok", false)
            put("error", message)
        }
        sendResponse(output, code, "application/json; charset=utf-8", json.toString().toByteArray(Charsets.UTF_8))
    }

    private fun sendResponse(
        output: OutputStream,
        statusCode: Int,
        contentType: String,
        bodyBytes: ByteArray,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val reason = when (statusCode) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            409 -> "Conflict"
            413 -> "Payload Too Large"
            else -> "OK"
        }
        val header = buildString {
            append("HTTP/1.1 $statusCode $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }
        runCatching {
            output.write(header.toByteArray(Charsets.US_ASCII))
            if (bodyBytes.isNotEmpty()) {
                output.write(bodyBytes)
            }
            output.flush()
        }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        return try {
            val headerBuf = ByteArrayOutputStream()
            var state = 0
            while (headerBuf.size() < MAX_HEADER_BYTES) {
                val b = input.read()
                if (b == -1) return null
                headerBuf.write(b)
                when (state) {
                    0 -> state = if (b == '\r'.code) 1 else 0
                    1 -> state = if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                    2 -> state = if (b == '\r'.code) 3 else 0
                    3 -> {
                        if (b == '\n'.code) break
                        state = 0
                    }
                }
            }
            val headerText = headerBuf.toString(Charsets.ISO_8859_1.name())
            val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
            if (lines.isEmpty()) return null
            val reqParts = lines[0].split(" ")
            if (reqParts.size < 2) return null
            val method = reqParts[0]
            val fullTarget = reqParts[1]
            val qIdx = fullTarget.indexOf('?')
            val path = if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget
            val queryString = if (qIdx >= 0) fullTarget.substring(qIdx + 1) else ""
            val queryParams = parseQueryParams(queryString)

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val colon = lines[i].indexOf(':')
                if (colon > 0) {
                    val key = lines[i].substring(0, colon).trim().lowercase()
                    val value = lines[i].substring(colon + 1).trim()
                    headers[key] = value
                }
            }
            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val bodyBytes = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val n = input.read(bodyBytes, readTotal, contentLength - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            val body = String(bodyBytes, 0, readTotal, Charsets.UTF_8)
            HttpRequest(method, path, queryParams, headers, body)
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotEmpty()) result[k] = v
            }
        }
        return result
    }

    companion object {
        const val DEFAULT_PORT = 9898
        private const val MAX_HEADER_BYTES = 32 * 1024
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024
        private const val CLIENT_SOCKET_TIMEOUT_MS = 15_000
        private const val MAX_CONCURRENT_CLIENTS = 24

        fun generatePin(): String {
            val rng = SecureRandom()
            return (100000 + rng.nextInt(900000)).toString()
        }

        fun constantTimeEquals(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            var diff = 0
            for (i in a.indices) {
                diff = diff or (a[i].code xor b[i].code)
            }
            return diff == 0
        }

        /** Canonical uniqueness key combining normalized name, host/IP, port, and username. */
        fun sessionUniqueKey(name: String, host: String, port: Int, username: String): String =
            SessionConfig.duplicateKey(name, host, port, username)

        fun effectiveUsername(config: SessionConfig, credentials: List<CredentialProfile>): String =
            SessionConfig.effectiveUsername(config, credentials)

        fun applyCredentialBinding(
            draft: LanSessionDraft,
            credentials: List<CredentialProfile>,
            fallbackCredentialId: String? = null
        ): LanSessionDraft {
            val resolvedCred = draft.config.credentialId?.let { id ->
                credentials.firstOrNull { it.id == id }
            } ?: draft.credentialLabelHint?.trim()?.takeIf { it.isNotEmpty() }?.let { label ->
                credentials.firstOrNull { it.label.equals(label, ignoreCase = true) }
            } ?: fallbackCredentialId?.trim()?.takeIf { it.isNotEmpty() }?.let { id ->
                credentials.firstOrNull { it.id == id }
            }

            return if (resolvedCred != null) {
                draft.copy(
                    config = draft.config.copy(
                        credentialId = resolvedCred.id,
                        username = resolvedCred.username,
                        authType = resolvedCred.authType,
                        keyId = resolvedCred.keyId
                    ),
                    password = null
                )
            } else {
                draft
            }
        }

        /**
         * Resolves credential bindings and removes duplicates based on (name, host, port, effective username)
         * against both existing sessions and earlier entries within the same batch.
         */
        fun deduplicateDrafts(
            drafts: List<LanSessionDraft>,
            existingSessions: List<SessionConfig>,
            credentials: List<CredentialProfile>,
            defaultCredentialId: String? = null
        ): Pair<List<LanSessionDraft>, List<String>> {
            val seenKeys = mutableSetOf<String>()
            existingSessions.forEach { existing ->
                seenKeys.add(
                    sessionUniqueKey(
                        existing.name,
                        existing.host,
                        existing.port,
                        effectiveUsername(existing, credentials)
                    )
                )
            }
            val accepted = mutableListOf<LanSessionDraft>()
            val skipped = mutableListOf<String>()
            drafts.forEach { raw ->
                val resolved = applyCredentialBinding(raw, credentials, defaultCredentialId)
                val effUser = effectiveUsername(resolved.config, credentials)
                val key = sessionUniqueKey(
                    resolved.config.name,
                    resolved.config.host,
                    resolved.config.port,
                    effUser
                )
                if (!seenKeys.add(key)) {
                    val labelName = resolved.config.name.ifBlank { "(未命名)" }
                    skipped.add("$labelName (${resolved.config.host}:${resolved.config.port}, ${effUser.ifBlank { "空用户" }})")
                } else {
                    accepted.add(resolved)
                }
            }
            return accepted to skipped
        }

        fun detectLanIpv4(): String {
            return runCatching {
                val candidates = mutableListOf<Pair<Int, String>>()
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return ""
                while (ifaces.hasMoreElements()) {
                    val ni = ifaces.nextElement()
                    if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                    val addrs = ni.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val ip = addr.hostAddress.orEmpty()
                            val name = ni.name.lowercase()
                            val score = when {
                                name.startsWith("wlan") || name.startsWith("wifi") -> 3
                                name.startsWith("eth") || name.startsWith("en") -> 2
                                addr.isSiteLocalAddress -> 1
                                else -> 0
                            }
                            if (ip.isNotBlank()) candidates.add(score to ip)
                        }
                    }
                }
                candidates.maxByOrNull { it.first }?.second.orEmpty()
            }.getOrDefault("")
        }

        fun parseSingleSessionJson(obj: JSONObject): LanSessionDraft {
            val host = obj.optString("host", "").trim()
            require(host.isNotEmpty() && !host.contains(" ")) { "Invalid host" }
            val protocol = runCatching {
                ProtocolType.valueOf(obj.optString("protocol", "SSH").trim().uppercase())
            }.getOrDefault(ProtocolType.SSH)
            val port = obj.optInt("port", protocol.defaultPort).let {
                if (it in 1..65535) it else protocol.defaultPort
            }
            val authType = runCatching {
                AuthType.valueOf(obj.optString("authType", AuthType.PASSWORD.name).trim().uppercase())
            }.getOrDefault(AuthType.PASSWORD)
            val credentialId = obj.optString("credentialId", "").trim().ifEmpty { null }
                ?.takeUnless { it == "null" }
            val credentialLabel = obj.optString("credentialLabel", "").trim().ifEmpty { null }
                ?.takeUnless { it == "null" }
            val shortcutProfileId = obj.optString("shortcutProfileId", "").trim().ifEmpty { null }
                ?.takeUnless { it == "null" }
            val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
            val groupName = obj.optString("groupName", "Default").trim().ifEmpty { "Default" }
            val password = obj.optString("password", "").takeIf { obj.has("password") && it.isNotEmpty() }
            val cfg = SessionConfig(
                id = id,
                name = obj.optString("name", "").trim(),
                groupName = groupName,
                protocol = protocol,
                host = host,
                port = port,
                username = obj.optString("username", "").trim(),
                authType = authType,
                credentialId = credentialId,
                shortcutProfileId = shortcutProfileId,
                notes = obj.optString("notes", "").trim(),
                isFavorite = obj.optBoolean("isFavorite", false),
                logonActions = parseLogonActionsJson(obj.optJSONArray("logonActions"))
            )
            return LanSessionDraft(cfg, password, credentialLabelHint = credentialLabel)
        }

        private fun encodeLogonActionsJson(rules: List<LogonActionRule>): JSONArray {
            val arr = JSONArray()
            rules.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("expect", r.expect)
                        put("send", r.send)
                        put("appendEnter", r.appendEnter)
                        put("isRegex", r.isRegex)
                        put("hideInLog", r.hideInLog)
                        put("enabled", r.enabled)
                    }
                )
            }
            return arr
        }

        private fun parseLogonActionsJson(arr: JSONArray?): List<LogonActionRule> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expect = obj.optString("expect", "")
                    if (expect.isEmpty()) continue
                    val isRegex = obj.optBoolean("isRegex", false)
                    if (isRegex && runCatching { Regex(expect) }.isFailure) continue
                    add(
                        LogonActionRule(
                            id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() },
                            expect = expect,
                            send = obj.optString("send", ""),
                            appendEnter = obj.optBoolean("appendEnter", true),
                            isRegex = isRegex,
                            hideInLog = obj.optBoolean("hideInLog", false),
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }

        fun parseBatchImportWithDefaults(rawBody: String): Pair<List<LanSessionDraft>, String?> {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return emptyList<LanSessionDraft>() to null
            if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                val defaultCredId = obj.optString("defaultCredentialId", "").trim().ifEmpty { null }
                if (obj.has("sessions")) {
                    val arr = obj.getJSONArray("sessions")
                    return parseJsonSessionArray(arr) to defaultCredId
                }
                if (obj.has("text")) {
                    val inner = obj.optString("text", "")
                    val defaultGroup = obj.optString("defaultGroup", "Default").trim().ifEmpty { "Default" }
                    return parseFlexibleText(inner, defaultGroup) to defaultCredId
                }
                return listOf(parseSingleSessionJson(obj)) to defaultCredId
            }
            if (trimmed.startsWith("[")) {
                return parseJsonSessionArray(JSONArray(trimmed)) to null
            }
            return parseFlexibleText(trimmed, "Default") to null
        }

        fun parseBatchImportPayload(rawBody: String): List<LanSessionDraft> =
            parseBatchImportWithDefaults(rawBody).first

        private fun parseJsonSessionArray(arr: JSONArray): List<LanSessionDraft> {
            val result = mutableListOf<LanSessionDraft>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                runCatching { parseSingleSessionJson(obj) }.onSuccess { result.add(it) }
            }
            return result
        }

        /**
         * Parses flexible CSV / line-based text:
         * Format: name,host,port,protocol,username,group,password (columns after host are optional).
         * Also accepts shorthand "user@host:port" or bare host/IP per line.
         */
        fun parseFlexibleText(text: String, defaultGroup: String = "Default"): List<LanSessionDraft> {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                return runCatching { parseBatchImportPayload(trimmed) }.getOrDefault(emptyList())
            }
            val result = mutableListOf<LanSessionDraft>()
            trimmed.lineSequence().forEachIndexed { idx, rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
                if (idx == 0 && line.lowercase().contains("host") && line.contains(",")) return@forEachIndexed

                if (!line.contains(",") && !line.contains("\t")) {
                    val parsed = parseShorthandHost(line, defaultGroup)
                    if (parsed != null) result.add(parsed)
                    return@forEachIndexed
                }

                val sep = if (line.contains("\t") && !line.contains(",")) '\t' else ','
                val cols = line.split(sep).map { it.trim() }
                if (cols.size < 2) return@forEachIndexed
                val name = cols[0]
                val host = cols[1]
                if (host.isEmpty() || host.contains(" ")) return@forEachIndexed
                val protocol = cols.getOrNull(3)?.takeIf { it.isNotEmpty() }?.let { p ->
                    runCatching { ProtocolType.valueOf(p.uppercase()) }.getOrNull()
                } ?: ProtocolType.SSH
                val port = cols.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: protocol.defaultPort
                val user = cols.getOrNull(4).orEmpty()
                val group = cols.getOrNull(5)?.ifBlank { defaultGroup } ?: defaultGroup
                val password = cols.getOrNull(6)?.takeIf { it.isNotEmpty() }
                result.add(
                    LanSessionDraft(
                        config = SessionConfig(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            groupName = group,
                            protocol = protocol,
                            host = host,
                            port = port,
                            username = user,
                            authType = AuthType.PASSWORD
                        ),
                        password = password
                    )
                )
            }
            return result
        }

        private fun parseShorthandHost(raw: String, defaultGroup: String): LanSessionDraft? {
            var rest = raw.trim()
            var user = ""
            val at = rest.indexOf('@')
            if (at > 0) {
                user = rest.substring(0, at)
                rest = rest.substring(at + 1)
            }
            val colon = rest.lastIndexOf(':')
            val host: String
            val port: Int
            if (colon > 0 && rest.substring(colon + 1).all { it.isDigit() }) {
                host = rest.substring(0, colon)
                port = rest.substring(colon + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: 22
            } else {
                host = rest
                port = 22
            }
            if (host.isEmpty() || host.contains(" ")) return null
            return LanSessionDraft(
                config = SessionConfig(
                    id = UUID.randomUUID().toString(),
                    name = "",
                    groupName = defaultGroup,
                    protocol = ProtocolType.SSH,
                    host = host,
                    port = port,
                    username = user,
                    authType = AuthType.PASSWORD
                ),
                password = null
            )
        }
    }
}
