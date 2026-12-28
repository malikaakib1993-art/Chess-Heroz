package com.chessheroz.offline

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Small MQTT 3.1.1 client over TLS. The servers are free public ones that need no account; they only
 * pass messages on and are meant for tests and small projects, so a big release needs its own server.
 * [onMessage] and [onChange] are called from the network thread.
 */
internal class OnlineLink(
    private var fixed: Int?, private val onMessage: (String, ByteArray) -> Unit, private val onChange: () -> Unit,
    private val servers: List<Pair<String, Int>> = SERVERS, private val dial: (String, Int) -> Socket = ::secure
) : Wire {
    companion object {
        /** The order is part of the room codes (A, B, C), so it must stay. */
        val SERVERS = listOf("broker.emqx.io" to 8883, "broker.hivemq.com" to 8883, "test.mosquitto.org" to 8886)
        private const val TIMEOUT = 8_000
        private const val LIMIT = 64 * 1024

        fun secure(host: String, port: Int): Socket {
            val plain = Socket()
            try {
                plain.connect(InetSocketAddress(host, port), TIMEOUT)
                plain.soTimeout = TIMEOUT
                val socket = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, host, port, true) as SSLSocket
                socket.startHandshake()
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, socket.session)) throw IOException("Wrong certificate for $host")
                return socket
            } catch (e: IOException) { plain.close(); throw e }
        }
    }

    private val topics = LinkedHashSet<String>()
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "online-write").apply { isDaemon = true } }
    @Volatile private var socket: Socket? = null
    @Volatile private var closed = false
    @Volatile override var connected = false
        private set
    @Volatile override var server = fixed ?: 0
        private set

    /** Why the last attempt failed, or empty while the connection is fine. */
    @Volatile var trouble = ""
        private set

    init { Thread(::run, "online-read").apply { isDaemon = true }.start() }

    private fun run() {
        var attempt = 0
        while (!closed) {
            server = fixed ?: attempt % servers.size
            try { session(servers[server]) { attempt = 0; trouble = "" } } catch (e: IOException) { trouble = "${servers[server].first}: $e" } catch (e: RuntimeException) { trouble = "${servers[server].first}: $e" }
            connected = false
            if (!closed) onChange()
            try { socket?.close() } catch (_: IOException) { }
            socket = null
            attempt++
            if (!closed) try { Thread.sleep(minOf(500L * attempt, 5_000L)) } catch (_: InterruptedException) { return }
        }
    }

    private fun session(address: Pair<String, Int>, online: () -> Unit) {
        val line = dial(address.first, address.second)
        socket = line
        if (closed) return
        val input = DataInputStream(line.getInputStream().buffered())
        val name = "og" + (1..16).map { "0123456789abcdef".random() }.joinToString("")
        // Protocol 4, clean session, 40 seconds keep-alive.
        write(0x10, text("MQTT") + byteArrayOf(4, 2, 0, 40) + text(name))
        val (type, reply) = packet(input)
        if (type != 0x20 || reply.size != 2 || reply[1].toInt() != 0) throw IOException("Refused")
        synchronized(topics) { topics.toList() }.forEach { ask(it) }
        // Once a room exists, a reconnect has to go to the same server.
        fixed = server
        online()
        connected = true
        onChange()
        line.soTimeout = 12_000
        var quiet = 0
        while (!closed) {
            val (kind, body) = try { packet(input) } catch (e: SocketTimeoutException) {
                if (++quiet > 2) throw e
                write(0xC0, ByteArray(0))
                continue
            }
            quiet = 0
            if (kind and 0xF0 == 0x30 && body.size >= 2) {
                val length = (body[0].toInt() and 255 shl 8) or (body[1].toInt() and 255)
                val skip = 2 + length + if (kind and 6 != 0) 2 else 0
                if (skip <= body.size) onMessage(String(body, 2, length), body.copyOfRange(skip, body.size))
            }
        }
    }

    /** Reads one packet; a timeout can only happen before its first byte, never in the middle. */
    private fun packet(input: DataInputStream): Pair<Int, ByteArray> {
        val type = input.readUnsignedByte()
        try {
            var size = 0; var shift = 0
            do {
                val part = input.readUnsignedByte()
                size = size or (part and 127 shl shift); shift += 7
            } while (part and 128 != 0 && shift < 28)
            if (size > LIMIT) throw IOException("Too long")
            return type to ByteArray(size).also { input.readFully(it) }
        } catch (_: SocketTimeoutException) { throw IOException("Broken packet") }
    }

    private fun text(value: String) = value.toByteArray().let { byteArrayOf((it.size shr 8).toByte(), it.size.toByte()) + it }

    private fun write(type: Int, body: ByteArray) {
        val out = ByteArrayOutputStream(body.size + 5)
        out.write(type)
        var size = body.size
        do { val part = size and 127; size = size shr 7; out.write(if (size > 0) part or 128 else part) } while (size > 0)
        out.write(body)
        val stream = socket?.getOutputStream() ?: return
        synchronized(this) { stream.write(out.toByteArray()); stream.flush() }
    }

    private fun ask(topic: String) = write(0x82, byteArrayOf(0, 1) + text(topic) + byteArrayOf(0))

    private fun later(work: () -> Unit) {
        try {
            writer.execute { try { work() } catch (_: IOException) { try { socket?.close() } catch (_: IOException) { } } }
        } catch (_: RejectedExecutionException) { }
    }

    override fun subscribe(topic: String) {
        if (synchronized(topics) { topics.add(topic) } && connected) later { ask(topic) }
    }

    override fun send(topic: String, data: ByteArray) { if (connected) later { write(0x30, text(topic) + data) } }

    override fun close() {
        closed = true
        connected = false
        // The last message (a resignation for example) still goes out.
        later { write(0xE0, ByteArray(0)); socket?.close() }
        writer.shutdown()
    }
}
