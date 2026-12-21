package org.simpmusic.listentogether

import com.maxrave.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "ListenTogetherHostServer"
private const val WS_MAGIC_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

/**
 * Real RFC-6455 binary WebSocket server backing [ListenTogetherRoomEngine] over TCP loopback/LAN.
 * Compatible directly with [ListenTogetherClient] (OkHttp WebSocket + compressed Protobuf frames).
 */
actual class ListenTogetherHostServer actual constructor(
    private val initialPort: Int,
    private val serverVersion: String,
) {
    private val codec = MessageCodec(compressionEnabled = true)
    private val engine = ListenTogetherRoomEngine(serverVersion = serverVersion, nowMs = { System.currentTimeMillis() })
    private val nextConnSeq = AtomicLong(0L)
    private val activeSockets = java.util.Collections.synchronizedSet(HashSet<Socket>())

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var scope: CoroutineScope? = null

    @Volatile
    private var boundPort: Int = initialPort

    actual val port: Int
        get() = boundPort

    actual val wsUrl: String
        get() = "ws://127.0.0.1:$boundPort/ws"

    actual fun start() {
        if (serverSocket != null) return
        val ss = ServerSocket(initialPort, 32, InetAddress.getByName("127.0.0.1"))
        this.boundPort = ss.localPort
        this.serverSocket = ss
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        this.scope = s
        s.launch {
            while (!ss.isClosed) {
                val socket =
                    try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                s.launch { handleSocket(socket) }
            }
        }
        Logger.i(TAG, "Started authoritative Listen Together WebSocket server at $wsUrl")
    }

    actual fun stop() {
        synchronized(activeSockets) {
            activeSockets.toList().forEach { sock -> runCatching { sock.close() } }
            activeSockets.clear()
        }
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope?.cancel()
        scope = null
    }

    /** Closes open client TCP sockets while keeping server rooms/sessions intact to test RECONNECT. */
    fun dropClientConnectionsForTest() {
        synchronized(activeSockets) {
            activeSockets.toList().forEach { sock -> runCatching { sock.close() } }
        }
    }

    private suspend fun handleSocket(socket: Socket) {
        activeSockets.add(socket)
        val connId = "conn_${nextConnSeq.incrementAndGet()}"
        var connection: RoomClientConnection? = null
        try {
            socket.tcpNoDelay = true
            val rawIn = BufferedInputStream(socket.getInputStream(), 16 * 1024)
            val out = socket.getOutputStream()
            val secKey = performHandshake(rawIn, out) ?: return

            val writeLock = Mutex()
            val handle =
                object : RoomClientConnection {
                    override val connectionId: String = connId

                    override suspend fun send(
                        msgType: String,
                        payload: Any?,
                    ) {
                        val encoded = codec.encode(msgType, payload)
                        writeLock.withLock {
                            runCatching {
                                writeFrame(out, opcode = 0x2, data = encoded)
                            }
                        }
                    }
                }
            connection = handle

            val dataIn = DataInputStream(rawIn)
            while (!socket.isClosed) {
                val frame = readFrame(dataIn) ?: break
                when (frame.first) {
                    0x2 -> {
                        val (type, payloadBytes) =
                            runCatching { codec.decode(frame.second) }.getOrNull() ?: continue
                        val payload = codec.decodePayload(type, payloadBytes)
                        engine.handleMessage(handle, type, payload)
                    }
                    0x8 -> {
                        writeLock.withLock { runCatching { writeFrame(out, opcode = 0x8, data = ByteArray(0)) } }
                        break
                    }
                    0x9 -> {
                        writeLock.withLock { runCatching { writeFrame(out, opcode = 0xA, data = frame.second) } }
                    }
                }
            }
        } catch (_: Exception) {
            // Normal socket close / drop
        } finally {
            activeSockets.remove(socket)
            connection?.let { engine.onDisconnected(it) }
            runCatching { socket.close() }
        }
    }

    private fun performHandshake(
        input: InputStream,
        output: OutputStream,
    ): String? {
        val headers = LinkedHashMap<String, String>()
        val requestLine = readAsciiLine(input) ?: return null
        if (!requestLine.startsWith("GET ")) return null
        while (true) {
            val line = readAsciiLine(input) ?: return null
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }
        val key = headers["sec-websocket-key"] ?: return null
        val acceptHash =
            MessageDigest.getInstance("SHA-1")
                .digest((key + WS_MAGIC_GUID).toByteArray(Charsets.ISO_8859_1))
        val accept = Base64.getEncoder().encodeToString(acceptHash)
        val response =
            "HTTP/1.1 101 Switching Protocols\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: $accept\r\n\r\n"
        output.write(response.toByteArray(Charsets.ISO_8859_1))
        output.flush()
        return accept
    }

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') sb.setLength(sb.length - 1)
                return sb.toString()
            }
            sb.append(b.toChar())
        }
    }

    private fun readFrame(dataIn: DataInputStream): Pair<Int, ByteArray>? {
        val b0: Int
        val b1: Int
        try {
            b0 = dataIn.readUnsignedByte()
            b1 = dataIn.readUnsignedByte()
        } catch (_: EOFException) {
            return null
        }
        val opcode = b0 and 0x0F
        val masked = (b1 and 0x80) != 0
        var len = (b1 and 0x7F).toLong()
        if (len == 126L) {
            len = dataIn.readUnsignedShort().toLong()
        } else if (len == 127L) {
            len = dataIn.readLong()
        }
        if (len < 0L || len > 16L * 1024 * 1024) return null
        val maskKey = if (masked) ByteArray(4).also { dataIn.readFully(it) } else null
        val payload = ByteArray(len.toInt())
        dataIn.readFully(payload)
        if (maskKey != null) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
            }
        }
        return opcode to payload
    }

    private fun writeFrame(
        out: OutputStream,
        opcode: Int,
        data: ByteArray,
    ) {
        out.write(0x80 or (opcode and 0x0F))
        when {
            data.size < 126 -> out.write(data.size)
            data.size <= 65535 -> {
                out.write(126)
                out.write((data.size ushr 8) and 0xFF)
                out.write(data.size and 0xFF)
            }
            else -> {
                out.write(127)
                val len = data.size.toLong()
                for (shift in 56 downTo 0 step 8) {
                    out.write(((len ushr shift) and 0xFF).toInt())
                }
            }
        }
        out.write(data)
        out.flush()
    }
}
