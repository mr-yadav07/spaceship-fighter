package app.espcontrol.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.espcontrol.EspApp
import app.espcontrol.core.DeviceInfo
import app.espcontrol.core.LinkState
import app.espcontrol.core.WaterLevelState
import app.espcontrol.core.RouteKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScrollMode { CLASSIC, ACCEL, FREE }

/** One controllable output (an RGB strip or an ON/OFF channel) of one device. */
data class OutItem(
    val key: String, val devId: String, val out: Int, val label: String,
    val on: Boolean, val color: Color, val isRgb: Boolean,
)

data class UiState(
    val devices: List<DeviceInfo> = emptyList(),
    val rgbItems: List<OutItem> = emptyList(),
    val swItems: List<OutItem> = emptyList(),
    val selRgb: Set<String> = emptySet(),
    val selSw: Set<String> = emptySet(),
    val r: Int = 240, val g: Int = 93, val b: Int = 255, val br: Int = 128,
    val enR: Boolean = true, val enG: Boolean = true, val enB: Boolean = true,
    val msg: String = "Ready",
    val mode: ScrollMode = ScrollMode.CLASSIC,
    val sens: Map<ScrollMode, Int> = mapOf(ScrollMode.CLASSIC to 0, ScrollMode.ACCEL to 50, ScrollMode.FREE to 50),
    val demo: Boolean = false,
    val rgbSyncActive: Boolean = false,
    val switchSyncActive: Boolean = false,
    val waterLevel: WaterLevelState? = null,
    val waterLevelDeviceId: String? = null,
) {
    val effR get() = if (enR) r else 0
    val effG get() = if (enG) g else 0
    val effB get() = if (enB) b else 0
    val rgbPowerOn get() = rgbItems.any { it.key in selRgb && it.on }
}

private data class RgbSnapshot(val r: Int, val g: Int, val b: Int, val brightness: Int, val on: Boolean)

class ControlViewModel(app: Application) : AndroidViewModel(app) {
    private val espApp = app as EspApp
    private val hub = espApp.hub
    val scanStatus = hub.scanStatus
    val scanActive = hub.scanActive
    val localBrokerRunning = hub.localBrokerRunning
    fun startLocalBroker() = hub.startLocalBroker()
    fun stopLocalBroker() = hub.stopLocalBroker()
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private val cloudPrefs = app.getSharedPreferences("transport_config", Context.MODE_PRIVATE)
    val themeId = MutableStateFlow(
        prefs.getInt("theme_id", if (prefs.getBoolean("light_theme", false)) AppTheme.LIGHT.id else AppTheme.MIDNIGHT.id)
            .coerceIn(AppTheme.MIDNIGHT.id, AppTheme.OCEAN.id)
    )
    val revolverUi = MutableStateFlow(prefs.getInt("revolver_ui", 1).coerceIn(1, 2))
    fun setRevolverUi(value: Int) {
        val safe = value.coerceIn(1, 2)
        prefs.edit().putInt("revolver_ui", safe).apply()
        revolverUi.value = safe
    }
    val waterDemo = MutableStateFlow(prefs.getBoolean("water_demo", false))
    fun setWaterDemo(enabled: Boolean) {
        prefs.edit().putBoolean("water_demo", enabled).apply()
        waterDemo.value = enabled
    }
    fun setTheme(theme: AppTheme) {
        prefs.edit().putInt("theme_id", theme.id)
            .putBoolean("light_theme", theme == AppTheme.LIGHT)
            .apply()
        themeId.value = theme.id
    }

    private data class Local(
        val selRgb: Set<String> = emptySet(), val selSw: Set<String> = emptySet(),
        val r: Int = 240, val g: Int = 93, val b: Int = 255, val br: Int = 128,
        val enR: Boolean = true, val enG: Boolean = true, val enB: Boolean = true,
        val msg: String = "Ready", val mode: ScrollMode = ScrollMode.CLASSIC,
        val sens: Map<ScrollMode, Int> = emptyMap(),
        val demo: Boolean = false, val demoRgb: List<OutItem> = emptyList(), val demoSw: List<OutItem> = emptyList(),
        val rgbSyncSnapshots: Map<String, RgbSnapshot>? = null,
        val switchSyncSnapshots: Map<String, Boolean>? = null,
        val selectedWaterDeviceId: String? = null,
    )

    private val local = MutableStateFlow(
        Local(
            mode = ScrollMode.valueOf(prefs.getString("mode", ScrollMode.CLASSIC.name) ?: ScrollMode.CLASSIC.name),
            sens = mapOf(
                ScrollMode.CLASSIC to prefs.getInt("sens_classic", 0),
                ScrollMode.ACCEL to prefs.getInt("sens_accel", 50),
                ScrollMode.FREE to prefs.getInt("sens_free", 50),
            ),
            demo = prefs.getBoolean("demo", false),
            demoRgb = demoItems(true), demoSw = demoItems(false),
            selectedWaterDeviceId = prefs.getString("water_device_id", null),
        ),
    )

    val ui: StateFlow<UiState> = combine(hub.devices, local) { devs, l -> build(devs, l) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiState())

    init {
        viewModelScope.launch { hub.events.collect { m -> local.update { it.copy(msg = m) } } }
    }

    // ---------------------------------------------------------------- state building

    private fun demoItems(rgb: Boolean): List<OutItem> {
        val prefixes = if (rgb) listOf("RGB Lamp", "RGB Strip", "Desk LED", "Bed LED", "Room RGB", "Accent") else listOf("LED", "Relay", "Fan", "Door", "Pump", "Switch")
        return (0 until 26).map { i ->
            val name = "${prefixes[i % prefixes.size]} ${i + 1}"
            OutItem(
                (if (rgb) "demoR" else "demoS") + i,
                "demo",
                i,
                name,
                if (rgb) i < 3 else i == 2,
                Color(240, 93, 255),
                rgb,
            )
        }
    }

    private fun build(devs: List<DeviceInfo>, l: Local): UiState {
        val rgb = ArrayList<OutItem>()
        val sw = ArrayList<OutItem>()
        if (l.demo) {
            rgb.addAll(l.demoRgb); sw.addAll(l.demoSw)
        } else {
            for (d in devs) {
                if (d.state != LinkState.ONLINE) continue
                val caps = d.caps ?: continue
                for (o in caps.rgb) {
                    val st = d.rgbStates[o.id]
                    val label = o.name.ifBlank { if (caps.rgb.size > 1) "${d.name} ${o.id + 1}" else d.name }
                    rgb.add(OutItem("${d.id}#r${o.id}", d.id, o.id, label, st?.on ?: false, Color(st?.r ?: 90, st?.g ?: 90, st?.b ?: 90), true))
                }
                for (o in caps.onoff) {
                    val label = o.name.ifBlank { if (caps.onoff.size > 1) "${d.name} ${o.id + 1}" else d.name }
                    sw.add(OutItem("${d.id}#s${o.id}", d.id, o.id, label, d.onOffStates[o.id] ?: false, Color.White, false))
                }
            }
        }
        // Keep the user's explicit controller selection; never silently switch devices.
        val waterDevice = devs.firstOrNull {
            it.id == l.selectedWaterDeviceId && RouteKind.MQTT in it.availableRoutes
        }
        return UiState(
            devices = devs, rgbItems = rgb, swItems = sw,
            selRgb = l.selRgb.filter { k -> rgb.any { it.key == k } }.toSet(),
            selSw = l.selSw.filter { k -> sw.any { it.key == k } }.toSet(),
            r = l.r, g = l.g, b = l.b, br = l.br, enR = l.enR, enG = l.enG, enB = l.enB,
            msg = l.msg, mode = l.mode, sens = l.sens, demo = l.demo,
            rgbSyncActive = l.rgbSyncSnapshots != null,
            switchSyncActive = l.switchSyncSnapshots != null,
            waterLevel = waterDevice?.takeIf { it.state == LinkState.ONLINE }?.waterLevel,
            waterLevelDeviceId = waterDevice?.id,
        )
    }

    private fun items(isRgb: Boolean): List<OutItem> = ui.value.let { if (isRgb) it.rgbItems else it.swItems }

    private fun selected(isRgb: Boolean): List<OutItem> {
        val s = ui.value
        val keys = if (isRgb) s.selRgb else s.selSw
        return items(isRgb).filter { it.key in keys }
    }

    private fun demoUpdate(key: String, f: (OutItem) -> OutItem) = local.update { l ->
        l.copy(demoRgb = l.demoRgb.map { if (it.key == key) f(it) else it }, demoSw = l.demoSw.map { if (it.key == key) f(it) else it })
    }

    private fun msg(m: String) = local.update { it.copy(msg = m) }

    // ---------------------------------------------------------------- colour / brightness / power

    private fun selectedRgb(state: Local = local.value): List<OutItem> =
        ui.value.rgbItems.filter { it.key in state.selRgb }

    private fun pushColor(state: Local = local.value) {
        val targets = selectedRgb(state)
        val rr = if (state.enR) state.r else 0
        val gg = if (state.enG) state.g else 0
        val bb = if (state.enB) state.b else 0
        if (state.demo) {
            targets.forEach { item -> demoUpdate(item.key) { x -> x.copy(color = Color(rr, gg, bb)) } }
        } else {
            val group = targets.groupBy { it.devId }.mapValues { (_, outputs) ->
                outputs.map { item ->
                    app.espcontrol.protocol.ProtocolV2.RgbCommand(item.out,rr,gg,bb,state.br,item.on)
                }
            }
            if (group.isNotEmpty()) hub.setRgbGroup(group)
        }
    }

    fun setColor(r: Int, g: Int, b: Int) { local.update { it.copy(r = r, g = g, b = b) }; pushColor(local.value) }
    fun setChannel(ch: Int, v: Int) {
        local.update { when (ch) { 0 -> it.copy(r = v); 1 -> it.copy(g = v); else -> it.copy(b = v) } }
        pushColor(local.value)
    }
    fun toggleChannel(ch: Int) {
        local.update { when (ch) { 0 -> it.copy(enR = !it.enR); 1 -> it.copy(enG = !it.enG); else -> it.copy(enB = !it.enB) } }
        pushColor(local.value)
    }

    fun setBrightness(v: Int) {
        local.update { it.copy(br = v) }
        val state = local.value
        if (!state.demo) selectedRgb(state).forEach { item -> hub.setBrightness(item.devId, item.out, v) }
    }

    fun togglePower() {
        val state = local.value
        val sel = selectedRgb(state)
        if (sel.isEmpty()) { msg("RGB: no device selected"); return }
        val target = !sel.any { it.on }
        if (state.demo) {
            sel.forEach { item -> demoUpdate(item.key) { x -> x.copy(on = target) } }
        } else {
            val group = sel.groupBy { it.devId }.mapValues { (_, outputs) ->
                outputs.map { item ->
                    app.espcontrol.protocol.ProtocolV2.RgbCommand(
                        item.out,
                        if (state.enR) state.r else 0,
                        if (state.enG) state.g else 0,
                        if (state.enB) state.b else 0,
                        state.br,
                        target,
                    )
                }
            }
            hub.setRgbGroup(group)
        }
        msg("RGB ${if (target) "ON" else "OFF"} · ${sel.size} outputs")
    }

    fun syncRgb() {
        val state = local.value
        val targets = selectedRgb(state)
        if (state.rgbSyncSnapshots == null) {
            if (targets.isEmpty()) { msg("Sync: no RGB selected"); return }
            val snapshots = targets.associate { item ->
                val saved = if (state.demo) {
                    RgbSnapshot((item.color.red * 255).toInt(), (item.color.green * 255).toInt(), (item.color.blue * 255).toInt(), state.br, item.on)
                } else {
                    val current = ui.value.devices.firstOrNull { it.id == item.devId }?.rgbStates?.get(item.out)
                    RgbSnapshot(current?.r ?: (item.color.red * 255).toInt(), current?.g ?: (item.color.green * 255).toInt(),
                        current?.b ?: (item.color.blue * 255).toInt(), current?.brightness ?: state.br, current?.on ?: item.on)
                }
                item.key to saved
            }
            local.update { it.copy(rgbSyncSnapshots = snapshots) }
            pushColor(local.value)
            msg("RGB sync ON · " + targets.size + " outputs")
        } else {
            restoreRgb(state.rgbSyncSnapshots)
            local.update { it.copy(rgbSyncSnapshots = null) }
            msg("RGB sync OFF · previous colours restored")
        }
    }

    private fun restoreRgb(snapshots: Map<String, RgbSnapshot>) {
        val targets = ui.value.rgbItems.filter { it.key in snapshots }
        if (local.value.demo) {
            targets.forEach { item ->
                val saved = snapshots[item.key] ?: return@forEach
                demoUpdate(item.key) { it.copy(color = Color(saved.r, saved.g, saved.b), on = saved.on) }
            }
        } else {
            val group = targets.groupBy { it.devId }.mapValues { (_, outputs) ->
                outputs.mapNotNull { item ->
                    snapshots[item.key]?.let { saved ->
                        app.espcontrol.protocol.ProtocolV2.RgbCommand(item.out, saved.r, saved.g, saved.b, saved.brightness, saved.on)
                    }
                }
            }
            if (group.isNotEmpty()) hub.setRgbGroup(group)
        }
    }

    // ---------------------------------------------------------------- selection / switches

    fun toggleSelect(item: OutItem) {
        local.update { l ->
            if (item.isRgb) l.copy(selRgb = if (item.key in l.selRgb) l.selRgb - item.key else l.selRgb + item.key)
            else l.copy(selSw = if (item.key in l.selSw) l.selSw - item.key else l.selSw + item.key)
        }
    }

    fun toggleItemOn(item: OutItem) {
        val target = !item.on
        if (ui.value.demo) demoUpdate(item.key) { it.copy(on = target) }
        else if (item.isRgb) hub.setPower(item.devId, item.out, target) else hub.setOnOff(item.devId, item.out, target)
    }

    fun toggleSelectAll(isRgb: Boolean) {
        val current = ui.value
        val items = if (isRgb) current.rgbItems else current.swItems
        if (items.isEmpty()) { msg(if (isRgb) "RGB: no devices available" else "Switches: no devices available"); return }
        val selected = if (isRgb) current.selRgb else current.selSw
        val deselect = selected.size == items.size && items.all { it.key in selected }
        local.update { l ->
            if (isRgb) l.copy(selRgb = if (deselect) emptySet() else items.map { it.key }.toSet())
            else l.copy(selSw = if (deselect) emptySet() else items.map { it.key }.toSet())
        }
        msg(if (deselect) (if (isRgb) "RGB: all deselected" else "Switches: all deselected")
            else (if (isRgb) "RGB: all selected" else "Switches: all selected"))
    }

    fun setSelectedSwitches(on: Boolean) {
        val sel = selected(false)
        if (sel.isEmpty()) { msg("Switches: none selected"); return }
        for (it in sel) if (ui.value.demo) demoUpdate(it.key) { x -> x.copy(on = on) } else hub.setOnOff(it.devId, it.out, on)
        msg("Switches ${if (on) "ON" else "OFF"} · ${sel.size}")
    }

    fun powerSwitches() {
        val sel = selected(false)
        if (sel.isEmpty()) { msg("Switches: none selected"); return }
        val target = !sel.any { it.on }
        for (it in sel) if (ui.value.demo) demoUpdate(it.key) { x -> x.copy(on = target) } else hub.setOnOff(it.devId, it.out, target)
        msg("Switches ${if (target) "ON" else "OFF"} · ${sel.size}")
    }

    fun syncSwitches(center: OutItem?) {
        val state = local.value
        val sel = selected(false)
        if (state.switchSyncSnapshots == null) {
            if (sel.isEmpty() || center == null) { msg("Sync: no switch selected"); return }
            val snapshots = sel.associate { it.key to it.on }
            local.update { it.copy(switchSyncSnapshots = snapshots) }
            for (item in sel) if (state.demo) demoUpdate(item.key) { x -> x.copy(on = center.on) }
                else hub.setOnOff(item.devId, item.out, center.on)
            msg("Switch sync ON · " + sel.size + " outputs")
        } else {
            val snapshots = state.switchSyncSnapshots
            val all = ui.value.swItems.filter { it.key in snapshots }
            for (item in all) {
                val old = snapshots[item.key] ?: continue
                if (state.demo) demoUpdate(item.key) { x -> x.copy(on = old) }
                else hub.setOnOff(item.devId, item.out, old)
            }
            local.update { it.copy(switchSyncSnapshots = null) }
            msg("Switch sync OFF · previous states restored")
        }
    }

    /** Trigger an effect by its advertised name. Each selected device resolves that name
     * to its own local effect ID; unsupported devices are deliberately skipped. */
    fun triggerEffectByName(effectName: String) {
        val s = ui.value
        val targets = selected(true)
        if (targets.isEmpty()) { msg("Effects: select at least one RGB candidate"); return }
        if (s.demo) { msg("Effects are unavailable in Demo mode"); return }
        var applied = 0
        targets.groupBy { it.devId }.forEach { (deviceId, outputs) ->
            val device = s.devices.firstOrNull { it.id == deviceId } ?: return@forEach
            val effect = device.caps?.effects?.firstOrNull { it.name.equals(effectName, ignoreCase = true) }
                ?: return@forEach
            outputs.forEach { hub.triggerEffect(deviceId, it.out, effect.id, true); applied++ }
        }
        msg(if (applied > 0) "Effect $effectName requested on $applied RGB outputs" else "No selected device supports $effectName")
    }

    fun stopEffects() {
        val s = ui.value
        selected(true).groupBy { it.devId }.forEach { (deviceId, outputs) ->
            val device = s.devices.firstOrNull { it.id == deviceId } ?: return@forEach
            val effects = device.caps?.effects.orEmpty()
            outputs.forEach { out ->
                val active = effects.firstOrNull()
                if (active != null) hub.triggerEffect(deviceId, out.out, active.id, false)
            }
        }
        msg("Stop effect requested")
    }

    // ---------------------------------------------------------------- devices / security / settings

    fun selectWaterDevice(id: String) {
        prefs.edit().putString("water_device_id", id).apply()
        local.update { it.copy(selectedWaterDeviceId = id) }
        msg("Selected water controller: " + (ui.value.devices.firstOrNull { it.id == id }?.name ?: id))
    }

    fun setMotor(on: Boolean) {
        val state = ui.value
        val id = state.waterLevelDeviceId
        if (id == null) { msg("Select an MQTT water-level controller"); return }
        val device = state.devices.firstOrNull { it.id == id }
        if (device?.state != LinkState.ONLINE) { msg("Water controller is disconnected"); return }
        if (state.waterLevel == null) { msg("Waiting for valid water-level telemetry; motor command blocked"); return }
        hub.setMotor(id,on)
        msg("Motor request queued · waiting for ESP32 telemetry")
    }

    fun refreshWaterLevel() {
        val id = ui.value.waterLevelDeviceId
        if (id != null) hub.getStatus(id)
    }

    fun connect(id: String) = hub.connect(id)
    fun disconnect(id: String) = hub.disconnect(id)
    fun forget(id: String) {
        if (local.value.selectedWaterDeviceId == id) {
            prefs.edit().remove("water_device_id").apply()
            local.update { it.copy(selectedWaterDeviceId = null) }
        }
        hub.forget(id)
    }
    fun rescan() { hub.rescan(); msg("Searching for BLE devices…") }
    fun stopScan() { hub.stopScan(); msg("BLE scan stopped") }

    data class CloudConfig(
        val host: String = "", val port: String = "8883", val ownerKey: String = "",
    )
    fun cloudConfig(): CloudConfig = CloudConfig(
        cloudPrefs.getString("cloud_host", "").orEmpty(),
        cloudPrefs.getString("cloud_port", "8883").orEmpty(),
        cloudPrefs.getString("cloud_owner_key", "").orEmpty(),
    )
    fun isCloudConfigValid(c: CloudConfig): Boolean {
        val host = c.host.trim()
        val key = c.ownerKey.trim()
        val allBlank = host.isBlank() && key.isBlank()
        val port = c.port.toIntOrNull() ?: return false
        if (port !in 1..65535) return false
        if (!allBlank && (host.isBlank() || key.isBlank())) return false
        return !(host.contains("://") || host.any { it.isWhitespace() } || host.contains("/") || host.contains(":"))
    }

    fun isTransportConfigValid(c: Map<String, String>): Boolean {
        val service = runCatching { java.util.UUID.fromString(c["ble_service"].orEmpty().trim()) }.getOrNull() ?: return false
        val command = runCatching { java.util.UUID.fromString(c["ble_command"].orEmpty().trim()) }.getOrNull() ?: return false
        val events = runCatching { java.util.UUID.fromString(c["ble_events"].orEmpty().trim()) }.getOrNull() ?: return false
        return service != command && service != events && command != events && c["ble_prefix"].orEmpty().trim().isNotEmpty()
    }

    fun saveConnectionSettings(transport: Map<String, String>, cloud: CloudConfig): Boolean {
        if (!isTransportConfigValid(transport) || !isCloudConfigValid(cloud)) return false
        val transportSaved = saveTransportConfig(transport)
        val cloudSaved = saveCloudConfig(cloud)
        return transportSaved && cloudSaved
    }

    fun saveCloudConfig(c: CloudConfig): Boolean {
        if (!isCloudConfigValid(c)) return false
        val host = c.host.trim()
        val key = c.ownerKey.trim()
        val allBlank = host.isBlank() && key.isBlank()
        val previousOwnerKey = cloudPrefs.getString("cloud_owner_key", "").orEmpty()
        val port = c.port.toInt()
        cloudPrefs.edit()
            .putString("cloud_host", host)
            .putString("cloud_port", port.toString())
            .putString("cloud_owner_key", key)
            .remove("cloud_user_id")
            .remove("cloud_device_id")
            .remove("cloud_ca_certificate")
            .apply()
        msg(if (allBlank) "Cloud broker configuration cleared" else "Cloud configuration saved")
        hub.reconnectCloud(resetLocalConnections = previousOwnerKey != key)
        return true
    }

    fun transportConfig(): Map<String, String> = hub.transportConfig()
    fun saveTransportConfig(c: Map<String, String>): Boolean {
        val ok = hub.configureTransport(
            c["ble_service"].orEmpty(), c["ble_command"].orEmpty(), c["ble_events"].orEmpty(),
            c["ble_prefix"].orEmpty(),
        )
        msg(if (ok) "Connection settings saved" else "Invalid BLE UUID or advertised name prefix")
        return ok
    }

    fun setMode(m: ScrollMode) { prefs.edit().putString("mode", m.name).apply(); local.update { it.copy(mode = m) } }
    fun setSens(v: Int) {
        val m = local.value.mode
        prefs.edit().putInt("sens_" + m.name.lowercase(), v).apply()
        local.update { it.copy(sens = it.sens + (m to v)) }
    }
    fun setDemo(on: Boolean) { prefs.edit().putBoolean("demo", on).apply(); local.update { it.copy(demo = on) } }
}
