package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Wire framing for Bosch mySPIN 2.0.9 screen protocol:
 *   Header (9 bytes, little-endian): [u8 type][4 zero bytes][u32 payloadLength]
 *   Payload: payloadLength bytes
 */
object DashProtocol {
    const val HEADER_SIZE = 9
    const val FRAMEBUFFER_HEADER_SIZE = 26
    const val MAX_PAYLOAD_BYTES = 8 * 1024 * 1024

    // Screen protocol packet types
    const val MSG_CLIENT_PROTOCOL_VERSION = 1
    const val MSG_SERVER_PROTOCOL_ACK = 2
    const val MSG_CLIENT_INIT = 11
    const val MSG_SERVER_INIT_ACK = 12
    const val MSG_SERVER_INIT = 14
    const val MSG_CLIENT_INIT_DONE = 17
    const val MSG_SERVER_INIT_DONE = 18
    const val MSG_OVERRIDE_COMPRESSION = 23
    const val MSG_OVERRIDE_COMPRESSION_ACK = 24
    const val MSG_FRAMEBUFFER_UPDATE_REQUEST = 25
    const val MSG_FRAMEBUFFER_UPDATE = 26
    const val MSG_CLIENT_STATE = 35
    const val MSG_SERVER_STATE = 36
    const val MSG_CLIENT_CUSTOM_DATA = 67
    const val MSG_SERVER_CUSTOM_DATA = 68
    const val MSG_CLIENT_SETTINGS = 69
    const val MSG_PING = 128
    const val MSG_PING_ACK = 129
    const val MSG_OEM_DATA = 161
    const val MSG_REQUEST = 162
    const val MSG_SET_MAX_FRAME_SIZE = 169

    const val COMPRESSION_JPEG = 1
    const val COMPRESSION_ZLIB = 2
    const val COMPRESSION_RAW = 4

    const val REQUEST_START_OEM_DATA = 6
    const val REQUEST_STOP_OEM_DATA = 7

    const val SERVER_STATE_LAUNCHER_APP = 4
    const val LAUNCHER_VISIBLE_FIRST = 1
    const val LAUNCHER_VISIBLE_OTHER = 2

    const val TIME_UTC = 4
    const val TIME_LOCAL = 6

    const val CUSTOM_STRING = 1
    const val CUSTOM_KEY = 5

    data class Packet(val type: Int, val payload: ByteArray)

    data class DashClientInit(
        val name: String,
        val width: Int,
        val height: Int,
        val physicalWidthMm: Int,
        val physicalHeightMm: Int,
        val capabilities: Long,
        val pixelFormat: Int,
        val pixelEndianness: Int,
        val compressionOverride: Long,
        val frameExtra: Int,
        val compressionSupported: Long,
        val keyCodes: IntArray,
    )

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

    // ---- mySPIN 2.0.9 binary payload builders ----

    fun encodePing(counter: Long): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(counter.toInt()).array()

    fun encodeServerProtocolAck(): ByteArray = byteArrayOf(1)

    fun encodeServerInitAck(): ByteArray = byteArrayOf(1)

    /** One soft key (1), server type 14, OS "Android", empty second string. */
    fun encodeServerInit(): ByteArray {
        val osBytes = "Android".toByteArray(StandardCharsets.UTF_8)
        val out = ByteArrayOutputStream(24)
        out.write(1) // soft-key count
        out.write(1) // key
        writeU32(out, 14L)
        out.write(1) // UTF-8
        writeU16(out, osBytes.size)
        out.write(osBytes)
        out.write(1) // UTF-8
        writeU16(out, 0)
        return out.toByteArray()
    }

    fun encodeServerInitDone(): ByteArray = byteArrayOf(1)

    fun encodeOverrideCompressionAck(): ByteArray = byteArrayOf(1)

    fun encodeServerState(type: Int, value: Int, screenId: Int = 0): ByteArray =
        ByteBuffer.allocate(6)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(type.toByte())
            .put(value.toByte())
            .putInt(screenId)
            .array()

    /** ServerCustomData (68) kind 2 (int64) clock in epoch seconds. */
    fun encodeTimeCustomData(subtype: Int, epochSeconds: Long): ByteArray =
        ByteBuffer.allocate(13)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(2.toByte())
            .putShort(subtype.toShort())
            .putShort(8.toShort())
            .putLong(epochSeconds)
            .array()

    /** Request (162) payload: u8 type, u32 0, u32 0 (9 bytes). */
    fun encodeRequest(type: Int): ByteArray =
        ByteBuffer.allocate(9)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(type.toByte())
            .putInt(0)
            .putInt(0)
            .array()

    /**
     * FramebufferUpdate (26) payload: 26-byte frame header + raw JPEG bytes.
     */
    fun encodeFramebufferUpdate(
        screenId: Int,
        width: Int,
        height: Int,
        dashInit: DashClientInit?,
        compression: Int,
        jpegBytes: ByteArray,
        length: Int,
    ): ByteArray {
        val w = dashInit?.width?.takeIf { it > 0 } ?: width
        val h = dashInit?.height?.takeIf { it > 0 } ?: height
        val pixelFmt = dashInit?.pixelFormat ?: 3
        val endianness = dashInit?.pixelEndianness ?: 2
        val extra = dashInit?.frameExtra ?: 0

        val out = ByteArray(FRAMEBUFFER_HEADER_SIZE + length)
        val buf = ByteBuffer.wrap(out, 0, FRAMEBUFFER_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(screenId)
        buf.put(1.toByte())           // rect count = 1
        buf.putShort(0)               // x
        buf.putShort(0)               // y
        buf.putShort(w.toShort())     // width
        buf.putShort(h.toShort())     // height
        buf.put(pixelFmt.toByte())
        buf.put(endianness.toByte())
        buf.putInt(compression)
        buf.put(extra.toByte())
        buf.put(100.toByte())         // scaleX %
        buf.put(100.toByte())         // scaleY %
        buf.putInt(length)
        System.arraycopy(jpegBytes, 0, out, FRAMEBUFFER_HEADER_SIZE, length)
        return out
    }

    /**
     * Parses a mySPIN 2.0.9 ClientInit (11) payload.
     */
    fun parseClientInit(payload: ByteArray): DashClientInit? = runCatching {
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val enc = buf.get().toInt() and 0xFF
        val nameLen = buf.short.toInt() and 0xFFFF
        val nameBytes = ByteArray(nameLen)
        buf.get(nameBytes)
        val name = String(nameBytes, if (enc == 2) StandardCharsets.ISO_8859_1 else StandardCharsets.UTF_8)

        val width = buf.short.toInt() and 0xFFFF
        val height = buf.short.toInt() and 0xFFFF
        val physW = buf.short.toInt() and 0xFFFF
        val physH = buf.short.toInt() and 0xFFFF
        val caps = buf.int.toLong() and 0xFFFFFFFFL
        val pixelFmt = buf.get().toInt() and 0xFF
        val endian = buf.get().toInt() and 0xFF
        val compOverride = buf.int.toLong() and 0xFFFFFFFFL
        val extra = buf.get().toInt() and 0xFF
        val compSupported = buf.int.toLong() and 0xFFFFFFFFL

        val customCount = if (buf.remaining() >= 1) buf.get().toInt() and 0xFF else 0
        repeat(customCount) { if (buf.remaining() >= 2) buf.short }

        val keyCount = if (buf.remaining() >= 1) buf.get().toInt() and 0xFF else 0
        val keys = IntArray(keyCount) { if (buf.remaining() >= 1) buf.get().toInt() and 0xFF else 0 }

        DashClientInit(
            name = name,
            width = width,
            height = height,
            physicalWidthMm = physW,
            physicalHeightMm = physH,
            capabilities = caps,
            pixelFormat = pixelFmt,
            pixelEndianness = endian,
            compressionOverride = compOverride,
            frameExtra = extra,
            compressionSupported = compSupported,
            keyCodes = keys,
        )
    }.getOrNull()

    /**
     * Serializes a read-only inner OEM command: [u32 command][u32 sequence][u32 length(0)].
     * Accepts only [ReadOnlyOemCommand] so write opcodes cannot be emitted.
     */
    fun encodeReadOnlyOemCommand(command: ReadOnlyOemCommand, sequence: Int = 0): ByteArray {
        return ByteBuffer.allocate(12)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command.code)
            .putInt(sequence)
            .putInt(0)
            .array()
    }

    /**
     * Wraps a read-only OEM command in the mySPIN OEMData (161) envelope:
     * [u32 key][u16 length][inner 12-byte OEM command].
     */
    fun encodeOemDataEnvelope(command: ReadOnlyOemCommand, sequence: Int = 0): ByteArray {
        val inner = encodeReadOnlyOemCommand(command, sequence)
        return ByteBuffer.allocate(6 + inner.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command.code)
            .putShort(inner.size.toShort())
            .put(inner)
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
     * Supports both the H2 SX binary BCD/reversed-hex layout (bytes 0..7 reversed, chars 7..11 + "-" + 12..15)
     * and ASCII fallback. Explicitly never extracts or retains the 17-character VIN.
     */
    fun extractPartNumberSafe(payload: ByteArray): String? {
        // 1. Real Kawasaki IDENTITY binary format: bytes 0..7 reversed -> 16 hex chars -> [7..11]-[12..15]
        if (payload.size >= 8) {
            val hex = buildString(16) {
                for (i in 7 downTo 0) {
                    val v = payload[i].toInt() and 0xFF
                    append(Character.forDigit((v ushr 4) and 0xF, 16))
                    append(Character.forDigit(v and 0xF, 16))
                }
            }
            val candidate = "${hex.substring(7, 12)}-${hex.substring(12, 16)}"
            if (Regex("""^\d{5}-\d{4}$""").matches(candidate) && candidate != "00000-0000") {
                return candidate
            }
        }
        // 2. Fallback: ASCII part number pattern (never matches 17-char alphanumeric VINs)
        val ascii = payload.map { b ->
            val c = b.toInt() and 0xFF
            if (c in 32..126) c.toChar() else ' '
        }.joinToString("")
        return Regex("""\b\d{5}-\d{4}\b""").find(ascii)?.value
    }

    private fun writeU16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun writeU32(out: ByteArrayOutputStream, v: Long) {
        out.write((v and 0xFF).toInt())
        out.write(((v ushr 8) and 0xFF).toInt())
        out.write(((v ushr 16) and 0xFF).toInt())
        out.write(((v ushr 24) and 0xFF).toInt())
    }
}
