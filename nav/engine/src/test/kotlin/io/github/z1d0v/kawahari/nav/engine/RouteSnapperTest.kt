package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSnapperTest {

    private val straightNorthRoute = listOf(
        GeoPoint(lat = 38.7000, lon = -9.1400),
        GeoPoint(lat = 38.7100, lon = -9.1400),
    )

    @Test
    fun `projects onto midpoint of long segment rather than nearest vertex`() {
        val snapper = RouteSnapper()
        // Midpoint of the 1.1 km segment, offset ~10 m East
        val fix = GeoPoint(lat = 38.7050, lon = -9.13988)
        val result = snapper.snap(fix, straightNorthRoute)

        assertFalse(result.isOffRoute)
        assertTrue("Expected lateral error ~10m, got ${result.lateralErrorMeters}", result.lateralErrorMeters in 5.0..15.0)
        assertTrue("Expected snapped lat near 38.7050, got ${result.snappedPoint.lat}", kotlin.math.abs(result.snappedPoint.lat - 38.7050) < 1e-4)
        assertTrue("Expected snapped lon on route (-9.1400), got ${result.snappedPoint.lon}", kotlin.math.abs(result.snappedPoint.lon - (-9.1400)) < 1e-5)
    }

    @Test
    fun `hysteresis prevents flapping between on-route and off-route`() {
        val snapper = RouteSnapper(snapEnterMeters = 25.0, offRouteExitMeters = 45.0)
        // Start on route
        assertFalse(snapper.snap(GeoPoint(38.7050, -9.1400), straightNorthRoute).isOffRoute)
        // Drift 35 m East: still on route (< 45 m exit threshold)
        assertFalse(snapper.snap(GeoPoint(38.7050, -9.13960), straightNorthRoute).isOffRoute)
        // Drift 60 m East: now off route (> 45 m)
        assertTrue(snapper.snap(GeoPoint(38.7050, -9.13930), straightNorthRoute).isOffRoute)
        // Return to 35 m East: stays off route until within 25 m enter threshold
        assertTrue(snapper.snap(GeoPoint(38.7050, -9.13960), straightNorthRoute).isOffRoute)
        // Return to 10 m East: snaps back on route
        assertFalse(snapper.snap(GeoPoint(38.7050, -9.13988), straightNorthRoute).isOffRoute)
    }
}
