package app.espcontrol.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.espcontrol.BuildConfig
import app.espcontrol.core.DeviceInfo
import app.espcontrol.core.LinkState
import app.espcontrol.core.RouteKind

private enum class Panel { NONE, SETTINGS, SCAN, RGB, SWITCH, MENU }
private enum class Sheet { NONE, UI, UI_SETTINGS, THEME, FIRMWARE, DEVICES, SCROLL, CONNECTION, EFFECTS }

@Composable
fun MainScreen(vm: ControlViewModel) {
    val s by vm.ui.collectAsState()
    val lightTheme by vm.lightTheme.collectAsState()
    var panel by remember { mutableStateOf(Panel.NONE) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var settingsSheet by remember { mutableStateOf(Sheet.NONE) }
    var menuSheet by remember { mutableStateOf(Sheet.NONE) }
    var infoOpen by remember { mutableStateOf(false) }
    var infoTopic by remember { mutableStateOf("") }
    var sheetOrigin by remember { mutableStateOf(Panel.NONE) }
    var panelOriginInfo by remember { mutableStateOf(false) }
    val revolverUi by vm.revolverUi.collectAsState()
    var activePage by remember { mutableStateOf(0) }
    val revolverController = remember { RevolverController() }
    val revolverScope = rememberCoroutineScope()

    BackHandler(enabled = panel != Panel.NONE || sheet != Sheet.NONE || infoOpen) {
        when {
            sheet != Sheet.NONE -> {
                sheet = Sheet.NONE
                panel = when (sheetOrigin) {
                    Panel.SETTINGS -> Panel.SETTINGS
                    Panel.MENU -> Panel.MENU
                    else -> Panel.NONE
                }
                if (sheetOrigin == Panel.NONE) infoOpen = true
            }
            panel != Panel.NONE -> {
                panel = Panel.NONE
                if (panelOriginInfo) infoOpen = true
                panelOriginInfo = false
                settingsSheet = Sheet.NONE
                menuSheet = Sheet.NONE
            }
            infoOpen -> {
                if (infoTopic.isNotEmpty()) infoTopic = "" else infoOpen = false
            }
        }
    }

    val eff = Triple(s.effR, s.effG, s.effB)
    val anySelOn = s.rgbPowerOn
    val discShade = 0.75f * (1f - s.br / 255f)
    val connected = s.devices.count { it.state == LinkState.ONLINE }

    val centerRgb = centerItem(s.rgbItems)
    val centerSw = centerItem(s.swItems)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        val canvasScale = minOf(1f, maxWidth / 390.dp, maxHeight / 844.dp)
        Box(
            Modifier.requiredSize(390.dp, 844.dp).graphicsLayer {
                scaleX = canvasScale
                scaleY = canvasScale
            }
                .background(Brush.verticalGradient(listOf(C.Bg1, C.Bg2)))
                .clip(RoundedCornerShape(0.dp)),
        ) {
        if (activePage == 0) {
        Box(Modifier.fillMaxSize().blur(if (sheet != Sheet.NONE || infoOpen) 9.dp else 0.dp)) {
        // glow behind the disc
        Box(
            Modifier.offset(29.dp, 239.dp).size(330.dp).clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        0f to Color(eff.first, eff.second, eff.third).copy(alpha = if (anySelOn) (0.45f * (0.3f + 0.7f * s.br / 255f)) else 0f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        InfoCard(s, connected, centerRgb, centerSw, onOpen = { infoOpen = true; infoTopic = "" }, onTopic = { infoOpen = true; infoTopic = it })

        ColorDisc(
            Modifier.offset(102.dp, 312.dp).size(184.dp).shadow(32.dp, CircleShape).alpha(if (anySelOn) 1f else 0.4f),
            eff, discShade,
        ) { r, g, b -> vm.setColor(r, g, b) }
        Box(Modifier.offset(102.dp, 312.dp).size(184.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(54.dp).clip(CircleShape).background(Color(0xFF0E0F14))
                    .border(3.dp, if (anySelOn) C.Green else C.Text, CircleShape)
                    .clickable { vm.togglePower() },
                contentAlignment = Alignment.Center,
            ) { T(if (anySelOn) "ON" else "OFF", 15f, weight = FontWeight.SemiBold) }
        }

        Column(Modifier.offset(282.dp, (303f + 184f * (1f - s.br / 255f)).dp).width(42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(42.dp).clip(RoundedCornerShape(8.dp)).background(C.Track).padding(horizontal = 4.dp, vertical = 2.dp), contentAlignment = Alignment.Center) { T("${s.br}", 11f, weight = FontWeight.SemiBold) }
        }
        VSlider(s.br, 255, { vm.setBrightness(it) }, Modifier.offset(323.dp, 312.dp).size(14.dp, 184.dp))

        ChannelSlider(116.dp, 520.dp, "R", s.r, s.enR, C.RedCh, { vm.setChannel(0, it) }, { vm.toggleChannel(0) })
        ChannelSlider(116.dp, 562.dp, "G", s.g, s.enG, C.GreenCh, { vm.setChannel(1, it) }, { vm.toggleChannel(1) })
        ChannelSlider(116.dp, 604.dp, "B", s.b, s.enB, C.BlueCh, { vm.setChannel(2, it) }, { vm.toggleChannel(2) })

        ActionRow(18.dp, 676.dp, "RGB", s.rgbSyncActive, s.rgbItems.isNotEmpty() && s.selRgb.size == s.rgbItems.size, { vm.syncRgb() }, { vm.toggleSelectAll(true) }, { vm.togglePower() })
        ActionRow(18.dp, 722.dp, "Switches", s.switchSyncActive, s.swItems.isNotEmpty() && s.selSw.size == s.swItems.size, { vm.syncSwitches(centerSw) }, { vm.toggleSelectAll(false) }, { vm.powerSwitches() })
        }
        } else {
            WaterLevelApp(s, vm, onExit = { activePage = 0 })
        }
        if (activePage == 0) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                    .fillMaxWidth().height(54.dp)
                    .pointerInput(activePage) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, amount -> drag += amount },
                            onDragEnd = { if (drag < -35f || drag > 35f) activePage = 1; drag = 0f },
                            onDragCancel = { drag = 0f },
                        )
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(0, 1).forEach { page ->
                        Box(Modifier.size(if (activePage == page) 20.dp else 7.dp, 7.dp).clip(CircleShape)
                            .background(if (activePage == page) C.Accent else C.Muted.copy(alpha = 0.55f))
                            .clickable { activePage = page })
                    }
                }
            }
        }

        if (panel != Panel.NONE || sheet != Sheet.NONE || infoOpen) {
            Box(
                Modifier.fillMaxSize().background(Color(0x50101420))
                    .clickable { panel = Panel.NONE; sheet = Sheet.NONE; infoOpen = false },
            )
        }

        AnimatedVisibility(panel != Panel.NONE, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
            when (panel) {
                Panel.SETTINGS -> SettingsRevolver(vm, s, revolverUi, revolverController, revolverScope) { open -> settingsSheet = open; sheetOrigin = Panel.SETTINGS; sheet = open; if (open != Sheet.NONE) panel = Panel.NONE }
                Panel.SCAN -> ScanPanel(s, vm) { panel = Panel.NONE }
                Panel.RGB -> ListRevolver(s.rgbItems, s.selRgb, s.mode, s.sens[s.mode] ?: 0, revolverUi, revolverController, revolverScope, vm::toggleSelect, vm::toggleItemOn)
                Panel.SWITCH -> ListRevolver(s.swItems, s.selSw, s.mode, s.sens[s.mode] ?: 0, revolverUi, revolverController, revolverScope, vm::toggleSelect, vm::toggleItemOn)
                Panel.MENU -> MenuPanel(onClose = { panel = Panel.NONE }, onOpen = { target -> menuSheet = target; sheetOrigin = Panel.MENU; panel = Panel.NONE; sheet = target })
                else -> {}
            }
        }
        AnimatedVisibility(infoOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            InfoDetailPanel(topic = infoTopic, state = s, connected = connected, onBack = { if (infoTopic.isNotEmpty()) infoTopic = "" else infoOpen = false }, onTopic = { infoTopic = it }, onOpenSheet = { sheetOrigin = Panel.NONE; sheet = it }, onOpenPanel = { panelOriginInfo = true; infoOpen = false; panel = it })
        }
        val closeSheet: () -> Unit = {
            sheet = Sheet.NONE
            panel = when (sheetOrigin) { Panel.SETTINGS -> Panel.SETTINGS; Panel.MENU -> Panel.MENU; else -> Panel.NONE }
            if (sheetOrigin == Panel.NONE) infoOpen = true
        }
        AnimatedVisibility(sheet != Sheet.NONE, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            when (sheet) {
                Sheet.UI -> UiStyleSheet(revolverUi, { vm.setRevolverUi(it); closeSheet() }, closeSheet)
                Sheet.UI_SETTINGS -> UiSettingsSheet(
                    lightTheme = lightTheme,
                    onUiStyle = { sheet = Sheet.UI },
                    onTheme = { sheet = Sheet.THEME },
                )
                Sheet.THEME -> ThemeSheet(lightTheme = lightTheme, onSelect = { vm.setLightTheme(it); closeSheet() })
                Sheet.DEVICES -> DevicesSheet(s, vm, closeSheet)
                Sheet.CONNECTION -> ConnectionSheet(vm, closeSheet)
                Sheet.SCROLL -> ScrollSheet(s, vm, closeSheet)
                Sheet.EFFECTS -> EffectsSheet(s, vm, closeSheet)
                Sheet.FIRMWARE -> FirmwareSheet(s, vm, closeSheet)
                else -> {}
            }
        }


        if (activePage == 0) SideColumn(
            panel, showScan = true,
            onSettings = {
                if (panel == Panel.SETTINGS) panel = Panel.NONE
                else if (settingsSheet != Sheet.NONE) { panel = Panel.NONE; sheetOrigin = Panel.SETTINGS; sheet = if (sheet == settingsSheet) Sheet.NONE else settingsSheet }
                else { sheet = Sheet.NONE; panel = Panel.SETTINGS }
            },
            onScan = { sheet = Sheet.NONE; panel = if (panel == Panel.SCAN) Panel.NONE else Panel.SCAN },
            onRgb = { sheet = Sheet.NONE; panel = if (panel == Panel.RGB) Panel.NONE else Panel.RGB },
            onSwitch = { sheet = Sheet.NONE; panel = if (panel == Panel.SWITCH) Panel.NONE else Panel.SWITCH },
            onMenu = {
                if (panel == Panel.MENU) panel = Panel.NONE
                else if (menuSheet != Sheet.NONE) { panel = Panel.NONE; sheetOrigin = Panel.MENU; sheet = if (sheet == menuSheet) Sheet.NONE else menuSheet }
                else { sheet = Sheet.NONE; panel = Panel.MENU }
            },
        )
        if (panel != Panel.NONE || sheet != Sheet.NONE || infoOpen) {
            val backPanelHeight = when {
                infoOpen -> 620.dp
                sheet == Sheet.FIRMWARE -> 690.dp
                sheet == Sheet.CONNECTION -> 590.dp
                sheet == Sheet.DEVICES || sheet == Sheet.EFFECTS -> 520.dp
                sheet == Sheet.SCROLL -> 340.dp
                sheet == Sheet.UI -> 280.dp
                panel == Panel.SCAN -> 620.dp
                panel == Panel.MENU -> 190.dp
                else -> 620.dp
            }
            Box(
                Modifier.align(Alignment.CenterStart)
                    .padding(start = 18.dp, end = 58.dp)
                    .fillMaxWidth()
                    .height(backPanelHeight),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Box(Modifier.padding(8.dp)) {
                    BackBtn(onClick = {
                        when {
                            sheet != Sheet.NONE -> closeSheet()
                            panel != Panel.NONE -> {
                                panel = Panel.NONE
                                if (panelOriginInfo) infoOpen = true
                                panelOriginInfo = false
                                settingsSheet = Sheet.NONE
                                menuSheet = Sheet.NONE
                            }
                            infoOpen -> {
                                if (infoTopic.isNotEmpty()) infoTopic = "" else infoOpen = false
                            }
                        }
                    })
                }
            }
        }
        }
    }
}

@Composable
private fun AquaText(
    text: String, size: Float = 13f, color: Color = Color(0xFFE4F8FF),
    weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier, maxLines: Int = 2,
) {
    var showFullText by remember(text) { mutableStateOf(false) }
    T(text, size, color, weight, modifier.clickable { showFullText = true }, maxLines)
    if (showFullText) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showFullText = false }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF102936)).border(1.dp, Color(0xFF24546A), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    androidx.compose.material3.Text(
                        text = text,
                        color = Color(0xFFE4F8FF),
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = size.sp, fontWeight = weight,
                        ),
                    )
                }
                PillButton("CLOSE", 100.dp, { showFullText = false }, primary = true)
            }
        }
    }
}

@Composable
private fun WaterLevelApp(s: UiState, vm: ControlViewModel, onExit: () -> Unit) {
    var page by remember { mutableStateOf(0) }
    val demo by vm.waterDemo.collectAsState()
    var cloudHost by remember { mutableStateOf(vm.cloudConfig().host) }
    var cloudPort by remember { mutableStateOf(vm.cloudConfig().port) }
    var ownerKey by remember { mutableStateOf(vm.cloudConfig().ownerKey) }
    var saveMessage by remember { mutableStateOf("") }
    val mqttDevices = s.devices.filter { RouteKind.MQTT in it.availableRoutes }
    val selected = mqttDevices.firstOrNull { it.id == s.waterLevelDeviceId }
    val liveWater = s.waterLevel
    val water = if (demo) app.espcontrol.core.WaterLevelState(
        levelPercent = 68, motorOn = true, lastMotorOnAgoSeconds = 420,
        motorRuntimeSeconds = 780, remainingFillSeconds = 540,
    ) else liveWater
    val connected = selected?.state == LinkState.ONLINE

    Column(Modifier.fillMaxSize().background(Color(0xFF07131D)).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 18.dp, top = 20.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF153746))
                    .clickable(onClick = onExit), contentAlignment = Alignment.Center) {
                    AquaText("‹", 25f, Color(0xFFBDEEFF), FontWeight.Bold)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    AquaText("AQUA CONTROL", 18f, Color(0xFFE8F8FF), FontWeight.Bold)
                    AquaText("WATER MANAGEMENT SYSTEM", 9f, Color(0xFF75A6B9), FontWeight.SemiBold)
                }
            }
            Row(
                Modifier.clip(RoundedCornerShape(20.dp))
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (connected || demo) Color(0xFF4BE0B2) else Color(0xFFFFC36B)))
                AquaText(if (demo) "DEMO" else if (connected) "ONLINE" else "OFFLINE", 9f, if (connected || demo) Color(0xFF4BE0B2) else Color(0xFFFFC36B), FontWeight.Bold)
            }
        }
        Crossfade(targetState = page, animationSpec = tween(240), label = "water-app-pages", modifier = Modifier.weight(1f)) { active ->
            when (active) {
                0 -> WaterDashboard(
                    water, connected && !demo, demo,
                    onStart = { if (!demo) vm.setMotor(true) },
                    onStop = { if (!demo) vm.setMotor(false) },
                    onRefresh = { if (!demo) vm.refreshWaterLevel() },
                    selectedName = selected?.name,
                    onOpenDevices = { page = 1 },
                )
                1 -> WaterDevicesPage(mqttDevices, s.waterLevelDeviceId, vm)
                2 -> WaterSettingsPage(
                    demo = demo, onDemo = { vm.setWaterDemo(it) },
                    cloudHost = cloudHost, onHost = { cloudHost = it },
                    cloudPort = cloudPort, onPort = { cloudPort = it },
                    ownerKey = ownerKey, onOwnerKey = { ownerKey = it },
                    message = saveMessage,
                    onSave = {
                        val ok = vm.saveCloudConfig(ControlViewModel.CloudConfig(cloudHost, cloudPort, ownerKey))
                        saveMessage = if (ok) "Connection settings saved" else "Check TLS port and Owner key"
                    },
                    onBrokerStart = { vm.startLocalBroker() }, onBrokerStop = { vm.stopLocalBroker() },
                    brokerRunning = vm.localBrokerRunning.collectAsState().value,
                )
                else -> WaterSettingsPage(
                    demo = demo, onDemo = { vm.setWaterDemo(it) },
                    cloudHost = cloudHost, onHost = { cloudHost = it },
                    cloudPort = cloudPort, onPort = { cloudPort = it },
                    ownerKey = ownerKey, onOwnerKey = { ownerKey = it },
                    message = saveMessage,
                    onSave = {
                        val ok = vm.saveCloudConfig(ControlViewModel.CloudConfig(cloudHost, cloudPort, ownerKey))
                        saveMessage = if (ok) "Connection settings saved" else "Check MQTT port and Owner Key"
                    },
                    onBrokerStart = { vm.startLocalBroker() }, onBrokerStop = { vm.stopLocalBroker() },
                    brokerRunning = vm.localBrokerRunning.collectAsState().value,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().height(70.dp)
                .background(Color(0xFF0B1D29))
                .pointerInput(page) {
                    var drag = 0f
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, amount -> drag += amount },
                        onDragEnd = {
                            if (drag < -28f) page = (page + 1) % 3
                            else if (drag > 28f) page = (page + 2) % 3
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                    )
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("OVERVIEW", "DEVICES", "SETTINGS").forEachIndexed { index, label ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                        .background(if (page == index) Color(0xFF16445A) else Color.Transparent)
                        .clickable { page = index }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AquaText(when (index) { 0 -> "◉"; 1 -> "⌁"; else -> "⚙" }, 16f, if (page == index) Color(0xFF63D8F5) else Color(0xFF7795A5), FontWeight.Bold)
                    AquaText(label, 8f, if (page == index) Color(0xFFBDEEFF) else Color(0xFF7795A5), FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun WaterDashboard(
    water: app.espcontrol.core.WaterLevelState?, connected: Boolean, demo: Boolean,
    onStart: () -> Unit, onStop: () -> Unit, onRefresh: () -> Unit,
    selectedName: String? = null, onOpenDevices: () -> Unit = {},
) {
    val level = (water?.levelPercent ?: 0).coerceIn(0, 100)
    val animatedLevel by androidx.compose.animation.core.animateFloatAsState(
        targetValue = level.toFloat(), animationSpec = tween(850), label = "tank-level"
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AquaText("WATER OVERVIEW", 17f, Color(0xFFE4F8FF), FontWeight.Bold)
                AquaText("Live tank and motor telemetry", 10f, Color(0xFF7899A9))
            }
            AquaText(if (demo) "DEMO MODE" else if (connected) "LIVE" else "OFFLINE", 9f,
                if (connected) Color(0xFF4BE0B2) else Color(0xFFFFC36B), FontWeight.Bold)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF123E55), Color(0xFF0B2637), Color(0xFF102C3A))))
                .border(1.dp, Color(0xFF24546A), RoundedCornerShape(24.dp)).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                Modifier.width(106.dp).height(174.dp).clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF06131D)).border(2.dp, Color(0xFF4D9BB8), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (water != null) Box(
                    Modifier.fillMaxWidth().fillMaxHeight((animatedLevel / 100f).coerceIn(0f, 1f))
                        .background(Brush.verticalGradient(listOf(Color(0xFF9AF3FF), Color(0xFF0879B9)))),
                )
                AquaText("$level%", 23f, Color.White, FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                AquaText("TANK LEVEL", 10f, Color(0xFF91B8C9), FontWeight.Bold)
                AquaText(if (water == null) "—" else "$level%", 38f, Color.White, FontWeight.Bold)
                AquaText(when { water == null -> "Awaiting telemetry"; level >= 95 -> "Tank nearly full"; level <= 10 -> "Water critically low"; else -> "Water level stable" }, 11f, Color(0xFFB9D9E9))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color(0xFF29495A))) {
                    Box(Modifier.fillMaxWidth(level / 100f).fillMaxHeight().clip(CircleShape).background(Color(0xFF58D8F5)))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WaterMetric("MOTOR", water?.let { if (it.motorOn) "RUNNING" else "STOPPED" } ?: "NO DATA", Modifier.weight(1f))
            WaterMetric("TIME TO FULL", water?.let { formatDuration(it.remainingFillSeconds) } ?: "—", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WaterMetric("LAST START", water?.let { if (it.lastMotorOnAgoSeconds == 0xFFFFFFFFL) "Unknown" else formatDuration(it.lastMotorOnAgoSeconds) + " ago" } ?: "—", Modifier.weight(1f))
            WaterMetric("MOTOR RUNTIME", water?.let { formatDuration(it.motorRuntimeSeconds) } ?: "—", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WaterActionButton("START MOTOR", connected && water != null && !water.motorOn, onStart, primary = true, modifier = Modifier.weight(1f))
            WaterActionButton("STOP MOTOR", connected && water != null && water.motorOn, onStop, modifier = Modifier.weight(1f))
        }
        WaterActionButton("REFRESH TELEMETRY", connected && !demo, onRefresh, modifier = Modifier.fillMaxWidth())
        if (!connected && !demo) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF102936)).border(1.dp, Color(0xFF234656), RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenDevices).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AquaText("NO CONTROLLER CONNECTED", 11f, Color(0xFFFFC36B), FontWeight.Bold)
                AquaText("Select and connect an MQTT controller to receive live water data.", 11f, Color(0xFF91ADBA))
                AquaText("OPEN DEVICES  ›", 10f, Color(0xFF63D8F5), FontWeight.Bold)
            }
        } else if (selectedName != null && !demo) {
            AquaText("CONTROLLER  ·  " + selectedName, 10f, Color(0xFF7899A9), FontWeight.SemiBold)
        }
        AquaText(if (demo) "Demo telemetry is simulated locally; no motor command is sent." else "Live readings and motor commands use the selected MQTT controller.", 10f, Color(0xFF7899A9))
    }
}

@Composable
private fun WaterMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF102936))
        .border(1.dp, Color(0xFF1F4353), RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AquaText(label, 9f, Color(0xFF7FA5B5), FontWeight.Bold)
        AquaText(value, 15f, Color(0xFFE4F8FF), FontWeight.Bold)
    }
}

@Composable
private fun WaterDevicesPage(devices: List<DeviceInfo>, selectedId: String?, vm: ControlViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AquaText("CONTROLLERS", 18f, Color(0xFFE4F8FF), FontWeight.Bold)
        AquaText("Only MQTT-capable water controllers are listed here.", 11f, Color(0xFF7899A9))
        if (devices.isEmpty()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF102936)).padding(18.dp)) {
                AquaText("No MQTT controller found", 14f, Color.White, FontWeight.SemiBold)
                AquaText("Start the local broker or configure cloud MQTT, then connect your ESP32.", 11f, Color(0xFF91ADBA))
            }
        }
        devices.forEach { device ->
            val chosen = device.id == selectedId
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(if (chosen) Color(0xFF123B4D) else Color(0xFF10232E))
                .border(1.dp, if (chosen) Color(0xFF50CFF0) else Color(0xFF23404E), RoundedCornerShape(18.dp))
                .clickable { vm.selectWaterDevice(device.id) }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AquaText(device.name, 13f, Color.White, FontWeight.SemiBold)
                    AquaText(device.state.name, 9f, if (device.state == LinkState.ONLINE) Color(0xFF4BE0B2) else Color(0xFFFFC36B), FontWeight.Bold)
                }
                AquaText(if (chosen) "SELECTED CONTROLLER" else "TAP TO SELECT", 9f, Color(0xFF80B1C4), FontWeight.Bold)
                AquaText(
                    if (device.waterLevel != null) "WATER-LEVEL TELEMETRY RECEIVED" else "WATER-LEVEL SUPPORT NOT CONFIRMED",
                    8.5f, if (device.waterLevel != null) Color(0xFF4BE0B2) else Color(0xFFFFC36B), FontWeight.SemiBold,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WaterActionButton(if (device.state == LinkState.ONLINE) "DISCONNECT" else "CONNECT",
                        device.state != LinkState.CONNECTING, { if (device.state == LinkState.ONLINE) vm.disconnect(device.id) else vm.connect(device.id) },
                        primary = device.state != LinkState.ONLINE, modifier = Modifier.weight(1f))
                    WaterActionButton("FORGET", device.paired, { vm.forget(device.id) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WaterSettingsPage(
    demo: Boolean, onDemo: (Boolean) -> Unit,
    cloudHost: String, onHost: (String) -> Unit,
    cloudPort: String, onPort: (String) -> Unit,
    ownerKey: String, onOwnerKey: (String) -> Unit,
    message: String, onSave: () -> Unit,
    onBrokerStart: () -> Unit, onBrokerStop: () -> Unit, brokerRunning: Boolean,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AquaText("SETTINGS", 18f, Color(0xFFE4F8FF), FontWeight.Bold)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF102936))
            .border(1.dp, Color(0xFF234656), RoundedCornerShape(18.dp)).padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AquaText("Demo data", 11f, Color(0xFF62D6F0), FontWeight.Bold)
            AquaText("Show sample tank and motor readings without connecting hardware.", 10f, Color(0xFF91ADBA), maxLines = 3)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                AquaText(if (demo) "Sample readings are being shown" else "Using real device readings", 12f, Color.White, FontWeight.SemiBold)
                PillButton(if (demo) "DISABLE" else "ENABLE", 94.dp, { onDemo(!demo) }, primary = !demo)
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF102936))
            .border(1.dp, Color(0xFF234656), RoundedCornerShape(18.dp)).padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AquaText("Hotspot connection", 11f, Color(0xFF62D6F0), FontWeight.Bold)
            AquaText(if (brokerRunning) "Phone hotspot connection is running · port 1883" else "Phone hotspot connection is stopped", 11f, Color(0xFF91ADBA), maxLines = 2)
            PillButton(if (brokerRunning) "STOP BROKER" else "START BROKER", 138.dp,
                { if (brokerRunning) onBrokerStop() else onBrokerStart() }, primary = !brokerRunning)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF102936))
            .border(1.dp, Color(0xFF234656), RoundedCornerShape(18.dp)).padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AquaText("Internet connection", 11f, Color(0xFF62D6F0), FontWeight.Bold)
            AquaText("Set the internet server address used by the water controller. Use the same Owner Key configured for your ESP32.", 10f, Color(0xFF91ADBA), maxLines = 4)
            ConfigInput("Server address", cloudHost, onChange = onHost)
            ConfigInput("TLS port", cloudPort, onChange = onPort)
            ConfigInput("Owner key", ownerKey, password = true, onChange = onOwnerKey)
            PillButton("SAVE SERVER SETTINGS", 180.dp, onSave, primary = true)
            if (message.isNotBlank()) AquaText(message, 10f, Color(0xFF70DDBB))
        }
    }
}

@Composable
private fun WaterActionButton(label: String, enabled: Boolean, onClick: () -> Unit,
    primary: Boolean = false, modifier: Modifier = Modifier) {
    Box(modifier.height(36.dp).clip(RoundedCornerShape(11.dp))
        .background(if (!enabled) C.Track else if (primary) C.Accent.copy(alpha = 0.22f) else C.Card)
        .border(1.dp, if (enabled && primary) C.Accent else C.Line, RoundedCornerShape(11.dp))
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) {
        T(label, 9.5f, if (enabled && primary) C.Accent else if (enabled) C.Text else C.Muted, FontWeight.SemiBold)
    }
}

private fun formatDuration(seconds: Long): String {
    if (seconds == 0xFFFFFFFFL) return "—"
    if (seconds <= 0L) return "0 min"
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

/** No rotation tracked here (that lives inside Revolver); Sync targets the first selected switch, or the first switch. */
private fun centerItem(items: List<OutItem>): OutItem? = items.firstOrNull { it.on } ?: items.firstOrNull()

@Composable
private fun InfoCard(s: UiState, connected: Int, centerRgb: OutItem?, centerSw: OutItem?, onOpen: () -> Unit, onTopic: (String) -> Unit) {
    Column(Modifier.offset(58.dp, 48.dp).width(274.dp).height(236.dp)
        .shadow(28.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp))
        .background(Brush.verticalGradient(listOf(Color(0x12FFFFFF), Color(0x06FFFFFF))))
        .border(1.dp, C.Line, RoundedCornerShape(28.dp)).clickable(onClick = onOpen)
        .padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            T("INFORMATION", 11f, C.Muted, FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (s.demo) C.Orange else C.Green))
                T(if (s.demo) "DEMO" else "LIVE", 11f, if (s.demo) C.Orange else C.Green, FontWeight.SemiBold)
            }
        }
        InfoRow("Connected", connected.toString() + " devices", { onTopic("Connected") })
        InfoRow("RGB", s.selRgb.size.toString() + "/" + s.rgbItems.size + " sel · " + s.rgbItems.count { it.on } + " on", { onTopic("RGB") })
        InfoRow("Switches", s.selSw.size.toString() + "/" + s.swItems.size + " sel · " + s.swItems.count { it.on } + " on", { onTopic("Switches") })
        InfoRow("Colour", "R " + s.r + " · G " + s.g + " · B " + s.b, { onTopic("Colour") })
        InfoRow("Brightness", (s.br * 100 / 255).toString() + "%", { onTopic("Brightness") })
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x18FFFFFF)))
        T(s.msg, 12f, C.Warn, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(20.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        T(label, 12.5f, C.Muted, modifier = Modifier.weight(1f))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { T(value, 12.5f, C.Text) }
        T("›", 17f, C.Muted, modifier = Modifier.width(18.dp))
    }
}

@Composable
private fun InfoDetailPanel(topic: String, state: UiState, connected: Int, onBack: () -> Unit, onTopic: (String) -> Unit, onOpenSheet: (Sheet) -> Unit, onOpenPanel: (Panel) -> Unit) {
    val descriptions = mapOf(
        "Connected" to "Shows connected ESP devices. Open Scan to discover and connect nearby BLE devices.",
        "RGB" to "View RGB outputs, select strips, toggle power, and control colour and brightness. Firmware setup manages ESP32 GPIO and LED candidates.",
        "Switches" to "View relay outputs and control ON/OFF state.",
        "Colour" to "The colour disc and R, G, B channels set output colour. Channel toggles exclude an individual colour component.",
        "Brightness" to "Controls RGB brightness from 0 to 255. The current value appears beside the vertical slider.",
        "Effect" to "Browse effects advertised by connected ESP32 devices."
    )
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth().height(620.dp).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                T(if (topic.isEmpty()) "INFORMATION GUIDE" else topic, 17f, weight = FontWeight.SemiBold)
                T("‹", 26f, C.Muted, modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 8.dp))
            }
            if (topic.isEmpty()) {
                T("Select a section to learn what it does and open its controls directly.", 12.5f, C.Muted)
                listOf("Connected", "RGB", "Switches", "Colour", "Brightness", "Effect").forEach { key ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x142A2D3A)).clickable { onTopic(key) }.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { T(key, 14f, weight = FontWeight.SemiBold); T("›", 19f, C.Muted) }
                        T(descriptions[key] ?: "", 11f, C.Muted, modifier = Modifier.padding(top = 3.dp), maxLines = 8)
                    }
                }
            } else {
                T(descriptions[topic] ?: "Information about this control.", 13f, C.Muted, modifier = Modifier.fillMaxWidth(), maxLines = 12)
                when (topic) {
                    "Connected" -> {
                        T(connected.toString() + " device(s) connected", 12f, C.Text)
                        PillButton("Open device scan", 190.dp, { onOpenPanel(Panel.SCAN) }, primary = true)
                        PillButton("Device connections", 190.dp, { onOpenSheet(Sheet.DEVICES) })
                    }
                    "RGB" -> {
                        T(state.selRgb.size.toString() + " selected · " + state.rgbItems.count { it.on } + " on", 12f, C.Text)
                        PillButton("Open RGB controls", 190.dp, { onOpenPanel(Panel.RGB) }, primary = true)
                        PillButton("Firmware configuration", 210.dp, { onOpenSheet(Sheet.FIRMWARE) }, primary = true)
                        PillButton("Effects catalogue", 190.dp, { onOpenSheet(Sheet.EFFECTS) })
                    }
                    "Switches" -> {
                        T(state.selSw.size.toString() + " selected · " + state.swItems.count { it.on } + " on", 12f, C.Text)
                        PillButton("Open switch controls", 200.dp, { onOpenPanel(Panel.SWITCH) }, primary = true)
                    }
                    "Colour" -> {
                        T("R " + state.r + " · G " + state.g + " · B " + state.b, 12f, C.Text)
                        PillButton("Open RGB controls", 190.dp, { onOpenPanel(Panel.RGB) }, primary = true)
                        PillButton("Effects catalogue", 190.dp, { onOpenSheet(Sheet.EFFECTS) })
                    }
                    "Brightness" -> {
                        T(state.br.toString() + " / 255 · " + (state.br * 100 / 255) + "%", 12f, C.Text)
                        PillButton("Open RGB controls", 190.dp, { onOpenPanel(Panel.RGB) }, primary = true)
                    }
                    "Effect" -> {
                        PillButton("Effects catalogue", 190.dp, { onOpenSheet(Sheet.EFFECTS) }, primary = true)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}
@Composable
private fun ChannelSlider(x: androidx.compose.ui.unit.Dp, y: androidx.compose.ui.unit.Dp, letter: String, value: Int, on: Boolean, color: Color, onChange: (Int) -> Unit, onToggle: () -> Unit) {
    HSlider(value, 255, if (on) color else C.Off, onChange, Modifier.offset(x, y).width(212.dp))
    ChannelButton(letter, on, color, if (letter == "B") Color.White else Color(0xFF0E0F14), onToggle, Modifier.offset(344.dp, y + 16.dp))
}

@Composable
private fun ActionRow(
    x: androidx.compose.ui.unit.Dp, y: androidx.compose.ui.unit.Dp, label: String,
    syncActive: Boolean, allSelected: Boolean,
    onSync: () -> Unit, onSelectAll: () -> Unit, onPower: () -> Unit,
) {
    Row(Modifier.offset(x, y).fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        T(label, 11f, C.Muted, modifier = Modifier.width(52.dp))
        Spacer(Modifier.width(6.dp))
        PillButton(if (syncActive) "Restore" else "Sync", 68.dp, onSync, primary = syncActive)
        Spacer(Modifier.width(6.dp))
        PillButton(if (allSelected) "Deselect All" else "Select All", 92.dp, onSelectAll)
        Spacer(Modifier.width(6.dp))
        PillButton("On/Off", 60.dp, onPower)
        Spacer(Modifier.width(34.dp))
    }
}

@Composable
private fun SideColumn(
    panel: Panel, showScan: Boolean = true, onSettings: () -> Unit, onScan: () -> Unit,
    onRgb: () -> Unit, onSwitch: () -> Unit, onMenu: () -> Unit,
) {
    Column(Modifier.offset(344.dp, 262.dp), verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.End) {
        SideBtn(panel == Panel.MENU, onMenu) { MenuIcon() }
        if (showScan) SideBtn(panel == Panel.SCAN, onScan) { T("Scan", 11f) }
        SideBtn(panel == Panel.SETTINGS, onSettings) { GearIcon() }
        SideBtn(panel == Panel.RGB, onRgb) { T("RGB", 11f) }
        SideBtn(panel == Panel.SWITCH, onSwitch) { T("0/1", 11f) }
    }
}

@Composable
private fun SideBtn(active: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(46.dp, 46.dp)
            .clip(RoundedCornerShape(topStart = 21.dp, bottomStart = 21.dp))
            .background(if (active) Color(0xFF1E2740) else Color(0xDB1E212D))
            .border(1.dp, if (active) C.Accent else C.Line, RoundedCornerShape(topStart = 21.dp, bottomStart = 21.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun MenuPanel(onClose: () -> Unit, onOpen: (Sheet) -> Unit) {
    val entries = listOf(
        "Connections" to Sheet.DEVICES,
        "UI Settings" to Sheet.UI_SETTINGS,
        "Firmware configuration" to Sheet.FIRMWARE,
        "Hotspot / internet connection" to Sheet.CONNECTION,
        "Effects catalogue" to Sheet.EFFECTS,
    )
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(22.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            entries.forEach { (label, target) ->
                Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp))
                    .clickable { onOpen(target) }.padding(start = 14.dp), contentAlignment = Alignment.CenterStart) {
                    T(label, 13f)
                }
            }
        }
    }
}

@Composable
private fun ListRevolver(
    items: List<OutItem>, selected: Set<String>, mode: ScrollMode, sens: Int, ui: Int,
    controller: RevolverController, motionScope: kotlinx.coroutines.CoroutineScope,
    onSelect: (OutItem) -> Unit, onToggle: (OutItem) -> Unit,
) {
    Revolver(
        items = items.map { RevItem(it.label, sel = it.key in selected, on = it.on, dot = if (it.isRgb) it.color else null) },
        mode = mode, sens = sens, ui = ui, controller = controller, motionScope = motionScope,
        onName = { i -> items.getOrNull(i)?.let(onSelect) },
        onToggle = { i -> items.getOrNull(i)?.let(onToggle) },
    )
}

@Composable
private fun SettingsRevolver(vm: ControlViewModel, s: UiState, ui: Int, controller: RevolverController, motionScope: kotlinx.coroutines.CoroutineScope, openSheet: (Sheet) -> Unit) {
    val items = listOf(
        "Devices" to Sheet.DEVICES,
        "Effects catalogue" to Sheet.EFFECTS,
        "UI Settings" to Sheet.UI_SETTINGS,
        "Firmware configuration" to Sheet.FIRMWARE,
        "Hotspot / internet connection" to Sheet.CONNECTION,
        "Scroll" to Sheet.SCROLL,
    )
    val visibleItems = items.map { (name, _) -> RevItem(name, sel = false, on = false, dot = null) } +
        if (BuildConfig.DEBUG) listOf(RevItem("Demo data", sel = false, on = s.demo, dot = null)) else emptyList()
    Revolver(
        items = visibleItems,
        mode = s.mode, sens = s.sens[s.mode] ?: 0, ui = ui, finite = true, controller = controller, motionScope = motionScope,
        onName = { i ->
            if (BuildConfig.DEBUG && i == items.size) vm.setDemo(!s.demo)
            else items.getOrNull(i)?.second?.let(openSheet)
        },
        onToggle = { i -> if (BuildConfig.DEBUG && i == items.size) vm.setDemo(!s.demo) },
    )
}

@Composable
private fun UiSettingsSheet(lightTheme: Boolean, onUiStyle: () -> Unit, onTheme: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(22.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T("UI Settings", 17f, weight = FontWeight.SemiBold)
            T("Customize the app appearance and controls.", 11.5f, C.Muted)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x12FFFFFF))
                .clickable(onClick = onUiStyle).padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("UI options", 13f, weight = FontWeight.Medium)
                    T("Choose the revolver layout.", 10.5f, C.Muted)
                }
                T("›", 18f, C.Muted)
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x12FFFFFF))
                .clickable(onClick = onTheme).padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Theme", 13f, weight = FontWeight.Medium)
                    T("Choose the app colour theme.", 10.5f, C.Muted)
                }
                T(if (lightTheme) "LIGHT" else "DARK", 10f, C.Orange, FontWeight.Bold)
            }
        }
    }
}


@Composable
private fun ThemeSheet(lightTheme: Boolean, onSelect: (Boolean) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(22.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            T("Choose theme", 17f, weight = FontWeight.SemiBold)
            listOf(false to "Dark", true to "Light").forEach { (light, label) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (lightTheme == light) C.Accent.copy(alpha = 0.16f) else C.Track)
                        .border(1.dp, if (lightTheme == light) C.Accent else C.Line, RoundedCornerShape(12.dp))
                        .clickable { onSelect(light) }.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(label, 13f, weight = FontWeight.Medium)
                    T(if (lightTheme == light) "SELECTED" else "SELECT", 10f, C.Accent, FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun UiStyleSheet(selected: Int, onSelect: (Int) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(Color(0xE612141C))
                .border(1.dp, C.Line, RoundedCornerShape(24.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            T("Choose revolver style", 12f, C.Muted)
            listOf(
                1 to ("UI 1" to "Oval revolver: tall list, more devices at a time"),
                2 to ("UI 2" to "Hub half-circle revolver: centre is big, edges are small"),
            ).forEach { (id, entry) ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (selected == id) Color(0xFF1E2740) else Color(0xFF0E0F14))
                        .border(2.dp, if (selected == id) C.Orange else C.Line, RoundedCornerShape(16.dp))
                        .clickable { onSelect(id) }.padding(14.dp),
                ) {
                    T(entry.first, 15f, weight = FontWeight.SemiBold)
                    T(entry.second, 12f, C.Muted)
                }
            }
        }
    }
}


@Composable
private fun ScanPanel(s: UiState, vm: ControlViewModel, onClose: () -> Unit) {
    val scanStatus by vm.scanStatus.collectAsState()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth().heightIn(max = 620.dp)
                .clip(RoundedCornerShape(26.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(26.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            T(if (s.demo) "Devices · DEMO DATA ON" else "Devices · BLE / MQTT", 16f, weight = FontWeight.SemiBold)
            LazyColumn(Modifier.height((s.devices.size * 56).coerceAtLeast(56).dp)) {
                items(s.devices) { d -> DeviceRow(d, vm) }
                if (s.devices.isEmpty()) item { T(scanStatus, 12f, C.Muted) }
            }
            val scanActive by vm.scanActive.collectAsState()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(if (scanActive) "Scanning…" else "Start scan", 112.dp, { if (!scanActive) vm.rescan() }, primary = !scanActive)
                PillButton("Stop scan", 100.dp, { vm.stopScan() })
            }
            T(if (scanActive) "BLE discovery is running. Stop it when you have found your device." else "BLE discovery is stopped. Start scanning to find nearby devices.", 10.5f, C.Muted)
        }
    }
}

@Composable
private fun DeviceRow(d: DeviceInfo, vm: ControlViewModel) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T(d.name, 14f, weight = FontWeight.Medium)
            val routes = d.availableRoutes.joinToString(" · ") { r -> when (r) { RouteKind.BLE -> "BLE"; RouteKind.MQTT -> "MQTT" } }
            T("${d.state.name.lowercase().replaceFirstChar { it.uppercase() }}${if (routes.isNotEmpty()) " · $routes" else ""}${d.lastError?.let { " · $it" } ?: ""}", 11.5f, C.Muted)
        }
        if (d.state == LinkState.ONLINE) PillButton("Disconnect", 96.dp, { vm.disconnect(d.id) })
        else PillButton("Connect", 86.dp, { vm.connect(d.id) }, primary = true)
    }
}

@Composable
private fun ConnectionSheet(vm: ControlViewModel, onClose: () -> Unit) {
    val initial = remember { vm.transportConfig() }
    var service by remember { mutableStateOf(initial["ble_service"].orEmpty()) }
    var command by remember { mutableStateOf(initial["ble_command"].orEmpty()) }
    var events by remember { mutableStateOf(initial["ble_events"].orEmpty()) }
    var prefix by remember { mutableStateOf(initial["ble_prefix"].orEmpty()) }
    val brokerRunning by vm.localBrokerRunning.collectAsState()
    val cloudInitial = remember { vm.cloudConfig() }
    var cloudHost by remember { mutableStateOf(cloudInitial.host) }
    var cloudPort by remember { mutableStateOf(cloudInitial.port) }
    var cloudOwnerKey by remember { mutableStateOf(cloudInitial.ownerKey) }
    var error by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth().height(590.dp)
                .clip(RoundedCornerShape(24.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(24.dp))
                .padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T("Connection configuration", 17f, weight = FontWeight.SemiBold)
            T("BLE Protocol v2, phone-hotspot MQTT on port 1883, or VPS TLS MQTT.", 11.5f, C.Muted)
            T("Hotspot connection", 13f, C.Orange, weight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    T(if (brokerRunning) "Broker is running · Port 1883" else "Broker is stopped", 12f, if (brokerRunning) C.Green else C.Muted, FontWeight.SemiBold)
                    T("Runs on this phone for ESP32 devices connected to its hotspot.", 10.5f, C.Muted)
                }
                PillButton(if (brokerRunning) "STOP" else "START", 78.dp, {
                    if (brokerRunning) vm.stopLocalBroker() else vm.startLocalBroker()
                }, primary = !brokerRunning)
            }
            T("BLE", 13f, C.Orange, weight = FontWeight.SemiBold)
            ConfigInput("Service UUID", service) { service = it }
            ConfigInput("Command characteristic UUID", command) { command = it }
            ConfigInput("Events characteristic UUID", events) { events = it }
            ConfigInput("Advertised name prefix", prefix) { prefix = it }
            T("Internet connection", 13f, C.Orange, weight = FontWeight.SemiBold)
            T("The app uses these settings for its internet connection. Enter the same Owner key in the ESP32 firmware configuration. Hotspot connection also uses this key to authenticate ESP32 devices.", 11.5f, C.Muted)
            ConfigInput("Server address", cloudHost) { cloudHost = it }
            ConfigInput("TLS port", cloudPort) { cloudPort = it }
            ConfigInput("Owner key", cloudOwnerKey, password = true) { cloudOwnerKey = it }
            T("The app verifies the VPS TLS certificate using Android's trusted certificate store.", 10.5f, C.Muted)
            if (error.isNotBlank()) T(error, 11f, C.Danger)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PillButton("Save", 90.dp, {
                    val bleOk = vm.saveTransportConfig(mapOf(
                        "ble_service" to service, "ble_command" to command, "ble_events" to events,
                        "ble_prefix" to prefix,
                    ))
                    val cloudOk = vm.saveCloudConfig(ControlViewModel.CloudConfig(
                        cloudHost, cloudPort, cloudOwnerKey
                    ))
                    error = when {
                        !bleOk -> "Check BLE UUIDs: service, command and events must be valid and different."
                        !cloudOk -> "Check server address, TLS port (1–65535) and Owner key. Clear both server address and Owner key to disable internet connection."
                        else -> ""
                    }
                }, primary = true)
            }
        }
    }
}

@Composable
private fun ConfigInput(label: String, value: String, password: Boolean = false, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        T(label, 10.5f, C.Muted)
        androidx.compose.foundation.text.BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
                else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = C.Text, fontSize = androidx.compose.ui.unit.TextUnit(12.5f, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
            modifier = Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF0E0F14)).border(1.dp, C.Line, RoundedCornerShape(9.dp))
                .padding(horizontal = 9.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ScrollSheet(s: UiState, vm: ControlViewModel, onClose: () -> Unit) {
    val descr = mapOf(
        ScrollMode.CLASSIC to "Turns exactly as much as you scroll (at 0%).",
        ScrollMode.ACCEL to "Mouse-like: slow swipe turns less, fast swipe turns much more.",
        ScrollMode.FREE to "Keeps spinning after you let go, then slows down and stops.",
    )
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            T("Scroll", 17f, weight = FontWeight.SemiBold)
            for (m in ScrollMode.values()) {
                val sel = s.mode == m
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0DFFFFFF))
                        .border(2.dp, if (sel) C.Orange else C.Line, RoundedCornerShape(14.dp))
                        .clickable { vm.setMode(m) }.padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    T("${m.name.lowercase().replaceFirstChar { it.uppercase() }} · ${s.sens[m] ?: 0}%", 14f, weight = FontWeight.SemiBold)
                    T(descr[m] ?: "", 11.5f, C.Muted, modifier = Modifier.padding(top = 3.dp))
                }
            }
            HSlider(s.sens[s.mode] ?: 0, 100, C.Accent, { vm.setSens(it) }, Modifier.fillMaxWidth())
            T("0% = turns exactly as much as you scroll. 100% = even a small scroll turns a lot.", 11.5f, C.Muted)
        }
    }
}


@Composable
private fun EffectsSheet(s: UiState, vm: ControlViewModel, onClose: () -> Unit) {
    val effects = s.devices.filter { it.state == LinkState.ONLINE }
        .flatMap { d -> d.caps?.effects.orEmpty().map { it.name } }
        .distinctBy { it.lowercase() }.sorted()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth().height(520.dp)
                .clip(RoundedCornerShape(24.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T("Effects catalogue", 17f, weight = FontWeight.SemiBold)
            T("Names are discovered from connected ESP32 devices. A selected device runs an effect only when it advertises that name; its local effect ID is resolved independently.", 11.5f, C.Muted)
            T("${s.selRgb.size} RGB candidates selected", 11f, C.Orange, weight = FontWeight.SemiBold)
            PillButton("STOP SELECTED EFFECTS", 190.dp, { vm.stopEffects() })
            LazyColumn(Modifier.weight(1f)) {
                items(effects) { name ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x12FFFFFF))
                            .clickable { vm.triggerEffectByName(name) }.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(name, 13f, weight = FontWeight.Medium)
                        T("RUN", 10f, C.Green, FontWeight.Bold)
                    }
                }
                if (effects.isEmpty()) item {
                    T("No effect catalogue received yet. Connect a device running firmware that advertises its effects in CAPS.", 12f, C.Muted)
                }
            }
        }
    }
}

@Composable
private fun FirmwareSheet(s: UiState, vm: ControlViewModel, onClose: () -> Unit) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    // Firmware connection settings are independent from the app's Cloud connection settings.
    var cloudHost by remember { mutableStateOf("") }
    var cloudPort by remember { mutableStateOf("8883") }
    var cloudOwnerKey by remember { mutableStateOf("") }
    var wifiSsid by remember { mutableStateOf("") }
    var wifiPassword by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf("ESP32") }
    var candidates by remember { mutableStateOf(listOf(
        FirmwareCandidate("1","RGB","18","64","RGB Strip"),
        FirmwareCandidate("2","SWITCH","13","0","Relay"),
        FirmwareCandidate("3","RGB","17","64","RGB 3"),
    )) }
    var enabledEffects by remember { mutableStateOf(setOf(1, 2, 3, 4)) }
    var generated by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth().height(690.dp)
                .clip(RoundedCornerShape(24.dp)).background(C.Card).border(1.dp,C.Line,RoundedCornerShape(24.dp))
                .padding(12.dp).verticalScroll(rememberScrollState()).padding(bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T("Firmware configuration",17f,weight=FontWeight.SemiBold)
            T("Create candidates one by one. Choose RGB or Switch, assign its GPIO, and set LED count for RGB candidates.",11.5f,C.Muted)
            T("Use supported output GPIOs only: 4, 13–19, 21–23, 25–27, 32–33. Avoid pins connected to flash, boot straps, or input-only functions.",10.5f,C.Warn)
            ConfigInput("ESP32 display name",deviceName){deviceName=it; generated=""}
            T("ESP32 network configuration",12f,C.Orange,FontWeight.SemiBold)
            T("These settings are embedded in this ESP32 firmware only. Enter the server address and TLS port, hotspot Wi-Fi credentials, and the Owner key shared with the app.",10.5f,C.Muted)
            ConfigInput("Server address", cloudHost) { cloudHost = it; generated = "" }
            ConfigInput("TLS port", cloudPort) { cloudPort = it; generated = "" }
            ConfigInput("ESP32 Wi-Fi SSID", wifiSsid) { wifiSsid = it; generated = "" }
            ConfigInput("ESP32 Wi-Fi password", wifiPassword, password = true) { wifiPassword = it; generated = "" }
            ConfigInput("Owner key", cloudOwnerKey, password = true) { cloudOwnerKey = it; generated = "" }
            T("Device ID is generated automatically from the ESP32 hardware MAC. TLS Root CA is embedded in the generated firmware.",10.5f,C.Muted)
            T("Enable the phone hotspot and use its SSID/password here. ESP32 connects to the phone gateway at port 1883; if local MQTT is unavailable for 6 seconds it switches to VPS TLS when configured. Without Wi-Fi credentials it uses BLE. Use the ESP32 Arduino Core built-in BLE API (BLE.h); no separate BLE library is required. Install PubSubClient and Adafruit NeoPixel.",10.5f,C.Warn)
            T("Preset effects included in this firmware",11.5f,C.Muted,FontWeight.SemiBold)
            listOf(1 to "Rainbow", 2 to "Pulse", 3 to "Color Cycle", 4 to "Chase").forEach { (id, name) ->
                PillButton(if (id in enabledEffects) "✓ $name" else "＋ $name", 138.dp, {
                    enabledEffects = if (id in enabledEffects) enabledEffects - id else enabledEffects + id
                    generated = ""
                }, primary = id in enabledEffects)
            }
            candidates.forEachIndexed { index, candidate ->
                CandidateEditor(candidate,{ updated -> candidates=candidates.mapIndexed { i,v -> if(i==index) updated else v }; generated="" },{
                    if(candidates.size>1) candidates=candidates.filterIndexed { i,_->i!=index }
                    generated=""
                })
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                PillButton("Add candidate",130.dp,{
                    candidates=candidates+FirmwareCandidate(
                        id=((candidates.mapNotNull{it.id.toIntOrNull()}.maxOrNull()?:0)+1).toString(),
                        type="RGB",gpio="17",leds="64",name="RGB ${candidates.size+1}"
                    ); generated=""
                })
                PillButton("Generate code",150.dp,{
                    val result=runCatching { FirmwareCodeGenerator.generate(
                        deviceName, candidates, enabledEffects,
                        FirmwareCloudConfig(cloudHost, cloudPort, cloudOwnerKey, wifiSsid, wifiPassword)
                    ) }
                    generated=result.getOrNull().orEmpty()
                    error=result.exceptionOrNull()?.message.orEmpty()
                },primary=true)
            }
            if(error.isNotBlank()) T(error,11f,C.Danger)
            if(generated.isNotBlank()) {
                T("Generated upload-ready sketch",12f,C.Orange,FontWeight.SemiBold)
                T("Use the Copy button for the complete source. No separate BLE library is required: BLE is built into the selected ESP32 Arduino Core. Install Adafruit NeoPixel and PubSubClient; select ESP32 Dev Module, then upload.",11f,C.Muted)
                PillButton("Copy complete firmware code",230.dp,{
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(generated))
                },primary=true)
                T("Firmware source preview · select text if needed",11f,C.Muted)
                androidx.compose.foundation.text.selection.SelectionContainer {
                    androidx.compose.material3.Text(
                        text = generated,
                        color = C.Text,
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = androidx.compose.ui.unit.TextUnit(9.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        ),
                        modifier = Modifier.fillMaxWidth().height(240.dp).verticalScroll(rememberScrollState()),
                    )
                }
            }
            T("Device candidates and effect catalogue are sent by the firmware through BLE CAPS. The app lists only candidates belonging to currently connected devices.",10.5f,C.Warn)
        }
    }
}

@Composable
private fun CandidateEditor(candidate: FirmwareCandidate,onChange:(FirmwareCandidate)->Unit,onRemove:()->Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x12FFFFFF))
            .border(1.dp,C.Line,RoundedCornerShape(14.dp)).padding(9.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            T("Candidate",12f,C.Orange,FontWeight.SemiBold)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(9.dp)).background(Color(0xFF202330)).clickable{expanded=true}.padding(horizontal=12.dp,vertical=7.dp)) {
                    T(candidate.type,11f,weight=FontWeight.SemiBold)
                }
                androidx.compose.material3.DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                    listOf("RGB","SWITCH").forEach { type ->
                        androidx.compose.material3.DropdownMenuItem(text={T(type,13f)},onClick={
                            onChange(candidate.copy(type=type,leds=if(type=="RGB") "64" else "0"));expanded=false
                        })
                    }
                }
                Spacer(Modifier.width(8.dp))
                T("Remove",10.5f,C.Danger,modifier=Modifier.clickable(onClick=onRemove).padding(5.dp))
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)){ConfigInput("Candidate ID",candidate.id){onChange(candidate.copy(id=it))}}
            Box(Modifier.weight(1f)){ConfigInput("GPIO pin",candidate.gpio){onChange(candidate.copy(gpio=it))}}
            if(candidate.type=="RGB") Box(Modifier.weight(1f)){ConfigInput("LED count",candidate.leds){onChange(candidate.copy(leds=it))}}
        }
        ConfigInput("Candidate name",candidate.name){onChange(candidate.copy(name=it))}
    }
}

@Composable
private fun DevicesSheet(s: UiState, vm: ControlViewModel, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 58.dp).fillMaxWidth().height(520.dp)
                .clip(RoundedCornerShape(24.dp)).background(C.Card).border(1.dp, C.Line, RoundedCornerShape(24.dp))
                .padding(16.dp),
        ) {
            T("Devices", 17f, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(s.devices.filter { it.paired }) { d ->
                    DeviceRow(d, vm)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        T("Forget", 12f, C.Danger, modifier = Modifier.clickable { vm.forget(d.id) }.padding(4.dp))
                    }
                }
                if (s.devices.none { it.paired }) item { T("No paired devices yet. Open Scan to add one.", 13f, C.Muted) }
            }
        }
    }
}
