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
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** TLS MQTT route. Topics are espcontrol/v2/{deviceId}/{up|down}. */
class MqttTransport(private val context: Context) : Transport {
    override val kind = RouteKind.MQTT
    private val prefs = context.getSharedPreferences("transport_config", Context.MODE_PRIVATE)
    private val incomingFlow = MutableSharedFlow<Rx>(extraBufferCapacity = 64)
    override val incoming: SharedFlow<Rx> = incomingFlow.asSharedFlow()
    private val connectedFlow = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = connectedFlow.asStateFlow()
    private var client: MqttAsyncClient? = null
    @Volatile private var deviceId = ""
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
        val user = prefs.getString("cloud_user_id", "").orEmpty().trim()
        val password = prefs.getString("cloud_owner_key", "").orEmpty()
        deviceId = prefs.getString("cloud_device_id", "").orEmpty().trim()
        val pem = prefs.getString("cloud_ca_certificate", "").orEmpty()
        if (host.isBlank() || user.isBlank() || password.isBlank() || deviceId.isBlank() ||
            !pem.contains("BEGIN CERTIFICATE") || port !in 1..65535) return
        try {
            val uri = "ssl://$host:$port"
            val clientId = ("app-" + user + "-" + android.os.Build.MODEL).replace(Regex("[^A-Za-z0-9_-]"), "-").take(60)
            val mqtt = MqttAsyncClient(uri, clientId, MemoryPersistence())
            client = mqtt
            val options = MqttConnectOptions().apply {
                userName = user
                setPassword(password.toCharArray())
                isCleanSession = true
                isAutomaticReconnect = true
                connectionTimeout = 10
                keepAliveInterval = 30
                socketFactory = sslSocketFactory(pem)
            }
            mqtt.setCallback(object : MqttCallbackExtended {
                override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                    connectedFlow.value = true
                    retryNeeded = false
                    mqtt.subscribe(topic("up"), 1)
                }
                override fun connectionLost(cause: Throwable?) { connectedFlow.value = false; retryNeeded = true }
                override fun messageArrived(topic: String?, message: MqttMessage?) {
                    val bytes = message?.payload ?: return
                    incomingFlow.tryEmit(Rx(kind, bytes.copyOf(), deviceId))
                }
                override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            })
            mqtt.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    connectedFlow.value = true
                    mqtt.subscribe(topic("up"), 1)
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

    fun send(bytes: ByteArray): Boolean {
        val mqtt = client ?: return false
        if (!mqtt.isConnected) return false
        return try {
            mqtt.publish(topic("down"), MqttMessage(bytes).apply { qos = 1; isRetained = false })
            true
        } catch (_: Exception) { false }
    }

    private fun topic(direction: String) = "espcontrol/v2/$deviceId/$direction"

    private fun sslSocketFactory(pem: String): javax.net.ssl.SSLSocketFactory {
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(pem.toByteArray(Charsets.UTF_8)))
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("vps-root", cert)
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(store)
        return SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }.socketFactory
    }
}
