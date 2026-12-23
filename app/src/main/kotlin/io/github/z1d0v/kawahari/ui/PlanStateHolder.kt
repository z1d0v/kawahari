package io.github.z1d0v.kawahari.ui

import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.TravelMode
import io.github.z1d0v.kawahari.nav.data.ParsedGpxRoute
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RegionSpec
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import io.github.z1d0v.kawahari.nav.data.RouteOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class PlanRoutingState(
    val travelMode: TravelMode = TravelMode.RIDE,
    val selectedDestName: String = "",
    val selectedDestSubtitle: String = "",
    val selectedDestPoint: GeoPoint? = null,
    val viaPoints: List<GeoPoint> = emptyList(),
    val benchmarks: List<RouteBenchmark> = emptyList(),
    val selectedIndex: Int = 0,
    val userPickedProfile: Boolean = false,
    val loadingProfiles: Set<RouteProfile> = emptySet(),
    val routingStage: String? = null,
    val busy: Boolean = false,
    val errorMsg: String? = null,
    val missingRegionNudge: RegionSpec? = null,
) {
    val chosen: RouteBenchmark?
        get() = benchmarks.getOrNull(selectedIndex)
}

/**
 * Deterministic state & progressive routing coordinator extracted from PlanTab.
 * Streams Fastest first (~0.2-1.2 s) so READY TO RIDE unlocks immediately, computes Curvy
 * in the background without blocking, and computes Extra Curvy lazily on demand.
 */
class PlanStateHolder(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlanRoutingState())
    val state: StateFlow<PlanRoutingState> = _state

    private var routingJob: Job? = null
    private var extraProfileJob: Job? = null

    fun cancelActiveRouting() {
        routingJob?.cancel()
        routingJob = null
        extraProfileJob?.cancel()
        extraProfileJob = null
        _state.update {
            it.copy(
                busy = false,
                loadingProfiles = emptySet(),
                routingStage = null,
            )
        }
    }

    fun clearRoute() {
        cancelActiveRouting()
        _state.value = PlanRoutingState()
    }

    fun selectProfileIndex(index: Int) {
        _state.update { it.copy(selectedIndex = index, userPickedProfile = true) }
    }

    fun selectSavedRoute(title: String, benchmark: RouteBenchmark) {
        cancelActiveRouting()
        _state.value = PlanRoutingState(
            travelMode = benchmark.route.profile.mode,
            selectedDestName = title,
            selectedDestSubtitle = if (benchmark.route.profile.isWalking) "Saved walk" else "Saved ride",
            selectedDestPoint = benchmark.route.geometry.lastOrNull(),
            benchmarks = listOf(benchmark),
            selectedIndex = 0,
        )
    }

    fun switchTravelMode(origin: GeoPoint, mode: TravelMode) {
        val cur = _state.value
        if (cur.travelMode == mode) return
        val dest = cur.selectedDestPoint
        if (dest == null) {
            _state.update { it.copy(travelMode = mode) }
            return
        }
        computeRoutesProgressively(
            origin = origin,
            destName = cur.selectedDestName,
            dest = dest,
            subtitle = cur.selectedDestSubtitle,
            vias = cur.viaPoints,
            travelMode = mode,
        )
    }

    fun clearMissingRegionNudge() {
        _state.update { it.copy(missingRegionNudge = null) }
    }

    fun setError(message: String) {
        _state.update { it.copy(errorMsg = message) }
    }

    fun computeRoutesProgressively(
        origin: GeoPoint,
        destName: String,
        dest: GeoPoint,
        subtitle: String = "",
        vias: List<GeoPoint> = _state.value.viaPoints,
        travelMode: TravelMode = _state.value.travelMode,
        avoidMotorways: Boolean = container.rideController.prefs.value.avoidMotorways,
        avoidUnpaved: Boolean = container.rideController.prefs.value.avoidUnpaved,
        avoidStairs: Boolean = container.rideController.prefs.value.avoidStairs,
    ) {
        cancelActiveRouting()

        if (!destName.startsWith("Pin ") && !destName.equals("Parked Bike", ignoreCase = true)) {
            container.placesStore.recordRecent(destName, subtitle.ifBlank { "Destination" }, dest)
        }

        val neededRegions = (listOf(origin, dest) + vias)
            .mapNotNull { RegionCatalog.detectRegion(it) }
            .distinctBy { it.id }
        val missingBeforeRoute = container.mapPackManager.missingRegionsForRoute(neededRegions).firstOrNull()
        if (missingBeforeRoute != null) {
            _state.value = PlanRoutingState(
                travelMode = travelMode,
                selectedDestName = destName,
                selectedDestSubtitle = subtitle,
                selectedDestPoint = dest,
                viaPoints = vias,
                missingRegionNudge = missingBeforeRoute,
            )
            return
        }

        val straightM = origin.distanceMetersTo(dest)
        val distHint = if (straightM < 1000.0) {
            "${straightM.toInt()} m"
        } else {
            String.format(Locale.US, "%.1f km", straightM / 1000.0)
        }
        val primaryProfile = if (travelMode == TravelMode.WALK) RouteProfile.WALK_DIRECT else RouteProfile.FASTEST
        val secondaryProfile = if (travelMode == TravelMode.WALK) RouteProfile.WALK_SCENIC else RouteProfile.CURVY

        _state.value = PlanRoutingState(
            travelMode = travelMode,
            selectedDestName = destName,
            selectedDestSubtitle = subtitle,
            selectedDestPoint = dest,
            viaPoints = vias,
            busy = true,
            loadingProfiles = setOf(primaryProfile, secondaryProfile),
            routingStage = if (travelMode == TravelMode.WALK) {
                "Finding footpaths ($distHint)…"
            } else {
                "Calculating Fastest route ($distHint)…"
            },
        )

        routingJob = scope.launch {
            val collected = mutableListOf<RouteBenchmark>()
            try {
                // Wave 1: Primary profile first (Fastest for Ride, Direct for Walk) -> unlocks Start immediately
                val wave1 = container.offlineRouter.computeRoute(
                    origin = origin,
                    destination = dest,
                    viaPoints = vias,
                    options = RouteOptions(
                        profile = primaryProfile,
                        avoidMotorways = avoidMotorways,
                        avoidUnpaved = avoidUnpaved,
                        avoidStairs = avoidStairs,
                    ),
                )
                collected += wave1
                _state.update {
                    it.copy(
                        benchmarks = collected.toList(),
                        selectedIndex = 0,
                        busy = false,
                        loadingProfiles = setOf(secondaryProfile),
                        routingStage = if (travelMode == TravelMode.WALK) {
                            "Direct walk ready • finding scenic footpaths…"
                        } else {
                            "Fastest ready • finding Curvy bends…"
                        },
                    )
                }

                // Wave 2: Secondary profile in background (Curvy for Ride, Scenic for Walk)
                try {
                    val wave2 = container.offlineRouter.computeRoute(
                        origin = origin,
                        destination = dest,
                        viaPoints = vias,
                        options = RouteOptions(
                            profile = secondaryProfile,
                            avoidMotorways = avoidMotorways,
                            avoidUnpaved = avoidUnpaved,
                            avoidStairs = avoidStairs,
                        ),
                    )
                    collected += wave2
                    val sorted = collected.sortedBy { it.route.profile.ordinal }
                    _state.update { cur ->
                        val targetProfile = if (cur.userPickedProfile) {
                            cur.chosen?.route?.profile ?: primaryProfile
                        } else {
                            primaryProfile
                        }
                        val nextIdx = sorted.indexOfFirst { it.route.profile == targetProfile }.coerceAtLeast(0)
                        cur.copy(benchmarks = sorted, selectedIndex = nextIdx)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Wave 1 route is already shown and navigable
                }

                val crossed = _state.value.chosen?.let {
                    RegionCatalog.regionsCrossedBy(it.route.geometry)
                }.orEmpty()
                val missing = container.mapPackManager.missingRegionsForRoute(crossed).firstOrNull()
                _state.update { it.copy(missingRegionNudge = missing) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val destReg = RegionCatalog.detectRegion(dest)
                if (destReg != null && !container.mapPackManager.statusFor(destReg).hasRouting) {
                    _state.update { it.copy(missingRegionNudge = destReg) }
                } else {
                    _state.update { it.copy(errorMsg = t.message ?: t.toString()) }
                }
            } finally {
                _state.update {
                    it.copy(
                        busy = false,
                        loadingProfiles = emptySet(),
                        routingStage = null,
                    )
                }
            }
        }
    }

    fun computeSingleProfileOnDemand(origin: GeoPoint, profile: RouteProfile) {
        val snap = _state.value
        val dest = snap.selectedDestPoint ?: return
        if (snap.loadingProfiles.contains(profile)) return
        extraProfileJob?.cancel()

        val prefs = container.rideController.prefs.value
        _state.update {
            it.copy(
                loadingProfiles = it.loadingProfiles + profile,
                routingStage = "Calculating ${profile.label} route…",
                errorMsg = null,
            )
        }
        extraProfileJob = scope.launch {
            try {
                val bm = container.offlineRouter.computeRoute(
                    origin = origin,
                    destination = dest,
                    viaPoints = snap.viaPoints,
                    options = RouteOptions(
                        profile = profile,
                        avoidMotorways = prefs.avoidMotorways,
                        avoidUnpaved = prefs.avoidUnpaved,
                        avoidStairs = prefs.avoidStairs,
                    ),
                )
                _state.update { cur ->
                    val updated = (cur.benchmarks.filterNot { it.route.profile == profile } + bm)
                        .sortedBy { it.route.profile.ordinal }
                    val idx = updated.indexOfFirst { it.route.profile == profile }.coerceAtLeast(0)
                    cur.copy(
                        benchmarks = updated,
                        selectedIndex = idx,
                        userPickedProfile = true,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { it.copy(errorMsg = "${profile.label}: ${t.message ?: "could not compute"}") }
            } finally {
                _state.update { cur ->
                    val remaining = cur.loadingProfiles - profile
                    cur.copy(
                        loadingProfiles = remaining,
                        routingStage = if (remaining.isEmpty()) null else cur.routingStage,
                    )
                }
            }
        }
    }

    fun computeQuickLoop(
        origin: GeoPoint,
        targetDistanceKm: Int = 80,
        headingDegrees: Float = 320f,
        directionLabel: String? = null,
    ) {
        cancelActiveRouting()
        val prefs = container.rideController.prefs.value
        val dirSuffix = directionLabel?.takeIf { it.isNotBlank() && !it.equals("Any", ignoreCase = true) }
        val loopTitle = if (dirSuffix != null) "$targetDistanceKm km $dirSuffix Loop" else "$targetDistanceKm km Curvy Loop"
        _state.value = PlanRoutingState(
            selectedDestName = loopTitle,
            selectedDestSubtitle = "Round trip",
            busy = true,
            routingStage = "Building $loopTitle…",
        )
        routingJob = scope.launch {
            try {
                val bm = container.offlineRouter.computeQuickLoop(
                    origin = origin,
                    targetDistanceKm = targetDistanceKm,
                    headingDegrees = headingDegrees,
                    options = RouteOptions(
                        profile = RouteProfile.CURVY,
                        avoidMotorways = prefs.avoidMotorways,
                        avoidUnpaved = prefs.avoidUnpaved,
                    ),
                )
                _state.update {
                    it.copy(
                        benchmarks = listOf(bm.copy(route = bm.route.copy(title = loopTitle))),
                        selectedIndex = 0,
                        busy = false,
                        routingStage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { it.copy(errorMsg = t.message ?: t.toString(), busy = false, routingStage = null) }
            }
        }
    }

    fun reverseRoute(route: PlannedRoute) {
        if (route.geometry.size < 2) return
        cancelActiveRouting()
        val prefs = container.rideController.prefs.value
        val reversedTitle = if (route.title.endsWith(" (Reverse)")) {
            route.title.removeSuffix(" (Reverse)")
        } else {
            "${route.title.ifBlank { "Route" }} (Reverse)"
        }
        val revGeom = route.geometry.asReversed()
        val revOrigin = revGeom.first()
        val revDest = revGeom.last()
        val shapingVias: List<GeoPoint> = if (route.waypoints.size > 2) {
            route.waypoints.drop(1).dropLast(1).asReversed().take(6)
        } else if (revGeom.size >= 12) {
            // Preserve the curvy shape of GPX / saved tracks when riding in reverse
            val count = 4.coerceAtMost(revGeom.size / 4)
            (1..count).map { idx -> revGeom[(idx * revGeom.size) / (count + 1)] }
        } else {
            emptyList()
        }

        _state.value = PlanRoutingState(
            selectedDestName = reversedTitle,
            selectedDestSubtitle = "Reversed route",
            selectedDestPoint = revDest,
            viaPoints = shapingVias,
            busy = true,
            routingStage = "Reversing route along roads…",
        )

        routingJob = scope.launch {
            try {
                val bm = container.offlineRouter.computeRoute(
                    origin = revOrigin,
                    destination = revDest,
                    viaPoints = shapingVias,
                    options = RouteOptions(
                        profile = route.profile,
                        avoidMotorways = prefs.avoidMotorways,
                        avoidUnpaved = prefs.avoidUnpaved,
                    ),
                )
                _state.update {
                    it.copy(
                        benchmarks = listOf(bm.copy(route = bm.route.copy(title = reversedTitle))),
                        selectedIndex = 0,
                        busy = false,
                        routingStage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Offline fallback: preserve exact reversed geometry even outside downloaded routing packs
                val fallback = route.copy(
                    id = "${route.id}-rev",
                    title = reversedTitle,
                    geometry = revGeom,
                    waypoints = route.waypoints.asReversed(),
                    steps = emptyList(),
                )
                _state.update {
                    it.copy(
                        benchmarks = listOf(RouteBenchmark(engineName = "Reversed Track", computeMs = 0L, route = fallback)),
                        selectedIndex = 0,
                        busy = false,
                        routingStage = null,
                    )
                }
            }
        }
    }

    fun importGpx(parsed: ParsedGpxRoute) {
        if (parsed.points.size < 2) {
            setError("GPX file contains fewer than 2 points")
            return
        }
        cancelActiveRouting()
        val prefs = container.rideController.prefs.value
        _state.value = PlanRoutingState(
            selectedDestName = parsed.name,
            selectedDestSubtitle = "Imported GPX",
            selectedDestPoint = parsed.points.last(),
            busy = true,
            routingStage = "Snapping GPX track to roads…",
        )
        routingJob = scope.launch {
            try {
                val shapingVias = parsed.extractShapingViaPoints(maxViaPoints = 6)
                val bm = container.offlineRouter.computeRoute(
                    origin = parsed.points.first(),
                    destination = parsed.points.last(),
                    viaPoints = shapingVias,
                    options = RouteOptions(
                        profile = RouteProfile.CURVY,
                        avoidMotorways = prefs.avoidMotorways,
                        avoidUnpaved = prefs.avoidUnpaved,
                    ),
                )
                _state.update {
                    it.copy(
                        benchmarks = listOf(bm.copy(route = bm.route.copy(title = parsed.name))),
                        selectedIndex = 0,
                        viaPoints = shapingVias,
                        busy = false,
                        routingStage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                val direct = parsed.toDirectPlannedRoute()
                _state.update {
                    it.copy(
                        benchmarks = listOf(RouteBenchmark(engineName = "GPX Track", computeMs = 0L, route = direct)),
                        selectedIndex = 0,
                        busy = false,
                        routingStage = null,
                    )
                }
            }
        }
    }
}
