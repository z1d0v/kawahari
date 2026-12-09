package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile

data class RouteOptions(
    val profile: RouteProfile = RouteProfile.CURVY,
    val avoidMotorways: Boolean = false,
    val avoidUnpaved: Boolean = true,
)

data class RouteBenchmark(
    val engineName: String,
    val computeMs: Long,
    val route: PlannedRoute,
)

/**
 * Swappable offline routing engine abstraction.
 * Phase 0.5 benchmarks GraphHopper (static precompiled profiles, no Janino) vs. embedded BRouter
 * directly on the Pixel 9 Pro behind this interface.
 */
interface OfflineRouter {
    val engineName: String

    suspend fun computeRoute(
        origin: GeoPoint,
        destination: GeoPoint,
        viaPoints: List<GeoPoint> = emptyList(),
        options: RouteOptions = RouteOptions(),
    ): RouteBenchmark

    suspend fun computeQuickLoop(
        origin: GeoPoint,
        targetDistanceKm: Int,
        headingDegrees: Float?,
        options: RouteOptions = RouteOptions(),
    ): RouteBenchmark
}
