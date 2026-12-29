package com.yangyx.AnchorTerm.protocol

import com.yangyx.AnchorTerm.model.SessionConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.telnet.EchoOptionHandler
import org.apache.commons.net.telnet.SuppressGAOptionHandler
import org.apache.commons.net.telnet.TelnetClient
import org.apache.commons.net.telnet.TerminalTypeOptionHandler
import org.apache.commons.net.telnet.WindowSizeOptionHandler
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

class TelnetTerminalConnection(
    private val tabId: String,
    private val config: SessionConfig,
    private val callbacks: TerminalCallbacks
) : TerminalConnection {

    @Volatile
    private var client: TelnetClient? = null
    @Volatile
    private var outputStream: OutputStream? = null
    @Volatile
    private var inputStream: InputStream? = null
    private val connected = AtomicBoolean(false)
    private var readerThread: Thread? = null

    override suspend fun connect(cols: Int, rows: Int) = withContext(Dispatchers.IO) {
        try {
            val telnet = TelnetClient("VT100").apply {
                connectTimeout = config.timeoutSec.coerceIn(5, 120) * 1000
                addOptionHandler(TerminalTypeOptionHandler("xterm-256color", false, false, true, false))
                addOptionHandler(EchoOptionHandler(true, false, true, false))
                addOptionHandler(SuppressGAOptionHandler(true, true, true, true))
                addOptionHandler(WindowSizeOptionHandler(cols.coerceAtLeast(20), rows.coerceAtLeast(8), true, true, false, false))
            }
            telnet.connect(config.host, config.port)
            client = telnet
            inputStream = telnet.inputStream
            outputStream = telnet.outputStream
            connected.set(true)
            callbacks.onConnected()

            val inStream = telnet.inputStream
            readerThread = Thread({
                val buf = ByteArray(4096)
                try {
                    while (connected.get() && telnet.isConnected) {
                        val read = inStream.read(buf)
                        if (read == -1) break
                        if (read > 0) callbacks.onOutput(buf, read)
                    }
                    if (connected.getAndSet(false)) {
                        callbacks.onDisconnected("Telnet session closed by remote host")
                    }
                } catch (e: Exception) {
                    if (connected.getAndSet(false)) {
                        callbacks.onDisconnected(e.message ?: "Telnet connection dropped")
                    }
                }
            }, "telnet-reader-$tabId").apply {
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
        val telnet = client ?: return
        if (!connected.get()) return
        // Send RFC 1073 NAWS subnegotiation bytes: IAC SB NAWS W1 W2 H1 H2 IAC SE
        val w = cols.coerceIn(20, 500)
        val h = rows.coerceIn(8, 200)
        val naws = byteArrayOf(
            255.toByte(), 250.toByte(), 31.toByte(),
            (w shr 8).toByte(), (w and 0xFF).toByte(),
            (h shr 8).toByte(), (h and 0xFF).toByte(),
            255.toByte(), 240.toByte()
        )
        runCatching {
            telnet.outputStream?.let { out ->
                Thread {
                    runCatching {
                        synchronized(out) {
                            out.write(naws)
                            out.flush()
                        }
                    }
                }.start()
            }
        }
    }

    override fun disconnect() {
        connected.set(false)
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { client?.disconnect() }
        client = null
        inputStream = null
        outputStream = null
        readerThread?.interrupt()
        readerThread = null
    }

    override fun isConnected(): Boolean = connected.get() && (client?.isConnected == true)
}
