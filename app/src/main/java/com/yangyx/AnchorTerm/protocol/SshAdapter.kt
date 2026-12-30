package com.yangyx.AnchorTerm.protocol

import android.util.Base64
import com.yangyx.AnchorTerm.data.SecurityRepository
import com.yangyx.AnchorTerm.model.AuthPromptChallenge
import com.yangyx.AnchorTerm.model.AuthType
import com.yangyx.AnchorTerm.model.HostKeyChallenge
import com.yangyx.AnchorTerm.model.PeerType
import com.yangyx.AnchorTerm.model.PortForwardRule
import com.yangyx.AnchorTerm.model.PortForwardState
import com.yangyx.AnchorTerm.model.PortForwardStatus
import com.yangyx.AnchorTerm.model.PortForwardType
import com.yangyx.AnchorTerm.model.SessionConfig
import com.yangyx.AnchorTerm.security.SshKeyManager
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean

object SshSessionFactory {

    /**
     * Builds and connects a JSch Session with strict host-key verification backed by Room's
     * known_hosts table (first-use fingerprint confirmation + hard block on changed keys).
     */
    suspend fun createConnectedSession(
        tabId: String,
        config: SessionConfig,
        credentials: SessionCredentials,
        securityRepository: SecurityRepository,
        onHostKeyChallenge: suspend (HostKeyChallenge) -> Boolean,
        onAuthPrompt: suspend (AuthPromptChallenge) -> List<String>?
    ): Session {
        val jsch = JSch()

        if (config.authType == AuthType.PRIVATE_KEY && !credentials.privateKeyPem.isNullOrBlank()) {
            val privBytes = credentials.privateKeyPem.toByteArray(Charsets.UTF_8)
            val passBytes = credentials.keyPassphrase?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
            jsch.addIdentity("key_${config.keyId ?: config.id}", privBytes, null, passBytes)
        }

        val session = jsch.getSession(config.username, config.host, config.port)
        session.timeout = config.timeoutSec.coerceIn(5, 120) * 1000
        if (config.useKeepalive) {
            session.serverAliveInterval = config.keepaliveIntervalSec * 1000
            session.serverAliveCountMax = 3
        }

        val jschConfig = Properties().apply {
            // StrictHostKeyChecking handled via custom verification below; never blindly accept.
            put("StrictHostKeyChecking", "yes")
            put("PreferredAuthentications", buildPreferredAuth(config.authType))
            put("TCPNoDelay", "yes")
            applyLegacyCompatibleAlgorithms(this)
        }
        session.setConfig(jschConfig)

        if (config.authType == AuthType.PASSWORD && !credentials.password.isNullOrEmpty()) {
            session.setPassword(credentials.password)
        }

        val kbdPasswordUsed = AtomicBoolean(false)
        session.userInfo = object : UserInfo, UIKeyboardInteractive {
            override fun getPassphrase(): String? = credentials.keyPassphrase
            override fun getPassword(): String? = credentials.password
            override fun promptPassword(message: String?): Boolean = !credentials.password.isNullOrEmpty()
            override fun promptPassphrase(message: String?): Boolean = !credentials.keyPassphrase.isNullOrEmpty()
            override fun promptYesNo(message: String?): Boolean = false
            override fun showMessage(message: String?) = Unit

            override fun promptKeyboardInteractive(
                destination: String?,
                name: String?,
                instruction: String?,
                prompt: Array<out String>?,
                echo: BooleanArray?
            ): Array<String>? {
                val promptList = prompt?.map { it } ?: return emptyArray()
                val echoList = echo?.map { it } ?: List(promptList.size) { false }
                // If single password-like prompt and we already have password, respond immediately once.
                val isSinglePasswordPrompt = promptList.size == 1 &&
                    !echoList.firstOrNull().let { it == true } &&
                    promptList[0].contains("password", ignoreCase = true)
                if (isSinglePasswordPrompt && !credentials.password.isNullOrEmpty() && kbdPasswordUsed.compareAndSet(false, true)) {
                    return arrayOf(credentials.password)
                }
                val responses = runBlocking {
                    onAuthPrompt(
                        AuthPromptChallenge(
                            sessionTabId = tabId,
                            title = name?.ifBlank { "Authentication" } ?: "Authentication",
                            instruction = instruction.orEmpty(),
                            prompts = promptList,
                            echoFlags = echoList
                        )
                    )
                }
                return responses?.toTypedArray()
            }
        }

        // Custom HostKeyRepository that enforces TOFU + MITM hard block against Room known_hosts.
        val hostKeyRejected = AtomicBoolean(false)
        val hostKeyChanged = AtomicBoolean(false)
        var changedDetails: String? = null

        val preKnown = securityRepository.findKnownHost(config.host, config.port)
        val repo = object : com.jcraft.jsch.HostKeyRepository {
            private val cached = mutableListOf<com.jcraft.jsch.HostKey>()
            override fun check(host: String, key: ByteArray): Int {
                val base64Key = Base64.encodeToString(key, Base64.NO_WRAP)
                val sha256 = SshKeyManager.sha256Fingerprint(key)
                val md5 = SshKeyManager.md5Fingerprint(key)
                val existing = runBlocking { securityRepository.findKnownHost(config.host, config.port) }
                if (existing != null) {
                    return if (existing.publicKeyBase64 == base64Key || existing.fingerprintSha256 == sha256) {
                        com.jcraft.jsch.HostKeyRepository.OK
                    } else {
                        hostKeyChanged.set(true)
                        changedDetails = "Host key CHANGED for ${config.host}:${config.port}. Saved: ${existing.fingerprintSha256}, Received: $sha256"
                        runBlocking {
                            onHostKeyChallenge(
                                HostKeyChallenge(
                                    sessionTabId = tabId,
                                    host = config.host,
                                    port = config.port,
                                    algorithm = detectAlgo(key),
                                    publicKeyBase64 = base64Key,
                                    fingerprintSha256 = sha256,
                                    fingerprintMd5 = md5,
                                    isChanged = true,
                                    previousFingerprintSha256 = existing.fingerprintSha256
                                )
                            )
                        }
                        com.jcraft.jsch.HostKeyRepository.CHANGED
                    }
                }
                val accepted = runBlocking {
                    onHostKeyChallenge(
                        HostKeyChallenge(
                            sessionTabId = tabId,
                            host = config.host,
                            port = config.port,
                            algorithm = detectAlgo(key),
                            publicKeyBase64 = base64Key,
                            fingerprintSha256 = sha256,
                            fingerprintMd5 = md5,
                            isChanged = false
                        )
                    )
                }
                return if (accepted) {
                    runBlocking {
                        securityRepository.trustHost(
                            host = config.host,
                            port = config.port,
                            algorithm = detectAlgo(key),
                            publicKeyBase64 = base64Key,
                            fingerprintSha256 = sha256,
                            fingerprintMd5 = md5
                        )
                    }
                    com.jcraft.jsch.HostKeyRepository.OK
                } else {
                    hostKeyRejected.set(true)
                    com.jcraft.jsch.HostKeyRepository.NOT_INCLUDED
                }
            }

            override fun add(hostkey: com.jcraft.jsch.HostKey?, ui: UserInfo?) {
                if (hostkey != null) cached.add(hostkey)
            }

            override fun remove(host: String?, type: String?) = Unit
            override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
            override fun getKnownHostsRepositoryID(): String = "mobileterm_room_known_hosts"
            override fun getHostKey(): Array<com.jcraft.jsch.HostKey> = cached.toTypedArray()
            override fun getHostKey(host: String?, type: String?): Array<com.jcraft.jsch.HostKey> = cached.toTypedArray()
        }
        jsch.hostKeyRepository = repo
        if (preKnown != null) {
            // Ensure JSch sees host repository even during algorithm negotiation.
            runCatching { session.hostKeyAlias = config.host }
        }

        try {
            session.connect(config.timeoutSec.coerceIn(5, 120) * 1000)
        } catch (t: Throwable) {
            runCatching { session.disconnect() }
            if (hostKeyChanged.get()) {
                throw HostKeyChangedException(changedDetails ?: "Host key has changed!")
            }
            if (hostKeyRejected.get()) {
                throw HostKeyRejectedException("Host key verification declined by user.")
            }
            throw t
        }
        return session
    }

    private fun buildPreferredAuth(authType: AuthType): String = when (authType) {
        AuthType.PRIVATE_KEY -> "publickey,keyboard-interactive,password"
        AuthType.KEYBOARD_INTERACTIVE -> "keyboard-interactive,password,publickey"
        else -> "password,keyboard-interactive,publickey"
    }

    private val LEGACY_HOST_KEYS = listOf("ssh-rsa", "ssh-dss")
    private val LEGACY_KEX = listOf(
        "diffie-hellman-group14-sha1",
        "diffie-hellman-group-exchange-sha1",
        "diffie-hellman-group1-sha1"
    )
    private val LEGACY_CIPHERS = listOf("aes128-cbc", "aes192-cbc", "aes256-cbc", "3des-cbc")
    private val LEGACY_MACS = listOf("hmac-sha1", "hmac-sha1-96")

    /**
     * Appends legacy algorithms (required by older H3C Comware, Huawei VRP, ZTE, and Cisco IOS
     * devices) strictly AFTER JSch's modern defaults so modern servers never downgrade.
     */
    internal fun applyLegacyCompatibleAlgorithms(props: Properties) {
        fun append(key: String, extras: List<String>) {
            val base = JSch.getConfig(key).orEmpty()
            props[key] = mergeAlgorithmList(base, extras)
        }
        append("server_host_key", LEGACY_HOST_KEYS)
        append("PubkeyAcceptedAlgorithms", LEGACY_HOST_KEYS)
        append("kex", LEGACY_KEX)
        append("cipher.s2c", LEGACY_CIPHERS)
        append("cipher.c2s", LEGACY_CIPHERS)
        append("mac.s2c", LEGACY_MACS)
        append("mac.c2s", LEGACY_MACS)
    }

    internal fun mergeAlgorithmList(defaultList: String, legacyExtras: List<String>): String {
        val merged = defaultList
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        for (algo in legacyExtras) {
            if (algo !in merged) merged.add(algo)
        }
        return merged.joinToString(",")
    }

    private fun detectAlgo(keyBlob: ByteArray): String {
        if (keyBlob.size < 4) return "SSH"
        val len = ((keyBlob[0].toInt() and 0xFF) shl 24) or
            ((keyBlob[1].toInt() and 0xFF) shl 16) or
            ((keyBlob[2].toInt() and 0xFF) shl 8) or
            (keyBlob[3].toInt() and 0xFF)
        if (len in 1..64 && keyBlob.size >= 4 + len) {
            return String(keyBlob, 4, len, Charsets.US_ASCII)
        }
        return "SSH"
    }
}

class SshTerminalConnection(
    private val tabId: String,
    private val config: SessionConfig,
    private val credentials: SessionCredentials,
    private val securityRepository: SecurityRepository,
    private val callbacks: TerminalCallbacks,
    private val onForwardStatusesChanged: (Map<String, PortForwardStatus>) -> Unit = {}
) : TerminalConnection {

    @Volatile
    private var session: Session? = null
    @Volatile
    private var channel: ChannelShell? = null
    @Volatile
    private var outputStream: OutputStream? = null
    @Volatile
    private var inputStream: InputStream? = null
    private val connected = AtomicBoolean(false)
    private var readerThread: Thread? = null
    private val activeRules = java.util.concurrent.ConcurrentHashMap<String, PortForwardRule>()
    private val activeSocksServers = java.util.concurrent.ConcurrentHashMap<String, Socks5ProxyServer>()
    private val forwardStatuses = java.util.concurrent.ConcurrentHashMap<String, PortForwardStatus>()

    override suspend fun connect(cols: Int, rows: Int) = withContext(Dispatchers.IO) {
        try {
            val s = SshSessionFactory.createConnectedSession(
                tabId = tabId,
                config = config,
                credentials = credentials,
                securityRepository = securityRepository,
                onHostKeyChallenge = callbacks::onHostKeyChallenge,
                onAuthPrompt = callbacks::onAuthPrompt
            )
            session = s
            val serverBanner = runCatching { s.serverVersion }.getOrDefault("")
            val peerInfo = PeerDetector.detectFromBanner(serverBanner)
            callbacks.onPeerDetected(peerInfo)

            val ch = s.openChannel("shell") as ChannelShell
            val safeCols = cols.coerceAtLeast(20)
            val safeRows = rows.coerceAtLeast(8)
            ch.setPty(true)
            val ptyType = if (peerInfo.type == PeerType.ROUTER) "vt100" else "xterm-256color"
            runCatching {
                ch.setPtyType(ptyType, safeCols, safeRows, 0, 0)
            }.onFailure {
                runCatching { ch.setPtyType("vt100", safeCols, safeRows, 0, 0) }
            }
            // Routers (Huawei VRP, H3C Comware, ZTE ZXROS, etc.) often reject SSH env requests;
            // only send LANG for confirmed Unix/Linux servers.
            if (peerInfo.type == PeerType.SERVER) {
                runCatching { ch.setEnv("LANG", "en_US.UTF-8") }
            }
            val inStream = ch.inputStream
            val outStream = ch.outputStream
            ch.connect(config.timeoutSec.coerceIn(5, 120) * 1000)

            channel = ch
            inputStream = inStream
            outputStream = outStream
            connected.set(true)
            callbacks.onConnected()

            // Start any enabled SSH port forwarding rules (-L / -R / -D).
            config.portForwards.forEach { rule ->
                if (rule.enabled) {
                    startPortForwardInternal(s, rule)
                } else {
                    forwardStatuses[rule.id] = PortForwardStatus(rule.id, PortForwardState.STOPPED)
                }
            }
            if (config.portForwards.isNotEmpty()) {
                onForwardStatusesChanged(forwardStatuses.toMap())
            }

            readerThread = Thread({
                val buf = ByteArray(8192)
                try {
                    while (connected.get() && !ch.isClosed) {
                        val read = inStream.read(buf)
                        if (read == -1) break
                        if (read > 0) callbacks.onOutput(buf, read)
                    }
                    if (connected.getAndSet(false)) {
                        callbacks.onDisconnected("Session closed by remote host")
                    }
                } catch (e: Exception) {
                    if (connected.getAndSet(false)) {
                        callbacks.onDisconnected(e.message ?: "Connection dropped")
                    }
                }
            }, "ssh-reader-$tabId").apply {
                isDaemon = true
                start()
            }
        } catch (t: Throwable) {
            connected.set(false)
            disconnect()
            callbacks.onError(ProtocolErrorMapper.map(t))
        }
    }

    override fun sendInput(bytes: ByteArray) {
        val out = outputStream ?: return
        if (!connected.get()) return
        Thread {
            runCatching {
                synchronized(out) {
                    out.write(bytes)
                    out.flush()
                }
            }.onFailure {
                if (connected.getAndSet(false)) {
                    callbacks.onDisconnected("Write failed: ${it.message}")
                }
            }
        }.start()
    }

    override fun resize(cols: Int, rows: Int) {
        val ch = channel ?: return
        if (!connected.get() || ch.isClosed) return
        Thread {
            runCatching {
                ch.setPtySize(cols.coerceAtLeast(20), rows.coerceAtLeast(8), 0, 0)
            }
        }.start()
    }

    fun applyPortForward(rule: PortForwardRule) {
        val s = session ?: return
        if (!connected.get() || !s.isConnected) return
        Thread {
            if (rule.enabled) {
                stopPortForwardInternal(s, rule.id)
                startPortForwardInternal(s, rule)
            } else {
                stopPortForwardInternal(s, rule.id)
                forwardStatuses[rule.id] = PortForwardStatus(rule.id, PortForwardState.STOPPED)
            }
            onForwardStatusesChanged(forwardStatuses.toMap())
        }.start()
    }

    fun removePortForward(ruleId: String) {
        val s = session
        Thread {
            stopPortForwardInternal(s, ruleId)
            forwardStatuses.remove(ruleId)
            onForwardStatusesChanged(forwardStatuses.toMap())
        }.start()
    }

    private fun startPortForwardInternal(s: Session, rule: PortForwardRule) {
        val bind = rule.bindHost.ifBlank { "127.0.0.1" }
        try {
            when (rule.type) {
                PortForwardType.LOCAL -> {
                    s.setPortForwardingL(bind, rule.localPort, rule.targetHost.ifBlank { "127.0.0.1" }, rule.targetPort)
                }
                PortForwardType.REMOTE -> {
                    s.setPortForwardingR(bind, rule.localPort, rule.targetHost.ifBlank { "127.0.0.1" }, rule.targetPort)
                }
                PortForwardType.DYNAMIC -> {
                    val server = Socks5ProxyServer(s, bind, rule.localPort)
                    server.start()
                    activeSocksServers[rule.id] = server
                }
            }
            activeRules[rule.id] = rule
            forwardStatuses[rule.id] = PortForwardStatus(rule.id, PortForwardState.ACTIVE)
        } catch (t: Throwable) {
            forwardStatuses[rule.id] = PortForwardStatus(
                rule.id,
                PortForwardState.ERROR,
                t.message ?: "Failed"
            )
        }
    }

    private fun stopPortForwardInternal(s: Session?, ruleId: String) {
        activeSocksServers.remove(ruleId)?.stop()
        val old = activeRules.remove(ruleId) ?: return
        if (s != null && s.isConnected) {
            runCatching {
                when (old.type) {
                    PortForwardType.LOCAL -> s.delPortForwardingL(old.bindHost.ifBlank { "127.0.0.1" }, old.localPort)
                    PortForwardType.REMOTE -> s.delPortForwardingR(old.bindHost.ifBlank { "127.0.0.1" }, old.localPort)
                    PortForwardType.DYNAMIC -> Unit
                }
            }
        }
    }

    override fun disconnect() {
        connected.set(false)
        activeSocksServers.values.forEach { runCatching { it.stop() } }
        activeSocksServers.clear()
        val s = session
        activeRules.keys.toList().forEach { id -> stopPortForwardInternal(s, id) }
        activeRules.clear()
        forwardStatuses.clear()
        onForwardStatusesChanged(emptyMap())
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { channel?.disconnect() }
        runCatching { session?.disconnect() }
        channel = null
        session = null
        inputStream = null
        outputStream = null
        readerThread?.interrupt()
        readerThread = null
    }

    override fun isConnected(): Boolean = connected.get() && (session?.isConnected == true)
}
