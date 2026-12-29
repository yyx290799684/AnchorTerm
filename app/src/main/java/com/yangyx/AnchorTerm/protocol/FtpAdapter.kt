package com.yangyx.AnchorTerm.protocol

import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.ProtocolType
import com.yangyx.AnchorTerm.model.RemoteFile
import com.yangyx.AnchorTerm.model.SessionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.apache.commons.net.util.TrustManagerUtils
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

class FtpFileConnection(
    private val config: SessionConfig,
    private val credentials: SessionCredentials
) : FileConnection {

    @Volatile
    private var client: FTPClient? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        val isFtps = config.protocol == ProtocolType.FTPS
        val ftp: FTPClient = if (isFtps) {
            FTPSClient("TLS", false).apply {
                // Enforce strict X.509 certificate validation for FTPS (never accept all certs).
                trustManager = TrustManagerUtils.getValidateServerCertificateTrustManager()
            }
        } else {
            FTPClient()
        }
        ftp.connectTimeout = config.timeoutSec * 1000
        ftp.defaultTimeout = config.timeoutSec * 1000
        ftp.controlEncoding = config.encoding.ifBlank { "UTF-8" }
        ftp.connect(config.host, config.port)
        val reply = ftp.replyCode
        if (!FTPReply.isPositiveCompletion(reply)) {
            ftp.disconnect()
            error("Server refused connection (reply code $reply)")
        }

        if (isFtps && ftp is FTPSClient) {
            ftp.execPBSZ(0)
            ftp.execPROT("P")
        }

        val user = if (config.authType == AuthType.ANONYMOUS) "anonymous" else config.username
        val pass = if (config.authType == AuthType.ANONYMOUS) "anchorterm@local" else credentials.password.orEmpty()
        if (!ftp.login(user, pass)) {
            val loginReply = ftp.replyString?.trim() ?: "530 Login incorrect"
            ftp.disconnect()
            error(loginReply)
        }
        ftp.enterLocalPassiveMode()
        ftp.setFileType(FTP.BINARY_FILE_TYPE)
        client = ftp
    }

    override suspend fun listDir(path: String, showHidden: Boolean): Result<List<RemoteFile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ftp = client ?: error("FTP client not connected")
                val target = if (path.isBlank()) ftp.printWorkingDirectory() ?: "/" else path
                val files = ftp.listFiles(target) ?: emptyArray()
                files.filterNot { it.name == "." || it.name == ".." }
                    .filter { showHidden || !it.name.startsWith(".") }
                    .map { f -> f.toRemoteFile(target) }
                    .sortedWith(compareByDescending<RemoteFile> { it.isDirectory }.thenBy { it.name.lowercase() })
            }
        }

    override suspend fun makeDir(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ftp = client ?: error("FTP client not connected")
            check(ftp.makeDirectory(path)) { ftp.replyString?.trim() ?: "Failed to create directory" }
        }
    }

    override suspend fun rename(oldPath: String, newPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ftp = client ?: error("FTP client not connected")
            check(ftp.rename(oldPath, newPath)) { ftp.replyString?.trim() ?: "Rename failed" }
        }
    }

    override suspend fun delete(remoteFile: RemoteFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ftp = client ?: error("FTP client not connected")
            val ok = if (remoteFile.isDirectory) {
                ftp.removeDirectory(remoteFile.fullPath)
            } else {
                ftp.deleteFile(remoteFile.fullPath)
            }
            check(ok) { ftp.replyString?.trim() ?: "Delete failed" }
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
            val ftp = client ?: error("FTP client not connected")
            val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            var targetPath = joinPath(remoteDir, safeName)
            val existing = ftp.listFiles(targetPath)?.firstOrNull()

            var offset = 0L
            when {
                existing == null -> Unit
                resume && existing.size in 1 until totalBytes -> {
                    offset = existing.size
                }
                conflictPolicy == ConflictPolicy.SKIP -> return@runCatching "SKIPPED"
                conflictPolicy == ConflictPolicy.RENAME -> {
                    targetPath = uniqueName(ftp, remoteDir, safeName)
                }
            }

            if (offset > 0L) {
                ftp.restartOffset = offset
            }
            val startTime = System.currentTimeMillis().coerceAtLeast(1L)
            var transferred = offset
            var lastEmit = 0L

            inputProvider()?.use { input ->
                if (offset > 0L) input.skip(offset)
                val out = ftp.storeFileStream(targetPath)
                    ?: error(ftp.replyString?.trim() ?: "Unable to open FTP upload stream")
                out.use { stream ->
                    val buf = ByteArray(16 * 1024)
                    while (!cancelled.get()) {
                        val read = input.read(buf)
                        if (read == -1) break
                        stream.write(buf, 0, read)
                        transferred += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L || transferred >= totalBytes) {
                            lastEmit = now
                            val elapsed = ((now - startTime).coerceAtLeast(100L)) / 1000.0
                            onProgress(
                                TransferProgress(
                                    transferredBytes = transferred,
                                    totalBytes = totalBytes.coerceAtLeast(transferred),
                                    speedBytesPerSec = (transferred / elapsed).toLong()
                                )
                            )
                        }
                    }
                }
                if (!cancelled.get()) {
                    check(ftp.completePendingCommand()) {
                        ftp.replyString?.trim() ?: "Upload completion failed"
                    }
                }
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
            val ftp = client ?: error("FTP client not connected")
            val offset = if (resume && existingLocalBytes in 1 until remoteFile.sizeBytes) existingLocalBytes else 0L
            if (offset > 0L) ftp.restartOffset = offset

            val startTime = System.currentTimeMillis().coerceAtLeast(1L)
            var transferred = offset
            var lastEmit = 0L

            outputProvider()?.use { out ->
                val input = ftp.retrieveFileStream(remoteFile.fullPath)
                    ?: error(ftp.replyString?.trim() ?: "Unable to open FTP download stream")
                input.use { stream ->
                    val buf = ByteArray(16 * 1024)
                    while (!cancelled.get()) {
                        val read = stream.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        transferred += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120L || transferred >= remoteFile.sizeBytes) {
                            lastEmit = now
                            val elapsed = ((now - startTime).coerceAtLeast(100L)) / 1000.0
                            onProgress(
                                TransferProgress(
                                    transferredBytes = transferred,
                                    totalBytes = remoteFile.sizeBytes.coerceAtLeast(transferred),
                                    speedBytesPerSec = (transferred / elapsed).toLong()
                                )
                            )
                        }
                    }
                }
                if (!cancelled.get()) {
                    check(ftp.completePendingCommand()) {
                        ftp.replyString?.trim() ?: "Download completion failed"
                    }
                }
            } ?: error("Could not open destination file via SAF")

            if (cancelled.get()) error("Transfer cancelled")
            transferred
        }
    }

    override fun disconnect() {
        runCatching { client?.logout() }
        runCatching { client?.disconnect() }
        client = null
    }

    override fun isConnected(): Boolean = client?.isConnected == true

    private fun joinPath(dir: String, name: String): String =
        if (dir.endsWith("/")) "$dir$name" else "$dir/$name"

    private fun uniqueName(ftp: FTPClient, dir: String, name: String): String {
        val base = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) ".${name.substringAfterLast('.')}" else ""
        var i = 1
        while (i < 100) {
            val candidate = joinPath(dir, "${base}_$i$ext")
            val exists = ftp.listFiles(candidate)?.isNotEmpty() == true
            if (!exists) return candidate
            i++
        }
        return joinPath(dir, "${base}_${System.currentTimeMillis()}$ext")
    }

    private fun FTPFile.toRemoteFile(parentDir: String): RemoteFile {
        val perm = buildString {
            append(if (isDirectory) 'd' else if (isSymbolicLink) 'l' else '-')
            for (access in listOf(FTPFile.USER_ACCESS, FTPFile.GROUP_ACCESS, FTPFile.WORLD_ACCESS)) {
                append(if (hasPermission(access, FTPFile.READ_PERMISSION)) 'r' else '-')
                append(if (hasPermission(access, FTPFile.WRITE_PERMISSION)) 'w' else '-')
                append(if (hasPermission(access, FTPFile.EXECUTE_PERMISSION)) 'x' else '-')
            }
        }
        return RemoteFile(
            name = name,
            fullPath = joinPath(parentDir, name),
            isDirectory = isDirectory,
            sizeBytes = size,
            permissions = perm,
            modifiedAt = timestamp?.timeInMillis ?: 0L,
            owner = user.orEmpty(),
            isSymlink = isSymbolicLink
        )
    }
}
