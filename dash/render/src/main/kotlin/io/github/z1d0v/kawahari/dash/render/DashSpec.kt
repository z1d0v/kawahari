package io.github.z1d0v.kawahari.dash.render

import io.github.z1d0v.kawahari.core.model.ResolvedTheme

object DashSpec {
    const val WIDTH = 864
    const val HEIGHT = 320
    const val STATUS_BAR_HEIGHT = 40
    const val MAP_HEIGHT_WITH_BAR = HEIGHT - STATUS_BAR_HEIGHT

    // Kawasaki H2 SX stock cluster palette
    const val COLOR_BLACK = 0xFF000000.toInt()
    const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    const val COLOR_LIME = 0xFF52B030.toInt()
    const val COLOR_DEEP_GREEN = 0xFF0C7A3C.toInt()
    const val COLOR_REDLINE = 0xFFE43C24.toInt()
    const val COLOR_AMBER = 0xFFE4902F.toInt()
    const val COLOR_ROUTE_CYAN = 0xFF39C5F4.toInt()
    const val COLOR_ROUTE_CASING = 0xFF092A38.toInt()

    const val JPEG_QUALITY_MAP = 74
    const val JPEG_QUALITY_MAP_MOTION = 62
    const val JPEG_QUALITY_MAP_STATIC = 80
    const val JPEG_QUALITY_MENU = 68
}

data class DashPalette(
    val mapBg: Int,
    val roadMinor: Int,
    val roadMajor: Int,
    val cardBg: Int,
    val cardImminentBg: Int,
    val cardText: Int,
    val cardSubtext: Int,
    val menuBg: Int,
    val menuRowBg: Int,
) {
    companion object {
        val NIGHT = DashPalette(
            mapBg = 0xFF0C1219.toInt(),
            roadMinor = 0xFF1D2733.toInt(),
            roadMajor = 0xFF2B3A4B.toInt(),
            cardBg = 0xF0151C24.toInt(),
            cardImminentBg = DashSpec.COLOR_DEEP_GREEN,
            cardText = DashSpec.COLOR_WHITE,
            cardSubtext = 0xFF9AA8B6.toInt(),
            menuBg = 0xFF0A0F14.toInt(),
            menuRowBg = 0xFF18222C.toInt(),
        )

        val DAY = DashPalette(
            mapBg = 0xFFE8ECEF.toInt(),
            roadMinor = 0xFFCBD4DC.toInt(),
            roadMajor = 0xFFFFFFFF.toInt(),
            cardBg = 0xF2151C24.toInt(),
            cardImminentBg = DashSpec.COLOR_DEEP_GREEN,
            cardText = DashSpec.COLOR_WHITE,
            cardSubtext = 0xFFB0BECB.toInt(),
            menuBg = 0xFF0A0F14.toInt(),
            menuRowBg = 0xFF18222C.toInt(),
        )

        val SUN = DashPalette(
            mapBg = 0xFFFFFFFF.toInt(),
            roadMinor = 0xFFB8C0C8.toInt(),
            roadMajor = 0xFF707C88.toInt(),
            cardBg = 0xFF000000.toInt(),
            cardImminentBg = DashSpec.COLOR_DEEP_GREEN,
            cardText = DashSpec.COLOR_WHITE,
            cardSubtext = 0xFFD8E0E8.toInt(),
            menuBg = 0xFF000000.toInt(),
            menuRowBg = 0xFF1A1A1A.toInt(),
        )

        fun forTheme(theme: ResolvedTheme): DashPalette = when (theme) {
            ResolvedTheme.NIGHT -> NIGHT
            ResolvedTheme.DAY -> DAY
            ResolvedTheme.SUN_HIGH_CONTRAST -> SUN
        }
    }
}
