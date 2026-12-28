package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.BikeMarketRegion
import io.github.z1d0v.kawahari.core.model.BikeRidingSetup
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.BikeTrim
import io.github.z1d0v.kawahari.core.model.BikeUnitSettings
import io.github.z1d0v.kawahari.core.model.DistanceUnit
import io.github.z1d0v.kawahari.core.model.FuelEconomyUnit
import io.github.z1d0v.kawahari.core.model.TemperatureUnit
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale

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

    // ---- GENERAL_SETTINGS (0x000E0000) & Strictly Clock-Only Sync (0x000D0000) ----

    const val GS_DATE_FORMAT = 0
    const val GS_CLOCK_FORMAT = 1
    const val GS_DAY = 2
    const val GS_MONTH = 3
    const val GS_YEAR = 4
    const val GS_HOUR = 5
    const val GS_MINUTE = 6
    const val GS_UNIT_DISTANCE = 7
    const val GS_UNIT_MILEAGE = 8
    const val GS_UNIT_TEMPERATURE = 9
    const val GS_UNIT_TYRE = 10
    const val GS_SHIFT_LAMP = 11
    const val GS_FIELD_COUNT = 12
    const val GS_CLOCK_24H = 2

    fun parseGeneralSettings(payload: ByteArray): IntArray? {
        if (payload.size < GS_FIELD_COUNT * 4) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        return IntArray(GS_FIELD_COUNT) { buf.int }
    }

    /**
     * Hardware sanity check before attempting a clock-only write:
     * validates calendar/time ranges (including battery-reset clocks from year 2000+)
     * without rejecting benign firmware enum variations in non-clock unit/format slots,
     * since all non-clock fields are cloned byte-for-byte from the bike's fresh read.
     */
    fun isValidGeneralSettings(fields: IntArray): Boolean {
        if (fields.size < GS_FIELD_COUNT) return false
        return fields[GS_DAY] in 1..31 &&
            fields[GS_MONTH] in 1..12 &&
            fields[GS_YEAR] in 2000..2099 &&
            fields[GS_HOUR] in 0..23 &&
            fields[GS_MINUTE] in 0..59
    }

    private fun is24HourClock(fields: IntArray): Boolean =
        fields[GS_CLOCK_FORMAT] != 0 || fields[GS_HOUR] > 12

    fun clockDiffersFromPhone(fields: IntArray, now: Calendar = Calendar.getInstance()): Boolean {
        if (!isValidGeneralSettings(fields)) return false
        val targetDay = now.get(Calendar.DAY_OF_MONTH)
        val targetMonth = now.get(Calendar.MONTH) + 1
        val targetYear = now.get(Calendar.YEAR).coerceAtLeast(2022)
        val is24h = is24HourClock(fields)
        val targetHour = now.get(if (is24h) Calendar.HOUR_OF_DAY else Calendar.HOUR)
        val targetMinute = now.get(Calendar.MINUTE)
        return fields[GS_YEAR] != targetYear ||
            fields[GS_MONTH] != targetMonth ||
            fields[GS_DAY] != targetDay ||
            fields[GS_HOUR] != targetHour ||
            fields[GS_MINUTE] != targetMinute
    }

    /**
     * Builds a strictly clock-only SET_GENERAL_SETTINGS (0x000D0000) mySPIN OEMData (161) envelope.
     * Returns null if:
     *  - [currentFields] fails hardware bounds validation, OR
     *  - the bike's clock & date already match [now].
     *
     * Every non-clock field (date format, 12h/24h, units, shift-lamp RPM) is copied byte-for-byte
     * from the bike's fresh read so nothing except day/month/year/hour/minute can ever change.
     */
    fun encodeClockOnlyGeneralSettings(
        currentFields: IntArray,
        now: Calendar = Calendar.getInstance(),
    ): ByteArray? {
        if (!isValidGeneralSettings(currentFields)) return null
        if (!clockDiffersFromPhone(currentFields, now)) return null

        val updated = currentFields.copyOf(GS_FIELD_COUNT)
        val is24h = is24HourClock(updated)
        updated[GS_DAY] = now.get(Calendar.DAY_OF_MONTH)
        updated[GS_MONTH] = now.get(Calendar.MONTH) + 1
        updated[GS_YEAR] = now.get(Calendar.YEAR).coerceAtLeast(2022)
        updated[GS_HOUR] = now.get(if (is24h) Calendar.HOUR_OF_DAY else Calendar.HOUR)
        updated[GS_MINUTE] = now.get(Calendar.MINUTE)

        val innerPayloadBytes = GS_FIELD_COUNT * 4
        val innerSize = 12 + innerPayloadBytes
        val out = ByteBuffer.allocate(6 + innerSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(CLOCK_ONLY_GENERAL_SETTINGS_WRITE)
        out.putShort(innerSize.toShort())
        out.putInt(CLOCK_ONLY_GENERAL_SETTINGS_WRITE)
        out.putInt(0) // sequence
        out.putInt(innerPayloadBytes)
        for (v in updated) out.putInt(v)
        return out.array()
    }

    fun formatDashClock(fields: IntArray): String? {
        if (!isValidGeneralSettings(fields)) return null
        val y = fields[GS_YEAR]
        val mo = fields[GS_MONTH]
        val d = fields[GS_DAY]
        val h = fields[GS_HOUR]
        val mi = fields[GS_MINUTE]
        val is24h = is24HourClock(fields)
        val hourDisp = if (!is24h && h == 0) 12 else h
        val suffix = if (is24h) "" else " (12h)"
        return String.format(Locale.US, "%04d-%02d-%02d %02d:%02d%s", y, mo, d, hourDisp, mi, suffix)
    }

    fun formatShiftLampRpm(raw: Int): String? {
        if (raw !in 0..37) return null
        return if (raw == 0) "Off" else String.format(Locale.US, "%,d rpm", 3000 + (raw - 1) * 250)
    }

    /**
     * Decodes cluster distance, fuel-economy, and temperature unit preferences from a validated
     * GENERAL_SETTINGS (0x000E0000) reply so Kawahari can automatically match the bike's dash units
     * across EU/UK, US/North America, and Japan models.
     */
    fun parseGeneralSettingsUnits(fields: IntArray): BikeUnitSettings? {
        if (fields.size < GS_FIELD_COUNT) return null
        val distance = when (fields[GS_UNIT_DISTANCE]) {
            0 -> DistanceUnit.KM
            1 -> DistanceUnit.MILES
            else -> return null
        }
        val fuelEconomy = when (fields[GS_UNIT_MILEAGE]) {
            0 -> FuelEconomyUnit.KM_PER_L
            1 -> FuelEconomyUnit.L_PER_100KM
            2 -> FuelEconomyUnit.MPG_US
            3 -> FuelEconomyUnit.MPG_UK
            else -> if (distance == DistanceUnit.MILES) FuelEconomyUnit.MPG_US else FuelEconomyUnit.L_PER_100KM
        }
        val temperature = when (fields[GS_UNIT_TEMPERATURE]) {
            0 -> TemperatureUnit.CELSIUS
            1 -> TemperatureUnit.FAHRENHEIT
            else -> TemperatureUnit.CELSIUS
        }
        return BikeUnitSettings(
            distance = distance,
            fuelEconomy = fuelEconomy,
            temperature = temperature,
        )
    }

    /**
     * Infers the likely regional specification (EU/UK, North America, Japan) from zero-VIN
     * GENERAL_SETTINGS unit, date-format, and clock-format fields.
     */
    fun inferMarketRegion(fields: IntArray): BikeMarketRegion {
        if (fields.size < GS_FIELD_COUNT) return BikeMarketRegion.UNKNOWN
        val dateFmt = fields[GS_DATE_FORMAT]
        val dist = fields[GS_UNIT_DISTANCE]
        val mileage = fields[GS_UNIT_MILEAGE]
        val temp = fields[GS_UNIT_TEMPERATURE]
        return when {
            temp == 1 || mileage == 2 || (dateFmt == 2 && dist == 1) -> BikeMarketRegion.NORTH_AMERICA
            dateFmt == 0 && mileage == 0 && dist == 0 -> BikeMarketRegion.JAPAN
            dateFmt == 1 || mileage == 1 || mileage == 3 -> BikeMarketRegion.EU_UK
            else -> BikeMarketRegion.OTHER
        }
    }

    /**
     * Distinguishes H2 SX SE (Showa KECS Skyhook electronic suspension) from Base H2 SX
     * (mechanical Showa suspension, no KECS payload) using strictly read-only RIDING_SETTINGS data.
     */
    fun inferTrim(setup: BikeRidingSetup?, previous: BikeTrim = BikeTrim.UNKNOWN): BikeTrim = when {
        setup == null || !setup.hasAnyData -> previous
        setup.hasKecsData -> BikeTrim.H2_SX_SE
        else -> BikeTrim.H2_SX_BASE
    }

    /**
     * Parses a RIDING_SETTINGS (0x00070000) reply into a read-only [BikeRidingSetup].
     * Tolerates both full 16 x int32 SE payloads (with KECS Skyhook indices i4, i5, i7..i12)
     * and shorter/zeroed non-SE Base H2 SX payloads (>= 7 ints: mode/power/KTRC/KQS/KEBC only).
     */
    fun parseRidingSetup(payload: ByteArray): BikeRidingSetup? {
        if (payload.size < 7 * 4) return null
        val count = (payload.size / 4).coerceAtMost(16)
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val f = IntArray(16) { idx -> if (idx < count) buf.int else 0 }
        fun signedDamping(v: Int): String? = when (v) {
            in 1..11 -> {
                val click = v - 6
                if (click > 0) "+$click" else click.toString()
            }
            else -> null
        }
        val setup = BikeRidingSetup(
            ridingMode = when (f[6]) {
                1 -> "Sport"
                2 -> "Road"
                3 -> "Rain"
                4 -> "Rider"
                else -> null
            },
            powerMode = when (f[1]) {
                1 -> "Full"
                2 -> "Medium"
                3 -> "Low"
                else -> null
            },
            ktrcLevel = when (f[0]) {
                1 -> "Off"
                2 -> "1"
                3 -> "2"
                4 -> "3"
                else -> null
            },
            kqsEnabled = when (f[2]) {
                1 -> "Off"
                2 -> "On"
                else -> null
            },
            kebcMode = when (f[3]) {
                1 -> "Off"
                2, 3 -> "Light"
                else -> null
            },
            kecsMode = when (f[7]) {
                1 -> "Hard"
                2 -> "Normal"
                3 -> "Soft"
                else -> null
            },
            kecsPreload = when (f[5]) {
                1 -> "Rider"
                2 -> "Rider + Luggage"
                3 -> "Rider + Pass. + Lugg."
                else -> null
            },
            kecsLoadAdjust = signedDamping(f[4]),
            frontCompression = signedDamping(f[8]),
            frontRebound = signedDamping(f[9]),
            rearCompression = signedDamping(f[10]),
            rearRebound = signedDamping(f[11]),
            riderLoadMode = when (f[12]) {
                1 -> "Solo"
                2 -> "With passenger"
                else -> null
            },
        )
        return setup.takeIf { it.hasAnyData }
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
