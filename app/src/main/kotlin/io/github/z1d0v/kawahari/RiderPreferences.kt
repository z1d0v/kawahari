package io.github.z1d0v.kawahari

import io.github.z1d0v.kawahari.core.model.AppLanguage
import io.github.z1d0v.kawahari.core.model.UnitSystemPreference
import io.github.z1d0v.kawahari.service.AudioOutputMode

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class RouteLineColor(val label: String, val lineHex: String, val casingHex: String) {
    BLUE("Nav Blue", "#1EA7FF", "#061E3A"),
    KAWASAKI_GREEN("Lime Green", "#79F247", "#05170B"),
}

data class RiderPreferences(
    val avoidMotorways: Boolean = false,
    val avoidUnpaved: Boolean = true,
    val avoidStairs: Boolean = false,
    val walkPocketHaptics: Boolean = true,
    val camerasEnabled: Boolean = true,
    val lessChattyVoice: Boolean = false,
    val intercomLeadInMs: Long = 300L,
    val useLiveGnss: Boolean = true,
    val telemetryEnabled: Boolean = true,
    val autoRecordRides: Boolean = true,
    val logTelemetryToFile: Boolean = true,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.AUTO,
    val appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val routeLineColor: RouteLineColor = RouteLineColor.BLUE,
    val showBusinesses: Boolean = true,
    val autoSyncBikeClock: Boolean = true,
    val unitSystem: UnitSystemPreference = UnitSystemPreference.AUTO_FROM_BIKE,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val safetyNoticeAccepted: Boolean = false,
)
