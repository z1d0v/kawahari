package io.github.z1d0v.kawahari.dash.link

/**
 * Exhaustive set of read-only OEM sub-channel opcodes Kawahari queries during normal operation.
 *
 * SAFETY INVARIANT:
 * Powertrain / suspension / riding-mode write opcode (0x00060000) and mail icon write (0x01000000)
 * MUST NEVER appear anywhere in :dash:link.
 *
 * The sole optional write permitted in Kawahari is [CLOCK_ONLY_GENERAL_SETTINGS_WRITE] (0x000D0000),
 * strictly gated behind [DashProtocol.encodeClockOnlyGeneralSettings] (opt-in preference, stationary
 * bike, fresh validated 0x000E0000 read, modifying ONLY day/month/year/hour/minute while echoing
 * every unit, format, and shift-lamp field untouched).
 */
enum class ReadOnlyOemCommand(val code: Int) {
    START_LIVE_DATA(0x00000100),
    STOP_LIVE_DATA(0x00000200),
    START_FAULT_CODES(0x00000400),
    STOP_FAULT_CODES(0x00000500),
    READ_INFO(0x00010000),
    READ_SERVICE(0x00030000),
    READ_RIDING_SETTINGS(0x00050000),
    READ_STATUS(0x000A0000),
    READ_GENERAL_SETTINGS(0x000C0000),
    READ_IDENTITY(0x02000000),
}

internal const val CLOCK_ONLY_GENERAL_SETTINGS_WRITE = 0x000D0000

object IncomingOemReply {
    const val LIVE_DATA = 0x00000300
    const val FAULT_CODE = 0x00000600
    const val INFO = 0x00020000
    const val SERVICE = 0x00040000
    const val RIDING_SETTINGS = 0x00070000
    const val RIDING_SETTINGS_ERROR = 0x00090000
    const val STATUS = 0x000B0000
    const val GENERAL_SETTINGS = 0x000E0000
    const val GENERAL_SETTINGS_RESULT = 0x000F0000
    const val IDENTITY = 0x03000000
}
