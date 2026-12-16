package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

data class SnapResult(
    val snappedPoint: GeoPoint,
    val segmentIndex: Int,
    val lateralErrorMeters: Double,
    val distanceAlongRouteMeters: Double,
    val isOffRoute: Boolean,
)

/**
 * Projects GPS fixes onto route polyline segments (not nearest vertex) with lateral hysteresis
 * so the rider arrow stays glued smoothly to the road without jittering across intersections.
 */
class RouteSnapper(
    private val snapEnterMeters: Double = 28.0,
    private val offRouteExitMeters: Double = 45.0,
) {
    private var lastSegmentIndex: Int = 0
    private var wasOffRoute: Boolean = false

    fun reset() {
        lastSegmentIndex = 0
        wasOffRoute = false
    }

    fun snap(fix: GeoPoint, route: List<GeoPoint>): SnapResult {
        if (route.size < 2) {
            return SnapResult(
                snappedPoint = fix,
                segmentIndex = 0,
                lateralErrorMeters = 0.0,
                distanceAlongRouteMeters = 0.0,
                isOffRoute = false,
            )
        }

        val cosLat = cos(Math.toRadians(fix.lat)).coerceAtLeast(1e-6)
        val metersPerDegLat = 111_320.0
        val metersPerDegLon = 111_320.0 * cosLat

        var bestSeg = 0
        var bestLat = fix.lat
        var bestLon = fix.lon
        var bestError = Double.POSITIVE_INFINITY
        var bestScore = Double.POSITIVE_INFINITY
        var bestDistanceAlong = 0.0
        var cumulativeMeters = 0.0

        for (i in 0 until route.lastIndex) {
            val a = route[i]
            val b = route[i + 1]

            val ax = (a.lon - fix.lon) * metersPerDegLon
            val ay = (a.lat - fix.lat) * metersPerDegLat
            val bx = (b.lon - fix.lon) * metersPerDegLon
            val by = (b.lat - fix.lat) * metersPerDegLat

            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            val segLen = hypot(abx, aby)

            val t = if (abLenSq > 1e-9) {
                ((-ax * abx - ay * aby) / abLenSq).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            val px = ax + t * abx
            val py = ay + t * aby
            val errorMeters = hypot(px, py)

            // Prefer staying near the previous segment when two segments overlap at a junction.
            val jumpPenalty = if (i < lastSegmentIndex) 8.0 else abs(i - lastSegmentIndex).coerceAtMost(5) * 1.5
            val score = errorMeters + jumpPenalty

            if (score < bestScore) {
                bestScore = score
                bestError = errorMeters
                bestSeg = i
                bestLat = a.lat + t * (b.lat - a.lat)
                bestLon = a.lon + t * (b.lon - a.lon)
                bestDistanceAlong = cumulativeMeters + t * segLen
            }
            cumulativeMeters += segLen
        }

        val threshold = if (wasOffRoute) snapEnterMeters else offRouteExitMeters
        val offRoute = bestError > threshold
        wasOffRoute = offRoute
        if (!offRoute) {
            lastSegmentIndex = bestSeg
        }

        val segBearing = route[bestSeg].bearingDegreesTo(route[bestSeg + 1])
        val snapped = if (offRoute) {
            fix
        } else {
            fix.copy(lat = bestLat, lon = bestLon, bearingDeg = segBearing)
        }

        return SnapResult(
            snappedPoint = snapped,
            segmentIndex = bestSeg,
            lateralErrorMeters = bestError,
            distanceAlongRouteMeters = bestDistanceAlong,
            isOffRoute = offRoute,
        )
    }
}
