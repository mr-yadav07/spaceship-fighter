package app.espcontrol.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProtocolV2Test {
    @Test
    fun frameRoundTripsWaterLevelPayload() {
        val payload = byteArrayOf(73, 1, 10, 0, 0, 0, 20, 0, 0, 0, 30, 0, 0, 0)
        val decoded = ProtocolV2.decode(ProtocolV2.encode(ProtocolV2.WATER_LEVEL, payload))
        requireNotNull(decoded)
        assertEquals(ProtocolV2.WATER_LEVEL, decoded.type)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun rejectsFrameWithIncorrectPayloadLength() {
        val frame = ProtocolV2.encode(ProtocolV2.WATER_LEVEL, ByteArray(14))
        val malformed = frame.copyOf(frame.size - 1)
        assertNull(ProtocolV2.decode(malformed))
    }

    @Test
    fun parsesLittleEndianTelemetryAndUnknownSentinels() {
        val payload = byteArrayOf(
            68, 1,
            0x78, 0x56, 0x34, 0x12,
            0xEF.toByte(), 0xCD.toByte(), 0xAB.toByte(), 0x89.toByte(),
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
        )
        val telemetry = ProtocolV2.parseWaterLevel(payload)
        requireNotNull(telemetry)
        assertEquals(68, telemetry.levelPercent)
        assertEquals(true, telemetry.motorOn)
        assertEquals(0x12345678L, telemetry.lastMotorOnAgoSeconds)
        assertEquals(0x89ABCDEFL, telemetry.motorRuntimeSeconds)
        assertEquals(0xFFFFFFFFL, telemetry.remainingFillSeconds)
    }

    @Test
    fun rejectsInvalidWaterLevelAndMotorState() {
        val badLevel = ByteArray(14).apply { this[0] = 101 }
        val badMotor = ByteArray(14).apply { this[1] = 2 }
        assertNull(ProtocolV2.parseWaterLevel(badLevel))
        assertNull(ProtocolV2.parseWaterLevel(badMotor))
        assertNull(ProtocolV2.parseWaterLevel(ByteArray(13)))
    }
}
