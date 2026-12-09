package io.github.z1d0v.kawahari.dash.link

import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.KeyAction
import io.github.z1d0v.kawahari.core.model.RawKeyEvent

/**
 * Maps H2 SX advertised handlebar key codes (12, 14, 30, 31) to semantic [DashAction]s.
 * Exact physical-button mapping is to be confirmed in Phase 0.1 on the bike and can be
 * remapped here without touching navigation or UI code.
 */
class InputMapper(
    private val okCode: Int = 12,
    private val backCode: Int = 14,
    private val upCode: Int = 30,
    private val downCode: Int = 31,
) {
    fun map(event: RawKeyEvent): DashAction? {
        // Ignore long presses (owned by the bike's riding-mode / home shortcuts).
        if (event.action == KeyAction.LONG_PRESS || event.action == KeyAction.RELEASE) {
            return null
        }
        return when (event.keyCode) {
            upCode -> DashAction.UP
            downCode -> DashAction.DOWN
            okCode -> DashAction.OK
            backCode -> DashAction.BACK
            else -> null
        }
    }
}
