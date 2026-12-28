package io.github.z1d0v.kawahari

import io.github.z1d0v.kawahari.core.model.BikeMarketRegion
import io.github.z1d0v.kawahari.core.model.BikeModelProfile
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import io.github.z1d0v.kawahari.core.model.BikeRidingSetup
import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.BikeTrim
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.DashChromeMode
import io.github.z1d0v.kawahari.core.model.DashFavorite
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.DirtyFlags
import io.github.z1d0v.kawahari.core.model.DisplayUnits
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.Maneuver
import io.github.z1d0v.kawahari.core.model.MenuState
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RideState
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.UnitFormatter
import io.github.z1d0v.kawahari.dash.link.DirectBikeLinkClient
import io.github.z1d0v.kawahari.dash.link.InputMapper
import io.github.z1d0v.kawahari.dash.render.DashFramePipeline
import io.github.z1d0v.kawahari.dash.render.MapLibreOffscreenLayer
import io.github.z1d0v.kawahari.dash.render.MapRendererBackend
import io.github.z1d0v.kawahari.dash.render.SpikeTelemetryLogger
import io.github.z1d0v.kawahari.nav.data.BRouterOfflineRouter
import io.github.z1d0v.kawahari.nav.data.FuelStopRepository
import io.github.z1d0v.kawahari.nav.data.MapPackManager
import io.github.z1d0v.kawahari.nav.data.OfflineRouter
import io.github.z1d0v.kawahari.nav.data.RouteOptions
import io.github.z1d0v.kawahari.nav.data.SqliteHazardRepository
import io.github.z1d0v.kawahari.nav.engine.GuidanceEngine
import io.github.z1d0v.kawahari.nav.engine.GuidanceEvent
import io.github.z1d0v.kawahari.nav.engine.InputController
import io.github.z1d0v.kawahari.nav.engine.InputSideEffect
import io.github.z1d0v.kawahari.nav.engine.SolarThemeResolver
import io.github.z1d0v.kawahari.service.AudioOutputMode
import io.github.z1d0v.kawahari.service.GnssLocationSource
import io.github.z1d0v.kawahari.service.PlacesStore
import io.github.z1d0v.kawahari.service.PlanStore
import io.github.z1d0v.kawahari.service.PreferencesStore
import io.github.z1d0v.kawahari.service.RideRecorder
import io.github.z1d0v.kawahari.service.SavedPlace
import io.github.z1d0v.kawahari.service.VoiceGuidanceEngine
import io.github.z1d0v.kawahari.service.WalkHapticCuePlayer
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Single source of truth for real-world ride, guidance, audio, and H2 SX dash state.
 * Zero fake/simulated bike telemetry or demo routes — operates purely on real GNSS & mySPIN ECU data.
 */
class RideController(
    val dashLink: DirectBikeLinkClient,
    private val inputMapper: InputMapper,
    private val inputController: InputController,
    private val guidanceEngine: GuidanceEngine,
    private val offlineRouter: OfflineRouter,
    private val hazardRepository: SqliteHazardRepository,
    private val fuelStopRepository: FuelStopRepository,
    val gnssLocation: GnssLocationSource,
    val voiceGuidance: VoiceGuidanceEngine,
    private val walkHaptics: WalkHapticCuePlayer,
    private val preferencesStore: PreferencesStore,
    private val placesStore: PlacesStore,
    private val planStore: PlanStore,
    val rideRecorder: RideRecorder,
    val framePipeline: DashFramePipeline,
    val mapLibreLayer: MapLibreOffscreenLayer,
    private val mapPackManager: MapPackManager,
    val spikeLogger: SpikeTelemetryLogger,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _prefs = MutableStateFlow(preferencesStore.load())
    val prefs: StateFlow<RiderPreferences> = _prefs

    private val _state = MutableStateFlow(initialState(_prefs.value))
    val state: StateFlow<RideState> = _state

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning

    private val _bikeInfo = MutableStateFlow(preferencesStore.loadBikeInfo())
    val bikeInfo: StateFlow<BikeProfileInfo> = _bikeInfo

    private var clockJob: Job? = null
    private var rerouteJob: Job? = null
    private var lastRerouteAtMs: Long = 0L

    init {
        val loaded = _prefs.value
        val initialUnits = resolveDisplayUnits(loaded, _bikeInfo.value, _state.value.bike)
        NavFormatters.activeUnits = initialUnits
        voiceGuidance.intercomLeadInMs = loaded.intercomLeadInMs
        voiceGuidance.setAudioOutputMode(loaded.audioOutputMode)
        voiceGuidance.setLanguage(loaded.appLanguage.toLocale())
        rideRecorder.setAutoTriggerEnabled(loaded.autoRecordRides)
        rideRecorder.setLogToFileEnabled(loaded.logTelemetryToFile)
        dashLink.setAutoSyncBikeClock(loaded.autoSyncBikeClock)
        mapLibreLayer.setRouteLineColor(loaded.routeLineColor.lineHex, loaded.routeLineColor.casingHex)
        mapLibreLayer.setMapLanguage(loaded.appLanguage)

        // Sync resolved units & language into initial RideState
        _state.value = _state.value.copy(displayUnits = initialUnits, language = loaded.appLanguage)

        // Always use high-FPS persistent GPU VirtualDisplay MapLibre renderer (offline PMTiles + online OSM)
        mapLibreLayer.configure(MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY, mapPackManager.firstAvailablePmTiles())
        framePipeline.submitState(_state.value, DirtyFlags.ALL)

        // Link status observer (auto-saves Parked Bike on H2 SX disconnect, clears when re-linked)
        scope.launch {
            var prevStatus = LinkStatus.DISCONNECTED
            dashLink.linkStatus.collect { status ->
                if (prevStatus == LinkStatus.CONNECTED && status == LinkStatus.DISCONNECTED) {
                    parkBikeHere(subtitle = "H2 SX disconnected", speak = false)
                } else if (status == LinkStatus.CONNECTED) {
                    placesStore.clearParkedBike()
                }
                prevStatus = status
                framePipeline.setDashConnected(status == LinkStatus.CONNECTED)
                updateState(DirtyFlags.HUD) { it.copy(linkStatus = status, dashPeerLabel = dashLink.peerLabel.value) }
            }
        }
        // Pull-protocol frame request observer
        scope.launch {
            dashLink.frameRequests.collect {
                framePipeline.onDashFrameRequest()
            }
        }
        // Handlebar key event observer
        scope.launch {
            dashLink.keyEvents.collect { raw ->
                inputMapper.map(raw)?.let { action ->
                    dispatchAction(action, raw.receivedAtNs)
                }
            }
        }
        // Bike identity, odometer, service, mode/powertrain/KECS & clock info observer (zero VIN)
        scope.launch {
            dashLink.bikeInfo.collect { incoming ->
                if (!incoming.hasAnyData) return@collect
                val prev = _bikeInfo.value
                val inSetup = incoming.ridingSetup
                val prevSetup = prev.ridingSetup
                val mergedSetup = BikeRidingSetup(
                    ridingMode = inSetup.ridingMode ?: prevSetup.ridingMode,
                    powerMode = inSetup.powerMode ?: prevSetup.powerMode,
                    ktrcLevel = inSetup.ktrcLevel ?: prevSetup.ktrcLevel,
                    kqsEnabled = inSetup.kqsEnabled ?: prevSetup.kqsEnabled,
                    kebcMode = inSetup.kebcMode ?: prevSetup.kebcMode,
                    kecsMode = inSetup.kecsMode ?: prevSetup.kecsMode,
                    kecsPreload = inSetup.kecsPreload ?: prevSetup.kecsPreload,
                    kecsLoadAdjust = inSetup.kecsLoadAdjust ?: prevSetup.kecsLoadAdjust,
                    frontCompression = inSetup.frontCompression ?: prevSetup.frontCompression,
                    frontRebound = inSetup.frontRebound ?: prevSetup.frontRebound,
                    rearCompression = inSetup.rearCompression ?: prevSetup.rearCompression,
                    rearRebound = inSetup.rearRebound ?: prevSetup.rearRebound,
                    riderLoadMode = inSetup.riderLoadMode ?: prevSetup.riderLoadMode,
                )
                val inProf = incoming.modelProfile
                val prevProf = prev.modelProfile
                val mergedProfile = BikeModelProfile(
                    trim = inProf.trim.takeIf { it != BikeTrim.UNKNOWN } ?: prevProf.trim,
                    marketRegion = inProf.marketRegion.takeIf { it != BikeMarketRegion.UNKNOWN } ?: prevProf.marketRegion,
                    hasKecs = inProf.hasKecs ?: prevProf.hasKecs,
                    hasTpms = inProf.hasTpms ?: prevProf.hasTpms,
                    dateFormatCode = inProf.dateFormatCode ?: prevProf.dateFormatCode,
                    clock24h = inProf.clock24h ?: prevProf.clock24h,
                )
                val merged = BikeProfileInfo(
                    dashModel = incoming.dashModel ?: prev.dashModel,
                    partNumber = incoming.partNumber ?: prev.partNumber,
                    mySpinProtocolVersion = incoming.mySpinProtocolVersion ?: prev.mySpinProtocolVersion,
                    odometerKm = incoming.odometerKm ?: prev.odometerKm,
                    batteryVoltage = incoming.batteryVoltage ?: prev.batteryVoltage,
                    coolantTempC = incoming.coolantTempC ?: prev.coolantTempC,
                    boostTempC = incoming.boostTempC ?: prev.boostTempC,
                    tyreFrontRaw = incoming.tyreFrontRaw ?: prev.tyreFrontRaw,
                    tyreRearRaw = incoming.tyreRearRaw ?: prev.tyreRearRaw,
                    tyreUnitCode = incoming.tyreUnitCode ?: prev.tyreUnitCode,
                    maxLeanLeftDeg = incoming.maxLeanLeftDeg ?: prev.maxLeanLeftDeg,
                    maxLeanRightDeg = incoming.maxLeanRightDeg ?: prev.maxLeanRightDeg,
                    fuelBars = incoming.fuelBars ?: prev.fuelBars,
                    estimatedRangeKm = incoming.estimatedRangeKm ?: prev.estimatedRangeKm,
                    serviceReminderText = incoming.serviceReminderText ?: prev.serviceReminderText,
                    dashClockText = incoming.dashClockText ?: prev.dashClockText,
                    clockSyncStatus = incoming.clockSyncStatus ?: prev.clockSyncStatus,
                    shiftLampRpmText = incoming.shiftLampRpmText ?: prev.shiftLampRpmText,
                    ridingSetup = mergedSetup,
                    units = incoming.units ?: prev.units,
                    modelProfile = mergedProfile,
                    faultCodes = if (incoming.faultCodes.isNotEmpty()) incoming.faultCodes else prev.faultCodes,
                    lastSyncedAtMs = incoming.lastSyncedAtMs.takeIf { it > 0L } ?: prev.lastSyncedAtMs,
                )
                _bikeInfo.value = merged
                preferencesStore.saveBikeInfo(merged)
                val nextUnits = resolveDisplayUnits(_prefs.value, merged, _state.value.bike)
                if (nextUnits != _state.value.displayUnits) {
                    NavFormatters.activeUnits = nextUnits
                    updateState(DirtyFlags.HUD) { it.copy(displayUnits = nextUnits) }
                }
            }
        }
        // Live 10 Hz real H2 SX ECU telemetry observer
        scope.launch {
            dashLink.telemetry.collect { live ->
                val prev = _state.value.bike
                val telemetryOn = _prefs.value.telemetryEnabled
                val nextUnits = resolveDisplayUnits(_prefs.value, _bikeInfo.value, live)
                val unitsChanged = nextUnits != _state.value.displayUnits
                if (unitsChanged) {
                    NavFormatters.activeUnits = nextUnits
                }
                val dirty = if (unitsChanged || (telemetryOn && (
                        live.rpmBucket() != prev.rpmBucket() ||
                            live.wheelSpeedKmh != prev.wheelSpeedKmh ||
                            live.gear != prev.gear ||
                            live.fuelBars != prev.fuelBars ||
                            live.hasFuelReading != prev.hasFuelReading
                        ))
                ) DirtyFlags.HUD else DirtyFlags.NONE
                updateState(dirty) { it.copy(bike = live, displayUnits = nextUnits) }
            }
        }
        // Real Fused + 1 Hz GNSS observer -> GuidanceEngine -> Hazards -> Helmet TTS -> Auto-reroute
        scope.launch {
            gnssLocation.location.filterNotNull().collect { fix ->
                if (_prefs.value.useLiveGnss) {
                    processLocationFix(fix)
                }
            }
        }
        // Keep TFT handlebar Favorites menu (Home, Work, starred places) live in RideState
        scope.launch {
            placesStore.memory.collect { mem ->
                val dashFavs = buildDashFavorites(mem)
                updateState(if (_state.value.menu.screen == DashScreen.FAVORITES || _state.value.menu.screen == DashScreen.QUICK_ACTIONS) DirtyFlags.MENU else DirtyFlags.NONE) {
                    it.copy(nav = it.nav.copy(favoriteDestinations = dashFavs))
                }
            }
        }
    }

    fun updatePreferences(transform: (RiderPreferences) -> RiderPreferences) {
        val next = transform(_prefs.value)
        _prefs.value = next
        preferencesStore.save(next)

        val nextUnits = resolveDisplayUnits(next, _bikeInfo.value, _state.value.bike)
        NavFormatters.activeUnits = nextUnits
        voiceGuidance.intercomLeadInMs = next.intercomLeadInMs
        voiceGuidance.setAudioOutputMode(next.audioOutputMode)
        voiceGuidance.setLanguage(next.appLanguage.toLocale())
        rideRecorder.setAutoTriggerEnabled(next.autoRecordRides)
        rideRecorder.setLogToFileEnabled(next.logTelemetryToFile)
        dashLink.setAutoSyncBikeClock(next.autoSyncBikeClock)
        mapLibreLayer.setRouteLineColor(next.routeLineColor.lineHex, next.routeLineColor.casingHex)
        mapLibreLayer.setMapLanguage(next.appLanguage)

        if (next.useLiveGnss) {
            gnssLocation.start()
        } else {
            gnssLocation.stop()
        }
        updateState(DirtyFlags.HUD or DirtyFlags.MENU) {
            it.copy(
                showTelemetry = next.telemetryEnabled,
                voiceMuted = next.audioOutputMode == AudioOutputMode.MUTED,
                displayUnits = nextUnits,
                language = next.appLanguage,
            )
        }
    }

    private fun resolveDisplayUnits(
        prefs: RiderPreferences,
        bikeInfo: BikeProfileInfo,
        liveBike: BikeTelemetry,
    ): DisplayUnits {
        val bikeUnits = if (liveBike.hasUnitsFromBike) liveBike.units else bikeInfo.units
        return UnitFormatter.resolve(
            preference = prefs.unitSystem,
            bikeUnits = bikeUnits,
            hasBikeUnits = bikeUnits != null,
        )
    }

    fun setAudioOutputMode(mode: AudioOutputMode) {
        updatePreferences { it.copy(audioOutputMode = mode) }
    }

    fun toggleVoiceMuted() {
        val cur = _prefs.value.audioOutputMode
        val next = if (cur == AudioOutputMode.MUTED) AudioOutputMode.AUTO else AudioOutputMode.MUTED
        setAudioOutputMode(next)
    }

    fun clearActiveRoute() {
        planStore.clear()
        guidanceEngine.reset(null)
        updateState(DirtyFlags.ALL) { current ->
            current.copy(
                nav = current.nav.copy(
                    activeRoute = null,
                    currentManeuver = null,
                    upcomingCurve = null,
                    remainingDistanceMeters = 0,
                    etaEpochMs = null,
                    isOffRoute = false,
                    isRerouting = false,
                    lowFuelAlertKm = null,
                ),
            )
        }
    }

    fun dispatchAction(action: DashAction, keyRxNs: Long = System.nanoTime()) {
        val current = _state.value
        val transition = inputController.onAction(current, action, System.currentTimeMillis())
        _state.value = transition.newState

        if (transition.newState.nav.activeAlert?.dismissed == true) {
            guidanceEngine.dismissAlert(transition.newState.nav.activeAlert!!.id)
        }
        when (val fx = transition.sideEffect) {
            InputSideEffect.RepeatLastVoiceCue -> voiceGuidance.repeatLast()
            is InputSideEffect.SelectFavorite -> triggerFavoriteRoute(fx.index)
            InputSideEffect.StartQuickLoop -> triggerQuickLoopFromMenu()
            InputSideEffect.SaveRide -> {
                rideRecorder.finishAndSave(_state.value.nav.activeRoute?.title)
                voiceGuidance.speak("Ride saved")
            }
            InputSideEffect.SaveParkingLocation -> parkBikeHere(subtitle = "Saved from handlebar", speak = true)
            InputSideEffect.Detour2Km -> triggerDetour2Km()
            InputSideEffect.OpenFuelStops -> refreshFuelStopsAhead()
            is InputSideEffect.AddFuelStop -> addFuelStopAtIndex(fx.index)
            InputSideEffect.SkipNextWaypoint -> skipNextWaypoint()
            InputSideEffect.EndRoute -> {
                clearActiveRoute()
                voiceGuidance.speak("Route cancelled")
            }
            InputSideEffect.ToggleVoiceMuted -> toggleVoiceMuted()
            InputSideEffect.CycleDashTheme -> cycleThemeMode()
            null -> Unit
        }
        syncLauncherHomeState(_state.value)
        if (transition.dirtyFlags != DirtyFlags.NONE) {
            framePipeline.submitState(_state.value, transition.dirtyFlags, keyRxNs)
        }
    }

    fun cycleThemeMode() {
        val modes = DashThemeMode.entries
        val nextIdx = (modes.indexOf(_state.value.themeMode) + 1) % modes.size
        setThemeMode(modes[nextIdx])
    }

    fun refreshFuelStopsAhead() {
        val current = _state.value
        val rider = gnssLocation.location.value ?: current.nav.currentLocation ?: return
        val geom = current.nav.activeRoute?.geometry.orEmpty()
        scope.launch {
            val stops = fuelStopRepository.findAlongRoute(rider, geom)
            updateState(DirtyFlags.MENU or DirtyFlags.HUD) {
                it.copy(nav = it.nav.copy(nearbyFuelStops = stops))
            }
        }
    }

    private fun triggerFavoriteRoute(index: Int) {
        val fav = _state.value.nav.favoriteDestinations.getOrNull(index)
        if (fav == null) {
            voiceGuidance.speak("No favorite selected")
            return
        }
        val origin = gnssLocation.location.value ?: _state.value.nav.currentLocation ?: return
        val prefsNow = _prefs.value
        val profile = _state.value.nav.activeRoute?.profile?.takeIf { !it.isWalking } ?: RouteProfile.FASTEST
        voiceGuidance.speak("Routing to ${fav.name}")
        scope.launch {
            runCatching {
                val bm = offlineRouter.computeRoute(
                    origin = origin,
                    destination = fav.location,
                    options = RouteOptions(
                        profile = profile,
                        avoidMotorways = prefsNow.avoidMotorways,
                        avoidUnpaved = prefsNow.avoidUnpaved,
                    ),
                )
                applyPlannedRoute(bm.route.copy(title = fav.name), persist = true)
            }.onFailure {
                voiceGuidance.speak("Could not compute route to ${fav.name}")
            }
        }
    }

    private fun buildDashFavorites(mem: io.github.z1d0v.kawahari.service.PlacesMemory): List<DashFavorite> = buildList {
        mem.home?.let { h ->
            add(DashFavorite(id = "home", name = "Home", tag = h.subtitle.ifBlank { "Home" }, location = h.location))
        }
        mem.work?.let { w ->
            add(DashFavorite(id = "work", name = "Work", tag = w.subtitle.ifBlank { "Work" }, location = w.location))
        }
        mem.favorites.forEach { f ->
            add(DashFavorite(id = f.id, name = f.name, tag = f.subtitle.ifBlank { "Favorite" }, location = f.location))
        }
    }

    private fun syncLauncherHomeState(state: RideState) {
        val hasAlert = state.nav.activeAlert != null && !state.nav.activeAlert!!.dismissed
        val hasManualZoom = state.mapZoomOffset != 0f && System.currentTimeMillis() < state.mapZoomOverrideUntilMs
        val isHome = state.menu.screen == DashScreen.GUIDANCE && !hasAlert && !hasManualZoom
        dashLink.setLauncherHomeShowing(isHome)
    }

    private fun addFuelStopAtIndex(index: Int) {
        val current = _state.value
        val stop = current.nav.nearbyFuelStops.getOrNull(index) ?: return
        val origin = gnssLocation.location.value ?: current.nav.currentLocation ?: return
        val active = current.nav.activeRoute
        val dest = active?.waypoints?.lastOrNull() ?: active?.geometry?.lastOrNull() ?: stop.location
        val remainingVias = if (dest == stop.location) emptyList() else listOf(stop.location) + active?.waypoints?.dropLast(1).orEmpty()
        val profile = active?.profile ?: RouteProfile.CURVY
        val prefsNow = _prefs.value

        voiceGuidance.speak("Adding fuel stop at ${stop.name}")
        scope.launch {
            runCatching {
                val bm = offlineRouter.computeRoute(
                    origin = origin,
                    destination = dest,
                    viaPoints = remainingVias,
                    options = RouteOptions(
                        profile = profile,
                        avoidMotorways = prefsNow.avoidMotorways,
                        avoidUnpaved = prefsNow.avoidUnpaved,
                    ),
                )
                applyPlannedRoute(bm.route.copy(title = active?.title ?: stop.name), persist = true)
            }
        }
    }

    fun triggerDetour2Km() {
        val current = _state.value
        val origin = gnssLocation.location.value ?: current.nav.currentLocation ?: return
        val active = current.nav.activeRoute ?: return
        val dest = active.waypoints.lastOrNull() ?: active.geometry.lastOrNull() ?: return
        val offsetHeading = ((origin.bearingDeg + 65f) % 360f).toDouble()
        val detourAnchor = BRouterOfflineRouter.offsetPoint(origin, 2_200.0, offsetHeading)
        val prefsNow = _prefs.value

        voiceGuidance.speak("Calculating 2 kilometer detour")
        scope.launch {
            runCatching {
                val bm = offlineRouter.computeRoute(
                    origin = origin,
                    destination = dest,
                    viaPoints = listOf(detourAnchor),
                    options = RouteOptions(
                        profile = active.profile,
                        avoidMotorways = prefsNow.avoidMotorways,
                        avoidUnpaved = prefsNow.avoidUnpaved,
                    ),
                )
                applyPlannedRoute(bm.route.copy(title = "${active.title} (Detour)"), persist = true)
            }
        }
    }

    private fun skipNextWaypoint() {
        val current = _state.value
        val active = current.nav.activeRoute ?: return
        if (active.waypoints.size <= 1) {
            voiceGuidance.speak("No intermediate waypoint to skip")
            return
        }
        val origin = gnssLocation.location.value ?: current.nav.currentLocation ?: return
        val trimmed = active.waypoints.drop(1)
        val prefsNow = _prefs.value

        voiceGuidance.speak("Skipping next waypoint")
        scope.launch {
            runCatching {
                val bm = offlineRouter.computeRoute(
                    origin = origin,
                    destination = trimmed.last(),
                    viaPoints = trimmed.dropLast(1),
                    options = RouteOptions(
                        profile = active.profile,
                        avoidMotorways = prefsNow.avoidMotorways,
                        avoidUnpaved = prefsNow.avoidUnpaved,
                    ),
                )
                applyPlannedRoute(bm.route.copy(title = active.title), persist = true)
            }
        }
    }

    fun setThemeMode(mode: DashThemeMode) {
        updateState(DirtyFlags.THEME or DirtyFlags.ALL) { current ->
            val loc = current.nav.currentLocation
            val now = System.currentTimeMillis()
            current.copy(
                themeMode = mode,
                resolvedTheme = SolarThemeResolver.resolve(mode, loc?.lat, loc?.lon, now),
                clockEpochMs = now,
            )
        }
    }

    fun applyPlannedRoute(route: PlannedRoute, persist: Boolean = true) {
        if (persist) {
            runCatching { planStore.save(route) }
        }
        guidanceEngine.reset(route.id)
        val now = System.currentTimeMillis()
        val liveFix = gnssLocation.location.value
        val startPt = liveFix ?: route.geometry.firstOrNull()
        val bearing = if (liveFix != null && liveFix.speedMps > 1.5f && liveFix.bearingDeg != 0f) {
            liveFix.bearingDeg
        } else if (route.geometry.size >= 2) {
            route.geometry[0].bearingDegreesTo(route.geometry[1])
        } else 0f
        val firstStep = route.steps.firstOrNull()
        updateState(DirtyFlags.ALL) { current ->
            current.copy(
                nav = current.nav.copy(
                    activeRoute = route,
                    currentLocation = startPt?.copy(bearingDeg = bearing),
                    snappedLocation = startPt?.copy(bearingDeg = bearing),
                    currentManeuver = firstStep?.let {
                        Maneuver(
                            type = it.type,
                            distanceMeters = it.distanceFromStartMeters,
                            streetName = it.streetName,
                            roundaboutExit = it.roundaboutExit,
                        )
                    },
                    remainingDistanceMeters = route.totalDistanceMeters,
                    etaEpochMs = now + route.estimatedDurationSec * 1000L,
                    isOffRoute = false,
                    isRerouting = false,
                ),
                menu = current.menu.copy(screen = DashScreen.GUIDANCE),
            )
        }
    }

    fun clearParkedBike() {
        placesStore.clearParkedBike()
    }

    fun parkBikeHere(subtitle: String? = null, speak: Boolean = false): Boolean {
        val loc = gnssLocation.location.value ?: _state.value.nav.currentLocation ?: return false
        val stamp = NavFormatters.formatEtaClock(System.currentTimeMillis())
        val label = subtitle?.takeIf { it.isNotBlank() }?.let { "$it · $stamp" } ?: "Parked at $stamp"
        placesStore.setParkedBike(SavedPlace(name = "Parked Bike", subtitle = label, location = loc))
        if (speak) {
            voiceGuidance.speak("Parked bike saved")
        }
        return true
    }

    fun startDirectBikeLink(forceRestart: Boolean = false) = dashLink.startDirectBikeListener(forceRestart)

    fun connectFakeDash(host: String, port: Int = 7195) = dashLink.connectTcp(host, port)

    fun disconnectDash() = dashLink.disconnect()

    fun setServiceActive(enabled: Boolean) {
        _serviceRunning.value = enabled
        if (enabled && _prefs.value.useLiveGnss) {
            gnssLocation.start()
        }
        clockJob?.cancel()
        clockJob = null
        if (enabled) {
            // Keep dash status-bar clock fresh every 30 s while phone is locked (zero fake bike motion)
            clockJob = scope.launch {
                while (isActive) {
                    delay(30_000L)
                    val cur = _state.value
                    if (cur.menu.screen == DashScreen.GUIDANCE) {
                        val now = System.currentTimeMillis()
                        val loc = cur.nav.currentLocation
                        updateState(DirtyFlags.HUD) {
                            it.copy(
                                clockEpochMs = now,
                                resolvedTheme = SolarThemeResolver.resolve(it.themeMode, loc?.lat, loc?.lon, now),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun processLocationFix(fix: GeoPoint) {
        val current = _state.value
        val prefsNow = _prefs.value
        val hazard = if (prefsNow.camerasEnabled) {
            val lookaheadM = (fix.speedMps * 15.0).coerceIn(300.0, 900.0)
            hazardRepository.findNearestAhead(fix, lookaheadMeters = lookaheadM)
        } else null

        val update = guidanceEngine.onLocationUpdate(
            fix = fix,
            currentNav = current.nav,
            nearbyHazard = hazard,
            lessChatty = prefsNow.lessChattyVoice,
            nowMs = System.currentTimeMillis(),
            language = prefsNow.appLanguage,
            units = current.displayUnits,
        )

        var nextMenu = current.menu
        for (ev in update.events) {
            when (ev) {
                is GuidanceEvent.Speak -> voiceGuidance.speak(ev.phrase)
                is GuidanceEvent.WalkHaptic -> if (prefsNow.walkPocketHaptics) walkHaptics.play(ev.cue)
                is GuidanceEvent.Arrived -> nextMenu = current.menu.copy(screen = DashScreen.ARRIVAL, focusedIndex = 0)
                is GuidanceEvent.RerouteNeeded -> triggerAutoReroute(ev.from, ev.remainingWaypoints)
            }
        }

        // Auto-clear stale Parked Bike pin once you start riding away (>25 km/h & >250 m from spot)
        val parked = placesStore.memory.value.parkedBike
        if (parked != null && fix.speedMps > 7.0f && fix.distanceMetersTo(parked.location) > 250.0) {
            placesStore.clearParkedBike()
        }

        val now = System.currentTimeMillis()
        val resolvedTheme = SolarThemeResolver.resolve(current.themeMode, fix.lat, fix.lon, now)
        val liveBike = current.bike
        val hasRealBikeTelemetry = liveBike.timestampMs > 0L

        if (prefsNow.autoRecordRides || rideRecorder.active.value.isRecording) {
            rideRecorder.onTelemetrySample(fix, liveBike)
        }

        // Fuel Range Guardian only fires once real ECU INFO fuel level has been read
        val lowFuelRange = if (prefsNow.telemetryEnabled && hasRealBikeTelemetry && liveBike.hasFuelReading) {
            val estRangeKm = liveBike.estimatedRangeKm
            val remKm = update.navState.remainingDistanceMeters / 1000
            if (liveBike.isLowFuel || (remKm > 10 && estRangeKm < remKm + 15)) estRangeKm else null
        } else null

        val fuelStops = if (lowFuelRange != null && current.nav.nearbyFuelStops.isEmpty()) {
            fuelStopRepository.findAlongRoute(fix, update.navState.activeRoute?.geometry.orEmpty())
        } else {
            current.nav.nearbyFuelStops
        }

        // Clear expired temporary manual zoom override so HUD chip drops cleanly back to Auto-Zoom
        val zoomExpired = current.mapZoomOffset != 0f && now >= current.mapZoomOverrideUntilMs

        updateState(DirtyFlags.MAP or DirtyFlags.HUD) {
            it.copy(
                nav = update.navState.copy(
                    lowFuelAlertKm = lowFuelRange,
                    nearbyFuelStops = fuelStops,
                ),
                menu = nextMenu,
                resolvedTheme = resolvedTheme,
                mapZoomOffset = if (zoomExpired) 0f else it.mapZoomOffset,
                mapZoomOverrideUntilMs = if (zoomExpired) 0L else it.mapZoomOverrideUntilMs,
                clockEpochMs = now,
            )
        }
    }

    private fun triggerAutoReroute(from: GeoPoint, remainingWaypoints: List<GeoPoint>) {
        val now = System.currentTimeMillis()
        if (rerouteJob?.isActive == true || remainingWaypoints.isEmpty()) return
        if (now - lastRerouteAtMs < 8_000L) return
        lastRerouteAtMs = now

        val activeRoute = _state.value.nav.activeRoute
        val activeProfile = activeRoute?.profile ?: RouteProfile.FASTEST
        val activeTitle = activeRoute?.title
        val prefsNow = _prefs.value

        updateState(DirtyFlags.HUD) { cur ->
            cur.copy(nav = cur.nav.copy(isRerouting = true))
        }

        rerouteJob = scope.launch {
            val dest = remainingWaypoints.last()
            val vias = remainingWaypoints.dropLast(1)
            val primaryAttempt = runCatching {
                offlineRouter.computeRoute(
                    origin = from,
                    destination = dest,
                    viaPoints = vias,
                    options = RouteOptions(
                        profile = activeProfile,
                        avoidMotorways = prefsNow.avoidMotorways,
                        avoidUnpaved = prefsNow.avoidUnpaved,
                        avoidStairs = prefsNow.avoidStairs,
                    ),
                )
            }
            // If preferred profile (e.g. Curvy or avoidMotorways) fails off-route, fall back to Fastest
            val finalResult = if (primaryAttempt.isSuccess) {
                primaryAttempt
            } else {
                val fallbackProfile = if (activeProfile.isWalking) RouteProfile.WALK_DIRECT else RouteProfile.FASTEST
                runCatching {
                    offlineRouter.computeRoute(
                        origin = from,
                        destination = dest,
                        viaPoints = vias,
                        options = RouteOptions(
                            profile = fallbackProfile,
                            avoidMotorways = false,
                            avoidUnpaved = prefsNow.avoidUnpaved,
                            avoidStairs = prefsNow.avoidStairs,
                        ),
                    )
                }
            }
            finalResult.onSuccess { bm ->
                val renamed = if (!activeTitle.isNullOrBlank()) bm.route.copy(title = activeTitle) else bm.route
                applyPlannedRoute(renamed, persist = true)
                voiceGuidance.speak("Route recalculated")
            }.onFailure {
                updateState(DirtyFlags.HUD) { cur ->
                    cur.copy(nav = cur.nav.copy(isRerouting = false))
                }
            }
        }
    }

    private fun triggerQuickLoopFromMenu() {
        val cfg = _state.value.menu.quickLoop
        val origin = gnssLocation.location.value ?: _state.value.nav.currentLocation ?: return
        val headingDeg = when (cfg.headingLabel) {
            "North" -> 0f
            "East" -> 90f
            "South" -> 180f
            "West" -> 270f
            else -> null
        }
        scope.launch {
            runCatching {
                val bm = offlineRouter.computeQuickLoop(
                    origin = origin,
                    targetDistanceKm = cfg.distanceKm,
                    headingDegrees = headingDeg,
                    options = RouteOptions(profile = cfg.profile, avoidMotorways = cfg.avoidMotorways),
                )
                applyPlannedRoute(bm.route, persist = true)
            }
        }
    }

    private fun updateState(dirtyFlags: Int, transform: (RideState) -> RideState) {
        val next = transform(_state.value)
        _state.value = next
        syncLauncherHomeState(next)
        if (dirtyFlags != DirtyFlags.NONE) {
            framePipeline.submitState(next, dirtyFlags)
        }
    }

    private fun initialState(prefs: RiderPreferences): RideState {
        val now = System.currentTimeMillis()
        val savedPlan = planStore.load()
        val liveLoc = gnssLocation.location.value
        val firstStep = savedPlan?.steps?.firstOrNull()

        return RideState(
            bike = BikeTelemetry(),
            nav = NavState(
                activeRoute = savedPlan,
                currentLocation = liveLoc ?: savedPlan?.geometry?.firstOrNull(),
                snappedLocation = liveLoc ?: savedPlan?.geometry?.firstOrNull(),
                currentManeuver = firstStep?.let {
                    Maneuver(
                        type = it.type,
                        distanceMeters = it.distanceFromStartMeters,
                        streetName = it.streetName,
                        roundaboutExit = it.roundaboutExit,
                    )
                },
                remainingDistanceMeters = savedPlan?.totalDistanceMeters ?: 0,
                etaEpochMs = savedPlan?.let { now + it.estimatedDurationSec * 1000L },
                favoriteDestinations = buildDashFavorites(placesStore.memory.value),
            ),
            menu = MenuState(screen = DashScreen.GUIDANCE, focusedIndex = 0),
            themeMode = DashThemeMode.AUTO_SOLAR,
            resolvedTheme = SolarThemeResolver.resolve(DashThemeMode.AUTO_SOLAR, liveLoc?.lat, liveLoc?.lon, now),
            chromeMode = DashChromeMode.VIEWPORT_NO_CHROME,
            showTelemetry = prefs.telemetryEnabled,
            voiceMuted = prefs.audioOutputMode == AudioOutputMode.MUTED,
            clockEpochMs = now,
        )
    }
}
