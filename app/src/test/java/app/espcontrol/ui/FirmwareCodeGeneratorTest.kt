package app.espcontrol.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareCodeGeneratorTest {
    @Test
    fun acceptsSupportedEsp32OutputPins() {
        val source = FirmwareCodeGenerator.generate(
            deviceName = "Test ESP32",
            candidates = listOf(FirmwareCandidate("1", "SWITCH", "13", "0", "Relay")),
        )
        assertTrue(source.contains("{SWITCH_KIND, 1, 13, 0, \"Relay\"}"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInputOnlyGpioPins() {
        FirmwareCodeGenerator.generate(
            deviceName = "Test ESP32",
            candidates = listOf(FirmwareCandidate("1", "SWITCH", "34", "0", "Relay")),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsServerAddressContainingPort() {
        FirmwareCodeGenerator.generate(
            deviceName = "Test ESP32",
            candidates = listOf(FirmwareCandidate("1", "SWITCH", "13", "0", "Relay")),
            cloud = FirmwareCloudConfig(
                host = "broker.example.com:8883",
                port = "8883",
                ownerKey = "test-owner",
                wifiSsid = "PhoneHotspot",
            ),
        )
    }
}
