package io.github.z1d0v.kawahari.core.model

enum class TravelMode(val label: String) {
    RIDE("Ride"),
    WALK("Walk"),
}

enum class RouteProfile(
    val label: String,
    val mode: TravelMode = TravelMode.RIDE,
) {
    FASTEST("Fastest", TravelMode.RIDE),
    CURVY("Curvy", TravelMode.RIDE),
    EXTRA_CURVY("Extra curvy", TravelMode.RIDE),
    WALK_DIRECT("Direct", TravelMode.WALK),
    WALK_SCENIC("Scenic", TravelMode.WALK),
    ;

    val isWalking: Boolean
        get() = mode == TravelMode.WALK

    companion object {
        val RIDE_PROFILES: List<RouteProfile> = listOf(FASTEST, CURVY, EXTRA_CURVY)
        val WALK_PROFILES: List<RouteProfile> = listOf(WALK_DIRECT, WALK_SCENIC)
    }
}

enum class ManeuverType {
    STRAIGHT,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    UTURN,
    ROUNDABOUT,
    ARRIVE,
}

data class Maneuver(
    val type: ManeuverType,
    val distanceMeters: Int,
    val streetName: String,
    val roundaboutExit: Int? = null,
    val thenType: ManeuverType? = null,
    val thenDistanceMeters: Int? = null,
) {
    val isImminent: Boolean
        get() = distanceMeters <= IMMINENT_THRESHOLD_M

    companion object {
        const val IMMINENT_THRESHOLD_M = 40
        const val SHOW_THEN_THRESHOLD_M = 150
    }
}

enum class HazardType {
    FIXED_SPEED_CAMERA,
    AVERAGE_SPEED_ZONE,
    RED_LIGHT_CAMERA,
    LEVEL_CROSSING,
    SPEED_BUMP,
}

data class ActiveAlert(
    val id: String,
    val type: HazardType,
    val distanceMeters: Int,
    val enforcedLimitKmh: Int? = null,
    val dismissed: Boolean = false,
)

enum class CurveSeverity {
    MODERATE,
    SHARP,
    HAIRPIN,
}

enum class CurveDirection {
    LEFT,
    RIGHT,
}

data class CurveWarning(
    val severity: CurveSeverity,
    val direction: CurveDirection,
    val distanceMeters: Int,
    val turnAngleDeg: Int,
)

data class FuelStop(
    val id: String,
    val name: String,
    val brand: String,
    val location: GeoPoint,
    val distanceAlongRouteMeters: Int,
    val detourMeters: Int,
)

data class DashFavorite(
    val id: String,
    val name: String,
    val tag: String,
    val location: GeoPoint,
)

data class RouteStep(
    val type: ManeuverType,
    val distanceFromStartMeters: Int,
    val geometryIndex: Int,
    val streetName: String = "",
    val roundaboutExit: Int? = null,
)

data class PlannedRoute(
    val id: String,
    val title: String,
    val profile: RouteProfile,
    val totalDistanceMeters: Int,
    val estimatedDurationSec: Int,
    val geometry: List<GeoPoint>,
    val waypoints: List<GeoPoint> = emptyList(),
    val steps: List<RouteStep> = emptyList(),
    val createdAtMs: Long = 0L,
)

data class NavState(
    val activeRoute: PlannedRoute? = null,
    val currentLocation: GeoPoint? = null,
    val snappedLocation: GeoPoint? = null,
    val currentManeuver: Maneuver? = null,
    val activeAlert: ActiveAlert? = null,
    val upcomingCurve: CurveWarning? = null,
    val nearbyFuelStops: List<FuelStop> = emptyList(),
    val favoriteDestinations: List<DashFavorite> = emptyList(),
    val lowFuelAlertKm: Int? = null,
    val speedLimitKmh: Int? = null,
    val remainingDistanceMeters: Int = 0,
    val etaEpochMs: Long? = null,
    val isOffRoute: Boolean = false,
    val isRerouting: Boolean = false,
)
