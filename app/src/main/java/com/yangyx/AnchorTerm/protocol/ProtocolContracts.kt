package com.yangyx.AnchorTerm.protocol

import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.ConflictPolicy
import com.yangyx.AnchorTerm.model.ErrorCode
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.PeerInfo
import com.yangyx.AnchorTerm.model.ProtocolError
import com.yangyx.AnchorTerm.model.RemoteFile
import com.yangyx.AnchorTerm.model.SessionConfig
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException

interface TerminalCallbacks {
    fun onOutput(bytes: ByteArray, length: Int)
    fun onPeerDetected(peerInfo: PeerInfo) = Unit
    fun onConnected()
    fun onDisconnected(reason: String?)
    fun onError(error: ProtocolError)
    suspend fun onHostKeyChallenge(challenge: HostKeyChallenge): Boolean
    suspend fun onAuthPrompt(challenge: AuthPromptChallenge): List<String>?
}

interface TerminalConnection {
    suspend fun connect(cols: Int, rows: Int)
    fun sendInput(bytes: ByteArray)
    fun resize(cols: Int, rows: Int)
    fun disconnect()
    fun isConnected(): Boolean
}

data class TransferProgress(
    val transferredBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long
)

interface FileConnection {
    suspend fun connect()
    suspend fun listDir(path: String, showHidden: Boolean): Result<List<RemoteFile>>
    suspend fun makeDir(path: String): Result<Unit>
    suspend fun rename(oldPath: String, newPath: String): Result<Unit>
    suspend fun delete(remoteFile: RemoteFile): Result<Unit>
    suspend fun upload(
        inputProvider: () -> InputStream?,
        totalBytes: Long,
        remoteDir: String,
        fileName: String,
        conflictPolicy: ConflictPolicy,
        resume: Boolean,
        cancelled: AtomicBoolean,
        onProgress: (TransferProgress) -> Unit
    ): Result<String>
    suspend fun download(
        remoteFile: RemoteFile,
        outputProvider: () -> OutputStream?,
        existingLocalBytes: Long,
        resume: Boolean,
        cancelled: AtomicBoolean,
        onProgress: (TransferProgress) -> Unit
    ): Result<Long>
    fun disconnect()
    fun isConnected(): Boolean
}

data class SessionCredentials(
    val password: String? = null,
    val privateKeyPem: String? = null,
    val keyPassphrase: String? = null
)

object ProtocolErrorMapper {
    fun map(throwable: Throwable): ProtocolError {
        val msg = (throwable.message ?: throwable.javaClass.simpleName).trim()
        val lower = msg.lowercase()
        return when {
            throwable is HostKeyChangedException -> ProtocolError(
                code = ErrorCode.HOST_KEY_CHANGED,
                message = msg,
                retryable = false,
                actionHint = "Connection blocked to prevent MITM. Verify with the server admin, then reset the fingerprint in Keys -> Known Hosts if expected."
            )
            throwable is HostKeyRejectedException -> ProtocolError(
                code = ErrorCode.HOST_KEY_REJECTED,
                message = msg,
                retryable = true,
                actionHint = "Host key was not trusted. Reconnect and confirm the SHA-256 fingerprint to proceed."
            )
            throwable is SSLException || lower.contains("certificate") || lower.contains("pkix") -> ProtocolError(
                code = ErrorCode.TLS_CERT_INVALID,
                message = "TLS certificate validation failed: $msg",
                retryable = false,
                actionHint = "The FTPS server certificate is invalid, expired, or untrusted. Verify the server certificate chain before retrying."
            )
            lower.contains("passphrase") || lower.contains("decrypt") || lower.contains("invalid privatekey") -> ProtocolError(
                code = ErrorCode.KEY_PASSPHRASE_INVALID,
                message = "Unable to unlock private key. Verify the key format and passphrase.",
                retryable = true,
                actionHint = "Re-check the key passphrase in Keys or re-import an uncorrupted OpenSSH/PEM private key."
            )
            lower.contains("auth fail") || lower.contains("auth cancel") || lower.contains("530") || lower.contains("login incorrect") -> ProtocolError(
                code = ErrorCode.AUTH_FAILED,
                message = "Authentication failed: $msg",
                retryable = true,
                actionHint = "Verify username, password, or public key authorization (~/.ssh/authorized_keys) on the server."
            )
            throwable is SocketTimeoutException || lower.contains("timed out") || lower.contains("timeout") -> ProtocolError(
                code = ErrorCode.TIMEOUT,
                message = "Connection timed out.",
                retryable = true,
                actionHint = "Check firewall rules, VPN routing, and port number, or increase the timeout in Settings."
            )
            throwable is UnknownHostException -> ProtocolError(
                code = ErrorCode.NETWORK_UNREACHABLE,
                message = "Unable to resolve host: ${throwable.message ?: ""}",
                retryable = true,
                actionHint = "Verify the hostname spelling and your device's DNS/network connectivity."
            )
            throwable is ConnectException || lower.contains("connection refused") -> ProtocolError(
                code = ErrorCode.CONNECTION_REFUSED,
                message = "Connection refused by server.",
                retryable = true,
                actionHint = "Confirm the remote service (sshd/telnetd/ftpd) is running and listening on the configured port."
            )
            lower.contains("permission denied") || lower.contains("550") -> ProtocolError(
                code = ErrorCode.PERMISSION_DENIED,
                message = "Permission denied: $msg",
                retryable = false,
                actionHint = "Check remote file/directory ownership and POSIX permissions."
            )
            lower.contains("no such file") -> ProtocolError(
                code = ErrorCode.FILE_NOT_FOUND,
                message = "Remote path not found: $msg",
                retryable = false,
                actionHint = "Refresh the directory listing and verify the path still exists."
            )
            lower.contains("algorithm negotiation fail") -> ProtocolError(
                code = ErrorCode.UNKNOWN,
                message = msg,
                retryable = false,
                actionHint = "SSH algorithm mismatch between client and device. Check the switch/router SSH cipher, KEX, or host-key settings, or upgrade its SSH firmware."
            )
            else -> ProtocolError(
                code = ErrorCode.UNKNOWN,
                message = msg.ifEmpty { "Unexpected network error" },
                retryable = true,
                actionHint = "Check network stability and server logs, then retry connecting."
            )
        }
    }
}

class HostKeyChangedException(message: String) : SecurityException(message)
class HostKeyRejectedException(message: String) : SecurityException(message)
