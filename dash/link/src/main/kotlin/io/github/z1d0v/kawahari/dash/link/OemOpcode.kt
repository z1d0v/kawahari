package io.github.z1d0v.kawahari.dash.link

/**
 * Exhaustive set of OEM sub-channel opcodes Kawahari is permitted to emit.
 *
 * SAFETY INVARIANT (Read-Only by Construction):
 * Write opcodes (0x00060000 set riding settings, 0x000D0000 set general settings,
 * 0x01000000 mail icon) MUST NEVER appear in this enum or anywhere in :dash:link.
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

object IncomingOemReply {
    const val LIVE_DATA = 0x00000300
    const val FAULT_CODE = 0x00000600
    const val INFO = 0x00020000
    const val SERVICE = 0x00040000
    const val RIDING_SETTINGS = 0x00070000
    const val STATUS = 0x000B0000
    const val GENERAL_SETTINGS = 0x000E0000
    const val IDENTITY = 0x03000000
}
