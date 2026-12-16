package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.CurveDirection
import io.github.z1d0v.kawahari.core.model.CurveSeverity
import io.github.z1d0v.kawahari.core.model.CurveWarning
import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.roundToInt

data class RouteProfileMetrics(
    val elevationGainM: Int,
    val elevationLossM: Int,
    val minElevationM: Int,
    val maxElevationM: Int,
    val hasElevationData: Boolean,
    /** Normalized 0f..1f elevation sparkline values across the route. */
    val elevationSamples: List<Float>,
    /** Normalized 0f..1f twistiness intensity per segment bucket across the route. */
    val twistinessSamples: List<Float>,
    val hairpinCount: Int,
    val sharpBendCount: Int,
    /** 0..100 fun/twistiness score for quick comparison between route profiles. */
    val twistyScore: Int,
)

/**
 * Pure-JVM geometric curve & elevation analyzer for motorcycle pace notes and route sparklines.
 * Works directly on BRouter's dense polyline (with SRTM elevationM when available).
 */
object CurveAnalyzer {

    fun analyzeRoute(geometry: List<GeoPoint>, buckets: Int = 44): RouteProfileMetrics {
        if (geometry.size < 3) {
            return RouteProfileMetrics(
                elevationGainM = 0,
                elevationLossM = 0,
                minElevationM = 0,
                maxElevationM = 0,
                hasElevationData = false,
                elevationSamples = emptyList(),
                twistinessSamples = emptyList(),
                hairpinCount = 0,
                sharpBendCount = 0,
                twistyScore = 0,
            )
        }

        val n = geometry.size
        val cumDist = DoubleArray(n)
        for (i in 1 until n) {
            cumDist[i] = cumDist[i - 1] + geometry[i - 1].distanceMetersTo(geometry[i])
        }
        val totalDistM = cumDist.last().coerceAtLeast(1.0)

        // Elevation stats (with 3 m deadband to ignore SRTM micro-jitter)
        val elevs = geometry.mapNotNull { it.elevationM }
        val hasElev = elevs.size >= (n / 3).coerceAtLeast(2)
        var gain = 0f
        var loss = 0f
        var minElev = Float.POSITIVE_INFINITY
        var maxElev = Float.NEGATIVE_INFINITY
        if (hasElev) {
            var anchor = elevs.first()
            for (e in elevs) {
                if (e < minElev) minElev = e
                if (e > maxElev) maxElev = e
                val diff = e - anchor
                if (diff >= 3.0f) {
                    gain += diff
                    anchor = e
                } else if (diff <= -3.0f) {
                    loss += -diff
                    anchor = e
                }
            }
        }

        // Bucketed elevation + twistiness intensity
        val bucketCount = buckets.coerceIn(8, 96)
        val bucketAngleSum = DoubleArray(bucketCount)
        val bucketDistSum = DoubleArray(bucketCount)
        val bucketElevSum = DoubleArray(bucketCount)
        val bucketElevCount = IntArray(bucketCount)

        var totalTurnDeg = 0.0
        var hairpins = 0
        var sharpBends = 0
        var inCurvePeak = 0f

        for (i in 1 until n - 1) {
            val d1 = geometry[i - 1].distanceMetersTo(geometry[i])
            val d2 = geometry[i].distanceMetersTo(geometry[i + 1])
            if (d1 < 2.0 || d2 < 2.0) continue

            val b1 = geometry[i - 1].bearingDegreesTo(geometry[i])
            val b2 = geometry[i].bearingDegreesTo(geometry[i + 1])
            val delta = abs(signedBearingDeltaDeg(b1, b2)).toDouble()
            totalTurnDeg += delta

            val bIdx = ((cumDist[i] / totalDistM) * (bucketCount - 1)).roundToInt().coerceIn(0, bucketCount - 1)
            bucketAngleSum[bIdx] += delta
            bucketDistSum[bIdx] += d1

            geometry[i].elevationM?.let { e ->
                bucketElevSum[bIdx] += e.toDouble()
                bucketElevCount[bIdx]++
            }

            // Track contiguous bend and classify by its peak chord deflection
            val chordDeflection = abs(measureWindowDeflectionDeg(geometry, cumDist, i, halfWindowM = 45.0))
            if (chordDeflection >= 72f) {
                if (chordDeflection > inCurvePeak) inCurvePeak = chordDeflection
            } else if (inCurvePeak >= 72f) {
                if (inCurvePeak >= 110f) hairpins++ else sharpBends++
                inCurvePeak = 0f
            }
        }
        if (inCurvePeak >= 72f) {
            if (inCurvePeak >= 110f) hairpins++ else sharpBends++
        }

        val elevSamples = if (hasElev && maxElev > minElev + 1f) {
            val span = (maxElev - minElev).toDouble()
            var lastNorm = 0.5f
            List(bucketCount) { b ->
                if (bucketElevCount[b] > 0) {
                    val avg = bucketElevSum[b] / bucketElevCount[b]
                    lastNorm = ((avg - minElev) / span).toFloat().coerceIn(0f, 1f)
                }
                lastNorm
            }
        } else {
            emptyList()
        }

        val rawTwist = DoubleArray(bucketCount) { b ->
            val km = (bucketDistSum[b] / 1000.0).coerceAtLeast(0.08)
            bucketAngleSum[b] / km
        }
        // Normalize twistiness against a lively mountain road (~500 deg/km = 1.0)
        val twistSamples = rawTwist.map { degPerKm -> (degPerKm / 500.0).toFloat().coerceIn(0.05f, 1f) }
        val degPerKmOverall = totalTurnDeg / (totalDistM / 1000.0).coerceAtLeast(0.2)
        val twistyScore = ((degPerKmOverall / 420.0) * 100.0).roundToInt().coerceIn(5, 100)

        return RouteProfileMetrics(
            elevationGainM = gain.roundToInt(),
            elevationLossM = loss.roundToInt(),
            minElevationM = if (hasElev) minElev.roundToInt() else 0,
            maxElevationM = if (hasElev) maxElev.roundToInt() else 0,
            hasElevationData = hasElev,
            elevationSamples = elevSamples,
            twistinessSamples = twistSamples,
            hairpinCount = hairpins,
            sharpBendCount = sharpBends,
            twistyScore = twistyScore,
        )
    }

    /**
     * Scans ahead of [currentIndex] along [geometry] and returns the nearest sharp bend or hairpin
     * within [[lookaheadMinM], [lookaheadMaxM]] for rally-style dash pace notes.
     */
    fun detectUpcomingCurve(
        geometry: List<GeoPoint>,
        currentIndex: Int,
        lookaheadMinM: Double = 65.0,
        lookaheadMaxM: Double = 360.0,
    ): CurveWarning? {
        if (geometry.size < 5) return null
        val startIdx = currentIndex.coerceIn(0, geometry.lastIndex - 2)

        // Build local cumulative distances up to lookaheadMaxM + 80 m
        val localDist = DoubleArray(geometry.size - startIdx)
        var endRel = 0
        for (k in 1 until localDist.size) {
            localDist[k] = localDist[k - 1] + geometry[startIdx + k - 1].distanceMetersTo(geometry[startIdx + k])
            endRel = k
            if (localDist[k] > lookaheadMaxM + 90.0) break
        }
        if (endRel < 3) return null

        var best: CurveWarning? = null
        for (rel in 1 until endRel) {
            val distAhead = localDist[rel]
            if (distAhead < lookaheadMinM) continue
            if (distAhead > lookaheadMaxM) break

            val signedDeflection = measureLocalDeflectionDeg(geometry, startIdx, localDist, endRel, rel, halfWindowM = 45.0)
            val mag = abs(signedDeflection)
            if (mag < 72f) continue

            val severity = when {
                mag >= 110f -> CurveSeverity.HAIRPIN
                mag >= 72f -> CurveSeverity.SHARP
                else -> CurveSeverity.MODERATE
            }
            val dir = if (signedDeflection < 0f) CurveDirection.LEFT else CurveDirection.RIGHT
            val roundedDist = ((distAhead / 10.0).roundToInt() * 10).coerceAtLeast(50)

            // Prefer the nearest hairpin, or nearest sharp bend if no hairpin is found immediately
            if (best == null || (severity == CurveSeverity.HAIRPIN && best.severity != CurveSeverity.HAIRPIN)) {
                best = CurveWarning(
                    severity = severity,
                    direction = dir,
                    distanceMeters = roundedDist,
                    turnAngleDeg = mag.roundToInt(),
                )
                if (severity == CurveSeverity.HAIRPIN) break
            }
        }
        return best
    }

    private fun measureWindowDeflectionDeg(
        geometry: List<GeoPoint>,
        cumDist: DoubleArray,
        centerIdx: Int,
        halfWindowM: Double,
    ): Float {
        var backIdx = centerIdx
        while (backIdx > 0 && (cumDist[centerIdx] - cumDist[backIdx]) < halfWindowM) backIdx--
        var fwdIdx = centerIdx
        while (fwdIdx < geometry.lastIndex && (cumDist[fwdIdx] - cumDist[centerIdx]) < halfWindowM) fwdIdx++
        if (backIdx == centerIdx || fwdIdx == centerIdx) return 0f

        val inBearing = geometry[backIdx].bearingDegreesTo(geometry[centerIdx])
        val outBearing = geometry[centerIdx].bearingDegreesTo(geometry[fwdIdx])
        return signedBearingDeltaDeg(inBearing, outBearing)
    }

    private fun measureLocalDeflectionDeg(
        geometry: List<GeoPoint>,
        startIdx: Int,
        localDist: DoubleArray,
        endRel: Int,
        centerRel: Int,
        halfWindowM: Double,
    ): Float {
        var backRel = centerRel
        while (backRel > 0 && (localDist[centerRel] - localDist[backRel]) < halfWindowM) backRel--
        var fwdRel = centerRel
        while (fwdRel < endRel && (localDist[fwdRel] - localDist[centerRel]) < halfWindowM) fwdRel++
        if (backRel == centerRel || fwdRel == centerRel) return 0f

        val inBearing = geometry[startIdx + backRel].bearingDegreesTo(geometry[startIdx + centerRel])
        val outBearing = geometry[startIdx + centerRel].bearingDegreesTo(geometry[startIdx + fwdRel])
        return signedBearingDeltaDeg(inBearing, outBearing)
    }

    /** Signed turn angle in degrees in (-180, +180]: negative = left turn, positive = right turn. */
    fun signedBearingDeltaDeg(fromBearing: Float, toBearing: Float): Float {
        var diff = (toBearing - fromBearing) % 360f
        if (diff > 180f) diff -= 360f
        if (diff <= -180f) diff += 360f
        return diff
    }
}
