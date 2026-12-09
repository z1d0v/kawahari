package io.github.z1d0v.kawahari.dash.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ReadOnlySafetyTest {

    private val forbiddenWriteOpcodes = setOf(
        0x00060000, // set riding settings
        0x000D0000, // set general settings (applied without dash confirmation!)
        0x01000000, // toggle mail icon
    )

    @Test
    fun `no forbidden write opcodes exist in ReadOnlyOemCommand`() {
        val defined = ReadOnlyOemCommand.entries.map { it.code }.toSet()
        for (forbidden in forbiddenWriteOpcodes) {
            assertFalse(
                "Forbidden write opcode 0x${forbidden.toString(16)} must never be compiled in",
                forbidden in defined,
            )
        }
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
