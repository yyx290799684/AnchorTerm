package com.yangyx.AnchorTerm.protocol

import com.yangyx.AnchorTerm.data.SecurityRepository
import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.RemoteFile
import com.yangyx.AnchorTerm.model.SessionConfig
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.SftpProgressMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

class SftpFileConnection(
    private val config: SessionConfig,
    private val credentials: SessionCredentials,
    private val securityRepository: SecurityRepository,
    private val onHostKeyChallenge: suspend (HostKeyChallenge) -> Boolean,
    private val onAuthPrompt: suspend (AuthPromptChallenge) -> List<String>?
) : FileConnection {

    @Volatile
    private var session: Session? = null
    @Volatile
    private var sftp: ChannelSftp? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        val s = SshSessionFactory.createConnectedSession(
            tabId = "files_${config.id}",
            config = config,
            credentials = credentials,
            securityRepository = securityRepository,
            onHostKeyChallenge = onHostKeyChallenge,
            onAuthPrompt = onAuthPrompt
        )
        session = s
        val ch = s.openChannel("sftp") as ChannelSftp
        ch.connect(config.timeoutSec * 1000)
        sftp = ch
    }

    override suspend fun listDir(path: String, showHidden: Boolean): Result<List<RemoteFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ch = sftp ?: error("SFTP channel is not connected")
                val target = if (path.isBlank()) ch.pwd() else path
                val raw = ch.ls(target)
                raw.filterNot { it.filename == "." || it.filename == ".." }
                    .filter { showHidden || !it.filename.startsWith(".") }
                    .map { entry ->
                        val attrs = entry.attrs
                        val joined = if (target.endsWith("/")) "$target${entry.filename}" else "$target/${entry.filename}"
                        RemoteFile(
                            name = entry.filename,
                            fullPath = joined,
                            isDirectory = attrs.isDir,
                            sizeBytes = attrs.size,
                            permissions = attrs.permissionsString ?: "----------",
                            modifiedAt = attrs.mTime * 1000L,
                            owner = attrs.uId.toString(),
                            isSymlink = attrs.isLink
                        )
                    }
                    .sortedWith(compareByDescending<RemoteFile> { it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }

    override suspend fun makeDir(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ch = sftp ?: error("SFTP channel is not connected")
            ch.mkdir(path)
        }
    }

    override suspend fun rename(oldPath: String, newPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ch = sftp ?: error("SFTP channel is not connected")
            ch.rename(oldPath, newPath)
        }
    }

    override suspend fun delete(remoteFile: RemoteFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ch = sftp ?: error("SFTP channel is not connected")
            if (remoteFile.isDirectory) {
                ch.rmdir(remoteFile.fullPath)
            } else {
                ch.rm(remoteFile.fullPath)
            }
        }
    }

    override suspend fun upload(
        inputProvider: () -> InputStream?,
        totalBytes: Long,
        remoteDir: String,
        fileName: String,
        conflictPolicy: ConflictPolicy,
        resume: Boolean,
        cancelled: AtomicBoolean,
        onProgress: (TransferProgress) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ch = sftp ?: error("SFTP channel is not connected")
            val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            var targetPath = joinPath(remoteDir, safeName)
            val existingAttrs = runCatching { ch.lstat(targetPath) }.getOrNull()

            val mode = when {
                existingAttrs == null -> ChannelSftp.OVERWRITE
                resume && existingAttrs.size < totalBytes -> ChannelSftp.RESUME
                conflictPolicy == ConflictPolicy.SKIP -> return@runCatching "SKIPPED"
                conflictPolicy == ConflictPolicy.RENAME -> {
                    targetPath = uniqueRemoteName(ch, remoteDir, safeName)
                    ChannelSftp.OVERWRITE
                }
                else -> ChannelSftp.OVERWRITE
            }

            val startTime = System.currentTimeMillis().coerceAtLeast(1L)
            var transferred = if (mode == ChannelSftp.RESUME) existingAttrs?.size ?: 0L else 0L
            var lastEmit = 0L

            inputProvider()?.use { input ->
                if (mode == ChannelSftp.RESUME && transferred > 0L) {
                    input.skip(transferred)
                }
                ch.put(
                    input,
                    targetPath,
                    object : SftpProgressMonitor {
                        override fun init(op: Int, src: String?, dest: String?, max: Long) = Unit
                        override fun count(count: Long): Boolean {
                            if (cancelled.get()) return false
                            transferred += count
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || transferred >= totalBytes) {
                                lastEmit = now
                                val elapsedSec = ((now - startTime).coerceAtLeast(100L)) / 1000.0
                                onProgress(
                                    TransferProgress(
                                        transferredBytes = transferred,
                                        totalBytes = totalBytes.coerceAtLeast(transferred),
                                        speedBytesPerSec = (transferred / elapsedSec).toLong()
                                    )
                                )
                            }
                            return true
                        }
                        override fun end() = Unit
                    },
                    mode
                )
            } ?: error("Could not open local file stream via SAF")

            if (cancelled.get()) error("Transfer cancelled")
            targetPath
        }
    }

    override suspend fun download(
        remoteFile: RemoteFile,
        outputProvider: () -> OutputStream?,
        existingLocalBytes: Long,
        resume: Boolean,
        cancelled: AtomicBoolean,
        onProgress: (TransferProgress) -> Unit
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val ch = sftp ?: error("SFTP channel is not connected")
            val startTime = System.currentTimeMillis().coerceAtLeast(1L)
            var transferred = if (resume && existingLocalBytes in 1 until remoteFile.sizeBytes) existingLocalBytes else 0L
            var lastEmit = 0L

            outputProvider()?.use { out ->
                val mode = if (transferred > 0L) ChannelSftp.RESUME else ChannelSftp.OVERWRITE
                ch.get(
                    remoteFile.fullPath,
                    out,
                    object : SftpProgressMonitor {
                        override fun init(op: Int, src: String?, dest: String?, max: Long) = Unit
                        override fun count(count: Long): Boolean {
                            if (cancelled.get()) return false
                            transferred += count
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || transferred >= remoteFile.sizeBytes) {
                                lastEmit = now
                                val elapsedSec = ((now - startTime).coerceAtLeast(100L)) / 1000.0
                                onProgress(
                                    TransferProgress(
                                        transferredBytes = transferred,
                                        totalBytes = remoteFile.sizeBytes.coerceAtLeast(transferred),
                                        speedBytesPerSec = (transferred / elapsedSec).toLong()
                                    )
                                )
                            }
                            return true
                        }
                        override fun end() = Unit
                    },
                    mode,
                    transferred
                )
            } ?: error("Could not open destination file via SAF")

            if (cancelled.get()) error("Transfer cancelled")
            transferred
        }
    }

    override fun disconnect() {
        runCatching { sftp?.disconnect() }
        runCatching { session?.disconnect() }
        sftp = null
        session = null
    }

    override fun isConnected(): Boolean = sftp?.isConnected == true && session?.isConnected == true

    private fun joinPath(dir: String, name: String): String =
        if (dir.endsWith("/")) "$dir$name" else "$dir/$name"

    private fun uniqueRemoteName(ch: ChannelSftp, dir: String, name: String): String {
        val base = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) ".${name.substringAfterLast('.')}" else ""
        var index = 1
        while (index < 100) {
            val candidate = joinPath(dir, "${base}_$index$ext")
            val exists = try {
                ch.lstat(candidate)
                true
            } catch (_: SftpException) {
                false
            }
            if (!exists) return candidate
            index++
        }
        return joinPath(dir, "${base}_${System.currentTimeMillis()}$ext")
    }
}
