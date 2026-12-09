package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import java.io.DataInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Wire framing for Bosch mySPIN 2.0.9 screen protocol:
 *   Header (9 bytes, little-endian): [u8 type][4 zero bytes][u32 payloadLength]
 *   Payload: payloadLength bytes
 */
object DashProtocol {
    const val HEADER_SIZE = 9
    const val MAX_PAYLOAD_BYTES = 2 * 1024 * 1024

    // Screen protocol packet types
    const val MSG_CLIENT_PROTOCOL_VERSION = 1
    const val MSG_SERVER_PROTOCOL_ACK = 2
    const val MSG_CLIENT_INIT = 11
    const val MSG_SERVER_INIT_ACK = 12
    const val MSG_SERVER_INIT = 14
    const val MSG_CLIENT_INIT_DONE = 17
    const val MSG_SERVER_INIT_DONE = 18
    const val MSG_FRAMEBUFFER_UPDATE_REQUEST = 25
    const val MSG_FRAMEBUFFER_UPDATE = 26
    const val MSG_CLIENT_CUSTOM_DATA = 67
    const val MSG_PING = 128
    const val MSG_OEM_DATA = 161
    const val MSG_REQUEST = 162

    data class Packet(val type: Int, val payload: ByteArray)

    fun readPacket(input: DataInputStream): Packet {
        val header = ByteArray(HEADER_SIZE)
        input.readFully(header)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val type = buf.get().toInt() and 0xFF
        buf.int // 4 reserved zero bytes
        val length = buf.int
        require(length in 0..MAX_PAYLOAD_BYTES) { "Invalid packet length: $length for type $type" }
        val payload = ByteArray(length)
        if (length > 0) {
            input.readFully(payload)
        }
        return Packet(type, payload)
    }

    fun writePacket(output: OutputStream, type: Int, payload: ByteArray, offset: Int = 0, length: Int = payload.size) {
        val header = ByteArray(HEADER_SIZE)
        val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(type.toByte())
        buf.putInt(0)
        buf.putInt(length)
        output.write(header)
        if (length > 0) {
            output.write(payload, offset, length)
        }
        output.flush()
    }

    /**
     * Serializes a read-only OEMData (161) payload: [u32 command][u32 sequence][u32 length].
     * Accepts only [ReadOnlyOemCommand] so write opcodes cannot be emitted.
     */
    fun encodeReadOnlyOemCommand(command: ReadOnlyOemCommand, sequence: Int): ByteArray {
        return ByteBuffer.allocate(12)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command.code)
            .putInt(sequence)
            .putInt(0)
            .array()
    }

    /**
     * Parses a 33 x int32 LIVE_DATA (0x300) payload into a [BikeTelemetry] snapshot.
     * Field indices match verified Kawasaki H2 SX SE OEMData layout (i1=odometer, i2=coolant,
     * i13=rpm, i14=wheel speed, i16=lean*0.1, i20=throttle, i21=boost, i22=gear).
     */
    fun parseLiveData(payload: ByteArray, previous: BikeTelemetry, timestampMs: Long): BikeTelemetry? {
        if (payload.size < 33 * 4) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val fields = IntArray(33) { buf.int }
        val odo = fields[1].takeIf { it > 0 } ?: previous.odometerKm
        return previous.copy(
            instantConsumptionLPer100Km = fields[0] * 0.1f,
            odometerKm = odo,
            coolantTempC = fields[2],
            rpm = fields[13].coerceAtLeast(0),
            wheelSpeedKmh = fields[14].coerceAtLeast(0),
            leanAngleDeg = fields[16] * 0.1f,
            throttlePct = fields[20],
            boostPct = fields[21],
            gear = fields[22],
            timestampMs = timestampMs,
        )
    }

    /**
     * Extracts safe, non-VIN hardware part number (e.g. "25036-0039") from an IDENTITY (0x03000000) reply.
     * Explicitly never extracts or retains the 17-character VIN.
     */
    fun extractPartNumberSafe(payload: ByteArray): String? {
        val ascii = payload.map { b ->
            val c = b.toInt() and 0xFF
            if (c in 32..126) c.toChar() else ' '
        }.joinToString("")
        return Regex("""\b\d{5}-\d{4}\b""").find(ascii)?.value
    }
}
