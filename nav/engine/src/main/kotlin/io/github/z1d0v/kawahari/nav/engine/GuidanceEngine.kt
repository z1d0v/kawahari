package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.HazardType
import io.github.z1d0v.kawahari.core.model.Maneuver
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteStep
import kotlin.math.max
import kotlin.math.roundToInt

enum class WalkHapticCue {
    LEFT,
    RIGHT,
    ARRIVED,
}

sealed interface GuidanceEvent {
    data class Speak(val phrase: String) : GuidanceEvent
    data class WalkHaptic(val cue: WalkHapticCue) : GuidanceEvent
    data class RerouteNeeded(val from: GeoPoint, val remainingWaypoints: List<GeoPoint>) : GuidanceEvent
    data object Arrived : GuidanceEvent
}

data class GuidanceUpdate(
    val navState: NavState,
    val events: List<GuidanceEvent> = emptyList(),
)

/**
 * Pure-JVM live turn-by-turn guidance engine.
 * - Snaps GNSS fixes to route segments with lateral hysteresis.
 * - Tracks next maneuver countdown, "then X m" chaining, imminent hold (<= 40 m), and arrival.
 * - Triggers reroute after [offRouteFixesToReroute] consecutive off-route fixes while preserving waypoints.
 * - Schedules speed-scaled voice cues (early + confirm) and directional camera alerts.
 */
class GuidanceEngine(
    private val snapper: RouteSnapper = RouteSnapper(),
    private val offRouteFixesToReroute: Int = 3,
    private val rerouteRetryIntervalMs: Long = 10_000L,
    private val arrivalRadiusMeters: Double = 35.0,
) {
    private var activeRouteId: String? = null
    private var consecutiveOffRoute: Int = 0
    private var lastRerouteEmitMs: Long = Long.MIN_VALUE
    private var spokeOffRouteForExcursion: Boolean = false
    private var arrivedEmitted: Boolean = false

    private val spokenEarlySteps = mutableSetOf<Int>()
    private val spokenConfirmSteps = mutableSetOf<Int>()
    private val spokenAlertIds = mutableSetOf<String>()
    private val dismissedAlertIds = mutableSetOf<String>()

    fun reset(routeId: String? = null) {
        activeRouteId = routeId
        snapper.reset()
        consecutiveOffRoute = 0
        lastRerouteEmitMs = Long.MIN_VALUE
        spokeOffRouteForExcursion = false
        arrivedEmitted = false
        spokenEarlySteps.clear()
        spokenConfirmSteps.clear()
        spokenAlertIds.clear()
        dismissedAlertIds.clear()
    }

    fun dismissAlert(alertId: String) {
        dismissedAlertIds.add(alertId)
    }

    fun onLocationUpdate(
        fix: GeoPoint,
        currentNav: NavState,
        nearbyHazard: ActiveAlert? = null,
        lessChatty: Boolean = false,
        nowMs: Long = fix.timestampMs,
    ): GuidanceUpdate {
        val route = currentNav.activeRoute
        val isWalking = route?.profile?.isWalking == true
        val events = mutableListOf<GuidanceEvent>()

        // Suppress vehicle speed-camera alerts while walking on foot
        val resolvedAlert = if (isWalking) {
            null
        } else {
            nearbyHazard?.let { hazard ->
                val dismissed = hazard.id in dismissedAlertIds
                if (!dismissed && spokenAlertIds.add(hazard.id)) {
                    events.add(GuidanceEvent.Speak(formatHazardPhrase(hazard)))
                }
                hazard.copy(dismissed = dismissed)
            }
        }

        if (route == null || route.geometry.size < 2) {
            return GuidanceUpdate(
                navState = currentNav.copy(
                    currentLocation = fix,
                    snappedLocation = fix,
                    activeAlert = resolvedAlert,
                    isOffRoute = false,
                ),
                events = events,
            )
        }

        if (route.id != activeRouteId) {
            reset(route.id)
        }

        val snap = snapper.snap(fix, route.geometry)
        val totalM = route.totalDistanceMeters.coerceAtLeast(1)
        val alongM = snap.distanceAlongRouteMeters.roundToInt().coerceIn(0, totalM)
        val remainingM = (totalM - alongM).coerceAtLeast(0)

        // Off-route tracking with reroute hysteresis, automatic retry on failure, & smart forward-only waypoints
        val rerouteRequestedThisTick: Boolean
        if (snap.isOffRoute) {
            consecutiveOffRoute++
            val retryElapsed = lastRerouteEmitMs == Long.MIN_VALUE || (nowMs - lastRerouteEmitMs) >= rerouteRetryIntervalMs
            if (consecutiveOffRoute >= offRouteFixesToReroute && retryElapsed) {
                lastRerouteEmitMs = nowMs
                rerouteRequestedThisTick = true
                val remainingWaypoints = resolveForwardRemainingWaypoints(
                    fix = fix,
                    route = route,
                    alongRouteMeters = alongM,
                )
                events.add(GuidanceEvent.RerouteNeeded(fix, remainingWaypoints))
                if (!spokeOffRouteForExcursion) {
                    spokeOffRouteForExcursion = true
                    events.add(GuidanceEvent.Speak("Off route, recalculating"))
                }
            } else {
                rerouteRequestedThisTick = false
            }
        } else {
            consecutiveOffRoute = 0
            lastRerouteEmitMs = Long.MIN_VALUE
            spokeOffRouteForExcursion = false
            rerouteRequestedThisTick = false
        }

        // Arrival check (tighter radius on foot so you reach the exact door/corner)
        val dest = route.geometry.last()
        val effectiveArrivalRadius = if (isWalking) 18.0 else arrivalRadiusMeters
        val effectiveArrivalRem = if (isWalking) 65 else 150
        if (!arrivedEmitted && fix.distanceMetersTo(dest) <= effectiveArrivalRadius && remainingM < effectiveArrivalRem) {
            arrivedEmitted = true
            events.add(GuidanceEvent.Speak("You have arrived at your destination"))
            if (isWalking) {
                events.add(GuidanceEvent.WalkHaptic(WalkHapticCue.ARRIVED))
            }
            events.add(GuidanceEvent.Arrived)
        }

        // Find next upcoming step
        val stepLeadM = if (isWalking) 4 else 8
        val nextIdx = route.steps.indexOfFirst { it.distanceFromStartMeters > alongM + stepLeadM }
            .takeIf { it >= 0 }
            ?: route.steps.lastIndex

        val maneuver = if (route.steps.isNotEmpty()) {
            val step = route.steps[nextIdx]
            val distToTurn = (step.distanceFromStartMeters - alongM).coerceAtLeast(0)
            val following = route.steps.getOrNull(nextIdx + 1)
            val thenGap = following?.let { (it.distanceFromStartMeters - step.distanceFromStartMeters).coerceAtLeast(0) }
            val showThenThreshold = if (isWalking) 45 else Maneuver.SHOW_THEN_THRESHOLD_M

            scheduleVoiceCues(
                stepIndex = nextIdx,
                step = step,
                distToTurnMeters = distToTurn,
                speedMps = if (isWalking) max(fix.speedMps, 1.35f) else max(fix.speedMps, 8f),
                isWalking = isWalking,
                lessChatty = lessChatty,
                events = events,
            )

            Maneuver(
                type = step.type,
                distanceMeters = roundDisplayDistance(distToTurn),
                streetName = step.streetName.ifBlank { defaultLabel(step.type) },
                roundaboutExit = step.roundaboutExit,
                thenType = following?.type?.takeIf { thenGap != null && thenGap <= showThenThreshold },
                thenDistanceMeters = thenGap?.takeIf { it <= showThenThreshold }?.let { roundDisplayDistance(it) },
            )
        } else {
            currentNav.currentManeuver
        }

        // Dynamic ETA from route nominal speed blended with current speed (walking vs riding scale)
        val nominalMps = totalM.toDouble() / route.estimatedDurationSec.coerceAtLeast(30)
        val blendedMps = if (isWalking) {
            if (fix.speedMps in 0.5f..3.0f) (nominalMps * 0.65 + fix.speedMps * 0.35) else nominalMps
        } else {
            if (fix.speedMps > 3f) (nominalMps * 0.65 + fix.speedMps * 0.35) else nominalMps
        }
        val minSpeedMps = if (isWalking) 0.8 else 5.0
        val etaSec = (remainingM / blendedMps.coerceAtLeast(minSpeedMps)).roundToInt()

        // Rally pace-note curve-ahead detector (motorcycle riding only — silent on foot)
        val upcomingCurve = if (!isWalking && !snap.isOffRoute) {
            CurveAnalyzer.detectUpcomingCurve(
                geometry = route.geometry,
                currentIndex = snap.segmentIndex,
            )
        } else null

        return GuidanceUpdate(
            navState = currentNav.copy(
                currentLocation = fix,
                snappedLocation = snap.snappedPoint,
                currentManeuver = maneuver,
                activeAlert = resolvedAlert,
                upcomingCurve = upcomingCurve,
                remainingDistanceMeters = remainingM,
                etaEpochMs = nowMs + etaSec * 1000L,
                isOffRoute = snap.isOffRoute,
                isRerouting = currentNav.isRerouting || rerouteRequestedThisTick,
            ),
            events = events,
        )
    }

    private fun scheduleVoiceCues(
        stepIndex: Int,
        step: RouteStep,
        distToTurnMeters: Int,
        speedMps: Float,
        isWalking: Boolean,
        lessChatty: Boolean,
        events: MutableList<GuidanceEvent>,
    ) {
        if (step.type == ManeuverType.ARRIVE) return

        val earlyTriggerM = if (isWalking) 60 else max(200f, speedMps * 15f).roundToInt().coerceAtMost(800)
        val confirmTriggerM = if (isWalking) 18 else max(55f, speedMps * 4f).roundToInt().coerceAtMost(180)

        if (distToTurnMeters <= confirmTriggerM && spokenConfirmSteps.add(stepIndex)) {
            events.add(GuidanceEvent.Speak(formatTurnPhrase(step, null)))
            if (isWalking) {
                hapticCueFor(step.type)?.let { events.add(GuidanceEvent.WalkHaptic(it)) }
            }
        } else if (!lessChatty && distToTurnMeters <= earlyTriggerM && distToTurnMeters > confirmTriggerM &&
            spokenEarlySteps.add(stepIndex)
        ) {
            events.add(GuidanceEvent.Speak(formatTurnPhrase(step, roundDisplayDistance(distToTurnMeters))))
        }
    }

    private fun hapticCueFor(type: ManeuverType): WalkHapticCue? = when (type) {
        ManeuverType.LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT, ManeuverType.UTURN -> WalkHapticCue.LEFT
        ManeuverType.RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT, ManeuverType.ROUNDABOUT -> WalkHapticCue.RIGHT
        ManeuverType.ARRIVE -> WalkHapticCue.ARRIVED
        ManeuverType.STRAIGHT -> null
    }

    private fun formatTurnPhrase(step: RouteStep, distanceMeters: Int?): String {
        val action = when (step.type) {
            ManeuverType.LEFT -> "turn left"
            ManeuverType.SHARP_LEFT -> "sharp left"
            ManeuverType.SLIGHT_LEFT -> "keep left"
            ManeuverType.RIGHT -> "turn right"
            ManeuverType.SHARP_RIGHT -> "sharp right"
            ManeuverType.SLIGHT_RIGHT -> "keep right"
            ManeuverType.UTURN -> "make a U-turn"
            ManeuverType.ROUNDABOUT -> if (step.roundaboutExit != null) {
                "take exit ${step.roundaboutExit} at the roundabout"
            } else {
                "enter the roundabout"
            }
            ManeuverType.ARRIVE -> "arrive at destination"
            ManeuverType.STRAIGHT -> "continue straight"
        }
        return if (distanceMeters != null) {
            "In $distanceMeters meters, $action"
        } else {
            action.replaceFirstChar { it.uppercase() }
        }
    }

    private fun formatHazardPhrase(alert: ActiveAlert): String {
        val dist = roundDisplayDistance(alert.distanceMeters)
        val kind = when (alert.type) {
            HazardType.FIXED_SPEED_CAMERA -> "Speed camera"
            HazardType.AVERAGE_SPEED_ZONE -> "Average speed zone"
            HazardType.RED_LIGHT_CAMERA -> "Red light camera"
            HazardType.LEVEL_CROSSING -> "Level crossing"
            HazardType.SPEED_BUMP -> "Speed bump"
        }
        val limit = alert.enforcedLimitKmh?.let { ", limit $it" } ?: ""
        return "$kind in $dist meters$limit"
    }

    private fun roundDisplayDistance(meters: Int): Int = when {
        meters < 50 -> (meters / 5) * 5
        meters < 200 -> (meters / 10) * 10
        meters < 1000 -> (meters / 50) * 50
        else -> (meters / 100) * 100
    }

    private fun defaultLabel(type: ManeuverType): String = when (type) {
        ManeuverType.ROUNDABOUT -> "Roundabout"
        ManeuverType.ARRIVE -> "Destination"
        else -> ""
    }

    companion object {
        /**
         * Smart forward-only reroute waypoint filter:
         * Drops the trip origin and any intermediate shaping/via point the rider has already passed
         * along the route (or bypassed so they are already closer to the next leg), preventing
         * annoying U-turn loop-backs while always preserving the final destination.
         */
        fun resolveForwardRemainingWaypoints(
            fix: GeoPoint,
            route: PlannedRoute,
            alongRouteMeters: Int,
        ): List<GeoPoint> {
            val dest = route.waypoints.lastOrNull() ?: route.geometry.last()
            if (route.waypoints.size <= 1) return listOf(dest)

            val geom = route.geometry
            val startPt = geom.firstOrNull()
            // Drop origin if included at index 0, and hold out the final destination
            val rawIntermediates = route.waypoints.dropLast(1).let { list ->
                if (startPt != null && list.isNotEmpty() && list.first().distanceMetersTo(startPt) <= 150.0) {
                    list.drop(1)
                } else {
                    list
                }
            }
            if (rawIntermediates.isEmpty()) return listOf(dest)

            // Precompute cumulative distance along route geometry to locate each shaping point
            val cumDist = DoubleArray(geom.size)
            for (i in 1 until geom.size) {
                cumDist[i] = cumDist[i - 1] + geom[i - 1].distanceMetersTo(geom[i])
            }

            fun alongMetersOf(pt: GeoPoint): Double {
                var bestIdx = 0
                var bestDist = Double.POSITIVE_INFINITY
                for (i in geom.indices) {
                    val d = pt.distanceMetersTo(geom[i])
                    if (d < bestDist) {
                        bestDist = d
                        bestIdx = i
                    }
                }
                return cumDist[bestIdx]
            }

            val kept = mutableListOf<GeoPoint>()
            for (i in rawIntermediates.indices) {
                val wp = rawIntermediates[i]
                val wpAlong = alongMetersOf(wp)
                // Already passed (or within 150 m of passing) this shaping point along the route
                if (wpAlong <= alongRouteMeters + 150.0) continue

                // If rider took a parallel road and is already closer to the next target than this shaping point is,
                // skip it rather than forcing a backwards U-turn!
                val nextTarget = rawIntermediates.getOrNull(i + 1) ?: dest
                val distFixToNext = fix.distanceMetersTo(nextTarget)
                val distWpToNext = wp.distanceMetersTo(nextTarget)
                val distFixToWp = fix.distanceMetersTo(wp)
                if (distFixToNext + 150.0 < distWpToNext && distFixToWp > 250.0) continue

                kept.add(wp)
            }

            return kept + dest
        }
    }
}
