package io.github.z1d0v.kawahari.core.model

enum class LinkStatus {
    DISCONNECTED,
    LISTENING_BT,
    NEGOTIATING_BT,
    JOINING_WIFI_DIRECT,
    CONNECTING_TCP,
    CONNECTED,
}

data class RideState(
    val linkStatus: LinkStatus = LinkStatus.DISCONNECTED,
    val dashPeerLabel: String? = null,
    val bike: BikeTelemetry = BikeTelemetry(),
    val nav: NavState = NavState(),
    val menu: MenuState = MenuState(),
    val themeMode: DashThemeMode = DashThemeMode.AUTO_SOLAR,
    val resolvedTheme: ResolvedTheme = ResolvedTheme.NIGHT,
    val chromeMode: DashChromeMode = DashChromeMode.VIEWPORT_NO_CHROME,
    val showTelemetry: Boolean = true,
    val voiceMuted: Boolean = false,
    val displayUnits: DisplayUnits = DisplayUnits.METRIC,
    val language: AppLanguage = AppLanguage.EN,
    val mapZoomOffset: Float = 0f,
    val mapZoomOverrideUntilMs: Long = 0L,
    val clockEpochMs: Long = 0L,
)
