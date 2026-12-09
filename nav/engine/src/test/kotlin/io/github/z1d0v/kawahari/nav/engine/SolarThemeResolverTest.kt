package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SolarThemeResolverTest {

    // Lisbon coordinates
    private val lisbonLat = 38.7223
    private val lisbonLon = -9.1393

    @Test
    fun `lisbon midday resolves to DAY`() {
        val noonUtc = Instant.parse("2026-06-21T13:00:00Z").toEpochMilli()
        val elev = SolarThemeResolver.solarElevationDegrees(lisbonLat, lisbonLon, noonUtc)
        assertTrue("Expected sun high at midday, was $elev", elev > 60.0)
        assertEquals(
            ResolvedTheme.DAY,
            SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, lisbonLat, lisbonLon, noonUtc),
        )
    }

    @Test
    fun `lisbon midnight resolves to NIGHT`() {
        val midnightUtc = Instant.parse("2026-06-21T01:00:00Z").toEpochMilli()
        val elev = SolarThemeResolver.solarElevationDegrees(lisbonLat, lisbonLon, midnightUtc)
        assertTrue("Expected sun well below horizon at midnight, was $elev", elev < -20.0)
        assertEquals(
            ResolvedTheme.NIGHT,
            SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, lisbonLat, lisbonLon, midnightUtc),
        )
    }

    @Test
    fun `manual overrides ignore solar angle`() {
        val midnightUtc = Instant.parse("2026-06-21T01:00:00Z").toEpochMilli()
        assertEquals(
            ResolvedTheme.SUN_HIGH_CONTRAST,
            SolarThemeResolver.resolve(DashThemeMode.SUN_HIGH_CONTRAST, lisbonLat, lisbonLon, midnightUtc),
        )
    }
}
