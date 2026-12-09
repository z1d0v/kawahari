package io.github.z1d0v.kawahari.nav.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavDataMathTest {

    @Test
    fun `brouter micro-degree conversion round-trips Lisbon accurately`() {
        val lat = 38.7223
        val lon = -9.1393
        val ilat = BRouterOfflineRouter.toBRouterLat(lat)
        val ilon = BRouterOfflineRouter.toBRouterLon(lon)

        assertEquals(lat, BRouterOfflineRouter.fromBRouterLat(ilat), 1e-5)
        assertEquals(lon, BRouterOfflineRouter.fromBRouterLon(ilon), 1e-5)
    }

    @Test
    fun `directional speed camera filter ignores opposite lane`() {
        // Rider heading North (355 deg), camera monitoring Northbound (10 deg) -> match
        assertTrue(SqliteHazardRepository.matchesDirection(355f, 10f))
        // Rider heading North (355 deg), camera monitoring Southbound (180 deg) -> ignore
        assertFalse(SqliteHazardRepository.matchesDirection(355f, 180f))
        // Hazard behind rider -> ignore
        assertFalse(SqliteHazardRepository.isAhead(riderBearingDeg = 90f, bearingToTargetDeg = 270f))
    }
}
