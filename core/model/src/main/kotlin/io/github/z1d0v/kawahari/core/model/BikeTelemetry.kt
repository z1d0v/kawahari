package io.github.z1d0v.kawahari.core.model

enum class DistanceUnit { KM, MILES }
enum class FuelEconomyUnit { L_PER_100KM, KM_PER_L, MPG_UK, MPG_US }
enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

data class BikeUnitSettings(
    val distance: DistanceUnit = DistanceUnit.KM,
    val fuelEconomy: FuelEconomyUnit = FuelEconomyUnit.L_PER_100KM,
    val temperature: TemperatureUnit = TemperatureUnit.CELSIUS,
)

/**
 * Read-only snapshot of live telemetry parsed from Kawasaki mySPIN OEMData (0x300 / INFO / STATUS).
 * Neutral gear encoding is marked [verify] on the bike in Phase 0.1; 0 represents neutral here.
 */
data class BikeTelemetry(
    val rpm: Int = 0,
    val wheelSpeedKmh: Int = 0,
    val gear: Int = 0,
    val coolantTempC: Int? = null,
    val fuelBars: Int = 6,
    val fuelMaxBars: Int = 6,
    val hasFuelReading: Boolean = false,
    val dashRangeKm: Int? = null,
    val avgConsumptionLPer100Km: Float? = null,
    val instantConsumptionLPer100Km: Float? = null,
    val leanAngleDeg: Float = 0f,
    val throttlePct: Int = 0,
    val boostPct: Int = 0,
    val odometerKm: Int? = null,
    val batteryVoltage: Float? = null,
    val units: BikeUnitSettings = BikeUnitSettings(),
    val timestampMs: Long = 0L,
) {
    val gearLabel: String
        get() = if (gear <= 0) "N" else gear.toString()

    val isLowFuel: Boolean
        get() = hasFuelReading && fuelBars <= 1

    /**
     * Prefers the ECU's own dash range when reported; otherwise conservative estimate based
     * on the Ninja H2 SX SE 19.0 L fuel tank and live average consumption.
     */
    val estimatedRangeKm: Int
        get() {
            dashRangeKm?.takeIf { it > 0 }?.let { return it }
            val fraction = fuelBars.coerceIn(0, fuelMaxBars).toFloat() / fuelMaxBars.coerceAtLeast(1).toFloat()
            val remainingLiters = TANK_LITERS * fraction
            val lPer100 = (avgConsumptionLPer100Km ?: DEFAULT_CONSUMPTION_L_PER_100KM).coerceIn(4.0f, 15.0f)
            return ((remainingLiters / lPer100) * 100f).toInt()
        }

    /**
     * Estimates fuel left in the Ninja H2 SX SE's 19.0 L tank upon reaching the end of a planned route.
     */
    fun estimateArrivalFuel(routeDistanceMeters: Int): ArrivalFuelEstimate {
        val fraction = fuelBars.coerceIn(0, fuelMaxBars).toFloat() / fuelMaxBars.coerceAtLeast(1).toFloat()
        val startLiters = TANK_LITERS * fraction
        val lPer100 = (avgConsumptionLPer100Km ?: DEFAULT_CONSUMPTION_L_PER_100KM).coerceIn(4.0f, 15.0f)
        val tripKm = (routeDistanceMeters / 1000f).coerceAtLeast(0f)
        val litersUsed = (tripKm / 100f) * lPer100
        val leftLiters = startLiters - litersUsed
        val leftRangeKm = ((leftLiters / lPer100) * 100f).toInt()
        val needsStop = leftLiters < RESERVE_WARNING_LITERS
        return ArrivalFuelEstimate(
            remainingLiters = leftLiters.coerceAtLeast(0f),
            remainingRangeKm = leftRangeKm,
            litersUsed = litersUsed,
            needsFuelStop = needsStop,
        )
    }

    val isShiftPoint: Boolean
        get() = rpm >= SHIFT_POINT_RPM

    val isRedline: Boolean
        get() = rpm >= REDLINE_RPM

    /**
     * Quantize RPM to pixel-visible steps (~70 RPM per pixel on a ~200 px rev bar)
     * so 10 Hz ECU jitter does not trigger useless full-frame redraws.
     */
    fun rpmBucket(maxPixels: Int = 228): Int {
        val clamped = rpm.coerceIn(0, MAX_RPM)
        return (clamped * maxPixels) / MAX_RPM
    }

    companion object {
        const val MAX_RPM = 14_000
        const val REDLINE_RPM = 12_000
        const val SHIFT_POINT_RPM = 11_800
        const val TANK_LITERS = 19.0f
        const val RESERVE_WARNING_LITERS = 3.2f
        const val DEFAULT_CONSUMPTION_L_PER_100KM = 6.2f
    }
}

data class ArrivalFuelEstimate(
    val remainingLiters: Float,
    val remainingRangeKm: Int,
    val litersUsed: Float,
    val needsFuelStop: Boolean,
)

/**
 * Read-only bike summary gathered from Kawasaki mySPIN 2.0.9 handshake & OEM replies
 * (INFO, SERVICE, STATUS, IDENTITY, LIVE_DATA).
 * Privacy invariant: VIN is NEVER stored, cached, or displayed.
 */
data class BikeProfileInfo(
    val dashModel: String? = null,
    val partNumber: String? = null,
    val mySpinProtocolVersion: String? = null,
    val odometerKm: Int? = null,
    val batteryVoltage: Float? = null,
    val coolantTempC: Int? = null,
    val fuelBars: Int? = null,
    val estimatedRangeKm: Int? = null,
    val serviceReminderText: String? = null,
    val faultCodes: List<Int> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
) {
    val hasAnyData: Boolean
        get() = lastSyncedAtMs > 0L || odometerKm != null || dashModel != null || partNumber != null
}
