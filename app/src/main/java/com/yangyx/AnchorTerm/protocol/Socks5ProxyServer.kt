package com.yangyx.AnchorTerm.protocol

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Minimal RFC 1928 SOCKS5 dynamic port forwarder (`ssh -D`) backed by JSch `direct-tcpip` channels.
 * Supports NO_AUTH (0x00) and CONNECT (0x01) for IPv4, domain names, and IPv6.
 */
class Socks5ProxyServer(
    private val session: Session,
    private val bindHost: String,
    private val localPort: Int
) {
    private val running = AtomicBoolean(false)
    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val activeClients = ConcurrentHashMap.newKeySet<Socket>()

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val bindAddr = InetAddress.getByName(bindHost.ifBlank { "127.0.0.1" })
        val server = ServerSocket(localPort, 32, bindAddr)
        serverSocket = server
        acceptThread = Thread({
            while (running.get() && !server.isClosed && session.isConnected) {
                val client = try {
                    server.accept()
                } catch (_: Throwable) {
                    break
                }
                activeClients.add(client)
                Thread({
                    try {
                        handleClient(client)
                    } catch (_: Throwable) {
                    } finally {
                        activeClients.remove(client)
                        runCatching { client.close() }
                    }
                }, "socks5-client-$localPort").apply {
                    isDaemon = true
                    start()
                }
            }
            stop()
        }, "socks5-accept-$localPort").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeClients.forEach { runCatching { it.close() } }
        activeClients.clear()
        acceptThread?.interrupt()
        acceptThread = null
    }

    private fun handleClient(client: Socket) {
        client.soTimeout = 30_000
        client.tcpNoDelay = true
        val input = DataInputStream(client.getInputStream())
        val output = client.getOutputStream()

        // 1. Greeting: VER(1) | NMETHODS(1) | METHODS(N)
        val ver = input.readUnsignedByte()
        if (ver != 0x05) return
        val nMethods = input.readUnsignedByte()
        val methods = ByteArray(nMethods)
        input.readFully(methods)
        if (!methods.contains(0x00.toByte())) {
            output.write(byteArrayOf(0x05, 0xFF.toByte()))
            output.flush()
            return
        }
        output.write(byteArrayOf(0x05, 0x00))
        output.flush()

        // 2. Request: VER(1) | CMD(1) | RSV(1) | ATYP(1) | DST.ADDR | DST.PORT(2)
        val reqVer = input.readUnsignedByte()
        val cmd = input.readUnsignedByte()
        input.readUnsignedByte() // RSV
        val atyp = input.readUnsignedByte()
        if (reqVer != 0x05 || cmd != 0x01) {
            sendReply(output, 0x07) // Command not supported
            return
        }

        val destHost = when (atyp) {
            0x01 -> { // IPv4
                val addr = ByteArray(4)
                input.readFully(addr)
                InetAddress.getByAddress(addr).hostAddress ?: return
            }
            0x03 -> { // Domain
                val len = input.readUnsignedByte()
                val domain = ByteArray(len)
                input.readFully(domain)
                String(domain, Charsets.US_ASCII)
            }
            0x04 -> { // IPv6
                val addr = ByteArray(16)
                input.readFully(addr)
                InetAddress.getByAddress(addr).hostAddress ?: return
            }
            else -> {
                sendReply(output, 0x08) // Address type not supported
                return
            }
        }
        val destPort = input.readUnsignedShort()

        // 3. Open SSH direct-tcpip channel
        val channel = try {
            (session.openChannel("direct-tcpip") as ChannelDirectTCPIP).apply {
                setHost(destHost)
                setPort(destPort)
                setOrgIPAddress(client.inetAddress?.hostAddress ?: "127.0.0.1")
                setOrgPort(client.port)
                connect(15_000)
            }
        } catch (_: Throwable) {
            sendReply(output, 0x05) // Connection refused
            return
        }

        sendReply(output, 0x00) // Succeeded
        client.soTimeout = 0

        val chIn = channel.inputStream
        val chOut = channel.outputStream
        val upstream = Thread({
            pipe(client.getInputStream(), chOut)
            runCatching { chOut.close() }
        }, "socks5-up-$localPort").apply {
            isDaemon = true
            start()
        }
        try {
            pipe(chIn, output)
        } finally {
            runCatching { channel.disconnect() }
            upstream.interrupt()
        }
    }

    private fun pipe(src: InputStream, dst: OutputStream) {
        val buf = ByteArray(8192)
        try {
            while (running.get()) {
                val n = src.read(buf)
                if (n <= 0) break
                dst.write(buf, 0, n)
                dst.flush()
            }
        } catch (_: Throwable) {
        }
    }

    private fun sendReply(output: OutputStream, status: Int) {
        runCatching {
            output.write(byteArrayOf(0x05, status.toByte(), 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()
        }
    }
}
