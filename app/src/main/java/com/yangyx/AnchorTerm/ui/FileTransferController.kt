package com.yangyx.AnchorTerm.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.yangyx.AnchorTerm.data.SecurityRepository
import com.yangyx.AnchorTerm.data.TransferRecordEntity
import com.yangyx.AnchorTerm.data.TransferRepository
import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.ConnectionState
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.ProtocolError
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.RemoteFile
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.model.TransferDirection
import com.yangyx.AnchorTerm.model.TransferStatus
import com.yangyx.AnchorTerm.protocol.FileConnection
import com.yangyx.AnchorTerm.protocol.FtpFileConnection
import com.yangyx.AnchorTerm.protocol.ProtocolErrorMapper
import com.yangyx.AnchorTerm.protocol.SessionCredentials
import com.yangyx.AnchorTerm.protocol.SftpFileConnection
import com.yangyx.AnchorTerm.security.SessionLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class FileSortMode { NAME, SIZE, DATE }

data class FileBrowserState(
    val activeSession: SessionConfig? = null,
    val connectionState: ConnectionState = ConnectionState.IDLE,
    val currentPath: String = "/",
    val files: List<RemoteFile> = emptyList(),
    val isLoading: Boolean = false,
    val sortMode: FileSortMode = FileSortMode.NAME,
    val showHidden: Boolean = false,
    val error: ProtocolError? = null,
    val statusBanner: String? = null
)

data class FileTab(
    val tabId: String,
    val state: FileBrowserState
)

data class UploadConflictPrompt(
    val id: String,
    val tabId: String,
    val uri: Uri,
    val fileName: String,
    val remoteDir: String,
    val resume: Boolean
)

class FileTransferController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val securityRepository: SecurityRepository,
    private val transferRepository: TransferRepository,
    private val sessionLogger: SessionLogger,
    private val onHostKeyChallenge: suspend (HostKeyChallenge) -> Boolean,
    private val onAuthPrompt: suspend (AuthPromptChallenge) -> List<String>?,
    private val onTransferCountChanged: (Int) -> Unit,
    private val onTransferFinishedNotify: (String, Boolean) -> Unit
) {
    private val stateLock = Any()

    private val _tabs = MutableStateFlow<List<FileTab>>(emptyList())
    val tabs: StateFlow<List<FileTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _browserState = MutableStateFlow(FileBrowserState())
    val browserState: StateFlow<FileBrowserState> = _browserState.asStateFlow()

    private val _pendingConflicts = MutableStateFlow<List<UploadConflictPrompt>>(emptyList())
    private val _activeConflictPrompt = MutableStateFlow<UploadConflictPrompt?>(null)
    val activeConflictPrompt: StateFlow<UploadConflictPrompt?> = _activeConflictPrompt.asStateFlow()

    private val connections = ConcurrentHashMap<String, FileConnection>()
    private val credentialsByTab = ConcurrentHashMap<String, SessionCredentials>()
    private val connectJobs = ConcurrentHashMap<String, Job>()
    private val loadJobs = ConcurrentHashMap<String, Job>()
    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val transferJobs = ConcurrentHashMap<String, Job>()
    private val transferTabById = ConcurrentHashMap<String, String>()

    fun findTabIdForSession(config: SessionConfig): String? {
        val candidate = normalizeConfig(config)
        return _tabs.value.firstOrNull { tab ->
            val existing = tab.state.activeSession ?: return@firstOrNull false
            matchesSession(existing, candidate)
        }?.tabId
    }

    fun connect(config: SessionConfig, credentials: SessionCredentials, showHidden: Boolean) {
        val effectiveConfig = normalizeConfig(config)
        val existingTab = synchronized(stateLock) {
            _tabs.value.firstOrNull { tab ->
                val existing = tab.state.activeSession ?: return@firstOrNull false
                matchesSession(existing, effectiveConfig)
            }
        }

        if (existingTab != null) {
            when (existingTab.state.connectionState) {
                ConnectionState.CONNECTED,
                ConnectionState.CONNECTING,
                ConnectionState.RECONNECTING -> {
                    selectTab(existingTab.tabId)
                    return
                }
                else -> {
                    reconnectTab(
                        tabId = existingTab.tabId,
                        updatedConfig = effectiveConfig,
                        updatedCredentials = credentials,
                        showHidden = showHidden
                    )
                    return
                }
            }
        }

        val tabId = UUID.randomUUID().toString()
        val initialState = FileBrowserState(
            activeSession = effectiveConfig,
            connectionState = ConnectionState.CONNECTING,
            currentPath = "/",
            isLoading = true,
            showHidden = showHidden
        )
        credentialsByTab[tabId] = credentials
        synchronized(stateLock) {
            _tabs.value = _tabs.value + FileTab(tabId = tabId, state = initialState)
            _activeTabId.value = tabId
            _browserState.value = initialState
        }
        startConnection(
            tabId = tabId,
            effectiveConfig = effectiveConfig,
            credentials = credentials,
            initialPath = "/",
            showHidden = showHidden
        )
    }

    fun selectTab(tabId: String) {
        synchronized(stateLock) {
            val tab = _tabs.value.firstOrNull { it.tabId == tabId } ?: return
            _activeTabId.value = tabId
            _browserState.value = tab.state
        }
    }

    fun reconnectTab(
        tabId: String? = null,
        updatedConfig: SessionConfig? = null,
        updatedCredentials: SessionCredentials? = null,
        showHidden: Boolean? = null
    ) {
        val resolvedTabId = tabId ?: _activeTabId.value ?: return
        val tab = synchronized(stateLock) {
            _tabs.value.firstOrNull { it.tabId == resolvedTabId } ?: return
        }
        val baseConfig = updatedConfig ?: tab.state.activeSession ?: return
        val effectiveConfig = normalizeConfig(baseConfig)
        val creds = updatedCredentials ?: credentialsByTab[resolvedTabId] ?: SessionCredentials()
        val targetHidden = showHidden ?: tab.state.showHidden
        val targetPath = tab.state.currentPath.ifBlank { "/" }

        credentialsByTab[resolvedTabId] = creds
        connectJobs.remove(resolvedTabId)?.cancel()
        loadJobs.remove(resolvedTabId)?.cancel()
        connections.remove(resolvedTabId)?.disconnect()

        synchronized(stateLock) {
            val updated = _tabs.value.map { current ->
                if (current.tabId == resolvedTabId) {
                    current.copy(
                        state = current.state.copy(
                            activeSession = effectiveConfig,
                            connectionState = ConnectionState.CONNECTING,
                            isLoading = true,
                            showHidden = targetHidden,
                            error = null
                        )
                    )
                } else {
                    current
                }
            }
            _tabs.value = updated
            _activeTabId.value = resolvedTabId
            updated.firstOrNull { it.tabId == resolvedTabId }?.let { _browserState.value = it.state }
        }

        startConnection(
            tabId = resolvedTabId,
            effectiveConfig = effectiveConfig,
            credentials = creds,
            initialPath = targetPath,
            showHidden = targetHidden
        )
    }

    fun closeTab(tabId: String) {
        connectJobs.remove(tabId)?.cancel()
        loadJobs.remove(tabId)?.cancel()
        credentialsByTab.remove(tabId)
        val conn = connections.remove(tabId)
        val tabTransferIds = transferTabById.entries
            .filter { it.value == tabId }
            .map { it.key }
        tabTransferIds.forEach { cancelTransfer(it) }

        if (conn != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { conn.disconnect() }
            }
        }

        synchronized(stateLock) {
            val remaining = _tabs.value.filterNot { it.tabId == tabId }
            _tabs.value = remaining
            val remainingConflicts = _pendingConflicts.value.filterNot { it.tabId == tabId }
            _pendingConflicts.value = remainingConflicts
            _activeConflictPrompt.value = remainingConflicts.firstOrNull()
            if (_activeTabId.value == tabId) {
                val next = remaining.lastOrNull()
                _activeTabId.value = next?.tabId
                _browserState.value = next?.state ?: FileBrowserState()
            }
        }
        emitRunningCount()
    }

    fun disconnect() {
        val jobSnapshot = connectJobs.values.toList()
        connectJobs.clear()
        jobSnapshot.forEach { it.cancel() }

        val loadSnapshot = loadJobs.values.toList()
        loadJobs.clear()
        loadSnapshot.forEach { it.cancel() }

        val connSnapshot = connections.values.toList()
        connections.clear()
        if (connSnapshot.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                connSnapshot.forEach { conn ->
                    runCatching { conn.disconnect() }
                }
            }
        }

        synchronized(stateLock) {
            _pendingConflicts.value = emptyList()
            _activeConflictPrompt.value = null
            val updated = _tabs.value.map { tab ->
                tab.copy(
                    state = tab.state.copy(
                        connectionState = ConnectionState.DISCONNECTED,
                        isLoading = false,
                        files = emptyList()
                    )
                )
            }
            _tabs.value = updated
            val activeId = _activeTabId.value
            _browserState.value = updated.firstOrNull { it.tabId == activeId }?.state ?: FileBrowserState()
        }
    }

    fun loadDir(
        path: String,
        showHidden: Boolean? = null,
        targetTabId: String? = null
    ) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val conn = connections[resolvedTabId] ?: return
        val tabState = getTabState(resolvedTabId) ?: return
        val effectiveHidden = showHidden ?: tabState.showHidden
        val normalizedPath = if (path.isBlank()) "/" else path

        updateTabState(resolvedTabId) {
            it.copy(isLoading = true, error = null, showHidden = effectiveHidden)
        }
        loadJobs.remove(resolvedTabId)?.cancel()
        val job = scope.launch(Dispatchers.IO) {
            val result = conn.listDir(normalizedPath, effectiveHidden)
            if (connections[resolvedTabId] !== conn) return@launch
            result.onSuccess { list ->
                updateTabState(resolvedTabId) { current ->
                    current.copy(
                        currentPath = normalizedPath,
                        files = sortFiles(list, current.sortMode),
                        isLoading = false,
                        error = null
                    )
                }
            }.onFailure { t ->
                if (t is CancellationException) return@onFailure
                updateTabState(resolvedTabId) {
                    it.copy(isLoading = false, error = ProtocolErrorMapper.map(t))
                }
            }
        }
        loadJobs[resolvedTabId] = job
    }

    fun navigateUp(targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val cur = getTabState(resolvedTabId)?.currentPath?.trimEnd('/') ?: return
        if (cur.isEmpty() || cur == "/") return
        val parent = cur.substringBeforeLast('/').ifEmpty { "/" }
        loadDir(parent, targetTabId = resolvedTabId)
    }

    fun setSortMode(mode: FileSortMode, targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        updateTabState(resolvedTabId) {
            it.copy(sortMode = mode, files = sortFiles(it.files, mode))
        }
    }

    fun setShowHidden(show: Boolean, targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val curPath = getTabState(resolvedTabId)?.currentPath ?: "/"
        updateTabState(resolvedTabId) { it.copy(showHidden = show) }
        if (connections[resolvedTabId]?.isConnected() == true) {
            loadDir(curPath, showHidden = show, targetTabId = resolvedTabId)
        }
    }

    fun createDirectory(name: String, targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val conn = connections[resolvedTabId] ?: return
        val currentPath = getTabState(resolvedTabId)?.currentPath ?: return
        val safe = name.trim().replace("/", "")
        if (safe.isEmpty()) return
        val target = joinPath(currentPath, safe)
        scope.launch(Dispatchers.IO) {
            conn.makeDir(target).onSuccess {
                if (connections[resolvedTabId] === conn) {
                    loadDir(currentPath, targetTabId = resolvedTabId)
                }
            }.onFailure { t ->
                if (connections[resolvedTabId] === conn && t !is CancellationException) {
                    updateTabState(resolvedTabId) { it.copy(error = ProtocolErrorMapper.map(t)) }
                }
            }
        }
    }

    fun renameFile(file: RemoteFile, newName: String, targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val conn = connections[resolvedTabId] ?: return
        val currentPath = getTabState(resolvedTabId)?.currentPath ?: return
        val safe = newName.trim().replace("/", "")
        if (safe.isEmpty()) return
        val parent = file.fullPath.substringBeforeLast('/').ifEmpty { "/" }
        val target = joinPath(parent, safe)
        scope.launch(Dispatchers.IO) {
            conn.rename(file.fullPath, target).onSuccess {
                if (connections[resolvedTabId] === conn) {
                    loadDir(currentPath, targetTabId = resolvedTabId)
                }
            }.onFailure { t ->
                if (connections[resolvedTabId] === conn && t !is CancellationException) {
                    updateTabState(resolvedTabId) { it.copy(error = ProtocolErrorMapper.map(t)) }
                }
            }
        }
    }

    fun deleteFile(file: RemoteFile, targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val conn = connections[resolvedTabId] ?: return
        val currentPath = getTabState(resolvedTabId)?.currentPath ?: return
        scope.launch(Dispatchers.IO) {
            conn.delete(file).onSuccess {
                if (connections[resolvedTabId] === conn) {
                    loadDir(currentPath, targetTabId = resolvedTabId)
                }
            }.onFailure { t ->
                if (connections[resolvedTabId] === conn && t !is CancellationException) {
                    updateTabState(resolvedTabId) { it.copy(error = ProtocolErrorMapper.map(t)) }
                }
            }
        }
    }

    fun enqueueUpload(
        uri: Uri,
        conflictPolicy: ConflictPolicy,
        resume: Boolean = false,
        targetTabId: String? = null
    ) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val tabState = getTabState(resolvedTabId) ?: return
        val conn = connections[resolvedTabId] ?: return
        val (name, _) = querySafFileMeta(uri)
        val safeName = name.substringAfterLast('/').substringAfterLast('\\')
        val remoteDir = tabState.currentPath

        if (conflictPolicy == ConflictPolicy.ASK) {
            scope.launch(Dispatchers.IO) {
                val exists = conn.listDir(remoteDir, showHidden = true)
                    .map { list -> list.any { it.name == safeName } }
                    .getOrElse { tabState.files.any { it.name == safeName } }
                if (connections[resolvedTabId] !== conn) return@launch
                if (exists) {
                    val prompt = UploadConflictPrompt(
                        id = UUID.randomUUID().toString(),
                        tabId = resolvedTabId,
                        uri = uri,
                        fileName = safeName,
                        remoteDir = remoteDir,
                        resume = resume
                    )
                    synchronized(stateLock) {
                        val next = _pendingConflicts.value + prompt
                        _pendingConflicts.value = next
                        _activeConflictPrompt.value = next.firstOrNull()
                    }
                } else {
                    startUpload(
                        resolvedTabId = resolvedTabId,
                        uri = uri,
                        conflictPolicy = ConflictPolicy.OVERWRITE,
                        resume = resume,
                        remoteDir = remoteDir
                    )
                }
            }
            return
        }

        startUpload(
            resolvedTabId = resolvedTabId,
            uri = uri,
            conflictPolicy = conflictPolicy,
            resume = resume,
            remoteDir = remoteDir
        )
    }

    fun resolveUploadConflict(promptId: String, chosenPolicy: ConflictPolicy?) {
        val prompt = synchronized(stateLock) {
            val found = _pendingConflicts.value.firstOrNull { it.id == promptId }
            val remaining = _pendingConflicts.value.filterNot { it.id == promptId }
            _pendingConflicts.value = remaining
            _activeConflictPrompt.value = remaining.firstOrNull()
            found
        } ?: return

        if (chosenPolicy == null || chosenPolicy == ConflictPolicy.ASK) return
        startUpload(
            resolvedTabId = prompt.tabId,
            uri = prompt.uri,
            conflictPolicy = chosenPolicy,
            resume = prompt.resume,
            remoteDir = prompt.remoteDir
        )
    }

    private fun startUpload(
        resolvedTabId: String,
        uri: Uri,
        conflictPolicy: ConflictPolicy,
        resume: Boolean,
        remoteDir: String
    ) {
        val tabState = getTabState(resolvedTabId) ?: return
        val session = tabState.activeSession ?: return
        val conn = connections[resolvedTabId] ?: return
        val (name, size) = querySafFileMeta(uri)
        val id = UUID.randomUUID().toString()
        val cancelled = AtomicBoolean(false)
        cancelFlags[id] = cancelled
        transferTabById[id] = resolvedTabId

        val record = TransferRecordEntity(
            id = id,
            sessionId = session.id,
            sessionName = session.name.ifBlank { session.host },
            protocol = session.protocol.name,
            direction = TransferDirection.UPLOAD.name,
            localUri = uri.toString(),
            localName = name,
            remotePath = joinPath(remoteDir, name),
            totalBytes = size,
            transferredBytes = 0L,
            status = TransferStatus.RUNNING.name,
            errorCode = null,
            errorMessage = null,
            actionHint = null,
            conflictPolicy = conflictPolicy.name,
            speedBytesPerSec = 0L,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val job = scope.launch(Dispatchers.IO) {
            try {
                transferRepository.upsert(record)
                emitRunningCount()
                val result = conn.upload(
                    inputProvider = { context.contentResolver.openInputStream(uri) },
                    totalBytes = size,
                    remoteDir = remoteDir,
                    fileName = name,
                    conflictPolicy = conflictPolicy,
                    resume = resume,
                    cancelled = cancelled,
                    onProgress = { prog ->
                        scope.launch(Dispatchers.IO) {
                            transferRepository.upsert(
                                record.copy(
                                    transferredBytes = prog.transferredBytes,
                                    totalBytes = prog.totalBytes,
                                    speedBytesPerSec = prog.speedBytesPerSec,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                )
                result.onSuccess { res ->
                    val status = if (res == "SKIPPED") TransferStatus.SKIPPED else TransferStatus.COMPLETED
                    transferRepository.upsert(
                        record.copy(
                            remotePath = if (res == "SKIPPED") record.remotePath else res,
                            transferredBytes = if (status == TransferStatus.COMPLETED) size else 0L,
                            status = status.name,
                            speedBytesPerSec = 0L,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    onTransferFinishedNotify(name, true)
                    if (connections[resolvedTabId] === conn) {
                        loadDir(remoteDir, targetTabId = resolvedTabId)
                    }
                }.onFailure { t ->
                    val isCancelled = cancelled.get() || t is CancellationException
                    val err = ProtocolErrorMapper.map(t)
                    val status = if (isCancelled) TransferStatus.CANCELLED else TransferStatus.FAILED
                    transferRepository.upsert(
                        record.copy(
                            status = status.name,
                            errorCode = if (isCancelled) null else err.code.code,
                            errorMessage = if (isCancelled) "Cancelled by user" else err.message,
                            actionHint = if (isCancelled) null else err.actionHint,
                            speedBytesPerSec = 0L,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (!isCancelled) onTransferFinishedNotify(name, false)
                }
            } finally {
                cancelFlags.remove(id)
                transferJobs.remove(id)
                transferTabById.remove(id)
                emitRunningCount()
            }
        }
        transferJobs[id] = job
    }

    fun enqueueDownload(
        remoteFile: RemoteFile,
        destinationUri: Uri,
        resume: Boolean = false,
        targetTabId: String? = null
    ) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        val tabState = getTabState(resolvedTabId) ?: return
        val session = tabState.activeSession ?: return
        val conn = connections[resolvedTabId] ?: return
        val id = UUID.randomUUID().toString()
        val cancelled = AtomicBoolean(false)
        cancelFlags[id] = cancelled
        transferTabById[id] = resolvedTabId

        val record = TransferRecordEntity(
            id = id,
            sessionId = session.id,
            sessionName = session.name.ifBlank { session.host },
            protocol = session.protocol.name,
            direction = TransferDirection.DOWNLOAD.name,
            localUri = destinationUri.toString(),
            localName = remoteFile.name,
            remotePath = remoteFile.fullPath,
            totalBytes = remoteFile.sizeBytes,
            transferredBytes = 0L,
            status = TransferStatus.RUNNING.name,
            errorCode = null,
            errorMessage = null,
            actionHint = null,
            conflictPolicy = ConflictPolicy.OVERWRITE.name,
            speedBytesPerSec = 0L,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val job = scope.launch(Dispatchers.IO) {
            try {
                transferRepository.upsert(record)
                emitRunningCount()
                val result = conn.download(
                    remoteFile = remoteFile,
                    outputProvider = {
                        val mode = if (resume) "wa" else "wt"
                        context.contentResolver.openOutputStream(destinationUri, mode)
                    },
                    existingLocalBytes = 0L,
                    resume = resume,
                    cancelled = cancelled,
                    onProgress = { prog ->
                        scope.launch(Dispatchers.IO) {
                            transferRepository.upsert(
                                record.copy(
                                    transferredBytes = prog.transferredBytes,
                                    totalBytes = prog.totalBytes,
                                    speedBytesPerSec = prog.speedBytesPerSec,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                )
                result.onSuccess { total ->
                    transferRepository.upsert(
                        record.copy(
                            transferredBytes = total,
                            status = TransferStatus.COMPLETED.name,
                            speedBytesPerSec = 0L,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    onTransferFinishedNotify(remoteFile.name, true)
                }.onFailure { t ->
                    val isCancelled = cancelled.get() || t is CancellationException
                    val err = ProtocolErrorMapper.map(t)
                    val status = if (isCancelled) TransferStatus.CANCELLED else TransferStatus.FAILED
                    transferRepository.upsert(
                        record.copy(
                            status = status.name,
                            errorCode = if (isCancelled) null else err.code.code,
                            errorMessage = if (isCancelled) "Cancelled by user" else err.message,
                            actionHint = if (isCancelled) null else err.actionHint,
                            speedBytesPerSec = 0L,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (!isCancelled) onTransferFinishedNotify(remoteFile.name, false)
                }
            } finally {
                cancelFlags.remove(id)
                transferJobs.remove(id)
                transferTabById.remove(id)
                emitRunningCount()
            }
        }
        transferJobs[id] = job
    }

    fun cancelTransfer(id: String) {
        cancelFlags[id]?.set(true)
        transferJobs[id]?.cancel()
    }

    fun clearError(targetTabId: String? = null) {
        val resolvedTabId = targetTabId ?: _activeTabId.value ?: return
        updateTabState(resolvedTabId) { it.copy(error = null) }
    }

    fun runningTransferCountForTab(tabId: String): Int =
        transferTabById.entries.count { (txId, ownerTabId) ->
            ownerTabId == tabId && transferJobs.containsKey(txId)
        }

    fun getRunningTransferCount(): Int = transferJobs.size

    private fun startConnection(
        tabId: String,
        effectiveConfig: SessionConfig,
        credentials: SessionCredentials,
        initialPath: String,
        showHidden: Boolean
    ) {
        val conn: FileConnection = when (effectiveConfig.protocol) {
            ProtocolType.FTP, ProtocolType.FTPS -> FtpFileConnection(effectiveConfig, credentials)
            else -> SftpFileConnection(
                effectiveConfig,
                credentials,
                securityRepository,
                onHostKeyChallenge,
                onAuthPrompt
            )
        }
        connections[tabId] = conn
        val job = scope.launch(Dispatchers.IO) {
            try {
                conn.connect()
                if (connections[tabId] !== conn) {
                    runCatching { conn.disconnect() }
                    return@launch
                }
                updateTabState(tabId) {
                    it.copy(connectionState = ConnectionState.CONNECTED, error = null)
                }
                sessionLogger.appendDiagnostic(
                    "File session connected: ${effectiveConfig.protocol.displayName} ${effectiveConfig.host}:${effectiveConfig.port}"
                )
                loadDir(initialPath, showHidden = showHidden, targetTabId = tabId)
            } catch (ce: CancellationException) {
                if (connections[tabId] === conn) {
                    connections.remove(tabId)
                }
                runCatching { conn.disconnect() }
                throw ce
            } catch (t: Throwable) {
                if (connections[tabId] !== conn) {
                    runCatching { conn.disconnect() }
                    return@launch
                }
                val mapped = ProtocolErrorMapper.map(t)
                sessionLogger.appendDiagnostic("File session error ${mapped.code.code}: ${mapped.message}")
                updateTabState(tabId) {
                    it.copy(
                        connectionState = ConnectionState.ERROR,
                        isLoading = false,
                        error = mapped
                    )
                }
            } finally {
                connectJobs.remove(tabId)
            }
        }
        connectJobs[tabId] = job
    }

    private fun normalizeConfig(config: SessionConfig): SessionConfig =
        if (config.protocol == ProtocolType.SSH) {
            config.copy(protocol = ProtocolType.SFTP)
        } else {
            config
        }

    private fun matchesSession(existing: SessionConfig, candidate: SessionConfig): Boolean {
        val idMatch = if (existing.id.isNotBlank() && candidate.id.isNotBlank()) {
            existing.id == candidate.id
        } else {
            true
        }
        return idMatch &&
            existing.protocol == candidate.protocol &&
            existing.host == candidate.host &&
            existing.port == candidate.port &&
            existing.username == candidate.username
    }

    private fun getTabState(tabId: String): FileBrowserState? =
        synchronized(stateLock) { _tabs.value.firstOrNull { it.tabId == tabId }?.state }

    private fun updateTabState(tabId: String, transform: (FileBrowserState) -> FileBrowserState) {
        synchronized(stateLock) {
            var updatedState: FileBrowserState? = null
            _tabs.value = _tabs.value.map { tab ->
                if (tab.tabId == tabId) {
                    val next = transform(tab.state)
                    updatedState = next
                    tab.copy(state = next)
                } else {
                    tab
                }
            }
            if (_activeTabId.value == tabId && updatedState != null) {
                _browserState.value = updatedState!!
            }
        }
    }

    private fun emitRunningCount() = onTransferCountChanged(transferJobs.size)

    private fun querySafFileMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "upload.bin"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun sortFiles(list: List<RemoteFile>, mode: FileSortMode): List<RemoteFile> {
        return when (mode) {
            FileSortMode.NAME -> list.sortedWith(
                compareByDescending<RemoteFile> { it.isDirectory }.thenBy { it.name.lowercase() }
            )
            FileSortMode.SIZE -> list.sortedWith(
                compareByDescending<RemoteFile> { it.isDirectory }.thenByDescending { it.sizeBytes }
            )
            FileSortMode.DATE -> list.sortedWith(
                compareByDescending<RemoteFile> { it.isDirectory }.thenByDescending { it.modifiedAt }
            )
        }
    }

    private fun joinPath(dir: String, name: String): String =
        if (dir.endsWith("/")) "$dir$name" else "$dir/$name"
}
