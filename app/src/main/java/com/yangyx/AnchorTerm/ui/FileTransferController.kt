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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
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
    private val _browserState = MutableStateFlow(FileBrowserState())
    val browserState: StateFlow<FileBrowserState> = _browserState.asStateFlow()

    private var connection: FileConnection? = null
    private var activeCredentials: SessionCredentials = SessionCredentials()
    private val cancelFlags = mutableMapOf<String, AtomicBoolean>()
    private val transferJobs = mutableMapOf<String, Job>()

    fun connect(config: SessionConfig, credentials: SessionCredentials, showHidden: Boolean) {
        disconnect()
        val effectiveConfig = if (config.protocol == ProtocolType.SSH) {
            config.copy(protocol = ProtocolType.SFTP)
        } else {
            config
        }
        activeCredentials = credentials
        _browserState.value = FileBrowserState(
            activeSession = effectiveConfig,
            connectionState = ConnectionState.CONNECTING,
            isLoading = true,
            showHidden = showHidden
        )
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
        connection = conn
        scope.launch(Dispatchers.IO) {
            try {
                conn.connect()
                _browserState.update { it.copy(connectionState = ConnectionState.CONNECTED, error = null) }
                sessionLogger.appendDiagnostic("File session connected: ${effectiveConfig.protocol.displayName} ${effectiveConfig.host}:${effectiveConfig.port}")
                loadDir("/", showHidden)
            } catch (t: Throwable) {
                val mapped = ProtocolErrorMapper.map(t)
                sessionLogger.appendDiagnostic("File session error ${mapped.code.code}: ${mapped.message}")
                _browserState.update {
                    it.copy(
                        connectionState = ConnectionState.ERROR,
                        isLoading = false,
                        error = mapped
                    )
                }
            }
        }
    }

    fun disconnect() {
        connection?.disconnect()
        connection = null
        _browserState.update {
            it.copy(connectionState = ConnectionState.DISCONNECTED, isLoading = false, files = emptyList())
        }
    }

    fun loadDir(path: String, showHidden: Boolean = _browserState.value.showHidden) {
        val conn = connection ?: return
        _browserState.update { it.copy(isLoading = true, error = null, showHidden = showHidden) }
        scope.launch(Dispatchers.IO) {
            val result = conn.listDir(path, showHidden)
            result.onSuccess { list ->
                val sorted = sortFiles(list, _browserState.value.sortMode)
                _browserState.update {
                    it.copy(
                        currentPath = if (path.isBlank()) "/" else path,
                        files = sorted,
                        isLoading = false,
                        error = null
                    )
                }
            }.onFailure { t ->
                _browserState.update {
                    it.copy(isLoading = false, error = ProtocolErrorMapper.map(t))
                }
            }
        }
    }

    fun navigateUp() {
        val cur = _browserState.value.currentPath.trimEnd('/')
        if (cur.isEmpty() || cur == "/") return
        val parent = cur.substringBeforeLast('/').ifEmpty { "/" }
        loadDir(parent)
    }

    fun setSortMode(mode: FileSortMode) {
        _browserState.update {
            it.copy(sortMode = mode, files = sortFiles(it.files, mode))
        }
    }

    fun setShowHidden(show: Boolean) {
        _browserState.update { it.copy(showHidden = show) }
        if (connection?.isConnected() == true) {
            loadDir(_browserState.value.currentPath, show)
        }
    }

    fun createDirectory(name: String) {
        val conn = connection ?: return
        val safe = name.trim().replace("/", "")
        if (safe.isEmpty()) return
        val target = joinPath(_browserState.value.currentPath, safe)
        scope.launch(Dispatchers.IO) {
            conn.makeDir(target).onSuccess {
                loadDir(_browserState.value.currentPath)
            }.onFailure { t ->
                _browserState.update { it.copy(error = ProtocolErrorMapper.map(t)) }
            }
        }
    }

    fun renameFile(file: RemoteFile, newName: String) {
        val conn = connection ?: return
        val safe = newName.trim().replace("/", "")
        if (safe.isEmpty()) return
        val parent = file.fullPath.substringBeforeLast('/').ifEmpty { "/" }
        val target = joinPath(parent, safe)
        scope.launch(Dispatchers.IO) {
            conn.rename(file.fullPath, target).onSuccess {
                loadDir(_browserState.value.currentPath)
            }.onFailure { t ->
                _browserState.update { it.copy(error = ProtocolErrorMapper.map(t)) }
            }
        }
    }

    fun deleteFile(file: RemoteFile) {
        val conn = connection ?: return
        scope.launch(Dispatchers.IO) {
            conn.delete(file).onSuccess {
                loadDir(_browserState.value.currentPath)
            }.onFailure { t ->
                _browserState.update { it.copy(error = ProtocolErrorMapper.map(t)) }
            }
        }
    }

    fun enqueueUpload(uri: Uri, conflictPolicy: ConflictPolicy, resume: Boolean = false) {
        val session = _browserState.value.activeSession ?: return
        val conn = connection ?: return
        val (name, size) = querySafFileMeta(uri)
        val remoteDir = _browserState.value.currentPath
        val id = UUID.randomUUID().toString()
        val cancelled = AtomicBoolean(false)
        cancelFlags[id] = cancelled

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
            cancelFlags.remove(id)
            transferJobs.remove(id)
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
                loadDir(remoteDir)
            }.onFailure { t ->
                val err = ProtocolErrorMapper.map(t)
                val status = if (cancelled.get()) TransferStatus.CANCELLED else TransferStatus.FAILED
                transferRepository.upsert(
                    record.copy(
                        status = status.name,
                        errorCode = if (cancelled.get()) null else err.code.code,
                        errorMessage = if (cancelled.get()) "Cancelled by user" else err.message,
                        actionHint = if (cancelled.get()) null else err.actionHint,
                        speedBytesPerSec = 0L,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                if (!cancelled.get()) onTransferFinishedNotify(name, false)
            }
            emitRunningCount()
        }
        transferJobs[id] = job
    }

    fun enqueueDownload(remoteFile: RemoteFile, destinationUri: Uri, resume: Boolean = false) {
        val session = _browserState.value.activeSession ?: return
        val conn = connection ?: return
        val id = UUID.randomUUID().toString()
        val cancelled = AtomicBoolean(false)
        cancelFlags[id] = cancelled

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
            cancelFlags.remove(id)
            transferJobs.remove(id)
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
                val err = ProtocolErrorMapper.map(t)
                val status = if (cancelled.get()) TransferStatus.CANCELLED else TransferStatus.FAILED
                transferRepository.upsert(
                    record.copy(
                        status = status.name,
                        errorCode = if (cancelled.get()) null else err.code.code,
                        errorMessage = if (cancelled.get()) "Cancelled by user" else err.message,
                        actionHint = if (cancelled.get()) null else err.actionHint,
                        speedBytesPerSec = 0L,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                if (!cancelled.get()) onTransferFinishedNotify(remoteFile.name, false)
            }
            emitRunningCount()
        }
        transferJobs[id] = job
    }

    fun cancelTransfer(id: String) {
        cancelFlags[id]?.set(true)
        transferJobs[id]?.cancel()
    }

    fun clearError() {
        _browserState.update { it.copy(error = null) }
    }

    fun getRunningTransferCount(): Int = transferJobs.size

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
