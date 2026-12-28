package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/**
 * Resolves Day/Night dash theme from GPS coordinates + UTC time via solar elevation.
 * Avoids the phone's ambient light sensor, which always reads 0 lux inside a jacket pocket or tank bag.
 */
object SolarThemeResolver {

    /** Civil twilight boundary (-2 deg keeps Day slightly into dusk before flipping to Night). */
    private const val DAY_ELEVATION_THRESHOLD_DEG = -2.0

    fun resolve(
        mode: DashThemeMode,
        latDeg: Double?,
        lonDeg: Double?,
        utcEpochMs: Long,
        fallbackZone: ZoneId = ZoneId.systemDefault(),
    ): ResolvedTheme = when (mode) {
        DashThemeMode.DAY -> ResolvedTheme.DAY
        DashThemeMode.NIGHT -> ResolvedTheme.NIGHT
        DashThemeMode.SUN_HIGH_CONTRAST -> ResolvedTheme.SUN_HIGH_CONTRAST
        DashThemeMode.AUTO_SOLAR -> {
            if (latDeg == null || lonDeg == null) {
                // Before the first GPS lock arrives (e.g. cold CDM wake in a garage),
                // use the phone's local wall clock so midday rides start in Day, not Night.
                val localHour = Instant.ofEpochMilli(utcEpochMs).atZone(fallbackZone).hour
                if (localHour in 7..19) ResolvedTheme.DAY else ResolvedTheme.NIGHT
            } else {
                val elevation = solarElevationDegrees(latDeg, lonDeg, utcEpochMs)
                if (elevation >= DAY_ELEVATION_THRESHOLD_DEG) ResolvedTheme.DAY else ResolvedTheme.NIGHT
            }
        }
    }

    /**
     * Approximate NOAA solar elevation angle in degrees (accurate to ~0.5 deg, plenty for Day/Night).
     */
    fun solarElevationDegrees(latDeg: Double, lonDeg: Double, utcEpochMs: Long): Double {
        val dt = Instant.ofEpochMilli(utcEpochMs).atZone(ZoneOffset.UTC)
        val dayOfYear = dt.dayOfYear
        val utcMinutes = dt.hour * 60.0 + dt.minute + dt.second / 60.0

        val gamma = 2.0 * Math.PI / 365.0 * (dayOfYear - 1 + (utcMinutes / 60.0 - 12.0) / 24.0)

        val eqTimeMin = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma)
            )

        val declRad = 0.006918 -
            0.399912 * cos(gamma) + 0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)

        val trueSolarTimeMin = ((utcMinutes + eqTimeMin + 4.0 * lonDeg) % 1440.0 + 1440.0) % 1440.0
        val hourAngleDeg = trueSolarTimeMin / 4.0 - 180.0
        val hourAngleRad = Math.toRadians(hourAngleDeg)
        val latRad = Math.toRadians(latDeg)

        val sinElev = (sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(hourAngleRad))
            .coerceIn(-1.0, 1.0)
        return Math.toDegrees(asin(sinElev))
    }
}
