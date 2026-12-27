package io.github.z1d0v.kawahari.dash.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import java.util.TimeZone

class ReadOnlySafetyTest {

    private val forbiddenReadOnlyEnumOpcodes = setOf(
        0x00060000, // set riding/powertrain/KECS settings — permanently forbidden
        0x000D0000, // set general settings — never in ReadOnlyOemCommand; strictly gated behind clock-only encoder
        0x01000000, // toggle mail icon — permanently forbidden
    )

    @Test
    fun `no write opcodes exist in ReadOnlyOemCommand`() {
        val defined = ReadOnlyOemCommand.entries.map { it.code }.toSet()
        for (forbidden in forbiddenReadOnlyEnumOpcodes) {
            assertFalse(
                "Write opcode 0x${forbidden.toString(16)} must never be in ReadOnlyOemCommand",
                forbidden in defined,
            )
        }
    }

    @Test
    fun `clock-only encoder refuses invalid fields and already-synced clock`() {
        val badYear = intArrayOf(1, 2, 27, 12, 1999, 14, 30, 0, 1, 0, 0, 21)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 27, 14, 30, 0)
        }
        assertNull(DashProtocol.encodeClockOnlyGeneralSettings(badYear, cal))

        val alreadySynced = intArrayOf(1, 2, 27, 12, 2026, 14, 30, 0, 1, 0, 0, 21)
        assertNull(DashProtocol.encodeClockOnlyGeneralSettings(alreadySynced, cal))
    }

    @Test
    fun `clock-only encoder updates ONLY date and time while preserving all units and shift lamp`() {
        // Bike has DD/MM/YYYY (1), 24h (2), stale clock 2026-10-15 09:05, km (0), L/100km (1), C (0), bar (1), shift 21 (8000 rpm)
        val fromBike = intArrayOf(1, 2, 15, 10, 2026, 9, 5, 0, 1, 0, 1, 21)
        val phoneNow = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 27, 14, 42, 0)
        }

        val envelope = DashProtocol.encodeClockOnlyGeneralSettings(fromBike, phoneNow)
        assertNotNull(envelope)
        assertEquals(66, envelope!!.size) // 6-byte OEMData envelope + 12-byte inner header + 48-byte payload

        val buf = ByteBuffer.wrap(envelope).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x000D0000, buf.int) // outer key
        assertEquals(60, buf.short.toInt()) // inner length
        assertEquals(0x000D0000, buf.int) // inner command
        assertEquals(0, buf.int) // sequence
        assertEquals(48, buf.int) // payload bytes
        val written = IntArray(12) { buf.int }

        // Non-clock fields preserved verbatim
        assertEquals(1, written[DashProtocol.GS_DATE_FORMAT])
        assertEquals(2, written[DashProtocol.GS_CLOCK_FORMAT])
        assertEquals(0, written[DashProtocol.GS_UNIT_DISTANCE])
        assertEquals(1, written[DashProtocol.GS_UNIT_MILEAGE])
        assertEquals(0, written[DashProtocol.GS_UNIT_TEMPERATURE])
        assertEquals(1, written[DashProtocol.GS_UNIT_TYRE])
        assertEquals(21, written[DashProtocol.GS_SHIFT_LAMP])

        // Clock fields updated to phoneNow
        assertEquals(27, written[DashProtocol.GS_DAY])
        assertEquals(12, written[DashProtocol.GS_MONTH])
        assertEquals(2026, written[DashProtocol.GS_YEAR])
        assertEquals(14, written[DashProtocol.GS_HOUR])
        assertEquals(42, written[DashProtocol.GS_MINUTE])
    }

    @Test
    fun `clock-only encoder respects 12h clock format`() {
        val fromBike12h = intArrayOf(2, 0, 27, 12, 2026, 1, 10, 1, 2, 1, 2, 0)
        val phoneNow = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 27, 15, 45, 0) // 3:45 PM -> hour 3 in 12h mode
        }
        val envelope = DashProtocol.encodeClockOnlyGeneralSettings(fromBike12h, phoneNow)
        assertNotNull(envelope)
        val buf = ByteBuffer.wrap(envelope!!, 18, 48).order(ByteOrder.LITTLE_ENDIAN)
        val written = IntArray(12) { buf.int }
        assertEquals(0, written[DashProtocol.GS_CLOCK_FORMAT])
        assertEquals(3, written[DashProtocol.GS_HOUR])
        assertEquals(45, written[DashProtocol.GS_MINUTE])
    }

    @Test
    fun `clock-only encoder syncs battery-reset year 2000 and unexpected unit enums`() {
        // Battery-reset dash year 2000 + non-standard clockFmt=1 + unexpected tyreUnit=9 -> still syncs date/time safely!
        val batteryResetBike = intArrayOf(5, 1, 1, 1, 2000, 19, 36, 0, 1, 0, 9, 99)
        val phoneNow = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 27, 15, 16, 0)
        }
        val envelope = DashProtocol.encodeClockOnlyGeneralSettings(batteryResetBike, phoneNow)
        assertNotNull(envelope)
        val buf = ByteBuffer.wrap(envelope!!, 18, 48).order(ByteOrder.LITTLE_ENDIAN)
        val written = IntArray(12) { buf.int }
        assertEquals(27, written[DashProtocol.GS_DAY])
        assertEquals(12, written[DashProtocol.GS_MONTH])
        assertEquals(2026, written[DashProtocol.GS_YEAR])
        assertEquals(15, written[DashProtocol.GS_HOUR])
        assertEquals(16, written[DashProtocol.GS_MINUTE])
        // Preserves unknown unit/format fields byte-for-byte
        assertEquals(5, written[DashProtocol.GS_DATE_FORMAT])
        assertEquals(1, written[DashProtocol.GS_CLOCK_FORMAT])
        assertEquals(9, written[DashProtocol.GS_UNIT_TYRE])
        assertEquals(99, written[DashProtocol.GS_SHIFT_LAMP])
    }

    @Test
    fun `packet framing round-trips cleanly in little-endian`() {
        val payload = DashProtocol.encodeReadOnlyOemCommand(ReadOnlyOemCommand.START_LIVE_DATA, sequence = 7)
        val out = ByteArrayOutputStream()
        DashProtocol.writePacket(out, DashProtocol.MSG_OEM_DATA, payload)

        val decoded = DashProtocol.readPacket(DataInputStream(ByteArrayInputStream(out.toByteArray())))
        assertEquals(DashProtocol.MSG_OEM_DATA, decoded.type)
        assertEquals(12, decoded.payload.size)

        val buf = ByteBuffer.wrap(decoded.payload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x00000100, buf.int)
        assertEquals(7, buf.int)
        assertEquals(0, buf.int)
    }
}
