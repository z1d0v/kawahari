package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile

data class RouteOptions(
    val profile: RouteProfile = RouteProfile.CURVY,
    val avoidMotorways: Boolean = false,
    val avoidUnpaved: Boolean = true,
    val avoidStairs: Boolean = false,
)

data class RouteBenchmark(
    val engineName: String,
    val computeMs: Long,
    val route: PlannedRoute,
)

/**
 * Swappable offline routing engine abstraction backed by embedded BRouter on device.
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
