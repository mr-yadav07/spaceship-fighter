package app.espcontrol.hub

import android.content.Context
import app.espcontrol.core.Capabilities
import app.espcontrol.core.DeviceInfo
import app.espcontrol.core.Hex
import app.espcontrol.core.LinkState
import app.espcontrol.core.RgbState
import app.espcontrol.core.WaterLevelState
import app.espcontrol.core.RouteKind
import app.espcontrol.data.DeviceStore
import app.espcontrol.data.PairedDevice
import app.espcontrol.protocol.ProtocolV2
import app.espcontrol.security.OwnerKeyStore
import app.espcontrol.transport.BleTransport
import app.espcontrol.transport.Rx
import app.espcontrol.transport.MqttTransport
import app.espcontrol.transport.LocalMqttBroker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Device hub routes unchanged Protocol v2 frames over BLE or TLS MQTT. */
class DeviceHub(ctx: Context, @Suppress("UNUSED_PARAMETER") keys: OwnerKeyStore, private val store: DeviceStore) {
    private val appCtx = ctx.applicationContext
    private val prefs = appCtx.getSharedPreferences("transport_config", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ble = BleTransport(appCtx)
    private val mqtt = MqttTransport(appCtx)
    private val localMqtt = LocalMqttBroker.get(appCtx)
    private val links = linkedMapOf<String, Link>()
    private val byAddress = hashMapOf<String,String>()
    // Cloud MQTT is one shared app-to-broker session; disconnecting one device
    // must not tear down every other device using that same session.
    private val mutedCloudDevices = mutableSetOf<String>()
    private val lock = Mutex()
    private val devicesFlow = MutableStateFlow<List<DeviceInfo>>(emptyList())
    val devices: StateFlow<List<DeviceInfo>> = devicesFlow.asStateFlow()
    val scanStatus: StateFlow<String> = ble.scanStatus
    val scanActive: StateFlow<Boolean> = ble.scanActive
    val localBrokerRunning: StateFlow<Boolean> = localMqtt.isRunning
    private val eventFlow = MutableSharedFlow<String>(extraBufferCapacity=16,onBufferOverflow=BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<String> = eventFlow.asSharedFlow()
    private var started=false
    private val savedPairs by lazy { store.load().associateBy { it.id.lowercase() } }

    private data class Link(
        val id:String, var address:String, var name:String, var state:LinkState=LinkState.OFFLINE,
        var paired:Boolean=false, var caps:Capabilities?=null, var waterLevel:WaterLevelState?=null, val rgb:HashMap<Int,RgbState> = hashMapOf(),
        val switches:HashMap<Int,Boolean> = hashMapOf(), var lastError:String?=null,
        val pending:HashMap<String,ByteArray> = hashMapOf(), var sendJob:Job? = null, var mqttRoute:Boolean=false, var localMqttRoute:Boolean=false
    )

    fun start() {
        if(started) return
        started=true
        scope.launch {
            launch { ble.incoming.collect { onRx(it) } }
            launch { mqtt.incoming.collect { onMqttRx(it, false) } }
            launch { localMqtt.incoming.collect { onMqttRx(it, true) } }
            launch { localMqtt.connected.collect { ids ->
                lock.withLock {
                    val onlineIds = ids.map { it.lowercase() }.toSet()
                    links.values.filter { it.localMqttRoute && it.id !in onlineIds }.forEach { l ->
                        l.state=LinkState.OFFLINE; l.caps=null; l.waterLevel=null; l.rgb.clear(); l.switches.clear()
                    }
                    ids.forEach { rawId ->
                        val id=rawId.lowercase()
                        if (!id.matches(Regex("[0-9a-f]{12}"))) return@forEach
                        val source="localmqtt:"+id
                        val l=links[id] ?: Link(id,source,"ESP32-${id.takeLast(4)}").also { links[id]=it }
                        l.address=source; l.localMqttRoute=true; l.mqttRoute=false
                        byAddress[source]=id
                        if (l.state != LinkState.ONLINE) {
                            l.state=LinkState.CONNECTING
                            send(l,ProtocolV2.CAPS_REQUEST); send(l,ProtocolV2.STATUS_REQUEST)
                        }
                    }
                    publish()
                }
            } }
            launch { mqtt.connected.collect { online ->
                if (!online) lock.withLock {
                    links.values.filter { it.mqttRoute }.forEach { l ->
                        l.state=LinkState.OFFLINE; l.caps=null; l.waterLevel=null; l.rgb.clear(); l.switches.clear()
                    }
                    publish()
                }
            } }
            launch { ble.adverts.collect { onAdvert(it) } }
            launch { ble.errors.collect { (address, message) ->
                lock.withLock {
                    links.values.firstOrNull { it.address.equals(address, ignoreCase = true) }?.let { link ->
                        if (link.state == LinkState.CONNECTING) {
                            link.state = LinkState.OFFLINE
                            link.lastError = message
                            publish()
                        }
                    }
                }
            } }
            launch { ble.ready.collect { ready ->
                lock.withLock {
                    links.values.forEach { l ->
                        if (l.mqttRoute || l.localMqttRoute) return@forEach
                        if(l.address in ready && l.state==LinkState.CONNECTING) {
                            l.state=LinkState.ONLINE
                            send(l,ProtocolV2.CAPS_REQUEST)
                            send(l,ProtocolV2.STATUS_REQUEST)
                        } else if(l.address !in ready && l.state==LinkState.ONLINE) { l.state=LinkState.OFFLINE; l.caps=null; l.waterLevel=null; l.rgb.clear(); l.switches.clear(); l.lastError=null }
                    }
                    publish()
                }
            } }
            ble.start(this)
            mqtt.start(this)
            // Start the phone-hotspot broker before local MQTT devices attempt discovery.
            localMqtt.start()
        }
    }

    private suspend fun onMqttRx(rx: Rx, local: Boolean) {
        val id=rx.source.lowercase()
        if (!id.matches(Regex("[0-9a-f]{12}"))) return
        if (!local && lock.withLock { id in mutedCloudDevices }) return
        val source=(if(local) "localmqtt:" else "mqtt:")+id
        lock.withLock {
            val l=links[id] ?: Link(id,source,"ESP32-${id.takeLast(4)}").also { links[id]=it }
            l.address=source
            l.localMqttRoute=local
            l.mqttRoute=!local
            byAddress[source]=id
            if(l.state==LinkState.OFFLINE) l.state=LinkState.CONNECTING
        }
        onRx(Rx(rx.route,rx.bytes,source))
    }

    private suspend fun onAdvert(a:BleTransport.Advert) = lock.withLock {
        val id=a.deviceId.lowercase()
        val l=links[id] ?: Link(id,a.address,a.name).also { links[id]=it }
        l.name=a.name
        l.localMqttRoute=false; l.mqttRoute=false
        savedPairs[id]?.let { saved -> l.name=saved.name.ifBlank { l.name }; l.paired=true }
        byAddress[a.address]=id
        publish()
    }

    private suspend fun onRx(rx:Rx) = lock.withLock {
        val id=byAddress[rx.source] ?: return@withLock
        val l=links[id] ?: return@withLock
        val f=ProtocolV2.decode(rx.bytes) ?: return@withLock
        when(f.type) {
            ProtocolV2.WATER_LEVEL -> {
                val state = ProtocolV2.parseWaterLevel(f.payload) ?: run { l.lastError="Invalid water-level telemetry"; publish(); return@withLock }
                l.waterLevel = WaterLevelState(state.levelPercent,state.motorOn,state.lastMotorOnAgoSeconds,state.motorRuntimeSeconds,state.remainingFillSeconds)
            }
            ProtocolV2.CAPS -> {
                val caps=ProtocolV2.parseCaps(f.payload) ?: run { l.lastError="Invalid capabilities packet"; publish(); return@withLock }
                l.caps=caps
                l.name=caps.name.ifBlank { l.name }
                l.paired=true
                l.state=LinkState.ONLINE
                persist()
            }
            ProtocolV2.UPDATE, ProtocolV2.STATUS -> {
                val entries=ProtocolV2.parseStates(f.payload) ?: run { l.lastError="Invalid status packet"; publish(); return@withLock }
                entries.forEach { e -> when(e) {
                    is ProtocolV2.StateEntry.Switch -> l.switches[e.id]=e.on
                    is ProtocolV2.StateEntry.Rgb -> l.rgb[e.id]=RgbState(e.on,e.r,e.g,e.b,e.brightness,(l.rgb[e.id]?.effectActive ?: false))
                    is ProtocolV2.StateEntry.Effect -> {
                        val old=l.rgb[e.id] ?: RgbState()
                        l.rgb[e.id]=old.copy(effectActive=e.effectId!=0)
                    }
                } }
            }
        }
        l.lastError=null
        publish()
    }

    private fun publish() {
        devicesFlow.value=links.values.map { l ->
            DeviceInfo(l.id,l.name,0,false,l.paired,l.state,
                if(l.mqttRoute || l.localMqttRoute) setOf(RouteKind.MQTT) else if(l.address.isNotBlank()) setOf(RouteKind.BLE) else emptySet(),
                if(l.state==LinkState.ONLINE) if(l.mqttRoute || l.localMqttRoute) RouteKind.MQTT else RouteKind.BLE else null,l.caps,
                HashMap(l.rgb),HashMap(l.switches),l.lastError,l.waterLevel)
        }.sortedWith(compareByDescending<DeviceInfo>{it.paired}.thenBy{it.name})
    }

    private fun persist() { store.save(links.values.filter{it.paired}.map{PairedDevice(it.id,it.name,0)}) }

    private suspend fun send(l:Link,type:Int,payload:ByteArray=byteArrayOf()):Boolean {
        val packet=ProtocolV2.encode(type,payload)
        if(l.localMqttRoute) return localMqtt.send(l.id,packet)
        if(l.mqttRoute) return mqtt.send(l.id,packet)
        if(!ble.isReady(l.address)) return false
        return ble.send(l.address,packet)
    }

    /** One serialized writer per device. Pending keys are latest-value-wins. */
    private fun queue(l:Link,key:String,bytes:ByteArray) {
        l.pending[key]=bytes
        if (l.sendJob?.isActive == true) return
        l.sendJob=scope.launch {
            while (true) {
                val batch=lock.withLock {
                    if(l.state!=LinkState.ONLINE) {
                        l.pending.clear()
                        l.sendJob=null
                        emptyList()
                    } else if(l.pending.isEmpty()) {
                        l.sendJob=null
                        emptyList()
                    } else {
                        l.pending.entries.map { it.key to it.value }.also { l.pending.clear() }
                    }
                }
                if(batch.isEmpty()) break
                for((key,packet) in batch) {
                    val online=lock.withLock { l.state==LinkState.ONLINE }
                    if(online) {
                        var ok=send(l,packet[0].toInt() and 255,packet.copyOfRange(1,packet.size))
                        if(!ok) {
                            val newerPending=lock.withLock { key in l.pending }
                            if(!newerPending) {
                                delay(20)
                                ok=send(l,packet[0].toInt() and 255,packet.copyOfRange(1,packet.size))
                            }
                        }
                        lock.withLock {
                            if(!ok) l.lastError="BLE write failed · check connection and retry"
                            else l.lastError=null
                            publish()
                        }
                    }
                }
            }
        }
    }

    fun connect(id:String) { scope.launch {
        lock.withLock {
            val l=links[id.lowercase()] ?: return@withLock
            if(l.state==LinkState.ONLINE || l.state==LinkState.CONNECTING) return@withLock
            l.state=LinkState.CONNECTING; l.caps=null; l.waterLevel=null; l.rgb.clear(); l.switches.clear(); l.lastError=null; publish()
            if(l.localMqttRoute) {
                if (!localMqtt.isRunning.value) {
                    l.state=LinkState.OFFLINE
                    l.lastError="Start the local MQTT broker in Connection settings first"
                    publish()
                }
            } else if(l.mqttRoute) {
                mutedCloudDevices.remove(l.id)
                if (mqtt.connected.value) {
                    send(l,ProtocolV2.CAPS_REQUEST)
                    send(l,ProtocolV2.STATUS_REQUEST)
                } else mqtt.reconnect()
            } else ble.connect(l.address)
        }
    } }
    fun disconnect(id:String) { scope.launch {
        lock.withLock { links[id.lowercase()]?.let {
            it.state=LinkState.OFFLINE; it.caps=null; it.waterLevel=null; it.rgb.clear(); it.switches.clear()
            if(it.localMqttRoute) localMqtt.disconnect(it.id)
            else if(it.mqttRoute) mutedCloudDevices.add(it.id)
            else ble.disconnect(it.address)
            publish()
        } }
    } }
    fun forget(id:String) { scope.launch {
        lock.withLock {
            val key=id.lowercase()
            mutedCloudDevices.remove(key)
            links.remove(key)?.let { if(!it.mqttRoute && !it.localMqttRoute) ble.disconnect(it.address) }
            persist(); publish()
        }
    } }
    fun rescan() { ble.ensureScanning() }
    fun stopScan() { ble.stopScanning() }
    fun onPermissionsChanged() { ble.ensureScanning() }
    fun startLocalBroker() {
        val service = android.content.Intent(appCtx, app.espcontrol.transport.LocalMqttBrokerService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 26) appCtx.startForegroundService(service) else appCtx.startService(service)
    }
    fun stopLocalBroker() {
        appCtx.stopService(android.content.Intent(appCtx, app.espcontrol.transport.LocalMqttBrokerService::class.java))
    }
    fun reconnectCloud() { mqtt.reconnect(); localMqtt.resetConnections() }

    fun setRgb(id:String,out:Int,r:Int,g:Int,b:Int) { setRgbs(id, listOf(ProtocolV2.RgbCommand(out,r.coerceIn(0,255),g.coerceIn(0,255),b.coerceIn(0,255),255,true))) }
    fun setRgbs(id:String, values:List<ProtocolV2.RgbCommand>) {
        setRgbGroup(mapOf(id to values))
    }

    /** Queue one coalesced packet per ESP32; device workers run concurrently. */
    fun setRgbGroup(group:Map<String,List<ProtocolV2.RgbCommand>>) { scope.launch {
        lock.withLock {
            group.forEach { (deviceId,values) ->
                val l=links[deviceId.lowercase()] ?: return@forEach
                if(l.state!=LinkState.ONLINE) return@forEach
                val valid=values.filter { v -> l.caps?.rgb?.any { it.id==v.id } == true }
                if(valid.isEmpty()) return@forEach
                valid.forEach { v ->
                    val old=l.rgb[v.id] ?: RgbState()
                    l.rgb[v.id]=old.copy(r=v.r,g=v.g,b=v.b,brightness=v.brightness,on=v.on)
                }
                val payload=ProtocolV2.rgbTransitions(valid.map {
                    ProtocolV2.RgbTransitionCommand(it.id,it.r,it.g,it.b,it.brightness,it.on)
                })
                queue(l,"rgb-batch",byteArrayOf(ProtocolV2.RGB_TRANSITION.toByte())+payload)
            }
            publish()
        }
    } }

    fun setBrightness(id:String,out:Int,value:Int) { updateRgb(id,out) { it.copy(brightness=value.coerceIn(0,255)) } }
    fun setPower(id:String,out:Int,on:Boolean) { updateRgb(id,out) { it.copy(on=on) } }
    private fun updateRgb(id:String,out:Int,change:(RgbState)->RgbState) { scope.launch {
        lock.withLock {
            val l=links[id.lowercase()] ?: return@withLock
            val old=l.rgb[out] ?: RgbState()
            val next=change(old)
            l.rgb[out]=next
            val p=ProtocolV2.rgbTransitions(listOf(ProtocolV2.RgbTransitionCommand(out,next.r,next.g,next.b,next.brightness,next.on)))
            queue(l,"rgb-batch",byteArrayOf(ProtocolV2.RGB_TRANSITION.toByte())+p)
            publish()
        }
    } }
    fun setOnOff(id:String,out:Int,on:Boolean) { scope.launch {
        lock.withLock {
            val l=links[id.lowercase()] ?: return@withLock
            l.switches[out]=on
            queue(l,"switch:$out",byteArrayOf(ProtocolV2.SWITCH_SET.toByte())+ProtocolV2.switches(listOf(out to on)))
            publish()
        }
    } }
    fun setMotor(id:String,on:Boolean) { scope.launch {
        lock.withLock {
            val l=links[id.lowercase()] ?: return@withLock
            if(l.state!=LinkState.ONLINE) return@withLock
            val packet=byteArrayOf(ProtocolV2.MOTOR_SET.toByte())+ProtocolV2.motor(on)
            queue(l,"water-motor",packet)
        }
    } }
    fun getStatus(id:String) { scope.launch { lock.withLock { links[id.lowercase()]?.let { send(it,ProtocolV2.STATUS_REQUEST) } } } }
    fun triggerEffect(id:String,out:Int,effectId:Int,start:Boolean) { scope.launch {
        lock.withLock {
            val l=links[id.lowercase()] ?: return@withLock
            val selected=if(start) effectId else 0
            queue(l,"effect:$out",byteArrayOf(ProtocolV2.EFFECT_SET.toByte())+ProtocolV2.effects(listOf(ProtocolV2.EffectCommand(out,selected,128))))
        }
    } }
    fun sendEffectData(@Suppress("UNUSED_PARAMETER") id:String,@Suppress("UNUSED_PARAMETER") effectId:Int,@Suppress("UNUSED_PARAMETER") index:Int,@Suppress("UNUSED_PARAMETER") total:Int,@Suppress("UNUSED_PARAMETER") data:ByteArray) {
        eventFlow.tryEmit("Custom effect data is not part of BLE protocol v2")
    }

    fun transportConfig():Map<String,String> = mapOf(
        "ble_service" to (prefs.getString("ble_service","a6c60001-6b9f-4d8e-a251-5bd248e8c101") ?: ""),
        "ble_command" to (prefs.getString("ble_command","a6c60002-6b9f-4d8e-a251-5bd248e8c101") ?: ""),
        "ble_events" to (prefs.getString("ble_events","a6c60003-6b9f-4d8e-a251-5bd248e8c101") ?: ""),
        "ble_prefix" to (prefs.getString("ble_prefix","ESPC-") ?: "ESPC-"),
        "relay_host" to "", "relay_port" to "47900", "udp_app_port" to "47901", "udp_device_port" to "47902"
    )
    fun configureTransport(service:String,command:String,events:String,prefix:String,
        @Suppress("UNUSED_PARAMETER") relayHost:String,@Suppress("UNUSED_PARAMETER") relayPort:Int,
        @Suppress("UNUSED_PARAMETER") udpAppPort:Int,@Suppress("UNUSED_PARAMETER") udpDevicePort:Int):Boolean {
        if(!ble.configure(service,command,events,prefix)) return false
        prefs.edit().putString("ble_service",service.trim()).putString("ble_command",command.trim())
            .putString("ble_events",events.trim()).putString("ble_prefix",prefix.trim()).apply()
        return true
    }
    fun changeOwnerKey(@Suppress("UNUSED_PARAMETER") key:String) {
        eventFlow.tryEmit("Owner-key security was removed in BLE protocol v2")
    }
}
