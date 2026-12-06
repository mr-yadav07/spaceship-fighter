package app.espcontrol.transport

import android.content.Context
import app.espcontrol.core.RouteKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/** TLS MQTT app connection. Owner Key authenticates the app; devices are discovered by MAC-based topics. */
class MqttTransport(private val context: Context) : Transport {
    override val kind = RouteKind.MQTT
    private val prefs = context.getSharedPreferences("transport_config", Context.MODE_PRIVATE)
    private val incomingFlow = MutableSharedFlow<Rx>(extraBufferCapacity = 64)
    override val incoming: SharedFlow<Rx> = incomingFlow.asSharedFlow()
    private val connectedFlow = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = connectedFlow.asStateFlow()
    private var client: MqttAsyncClient? = null
    @Volatile private var enabled = false
    @Volatile private var retryNeeded = false

    override fun start(scope: CoroutineScope) {
        enabled = true
        reconnect()
        scope.launch {
            while (isActive) {
                delay(8000)
                if (enabled && retryNeeded) reconnect()
            }
        }
    }

    override fun stop() {
        enabled = false
        connectedFlow.value = false
        runCatching { client?.disconnect() }
        runCatching { client?.close() }
        client = null
    }

    @Synchronized fun reconnect() {
        enabled = true
        connectedFlow.value = false
        runCatching { client?.disconnect() }
        runCatching { client?.close() }
        client = null
        retryNeeded = false
        val host = prefs.getString("cloud_host", "").orEmpty().trim()
        val port = prefs.getString("cloud_port", "8883")?.toIntOrNull() ?: 8883
        val ownerKey = prefs.getString("cloud_owner_key", "").orEmpty()
        if (host.isBlank() || ownerKey.isBlank() || port !in 1..65535) return
        try {
            val uri = "ssl://$host:$port"
            val androidId = android.provider.Settings.Secure.getString(
                context.contentResolver, android.provider.Settings.Secure.ANDROID_ID
            ).orEmpty()
            val clientId = ("app-" + androidId).replace(Regex("[^A-Za-z0-9_-]"), "-").take(60)
            val mqtt = MqttAsyncClient(uri, clientId, MemoryPersistence())
            client = mqtt
            val options = MqttConnectOptions().apply {
                // One Owner Key is the only user-facing credential for app and ESP32.
                userName = ownerKey
                setPassword(ownerKey.toCharArray())
                isCleanSession = true
                isAutomaticReconnect = true
                connectionTimeout = 10
                keepAliveInterval = 30
                // Paho's default SSL socket factory uses Android's system trust store
                // and performs normal certificate-chain and hostname verification.
            }
            mqtt.setCallback(object : MqttCallbackExtended {
                override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                    connectedFlow.value = true
                    retryNeeded = false
                    mqtt.subscribe("espcontrol/v2/+/up", 1)
                }
                override fun connectionLost(cause: Throwable?) {
                    connectedFlow.value = false
                    retryNeeded = true
                }
                override fun messageArrived(topic: String?, message: MqttMessage?) {
                    val parts = topic?.split('/') ?: return
                    if (parts.size != 4 || parts[0] != "espcontrol" || parts[1] != "v2" || parts[3] != "up") return
                    val deviceId = parts[2].lowercase()
                    if (!deviceId.matches(Regex("[0-9a-f]{12}"))) return
                    val bytes = message?.payload ?: return
                    incomingFlow.tryEmit(Rx(kind, bytes.copyOf(), deviceId))
                }
                override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            })
            mqtt.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    connectedFlow.value = true
                    mqtt.subscribe("espcontrol/v2/+/up", 1)
                }
                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    connectedFlow.value = false
                    retryNeeded = true
                }
            })
        } catch (_: Exception) {
            connectedFlow.value = false
            retryNeeded = true
        }
    }

    fun send(deviceId: String, bytes: ByteArray): Boolean {
        val mqtt = client ?: return false
        if (!mqtt.isConnected || !deviceId.matches(Regex("[0-9a-fA-F]{12}"))) return false
        return try {
            mqtt.publish("espcontrol/v2/${deviceId.lowercase()}/down", MqttMessage(bytes).apply {
                qos = 1
                isRetained = false
            })
            true
        } catch (_: Exception) { false }
    }
}
