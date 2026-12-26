package io.github.z1d0v.kawahari.service

import android.content.Context
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.RiderPreferences
import io.github.z1d0v.kawahari.RouteLineColor
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.DashChromeMode

/**
 * Persists rider preferences and last-synced read-only H2 SX bike summary
 * (odometer, maintenance, dash model, part number, mySPIN version — never VIN).
 */
class PreferencesStore(context: Context) {
    private val sp = context.getSharedPreferences("kawahari_prefs", Context.MODE_PRIVATE)

    fun load(): RiderPreferences = RiderPreferences(
        avoidMotorways = sp.getBoolean("avoidMotorways", false),
        avoidUnpaved = sp.getBoolean("avoidUnpaved", true),
        avoidStairs = sp.getBoolean("avoidStairs", false),
        walkPocketHaptics = sp.getBoolean("walkPocketHaptics", true),
        camerasEnabled = sp.getBoolean("camerasEnabled", true),
        lessChattyVoice = sp.getBoolean("lessChattyVoice", false),
        intercomLeadInMs = sp.getLong("intercomLeadInMs", 300L),
        useLiveGnss = sp.getBoolean("useLiveGnss", true),
        telemetryEnabled = sp.getBoolean("telemetryEnabled", true),
        autoRecordRides = sp.getBoolean("autoRecordRides", true),
        logTelemetryToFile = sp.getBoolean("logTelemetryToFile", true),
        audioOutputMode = runCatching {
            AudioOutputMode.valueOf(sp.getString("audioOutputMode", AudioOutputMode.AUTO.name)!!)
        }.getOrDefault(AudioOutputMode.AUTO),
        appThemeMode = runCatching {
            AppThemeMode.valueOf(sp.getString("appThemeMode", AppThemeMode.SYSTEM.name)!!)
        }.getOrDefault(AppThemeMode.SYSTEM),
        routeLineColor = runCatching {
            RouteLineColor.valueOf(sp.getString("routeLineColor", RouteLineColor.BLUE.name)!!)
        }.getOrDefault(RouteLineColor.BLUE),
        dashChromeMode = runCatching {
            DashChromeMode.valueOf(sp.getString("dashChromeMode", DashChromeMode.VIEWPORT_NO_CHROME.name)!!)
        }.getOrDefault(DashChromeMode.VIEWPORT_NO_CHROME),
        showBusinesses = sp.getBoolean("showBusinesses", true),
        showDeveloperBench = sp.getBoolean("showDeveloperBench", false),
    )

    fun save(p: RiderPreferences) {
        sp.edit()
            .putBoolean("avoidMotorways", p.avoidMotorways)
            .putBoolean("avoidUnpaved", p.avoidUnpaved)
            .putBoolean("avoidStairs", p.avoidStairs)
            .putBoolean("walkPocketHaptics", p.walkPocketHaptics)
            .putBoolean("camerasEnabled", p.camerasEnabled)
            .putBoolean("lessChattyVoice", p.lessChattyVoice)
            .putLong("intercomLeadInMs", p.intercomLeadInMs)
            .putBoolean("useLiveGnss", p.useLiveGnss)
            .putBoolean("telemetryEnabled", p.telemetryEnabled)
            .putBoolean("autoRecordRides", p.autoRecordRides)
            .putBoolean("logTelemetryToFile", p.logTelemetryToFile)
            .putString("audioOutputMode", p.audioOutputMode.name)
            .putString("appThemeMode", p.appThemeMode.name)
            .putString("routeLineColor", p.routeLineColor.name)
            .putString("dashChromeMode", p.dashChromeMode.name)
            .putBoolean("showBusinesses", p.showBusinesses)
            .putBoolean("showDeveloperBench", p.showDeveloperBench)
            .apply()
    }

    fun loadBikeInfo(): BikeProfileInfo {
        val synced = sp.getLong("bike_lastSyncedAtMs", 0L)
        if (synced <= 0L) return BikeProfileInfo()
        return BikeProfileInfo(
            dashModel = sp.getString("bike_dashModel", null),
            partNumber = sp.getString("bike_partNumber", null),
            mySpinProtocolVersion = sp.getString("bike_mySpinVersion", null),
            odometerKm = sp.getInt("bike_odometerKm", -1).takeIf { it >= 0 },
            batteryVoltage = sp.getFloat("bike_batteryV", -1f).takeIf { it > 0f },
            coolantTempC = sp.getInt("bike_coolantC", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            fuelBars = sp.getInt("bike_fuelBars", -1).takeIf { it >= 0 },
            estimatedRangeKm = sp.getInt("bike_rangeKm", -1).takeIf { it >= 0 },
            serviceReminderText = sp.getString("bike_serviceText", null),
            lastSyncedAtMs = synced,
        )
    }

    fun saveBikeInfo(info: BikeProfileInfo) {
        if (!info.hasAnyData) return
        sp.edit()
            .putString("bike_dashModel", info.dashModel)
            .putString("bike_partNumber", info.partNumber)
            .putString("bike_mySpinVersion", info.mySpinProtocolVersion)
            .putInt("bike_odometerKm", info.odometerKm ?: -1)
            .putFloat("bike_batteryV", info.batteryVoltage ?: -1f)
            .putInt("bike_coolantC", info.coolantTempC ?: Int.MIN_VALUE)
            .putInt("bike_fuelBars", info.fuelBars ?: -1)
            .putInt("bike_rangeKm", info.estimatedRangeKm ?: -1)
            .putString("bike_serviceText", info.serviceReminderText)
            .putLong("bike_lastSyncedAtMs", info.lastSyncedAtMs)
            .apply()
    }
}
