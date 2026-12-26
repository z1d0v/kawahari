package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.HazardType
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidanceEngineTest {

    private fun sampleRoute(): PlannedRoute {
        // ~1.11 km North segment
        val p0 = GeoPoint(47.3000, 8.5400)
        val p1 = GeoPoint(47.3100, 8.5400)
        return PlannedRoute(
            id = "route-1",
            title = "Test",
            profile = RouteProfile.CURVY,
            totalDistanceMeters = 1113,
            estimatedDurationSec = 60,
            geometry = listOf(p0, p1),
            waypoints = listOf(p1),
            steps = listOf(
                RouteStep(ManeuverType.RIGHT, distanceFromStartMeters = 500, geometryIndex = 0, streetName = "H19"),
                RouteStep(ManeuverType.LEFT, distanceFromStartMeters = 600, geometryIndex = 0, streetName = "S42"),
                RouteStep(ManeuverType.ARRIVE, distanceFromStartMeters = 1113, geometryIndex = 1, streetName = "Destination"),
            ),
        )
    }

    @Test
    fun `computes countdown, then-turn chaining, and speed-scaled voice cues`() {
        val engine = GuidanceEngine()
        val nav = NavState(activeRoute = sampleRoute())

        // At ~222 m along route (~280 m before RIGHT turn at 500 m), moving 20 m/s -> early cue (300 m) fires
        val fix1 = GeoPoint(lat = 47.3020, lon = 8.5400, speedMps = 20f, timestampMs = 1000L)
        val u1 = engine.onLocationUpdate(fix1, nav)
        assertEquals(ManeuverType.RIGHT, u1.navState.currentManeuver?.type)
        assertEquals(ManeuverType.LEFT, u1.navState.currentManeuver?.thenType)
        assertEquals(100, u1.navState.currentManeuver?.thenDistanceMeters)
        assertTrue(u1.events.any { it is GuidanceEvent.Speak && it.phrase.contains("turn right") })

        // At ~466 m along route (~34 m before turn) -> imminent & confirm cue fires
        val fix2 = GeoPoint(lat = 47.3042, lon = 8.5400, speedMps = 12f, timestampMs = 2000L)
        val u2 = engine.onLocationUpdate(fix2, u1.navState)
        assertTrue(u2.navState.currentManeuver!!.isImminent)
        assertTrue(u2.events.any { it is GuidanceEvent.Speak && it.phrase == "Turn right" })
    }

    @Test
    fun `emits reroute after three consecutive off-route fixes and retries after cooldown if still off route`() {
        val engine = GuidanceEngine(offRouteFixesToReroute = 3, rerouteRetryIntervalMs = 10_000L)
        val nav = NavState(activeRoute = sampleRoute())

        // ~100 m East of route
        val off = GeoPoint(lat = 47.3030, lon = 8.5414, speedMps = 15f, timestampMs = 1_000L)
        val u1 = engine.onLocationUpdate(off, nav, nowMs = 1_000L)
        assertTrue(u1.events.none { it is GuidanceEvent.RerouteNeeded })
        val u2 = engine.onLocationUpdate(off.copy(timestampMs = 2_000L), u1.navState, nowMs = 2_000L)
        assertTrue(u2.events.none { it is GuidanceEvent.RerouteNeeded })
        val u3 = engine.onLocationUpdate(off.copy(timestampMs = 3_000L), u2.navState, nowMs = 3_000L)
        assertTrue(u3.events.any { it is GuidanceEvent.RerouteNeeded })

        // Within cooldown (5 s later): no duplicate reroute
        val u4 = engine.onLocationUpdate(off.copy(timestampMs = 8_000L), u3.navState.copy(isRerouting = false), nowMs = 8_000L)
        assertTrue(u4.events.none { it is GuidanceEvent.RerouteNeeded })

        // Past 10 s retry interval while still off-route: automatically retries reroute!
        val u5 = engine.onLocationUpdate(off.copy(timestampMs = 14_000L), u4.navState, nowMs = 14_000L)
        assertTrue(u5.events.any { it is GuidanceEvent.RerouteNeeded })
    }

    @Test
    fun `forward-only rerouting drops passed and bypassed shaping points while keeping upcoming ones`() {
        val origin = GeoPoint(47.3000, 8.5400)
        val viaPassed = GeoPoint(47.3100, 8.5400)    // ~1.1 km North
        val viaBypassed = GeoPoint(47.3200, 8.5400)  // ~2.2 km North
        val viaAhead = GeoPoint(47.3400, 8.5400)     // ~4.4 km North
        val dest = GeoPoint(47.3600, 8.5400)         // ~6.6 km North

        val route = PlannedRoute(
            id = "multi-via",
            title = "Multi Via",
            profile = RouteProfile.CURVY,
            totalDistanceMeters = 6670,
            estimatedDurationSec = 400,
            geometry = listOf(origin, viaPassed, viaBypassed, viaAhead, dest),
            waypoints = listOf(origin, viaPassed, viaBypassed, viaAhead, dest),
            steps = emptyList(),
        )

        // Rider bypassed viaBypassed on a parallel road ~300 m East and is already North of it
        val parallelFix = GeoPoint(47.3260, 8.5440)
        val remaining = GuidanceEngine.resolveForwardRemainingWaypoints(
            fix = parallelFix,
            route = route,
            alongRouteMeters = 1800,
        )
        assertEquals(listOf(viaAhead, dest), remaining)
    }

    @Test
    fun `walking guidance uses pedestrian ETA, suppresses speed cameras, and emits pocket haptics`() {
        val p0 = GeoPoint(47.3000, 8.5400)
        val p1 = GeoPoint(47.3050, 8.5400) // ~556 m North
        val walkRoute = PlannedRoute(
            id = "walk-1",
            title = "Cafe Walk",
            profile = RouteProfile.WALK_DIRECT,
            totalDistanceMeters = 556,
            estimatedDurationSec = 420,
            geometry = listOf(p0, p1),
            waypoints = listOf(p1),
            steps = listOf(
                RouteStep(ManeuverType.LEFT, distanceFromStartMeters = 200, geometryIndex = 0, streetName = "Footpath"),
                RouteStep(ManeuverType.ARRIVE, distanceFromStartMeters = 556, geometryIndex = 1, streetName = "Cafe"),
            ),
        )
        val engine = GuidanceEngine()
        val nav = NavState(activeRoute = walkRoute)
        val camera = ActiveAlert(
            id = "cam-1",
            type = HazardType.FIXED_SPEED_CAMERA,
            distanceMeters = 120,
            enforcedLimitKmh = 50,
        )

        // ~150 m along (50 m before LEFT turn) -> early 60 m cue fires, NO camera alert, pedestrian ETA (>250 s)
        val fix1 = GeoPoint(lat = 47.30135, lon = 8.5400, speedMps = 1.35f, timestampMs = 10_000L)
        val u1 = engine.onLocationUpdate(fix1, nav, nearbyHazard = camera, nowMs = 10_000L)
        assertNull("Speed cameras must be suppressed in walking mode", u1.navState.activeAlert)
        assertNull("Rally curve warnings must be suppressed in walking mode", u1.navState.upcomingCurve)
        val etaSec = ((u1.navState.etaEpochMs!! - 10_000L) / 1000L).toInt()
        assertTrue("Expected walking ETA ~300s, got $etaSec", etaSec in 240..380)
        assertTrue(u1.events.any { it is GuidanceEvent.Speak && it.phrase.contains("turn left") })

        // ~188 m along (12 m before LEFT turn) -> confirm cue + LEFT pocket haptic fires
        val fix2 = GeoPoint(lat = 47.30169, lon = 8.5400, speedMps = 1.3f, timestampMs = 35_000L)
        val u2 = engine.onLocationUpdate(fix2, u1.navState, nowMs = 35_000L)
        assertTrue(u2.events.contains(GuidanceEvent.WalkHaptic(WalkHapticCue.LEFT)))

        // ~8 m from destination -> arrives & emits ARRIVED pocket haptic
        val fix3 = GeoPoint(lat = 47.30493, lon = 8.5400, speedMps = 1.2f, timestampMs = 300_000L)
        val u3 = engine.onLocationUpdate(fix3, u2.navState, nowMs = 300_000L)
        assertTrue(u3.events.contains(GuidanceEvent.Arrived))
        assertTrue(u3.events.contains(GuidanceEvent.WalkHaptic(WalkHapticCue.ARRIVED)))
    }
}
