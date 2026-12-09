package app.espcontrol.transport

import android.content.Context
import app.espcontrol.core.RouteKind
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Small MQTT 3.1.1 broker for the phone hotspot. It deliberately exposes only the
 * configured device's up/down topics and authenticates every ESP32 connection.
 */
class LocalMqttBroker private constructor(private val context: Context) {
    companion object {
        @Volatile private var singleton: LocalMqttBroker? = null
        fun get(context: Context): LocalMqttBroker = singleton ?: synchronized(this) {
            singleton ?: LocalMqttBroker(context.applicationContext).also { singleton = it }
        }
    }

    private val prefs = context.getSharedPreferences("transport_config", Context.MODE_PRIVATE)
    private val running = AtomicBoolean(false)
    private val runningFlow = MutableStateFlow(false)
    val isRunning = runningFlow.asStateFlow()
    private val workers = Executors.newCachedThreadPool()
    private val clients = ConcurrentHashMap<String, Client>()
    private val rxFlow = MutableSharedFlow<Rx>(extraBufferCapacity = 128)
    val incoming = rxFlow.asSharedFlow()
    private val connectedFlow = MutableStateFlow<Set<String>>(emptySet())
    private val packetIds = java.util.concurrent.atomic.AtomicInteger(1)
    val connected = connectedFlow.asStateFlow()
    @Volatile private var server: ServerSocket? = null

    private data class Client(val id: String, val socket: Socket, val out: DataOutputStream, val writeLock: Any = Any())

    fun start() {
        if (!running.compareAndSet(false, true)) return
        workers.execute {
            try {
                ServerSocket(1883, 16, java.net.InetAddress.getByName("0.0.0.0")).use { listener ->
                    server = listener
                    runningFlow.value = true
                    while (running.get()) {
                        val socket = listener.accept()
                        socket.tcpNoDelay = true
                        workers.execute { serve(socket) }
                    }
                }
            } catch (_: Exception) {
                // The service can be restarted; port conflicts are surfaced through connected state.
            } finally {
                server = null
                running.set(false)
                runningFlow.value = false
                clients.values.toList().forEach { runCatching { it.socket.close() } }
                clients.clear()
                connectedFlow.value = emptySet()
            }
        }
    }

    fun stop() {
        running.set(false)
        runningFlow.value = false
        runCatching { server?.close() }
        clients.values.toList().forEach { runCatching { it.socket.close() } }
        clients.clear()
        connectedFlow.value = emptySet()
    }

    fun disconnect(deviceId: String) {
        clients[deviceId.lowercase()]?.let { runCatching { it.socket.close() } }
    }

    /** Drop existing sessions after the app Owner Key changes. */
    fun resetConnections() {
        clients.values.toList().forEach { runCatching { it.socket.close() } }
        clients.clear()
        connectedFlow.value = emptySet()
    }

    fun send(deviceId: String, payload: ByteArray): Boolean {
        val client = clients[deviceId.lowercase()] ?: return false
        return runCatching {
            val topic = "espcontrol/v2/${client.id.lowercase()}/down".toByteArray(Charsets.UTF_8)
            val body = ByteArrayOutputStreamCompat()
            body.writeShort(topic.size); body.write(topic)
            val packetId = packetIds.getAndUpdate { if (it >= 65535) 1 else it + 1 }
            body.writeShort(packetId); body.write(payload)
            synchronized(client.writeLock) { writePacket(client.out, 0x32, body.toByteArray()) }
            true
        }.getOrDefault(false)
    }

    private fun serve(socket: Socket) {
        var registered: Client? = null
        try {
            socket.soTimeout = 90000
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            while (running.get() && !socket.isClosed) {
                val header = input.readUnsignedByte()
                var remaining = 0
                var multiplier = 1
                while (true) {
                    val digit = input.readUnsignedByte()
                    remaining += (digit and 127) * multiplier
                    if ((digit and 128) == 0) break
                    multiplier *= 128
                    if (multiplier > 128 * 128 * 128) throw IllegalArgumentException("Invalid MQTT length")
                }
                if (remaining !in 0..8192) throw IllegalArgumentException("MQTT packet too large")
                val body = ByteArray(remaining); input.readFully(body)
                when (header ushr 4) {
                    1 -> {
                        val connect = parseConnect(body)
                        val expectedKey = prefs.getString("cloud_owner_key", "").orEmpty()
                        val deviceId = connect.clientId.removePrefix("esp-").lowercase()
                        val valid = expectedKey.isNotBlank() &&
                            connect.user == expectedKey && connect.password == expectedKey &&
                            connect.clientId.startsWith("esp-") &&
                            deviceId.matches(Regex("[0-9a-f]{12}"))
                        if (!valid) {
                            writePacket(output, 0x20, byteArrayOf(0, 5)); return
                        }
                        registered = Client(deviceId, socket, output)
                        clients.put(deviceId, registered!!)?.let { old ->
                            if (old.socket !== socket) runCatching { old.socket.close() }
                        }
                        connectedFlow.value = clients.keys.toSet()
                        writePacket(output, 0x20, byteArrayOf(0, 0))
                    }
                    8 -> {
                        val c = registered ?: throw IllegalStateException("CONNECT required")
                        val id = ((body[0].toInt() and 255) shl 8) or (body[1].toInt() and 255)
                        var p = 2
                        val grants = ArrayList<Byte>()
                        while (p < body.size) {
                            val n = u16(body, p); p += 2
                            val topic = String(body, p, n, Charsets.UTF_8); p += n
                            val qos = body[p++].toInt() and 255
                            val wanted = "espcontrol/v2/${c.id.lowercase()}/down"
                            grants.add(if (topic == wanted && qos <= 1) 1.toByte() else 0x80.toByte())
                        }
                        val ack = byteArrayOf((id shr 8).toByte(), id.toByte()) + grants.toByteArray()
                        writePacket(output, 0x90, ack)
                    }
                    3 -> {
                        val c = registered ?: throw IllegalStateException("CONNECT required")
                        val n = u16(body, 0)
                        val topic = String(body, 2, n, Charsets.UTF_8)
                        var p = 2 + n
                        val qos = (header shr 1) and 3
                        var packetId = 0
                        if (qos > 0) { packetId = u16(body, p); p += 2 }
                        val expected = "espcontrol/v2/${c.id.lowercase()}/up"
                        if (topic == expected && p <= body.size) {
                            rxFlow.tryEmit(Rx(RouteKind.MQTT, body.copyOfRange(p, body.size), "localmqtt:${c.id.lowercase()}"))
                        }
                        if (qos == 1) writePacket(output, 0x40, byteArrayOf((packetId shr 8).toByte(), packetId.toByte()))
                    }
                    12 -> writePacket(output, 0xD0, byteArrayOf())
                    14 -> return
                    4, 5, 6 -> Unit
                    else -> throw IllegalArgumentException("Unsupported MQTT packet")
                }
            }
        } catch (_: Exception) {
        } finally {
            registered?.let { c ->
                clients.remove(c.id.lowercase(), c)
                connectedFlow.value = clients.keys.toSet()
            }
            runCatching { socket.close() }
        }
    }

    private data class Connect(val clientId: String, val user: String, val password: String)
    private fun parseConnect(b: ByteArray): Connect {
        var p = 0
        fun string(): String {
            val n = u16(b, p); p += 2
            if (n < 0 || p + n > b.size) throw IllegalArgumentException("Malformed CONNECT")
            return String(b, p, n, Charsets.UTF_8).also { p += n }
        }
        val protocol = string()
        if (protocol != "MQTT" || (b[p++].toInt() and 255) != 4) throw IllegalArgumentException("MQTT 3.1.1 required")
        val flags = b[p++].toInt() and 255
        p += 2 // keepalive
        val clientId = string()
        if ((flags and 0x80) == 0 || (flags and 0x40) == 0) throw IllegalArgumentException("Credentials required")
        if ((flags and 0x04) != 0) throw IllegalArgumentException("Will not supported")
        val user = string()
        val password = string()
        return Connect(clientId, user, password)
    }

    private fun u16(b: ByteArray, p: Int): Int =
        ((b[p].toInt() and 255) shl 8) or (b[p + 1].toInt() and 255)

    private fun writePacket(out: DataOutputStream, header: Int, body: ByteArray) {
        synchronized(out) {
            out.writeByte(header)
            var n = body.size
            do {
                var digit = n % 128
                n /= 128
                if (n > 0) digit = digit or 128
                out.writeByte(digit)
            } while (n > 0)
            out.write(body)
            out.flush()
        }
    }

    private class ByteArrayOutputStreamCompat {
        private val stream = java.io.ByteArrayOutputStream()
        fun writeShort(v: Int) { stream.write((v shr 8) and 255); stream.write(v and 255) }
        fun write(b: ByteArray) { stream.write(b) }
        fun toByteArray() = stream.toByteArray()
    }
}
