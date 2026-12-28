package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class SolarThemeResolverTest {

    // Zurich coordinates
    private val refLat = 47.3769
    private val refLon = 8.5417

    @Test
    fun `midday resolves to DAY`() {
        val noonUtc = Instant.parse("2026-06-21T12:00:00Z").toEpochMilli()
        val elev = SolarThemeResolver.solarElevationDegrees(refLat, refLon, noonUtc)
        assertTrue("Expected sun high at midday, was $elev", elev > 55.0)
        assertEquals(
            ResolvedTheme.DAY,
            SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, refLat, refLon, noonUtc),
        )
    }

    @Test
    fun `midnight resolves to NIGHT`() {
        val midnightUtc = Instant.parse("2026-06-21T00:00:00Z").toEpochMilli()
        val elev = SolarThemeResolver.solarElevationDegrees(refLat, refLon, midnightUtc)
        assertTrue("Expected sun well below horizon at midnight, was $elev", elev < -15.0)
        assertEquals(
            ResolvedTheme.NIGHT,
            SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, refLat, refLon, midnightUtc),
        )
    }

    @Test
    fun `missing gps falls back to local wall clock`() {
        val middayUtc = Instant.parse("2026-12-28T12:27:00Z").toEpochMilli()
        val lateNightUtc = Instant.parse("2026-12-28T23:30:00Z").toEpochMilli()
        assertEquals(
            ResolvedTheme.DAY,
            SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, null, null, middayUtc, ZoneOffset.UTC),
        )
        assertEquals(
            ResolvedTheme.NIGHT,
            SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, null, null, lateNightUtc, ZoneOffset.UTC),
        )
    }

    @Test
    fun `manual overrides ignore solar angle`() {
        val midnightUtc = Instant.parse("2026-06-21T00:00:00Z").toEpochMilli()
        assertEquals(
            ResolvedTheme.SUN_HIGH_CONTRAST,
            SolarThemeResolver.resolve(DashThemeMode.SUN_HIGH_CONTRAST, refLat, refLon, midnightUtc),
        )
    }
}
