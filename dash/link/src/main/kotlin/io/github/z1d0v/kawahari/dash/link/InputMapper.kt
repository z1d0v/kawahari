package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.KeyAction
import io.github.z1d0v.kawahari.core.model.RawKeyEvent

/**
 * Maps H2 SX advertised handlebar key codes (12=SELECT, 14=BACK, 30=UP, 31=DOWN, plus Bosch
 * mySPIN focus-control fallbacks) to semantic [DashAction]s.
 *
 * Fires strictly on [KeyAction.RELEASE] / [KeyAction.CLICK] (ignoring [KeyAction.PRESS] and
 * [KeyAction.LONG_PRESS], which the bike firmware owns for Riding Mode / Home shortcuts) with
 * per-action bounce protection so a single physical click can never double-fire.
 */
class InputMapper(
    private val okCode: Int = 12,
    private val backCode: Int = 14,
    private val upCode: Int = 30,
    private val downCode: Int = 31,
    private val debounceNs: Long = 110_000_000L,
) {
    private var lastAction: DashAction? = null
    private var lastActionNs: Long = Long.MIN_VALUE

    fun map(event: RawKeyEvent): DashAction? {
        // The H2 SX sends PRESS + RELEASE pairs per tap and owns LONG_PRESS for Riding Mode / Home.
        if (event.action != KeyAction.RELEASE && event.action != KeyAction.CLICK) {
            return null
        }
        val mapped = when (event.keyCode) {
            upCode, KEYCODE_PREVIOUS, KEYCODE_DPAD_UP -> DashAction.UP
            downCode, KEYCODE_NEXT, KEYCODE_DPAD_DOWN -> DashAction.DOWN
            okCode, KEYCODE_OK -> DashAction.OK
            backCode, KEYCODE_BACK -> DashAction.BACK
            else -> null
        } ?: return null

        // Guard against a dash emitting both RELEASE and CLICK a few ms apart for one tap.
        if (mapped == lastAction &&
            lastActionNs != Long.MIN_VALUE &&
            (event.receivedAtNs - lastActionNs) in 0 until debounceNs
        ) {
            return null
        }
        lastAction = mapped
        lastActionNs = event.receivedAtNs
        return mapped
    }

    companion object {
        private const val KEYCODE_BACK = 4
        private const val KEYCODE_DPAD_UP = 19
        private const val KEYCODE_DPAD_DOWN = 20
        private const val KEYCODE_OK = 66
        private const val KEYCODE_PREVIOUS = 1002
        private const val KEYCODE_NEXT = 1003
    }
}
