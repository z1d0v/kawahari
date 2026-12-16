package io.github.z1d0v.kawahari.core.model

object DirtyFlags {
    const val NONE = 0
    const val MAP = 1 shl 0
    const val HUD = 1 shl 1
    const val MENU = 1 shl 2
    const val THEME = 1 shl 3
    const val ALL = MAP or HUD or MENU or THEME
}
