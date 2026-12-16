package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DashProtocolTest {

    @Test
    fun `packet write and read round-trips little-endian 9-byte header and payload`() {
        val payload = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55)
        val out = ByteArrayOutputStream()
        DashProtocol.writePacket(out, DashProtocol.MSG_FRAMEBUFFER_UPDATE, payload)

        val wire = out.toByteArray()
        assertEquals(DashProtocol.HEADER_SIZE + payload.size, wire.size)
        assertEquals(DashProtocol.MSG_FRAMEBUFFER_UPDATE, wire[0].toInt() and 0xFF)

        val decoded = DashProtocol.readPacket(DataInputStream(ByteArrayInputStream(wire)))
        assertEquals(DashProtocol.MSG_FRAMEBUFFER_UPDATE, decoded.type)
        assertArrayEquals(payload, decoded.payload)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `readPacket rejects corrupted oversized payload length`() {
        val badHeader = ByteBuffer.allocate(DashProtocol.HEADER_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(DashProtocol.MSG_OEM_DATA.toByte())
            .putInt(0)
            .putInt(DashProtocol.MAX_PAYLOAD_BYTES + 1024)
            .array()
        DashProtocol.readPacket(DataInputStream(ByteArrayInputStream(badHeader)))
    }

    @Test
    fun `encodeReadOnlyOemCommand writes 12-byte little-endian command and sequence`() {
        val raw = DashProtocol.encodeReadOnlyOemCommand(ReadOnlyOemCommand.START_LIVE_DATA, sequence = 42)
        assertEquals(12, raw.size)
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x00000100, buf.int)
        assertEquals(42, buf.int)
        assertEquals(0, buf.int)
    }

    @Test
    fun `parseLiveData decodes verified H2 SX SE OEM fields cleanly`() {
        val buf = ByteBuffer.allocate(33 * 4).order(ByteOrder.LITTLE_ENDIAN)
        val fields = IntArray(33)
        fields[0] = 64        // 6.4 L/100km instant
        fields[1] = 14_820    // odometer km
        fields[2] = 84        // coolant C
        fields[13] = 7_600    // RPM
        fields[14] = 132      // wheel speed km/h
        fields[16] = -315     // -31.5 deg left lean
        fields[20] = 48       // throttle %
        fields[21] = 62       // supercharger boost %
        fields[22] = 4        // 4th gear
        fields.forEach { buf.putInt(it) }

        val telemetry = DashProtocol.parseLiveData(buf.array(), BikeTelemetry(), timestampMs = 123456L)
        assertNotNull(telemetry)
        telemetry!!
        assertEquals(6.4f, telemetry.instantConsumptionLPer100Km!!, 0.01f)
        assertEquals(14_820, telemetry.odometerKm)
        assertEquals(84, telemetry.coolantTempC)
        assertEquals(7_600, telemetry.rpm)
        assertEquals(132, telemetry.wheelSpeedKmh)
        assertEquals(-31.5f, telemetry.leanAngleDeg, 0.01f)
        assertEquals(48, telemetry.throttlePct)
        assertEquals(62, telemetry.boostPct)
        assertEquals(4, telemetry.gear)
        assertEquals("4", telemetry.gearLabel)
    }

    @Test
    fun `extractPartNumberSafe extracts dash part number and never leaks VIN`() {
        val simulatedIdentity = "KAWASAKI\u0000JKBZXT029RA001234\u0000PN:25036-0039\u0000MY24".toByteArray()
        val part = DashProtocol.extractPartNumberSafe(simulatedIdentity)
        assertEquals("25036-0039", part)
        assertFalse(part!!.contains("JKB"))
    }

    @Test
    fun `extractPartNumberSafe returns null when only VIN is present`() {
        val onlyVin = "JKBZXT029RA001234".toByteArray()
        assertNull(DashProtocol.extractPartNumberSafe(onlyVin))
    }

    @Test
    fun `H2 SX 19L arrival fuel estimate warns accurately on long rides`() {
        val fullTank = BikeTelemetry(fuelBars = 6, fuelMaxBars = 6, avgConsumptionLPer100Km = 6.2f)
        val shortRide = fullTank.estimateArrivalFuel(100_000) // 100 km -> 6.2 L used, 12.8 L left
        assertFalse(shortRide.needsFuelStop)
        assertTrue(shortRide.remainingLiters in 12.5f..13.1f)
        assertTrue(shortRide.remainingRangeKm > 180)

        val longRide = fullTank.estimateArrivalFuel(290_000) // 290 km -> ~18.0 L used, ~1.0 L left (< 3.2 L reserve)
        assertTrue(longRide.needsFuelStop)
        assertTrue(longRide.remainingLiters < BikeTelemetry.RESERVE_WARNING_LITERS)
    }
}
