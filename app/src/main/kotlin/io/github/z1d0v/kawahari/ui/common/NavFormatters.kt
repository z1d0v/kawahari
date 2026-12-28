package io.github.z1d0v.kawahari.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.z1d0v.kawahari.core.model.DisplayUnits
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.UnitFormatter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Thread-safe, unit-aware formatters and maneuver icon mappings shared across
 * Plan, Live Navigation, Cockpit, and Settings screens.
 */
object NavFormatters {

    @Volatile
    var activeUnits: DisplayUnits = DisplayUnits.METRIC

    private val CLOCK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val SYNC_STAMP_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.US)

    fun formatDistanceMeters(meters: Int, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatDistanceMeters(meters, units, precise = false)

    fun formatPreciseDistanceMeters(meters: Int, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatDistanceMeters(meters, units, precise = true)

    fun formatSpeedValue(kmh: Int, units: DisplayUnits = activeUnits): Int =
        UnitFormatter.speedValue(kmh, units)

    fun speedUnitLabel(units: DisplayUnits = activeUnits): String =
        UnitFormatter.speedUnitLabel(units)

    fun formatSpeedKmh(kmh: Int, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatSpeed(kmh, units)

    fun formatOdometerKm(km: Int, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatOdometerKm(km, units)

    fun formatRangeKm(km: Int, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatRangeKm(km, units)

    fun formatTemperatureC(celsius: Int, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatTemperatureC(celsius, units)

    fun formatFuelConsumption(lPer100Km: Float, units: DisplayUnits = activeUnits): String =
        UnitFormatter.formatFuelConsumption(lPer100Km, units)

    fun formatDurationSeconds(seconds: Int): String {
        val totalMin = (seconds / 60).coerceAtLeast(1)
        val hours = totalMin / 60
        val mins = totalMin % 60
        return if (hours > 0) "${hours}h ${mins}m" else "$totalMin min"
    }

    fun formatEtaClock(etaEpochMs: Long?): String {
        if (etaEpochMs == null || etaEpochMs <= 0L) return "—"
        return Instant.ofEpochMilli(etaEpochMs)
            .atZone(ZoneId.systemDefault())
            .format(CLOCK_FORMATTER)
    }

    fun formatSyncTimestamp(epochMs: Long): String {
        if (epochMs <= 0L) return "Never"
        return Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(SYNC_STAMP_FORMATTER)
    }

    fun formatStorageBytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }

    fun maneuverIcon(type: ManeuverType): ImageVector = when (type) {
        ManeuverType.LEFT -> Icons.Rounded.TurnLeft
        ManeuverType.RIGHT -> Icons.Rounded.TurnRight
        ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
        ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
        ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
        ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
        ManeuverType.UTURN -> Icons.Rounded.UTurnLeft
        ManeuverType.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
        ManeuverType.ARRIVE -> Icons.Rounded.Flag
        ManeuverType.STRAIGHT -> Icons.Rounded.Straight
    }
}
