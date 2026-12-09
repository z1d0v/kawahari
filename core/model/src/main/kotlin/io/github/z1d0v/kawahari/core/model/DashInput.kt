package io.github.z1d0v.kawahari.core.model

enum class KeyAction {
    PRESS,
    RELEASE,
    CLICK,
    LONG_PRESS,
}

enum class DashAction {
    UP,
    DOWN,
    OK,
    BACK,
}

data class RawKeyEvent(
    val keyCode: Int,
    val action: KeyAction,
    val receivedAtNs: Long,
)
