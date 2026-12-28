package io.github.z1d0v.kawahari.core.model

import java.util.Locale
import kotlin.math.roundToInt

/**
 * User-selectable unit system preference.
 * [AUTO_FROM_BIKE] mirrors the connected motorcycle cluster's `0x000E0000` unit settings when available,
 * and falls back to the phone's region locale (US -> Imperial US, UK -> Imperial UK, rest -> Metric).
 */
enum class UnitSystemPreference {
    AUTO_FROM_BIKE,
    METRIC,
    IMPERIAL_US,
    IMPERIAL_UK,
}

enum class ShortDistanceUnit {
    METERS,
    FEET,
    YARDS,
}

enum class SpokenDistanceUnit {
    METERS,
    KILOMETERS,
    FEET,
    YARDS,
    MILES,
}

data class DisplayUnits(
    val distance: DistanceUnit = DistanceUnit.KM,
    val shortDistance: ShortDistanceUnit = ShortDistanceUnit.METERS,
    val fuelEconomy: FuelEconomyUnit = FuelEconomyUnit.L_PER_100KM,
    val temperature: TemperatureUnit = TemperatureUnit.CELSIUS,
) {
    val isImperialDistance: Boolean
        get() = distance == DistanceUnit.MILES

    companion object {
        val METRIC = DisplayUnits(
            distance = DistanceUnit.KM,
            shortDistance = ShortDistanceUnit.METERS,
            fuelEconomy = FuelEconomyUnit.L_PER_100KM,
            temperature = TemperatureUnit.CELSIUS,
        )
        val IMPERIAL_US = DisplayUnits(
            distance = DistanceUnit.MILES,
            shortDistance = ShortDistanceUnit.FEET,
            fuelEconomy = FuelEconomyUnit.MPG_US,
            temperature = TemperatureUnit.FAHRENHEIT,
        )
        val IMPERIAL_UK = DisplayUnits(
            distance = DistanceUnit.MILES,
            shortDistance = ShortDistanceUnit.YARDS,
            fuelEconomy = FuelEconomyUnit.MPG_UK,
            temperature = TemperatureUnit.CELSIUS,
        )
    }
}

data class SpokenDistance(
    val wholeValue: Int,
    val decimalTenths: Int? = null,
    val unit: SpokenDistanceUnit,
)

/**
 * Pure-JVM unit converter & formatter shared by guidance TTS, TFT dash renderer, and Android UI.
 */
object UnitFormatter {

    private const val METERS_PER_MILE = 1609.344
    private const val FEET_PER_METER = 3.28084
    private const val YARDS_PER_METER = 1.0936133
    private const val KMH_TO_MPH = 0.62137119
    private const val MPG_US_FACTOR = 235.214583f
    private const val MPG_UK_FACTOR = 282.480936f

    fun resolve(
        preference: UnitSystemPreference,
        bikeUnits: BikeUnitSettings? = null,
        hasBikeUnits: Boolean = false,
        locale: Locale = Locale.getDefault(),
    ): DisplayUnits = when (preference) {
        UnitSystemPreference.METRIC -> DisplayUnits.METRIC
        UnitSystemPreference.IMPERIAL_US -> DisplayUnits.IMPERIAL_US
        UnitSystemPreference.IMPERIAL_UK -> DisplayUnits.IMPERIAL_UK
        UnitSystemPreference.AUTO_FROM_BIKE -> {
            if (hasBikeUnits && bikeUnits != null) {
                val shortUnit = when {
                    bikeUnits.distance == DistanceUnit.KM -> ShortDistanceUnit.METERS
                    bikeUnits.fuelEconomy == FuelEconomyUnit.MPG_UK ||
                        locale.country.equals("GB", ignoreCase = true) -> ShortDistanceUnit.YARDS
                    else -> ShortDistanceUnit.FEET
                }
                DisplayUnits(
                    distance = bikeUnits.distance,
                    shortDistance = shortUnit,
                    fuelEconomy = bikeUnits.fuelEconomy,
                    temperature = bikeUnits.temperature,
                )
            } else {
                when (locale.country.uppercase(Locale.US)) {
                    "US", "LR", "MM" -> DisplayUnits.IMPERIAL_US
                    "GB", "UK" -> DisplayUnits.IMPERIAL_UK
                    else -> DisplayUnits.METRIC
                }
            }
        }
    }

    fun formatDistanceMeters(
        meters: Int,
        units: DisplayUnits = DisplayUnits.METRIC,
        precise: Boolean = false,
    ): String {
        val safeM = meters.coerceAtLeast(0)
        return when (units.distance) {
            DistanceUnit.KM -> when {
                !precise && safeM >= 10_000 -> "${(safeM + 500) / 1000} km"
                safeM >= 1_000 -> String.format(Locale.US, "%.1f km", safeM / 1000.0)
                else -> "$safeM m"
            }
            DistanceUnit.MILES -> {
                val miles = safeM / METERS_PER_MILE
                if (miles < 0.2) {
                    if (units.shortDistance == ShortDistanceUnit.YARDS) {
                        val yd = roundShortImperial((safeM * YARDS_PER_METER).roundToInt())
                        "$yd yd"
                    } else {
                        val ft = roundShortImperial((safeM * FEET_PER_METER).roundToInt())
                        "$ft ft"
                    }
                } else if (!precise && miles >= 10.0) {
                    "${miles.roundToInt()} mi"
                } else {
                    String.format(Locale.US, "%.1f mi", miles)
                }
            }
        }
    }

    fun formatCompactRemainingDistance(meters: Int, units: DisplayUnits = DisplayUnits.METRIC): String {
        val safeM = meters.coerceAtLeast(0)
        return when (units.distance) {
            DistanceUnit.KM -> {
                if (safeM >= 10_000) "${(safeM + 500) / 1000} km"
                else if (safeM >= 1_000) String.format(Locale.US, "%.1f km", safeM / 1000.0)
                else "$safeM m"
            }
            DistanceUnit.MILES -> {
                val miles = safeM / METERS_PER_MILE
                if (miles >= 10.0) "${miles.roundToInt()} mi"
                else if (miles >= 0.2) String.format(Locale.US, "%.1f mi", miles)
                else formatDistanceMeters(safeM, units, precise = false)
            }
        }
    }

    fun spokenDistance(meters: Int, units: DisplayUnits = DisplayUnits.METRIC): SpokenDistance {
        val safeM = meters.coerceAtLeast(0)
        return when (units.distance) {
            DistanceUnit.KM -> {
                if (safeM >= 1_000) {
                    val tenths = ((safeM / 100.0).roundToInt()).coerceAtLeast(10)
                    SpokenDistance(
                        wholeValue = tenths / 10,
                        decimalTenths = (tenths % 10).takeIf { it > 0 && tenths < 100 },
                        unit = SpokenDistanceUnit.KILOMETERS,
                    )
                } else {
                    SpokenDistance(wholeValue = roundMetricMeters(safeM), unit = SpokenDistanceUnit.METERS)
                }
            }
            DistanceUnit.MILES -> {
                val miles = safeM / METERS_PER_MILE
                if (miles >= 0.25) {
                    val tenths = (miles * 10.0).roundToInt().coerceAtLeast(2)
                    SpokenDistance(
                        wholeValue = tenths / 10,
                        decimalTenths = (tenths % 10).takeIf { it > 0 && tenths < 100 },
                        unit = SpokenDistanceUnit.MILES,
                    )
                } else if (units.shortDistance == ShortDistanceUnit.YARDS) {
                    SpokenDistance(
                        wholeValue = roundShortImperial((safeM * YARDS_PER_METER).roundToInt()),
                        unit = SpokenDistanceUnit.YARDS,
                    )
                } else {
                    SpokenDistance(
                        wholeValue = roundShortImperial((safeM * FEET_PER_METER).roundToInt()),
                        unit = SpokenDistanceUnit.FEET,
                    )
                }
            }
        }
    }

    fun speedValue(kmh: Int, units: DisplayUnits = DisplayUnits.METRIC): Int =
        when (units.distance) {
            DistanceUnit.KM -> kmh.coerceAtLeast(0)
            DistanceUnit.MILES -> (kmh.coerceAtLeast(0) * KMH_TO_MPH).roundToInt()
        }

    fun speedLimitDisplayValue(limitKmh: Int, units: DisplayUnits = DisplayUnits.METRIC): Int =
        when (units.distance) {
            DistanceUnit.KM -> limitKmh.coerceAtLeast(0)
            DistanceUnit.MILES -> {
                val rawMph = limitKmh.coerceAtLeast(0) * KMH_TO_MPH
                ((rawMph / 5.0).roundToInt() * 5).coerceAtLeast(5)
            }
        }

    fun speedUnitLabel(units: DisplayUnits = DisplayUnits.METRIC): String =
        if (units.distance == DistanceUnit.MILES) "mph" else "km/h"

    fun formatSpeed(kmh: Int, units: DisplayUnits = DisplayUnits.METRIC): String =
        "${speedValue(kmh, units)} ${speedUnitLabel(units)}"

    fun distanceKmValue(km: Int, units: DisplayUnits = DisplayUnits.METRIC): Int =
        when (units.distance) {
            DistanceUnit.KM -> km.coerceAtLeast(0)
            DistanceUnit.MILES -> (km.coerceAtLeast(0) * KMH_TO_MPH).roundToInt()
        }

    fun formatRangeKm(km: Int, units: DisplayUnits = DisplayUnits.METRIC): String =
        when (units.distance) {
            DistanceUnit.KM -> "$km km"
            DistanceUnit.MILES -> "${distanceKmValue(km, units)} mi"
        }

    fun formatOdometerKm(km: Int, units: DisplayUnits = DisplayUnits.METRIC): String =
        when (units.distance) {
            DistanceUnit.KM -> String.format(Locale.US, "%,d km", km)
            DistanceUnit.MILES -> String.format(Locale.US, "%,d mi", distanceKmValue(km, units))
        }

    fun formatFuelConsumption(lPer100Km: Float, units: DisplayUnits = DisplayUnits.METRIC): String {
        val safe = lPer100Km.coerceAtLeast(0.1f)
        return when (units.fuelEconomy) {
            FuelEconomyUnit.L_PER_100KM -> String.format(Locale.US, "%.1f L/100 km", safe)
            FuelEconomyUnit.KM_PER_L -> String.format(Locale.US, "%.1f km/L", 100f / safe)
            FuelEconomyUnit.MPG_US -> String.format(Locale.US, "%.1f mpg", MPG_US_FACTOR / safe)
            FuelEconomyUnit.MPG_UK -> String.format(Locale.US, "%.1f mpg", MPG_UK_FACTOR / safe)
        }
    }

    fun formatTemperatureC(celsius: Int, units: DisplayUnits = DisplayUnits.METRIC): String =
        when (units.temperature) {
            TemperatureUnit.CELSIUS -> "$celsius °C"
            TemperatureUnit.FAHRENHEIT -> "${((celsius * 9.0 / 5.0) + 32.0).roundToInt()} °F"
        }

    private fun roundMetricMeters(meters: Int): Int = when {
        meters < 50 -> ((meters + 2) / 5) * 5
        meters < 200 -> ((meters + 5) / 10) * 10
        else -> ((meters + 25) / 50) * 50
    }.coerceAtLeast(5)

    private fun roundShortImperial(value: Int): Int = when {
        value < 100 -> ((value + 5) / 10) * 10
        value < 500 -> ((value + 12) / 25) * 25
        else -> ((value + 25) / 50) * 50
    }.coerceAtLeast(10)
}
