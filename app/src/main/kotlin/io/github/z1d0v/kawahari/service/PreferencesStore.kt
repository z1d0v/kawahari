package io.github.z1d0v.kawahari.service

import android.content.Context
import io.github.z1d0v.kawahari.AppThemeMode
import io.github.z1d0v.kawahari.RiderPreferences
import io.github.z1d0v.kawahari.RouteLineColor
import io.github.z1d0v.kawahari.core.model.AppLanguage
import io.github.z1d0v.kawahari.core.model.BikeMarketRegion
import io.github.z1d0v.kawahari.core.model.BikeModelProfile
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.BikeRidingSetup
import io.github.z1d0v.kawahari.core.model.BikeTrim
import io.github.z1d0v.kawahari.core.model.BikeUnitSettings
import io.github.z1d0v.kawahari.core.model.DistanceUnit
import io.github.z1d0v.kawahari.core.model.FuelEconomyUnit
import io.github.z1d0v.kawahari.core.model.TemperatureUnit
import io.github.z1d0v.kawahari.core.model.UnitSystemPreference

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
        showBusinesses = sp.getBoolean("showBusinesses", true),
        autoSyncBikeClock = sp.getBoolean("autoSyncBikeClock_v2", true),
        unitSystem = runCatching {
            UnitSystemPreference.valueOf(sp.getString("unitSystem", UnitSystemPreference.AUTO_FROM_BIKE.name)!!)
        }.getOrDefault(UnitSystemPreference.AUTO_FROM_BIKE),
        appLanguage = AppLanguage.fromTag(sp.getString("appLanguage", "")),
        safetyNoticeAccepted = sp.getBoolean("safetyNoticeAccepted", false),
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
            .putBoolean("showBusinesses", p.showBusinesses)
            .putBoolean("autoSyncBikeClock_v2", p.autoSyncBikeClock)
            .putString("unitSystem", p.unitSystem.name)
            .putString("appLanguage", p.appLanguage.tag)
            .putBoolean("safetyNoticeAccepted", p.safetyNoticeAccepted)
            .apply()
    }

    fun loadBikeInfo(): BikeProfileInfo {
        val synced = sp.getLong("bike_lastSyncedAtMs", 0L)
        if (synced <= 0L) return BikeProfileInfo()
        val setup = BikeRidingSetup(
            ridingMode = sp.getString("bike_ridingMode", null),
            powerMode = sp.getString("bike_powerMode", null),
            ktrcLevel = sp.getString("bike_ktrcLevel", null),
            kqsEnabled = sp.getString("bike_kqsEnabled", null),
            kebcMode = sp.getString("bike_kebcMode", null),
            kecsMode = sp.getString("bike_kecsMode", null),
            kecsPreload = sp.getString("bike_kecsPreload", null),
            kecsLoadAdjust = sp.getString("bike_kecsLoadAdjust", null),
            frontCompression = sp.getString("bike_frontComp", null),
            frontRebound = sp.getString("bike_frontReb", null),
            rearCompression = sp.getString("bike_rearComp", null),
            rearRebound = sp.getString("bike_rearReb", null),
            riderLoadMode = sp.getString("bike_riderLoadMode", null),
        )
        val savedUnits = if (sp.getBoolean("bike_hasUnits", false)) {
            BikeUnitSettings(
                distance = runCatching {
                    DistanceUnit.valueOf(sp.getString("bike_unitDist", DistanceUnit.KM.name)!!)
                }.getOrDefault(DistanceUnit.KM),
                fuelEconomy = runCatching {
                    FuelEconomyUnit.valueOf(sp.getString("bike_unitFuel", FuelEconomyUnit.L_PER_100KM.name)!!)
                }.getOrDefault(FuelEconomyUnit.L_PER_100KM),
                temperature = runCatching {
                    TemperatureUnit.valueOf(sp.getString("bike_unitTemp", TemperatureUnit.CELSIUS.name)!!)
                }.getOrDefault(TemperatureUnit.CELSIUS),
            )
        } else null
        val savedProfile = BikeModelProfile(
            trim = runCatching {
                BikeTrim.valueOf(sp.getString("bike_trim", BikeTrim.UNKNOWN.name)!!)
            }.getOrDefault(BikeTrim.UNKNOWN),
            marketRegion = runCatching {
                BikeMarketRegion.valueOf(sp.getString("bike_market", BikeMarketRegion.UNKNOWN.name)!!)
            }.getOrDefault(BikeMarketRegion.UNKNOWN),
            hasKecs = when (sp.getInt("bike_hasKecs", -1)) {
                1 -> true
                0 -> false
                else -> null
            },
            hasTpms = when (sp.getInt("bike_hasTpms", -1)) {
                1 -> true
                0 -> false
                else -> null
            },
            dateFormatCode = sp.getInt("bike_dateFmt", -1).takeIf { it >= 0 },
            clock24h = when (sp.getInt("bike_clock24h", -1)) {
                1 -> true
                0 -> false
                else -> null
            },
        )
        return BikeProfileInfo(
            dashModel = sp.getString("bike_dashModel", null),
            partNumber = sp.getString("bike_partNumber", null),
            mySpinProtocolVersion = sp.getString("bike_mySpinVersion", null),
            odometerKm = sp.getInt("bike_odometerKm", -1).takeIf { it >= 0 },
            batteryVoltage = sp.getFloat("bike_batteryV", -1f).takeIf { it > 0f },
            coolantTempC = sp.getInt("bike_coolantC", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            boostTempC = sp.getInt("bike_boostTempC", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            tyreFrontRaw = sp.getInt("bike_tyreFrontRaw", -1).takeIf { it > 0 },
            tyreRearRaw = sp.getInt("bike_tyreRearRaw", -1).takeIf { it > 0 },
            tyreUnitCode = sp.getInt("bike_tyreUnitCode", -1).takeIf { it >= 0 },
            maxLeanLeftDeg = sp.getInt("bike_maxLeanLeft", -1).takeIf { it > 0 },
            maxLeanRightDeg = sp.getInt("bike_maxLeanRight", -1).takeIf { it > 0 },
            fuelBars = sp.getInt("bike_fuelBars", -1).takeIf { it >= 0 },
            estimatedRangeKm = sp.getInt("bike_rangeKm", -1).takeIf { it >= 0 },
            serviceReminderText = sp.getString("bike_serviceText", null),
            dashClockText = sp.getString("bike_dashClockText", null),
            clockSyncStatus = sp.getString("bike_clockSyncStatus", null),
            shiftLampRpmText = sp.getString("bike_shiftLampRpmText", null),
            ridingSetup = setup,
            units = savedUnits,
            modelProfile = savedProfile,
            lastSyncedAtMs = synced,
        )
    }

    fun saveBikeInfo(info: BikeProfileInfo) {
        if (!info.hasAnyData) return
        val s = info.ridingSetup
        val p = info.modelProfile
        val u = info.units
        sp.edit()
            .putString("bike_dashModel", info.dashModel)
            .putString("bike_partNumber", info.partNumber)
            .putString("bike_mySpinVersion", info.mySpinProtocolVersion)
            .putInt("bike_odometerKm", info.odometerKm ?: -1)
            .putFloat("bike_batteryV", info.batteryVoltage ?: -1f)
            .putInt("bike_coolantC", info.coolantTempC ?: Int.MIN_VALUE)
            .putInt("bike_boostTempC", info.boostTempC ?: Int.MIN_VALUE)
            .putInt("bike_tyreFrontRaw", info.tyreFrontRaw ?: -1)
            .putInt("bike_tyreRearRaw", info.tyreRearRaw ?: -1)
            .putInt("bike_tyreUnitCode", info.tyreUnitCode ?: -1)
            .putInt("bike_maxLeanLeft", info.maxLeanLeftDeg ?: -1)
            .putInt("bike_maxLeanRight", info.maxLeanRightDeg ?: -1)
            .putInt("bike_fuelBars", info.fuelBars ?: -1)
            .putInt("bike_rangeKm", info.estimatedRangeKm ?: -1)
            .putString("bike_serviceText", info.serviceReminderText)
            .putString("bike_dashClockText", info.dashClockText)
            .putString("bike_clockSyncStatus", info.clockSyncStatus)
            .putString("bike_shiftLampRpmText", info.shiftLampRpmText)
            .putString("bike_ridingMode", s.ridingMode)
            .putString("bike_powerMode", s.powerMode)
            .putString("bike_ktrcLevel", s.ktrcLevel)
            .putString("bike_kqsEnabled", s.kqsEnabled)
            .putString("bike_kebcMode", s.kebcMode)
            .putString("bike_kecsMode", s.kecsMode)
            .putString("bike_kecsPreload", s.kecsPreload)
            .putString("bike_kecsLoadAdjust", s.kecsLoadAdjust)
            .putString("bike_frontComp", s.frontCompression)
            .putString("bike_frontReb", s.frontRebound)
            .putString("bike_rearComp", s.rearCompression)
            .putString("bike_rearReb", s.rearRebound)
            .putString("bike_riderLoadMode", s.riderLoadMode)
            .putBoolean("bike_hasUnits", u != null)
            .putString("bike_unitDist", u?.distance?.name)
            .putString("bike_unitFuel", u?.fuelEconomy?.name)
            .putString("bike_unitTemp", u?.temperature?.name)
            .putString("bike_trim", p.trim.name)
            .putString("bike_market", p.marketRegion.name)
            .putInt("bike_hasKecs", when (p.hasKecs) { true -> 1; false -> 0; null -> -1 })
            .putInt("bike_hasTpms", when (p.hasTpms) { true -> 1; false -> 0; null -> -1 })
            .putInt("bike_dateFmt", p.dateFormatCode ?: -1)
            .putInt("bike_clock24h", when (p.clock24h) { true -> 1; false -> 0; null -> -1 })
            .putLong("bike_lastSyncedAtMs", info.lastSyncedAtMs)
            .apply()
    }
}
