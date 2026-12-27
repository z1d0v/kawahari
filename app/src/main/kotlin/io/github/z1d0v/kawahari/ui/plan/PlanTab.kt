package io.github.z1d0v.kawahari.ui.plan

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.TravelMode
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.QuickSearchCategory
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import io.github.z1d0v.kawahari.service.RideForegroundService
import io.github.z1d0v.kawahari.service.SavedPlace
import io.github.z1d0v.kawahari.ui.map.InteractiveRouteMap
import io.github.z1d0v.kawahari.ui.map.MapFavoriteSlot
import io.github.z1d0v.kawahari.ui.map.MapPickedLocation
import io.github.z1d0v.kawahari.ui.map.TappedFavorite
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import kotlinx.coroutines.launch

/**
 * Full-bleed Map-First Planning Screen.
 * Composes [InteractiveRouteMap], [PlanSearchOverlay], [PlacePreviewBottomCard],
 * and [RouteCommandBottomSheet], delegating routing state to [PlanStateHolder].
 */
@Composable
fun PlanTab(
    container: AppContainer,
    onRouteReady: () -> Unit,
    onOpenPhoneRideView: () -> Unit = {},
    onOpenSettings: (regionId: String?) -> Unit,
    onRequestLocationPermission: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val controller = container.rideController
    val prefs by controller.prefs.collectAsState()
    val rideState by controller.state.collectAsState()
    val dlProgress by container.mapPackDownloader.progress.collectAsState()
    val savedRides by container.savedRidesStore.rides.collectAsState()
    val placesMem by container.placesStore.memory.collectAsState()
    val audioStatus by controller.voiceGuidance.routeStatus.collectAsState()
    val pendingShare by container.pendingShare.collectAsState()
    val liveGps by controller.gnssLocation.location.collectAsState()
    val compassAzimuth by container.compassHeading.azimuthDeg.collectAsState()

    DisposableEffect(container.compassHeading) {
        container.compassHeading.acquire()
        onDispose { container.compassHeading.release() }
    }

    val planner = remember(container, scope) { PlanStateHolder(container, scope) }
    val routingState by planner.state.collectAsState()

    val pmTiles = container.mapPackManager.firstAvailablePmTiles()
    var searchQuery by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var searchBusy by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<PlaceSearchResult>>(emptyList()) }
    var activeCategory by remember { mutableStateOf<QuickSearchCategory?>(null) }
    var editingFavorites by remember { mutableStateOf(false) }
    var pickingFavoriteSlot by remember { mutableStateOf<String?>(null) }
    var previewPlace by remember { mutableStateOf<PlaceSearchResult?>(null) }
    var previewPicked by remember { mutableStateOf<MapPickedLocation?>(null) }
    var previewFavoriteSlot by remember { mutableStateOf<MapFavoriteSlot?>(null) }
    var managingFavorite by remember { mutableStateOf<TappedFavorite?>(null) }
    var previewRequestId by remember { mutableIntStateOf(0) }
    var previewResolving by remember { mutableStateOf(false) }
    var dismissedBorderRegionId by remember { mutableStateOf<String?>(null) }
    var addViaMode by remember { mutableStateOf(false) }
    var showSavedDrawer by remember { mutableStateOf(false) }
    var showAudioPicker by remember { mutableStateOf(false) }
    var showLoopPicker by remember { mutableStateOf(false) }
    var sheetCollapsed by remember { mutableStateOf(false) }

    val fallbackCenter = rideState.nav.currentLocation ?: GeoPoint(lat = 46.8182, lon = 8.2275)
    val origin = liveGps ?: fallbackCenter

    fun closeSearch(clearText: Boolean = false) {
        focusManager.clearFocus()
        searchOpen = false
        activeCategory = null
        searchResults = emptyList()
        if (clearText) searchQuery = ""
    }

    fun clearPreviewState() {
        previewPlace = null
        previewPicked = null
        previewFavoriteSlot = null
        previewResolving = false
    }

    fun startRouteTo(
        destName: String,
        dest: GeoPoint,
        subtitle: String = "",
        vias: List<GeoPoint> = emptyList(),
        travelMode: TravelMode = routingState.travelMode,
    ) {
        closeSearch(clearText = true)
        previewPlace = null
        showSavedDrawer = false
        sheetCollapsed = false
        planner.computeRoutesProgressively(
            origin = origin,
            destName = destName,
            dest = dest,
            subtitle = subtitle,
            vias = vias,
            travelMode = travelMode,
        )
    }

    fun handleSearchSelection(place: PlaceSearchResult) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val slot = pickingFavoriteSlot
        if (slot != null) {
            val saved = SavedPlace(name = if (slot == "HOME") "Home" else "Work", subtitle = place.name, location = place.location)
            if (slot == "HOME") container.placesStore.setHome(saved) else container.placesStore.setWork(saved)
            pickingFavoriteSlot = null
            editingFavorites = false
            closeSearch(clearText = true)
        } else {
            startRouteTo(place.name, place.location, place.subtitle)
        }
    }

    val gpxPicker = rememberGpxImportLauncher(
        onImported = { parsed ->
            closeSearch(clearText = false)
            showSavedDrawer = false
            sheetCollapsed = false
            planner.importGpx(parsed)
        },
        onError = { msg -> planner.setError(msg) },
    )

    PlanLiveSearchEffect(
        container = container,
        searchQuery = searchQuery,
        activeCategory = activeCategory,
        searchOpen = searchOpen,
        showBusinesses = prefs.showBusinesses,
        origin = origin,
        placesMem = placesMem,
        onBusyChange = { searchBusy = it },
        onClearActiveCategory = { activeCategory = null },
        onResultsChange = { searchResults = it },
    )

    fun beginPinPreview(picked: MapPickedLocation) {
        previewRequestId += 1
        previewPicked = picked
        previewFavoriteSlot = null
        previewResolving = true
        previewPlace = buildInitialPinPreview(picked)
    }

    fun savePickedFavoriteSlot(slot: String, picked: MapPickedLocation) {
        persistPickedFavoriteSlot(container, scope, slot, picked)
        pickingFavoriteSlot = null
        editingFavorites = false
        closeSearch(clearText = true)
    }

    // Reverse-geocode tapped / long-pressed map pins and merge with instant MapLibre vector-tile hits
    PlanPinReverseGeocodeEffect(
        container = container,
        previewRequestId = previewRequestId,
        previewPicked = previewPicked,
        hasActivePreview = { previewPlace != null },
        onMerged = { previewPlace = it },
        onDoneResolving = { previewResolving = false },
    )

    // Border-arrival / first-open local map prompt whenever GPS detects a country without offline routing
    val missingCurrentRegion = remember(liveGps?.lat, liveGps?.lon, dlProgress.active, dismissedBorderRegionId) {
        val loc = liveGps ?: return@remember null
        val reg = RegionCatalog.detectRegion(loc) ?: return@remember null
        if (reg.id == dismissedBorderRegionId) return@remember null
        if (container.mapPackManager.statusFor(reg).hasRouting) null else reg
    }

    PlanDownloadAutoRouteEffect(dlProgress = dlProgress, routingState = routingState, origin = origin, planner = planner)

    PlanIncomingShareEffect(
        container = container,
        pendingShare = pendingShare,
        onImportGpx = { parsed ->
            closeSearch(clearText = false)
            showSavedDrawer = false
            sheetCollapsed = false
            planner.importGpx(parsed)
        },
        onRouteToCoordinates = { label, point, subtitle -> startRouteTo(label, point, subtitle) },
        onBeginSearchQuery = { query ->
            searchQuery = query
            searchOpen = true
        },
        onSearchHitsLoaded = { hits -> searchResults = hits },
    )

    val activeRideRoute = rideState.nav.activeRoute
    val displayedRoutes = remember(routingState.benchmarks, activeRideRoute?.id) {
        when {
            routingState.benchmarks.isNotEmpty() -> routingState.benchmarks
            activeRideRoute != null -> listOf(RouteBenchmark(engineName = "Active", computeMs = 0L, route = activeRideRoute))
            else -> emptyList()
        }
    }
    val displayedSelectedIndex = if (routingState.benchmarks.isNotEmpty()) routingState.selectedIndex else 0
    val displayedDestPin = routingState.selectedDestPoint
        ?: activeRideRoute?.waypoints?.lastOrNull()
        ?: activeRideRoute?.geometry?.lastOrNull()

    val chosen = routingState.chosen
    val isCurrentSaved = chosen != null && savedRides.any { it.id == chosen.route.id }
    val isCurrentStarred = routingState.selectedDestPoint != null && container.placesStore.isFavorite(routingState.selectedDestPoint!!)
    val hasPlanningSheet = routingState.benchmarks.isNotEmpty() ||
        routingState.busy ||
        routingState.errorMsg != null ||
        routingState.missingRegionNudge != null
    val hasActiveSheet = hasPlanningSheet || previewPlace != null || activeRideRoute != null

    val mapControlsBottomPad by animateDpAsState(
        targetValue = when {
            !hasActiveSheet -> 16.dp
            previewPlace != null -> 182.dp
            !hasPlanningSheet && activeRideRoute != null -> 208.dp
            sheetCollapsed -> 96.dp
            else -> 338.dp
        },
        label = "controls-pad",
    )

    BackHandler(
        enabled = searchOpen ||
            pickingFavoriteSlot != null ||
            showSavedDrawer ||
            showAudioPicker ||
            showLoopPicker ||
            previewPlace != null ||
            addViaMode,
    ) {
        when {
            searchOpen || pickingFavoriteSlot != null -> {
                editingFavorites = false
                pickingFavoriteSlot = null
                closeSearch(clearText = true)
            }
            showSavedDrawer || showAudioPicker || showLoopPicker -> {
                showSavedDrawer = false
                showAudioPicker = false
                showLoopPicker = false
            }
            addViaMode -> addViaMode = false
            previewPlace != null -> clearPreviewState()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Interactive full-bleed MapLibre map (shows planned OR active route line + 60 FPS compass cone!)
        InteractiveRouteMap(
            pmTilesFile = pmTiles,
            userLocation = liveGps,
            compassAzimuthDeg = compassAzimuth,
            fallbackCenter = fallbackCenter,
            routes = displayedRoutes,
            selectedIndex = displayedSelectedIndex,
            viaPoints = routingState.viaPoints,
            destinationPin = displayedDestPin,
            previewPin = previewPlace?.location,
            placesMemory = placesMem,
            isDarkTheme = KawahariPalette.isDark,
            showBusinesses = prefs.showBusinesses,
            routeLineHex = prefs.routeLineColor.lineHex,
            routeCasingHex = prefs.routeLineColor.casingHex,
            controlsBottomPadding = mapControlsBottomPad,
            onMapTap = { picked ->
                val slot = pickingFavoriteSlot
                if (slot != null) {
                    savePickedFavoriteSlot(slot, picked)
                    return@InteractiveRouteMap
                }
                if (searchOpen || showSavedDrawer || showAudioPicker || showLoopPicker) {
                    closeSearch(clearText = false)
                    showSavedDrawer = false
                    showAudioPicker = false
                    showLoopPicker = false
                    return@InteractiveRouteMap
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val destPt = routingState.selectedDestPoint
                if (addViaMode && destPt != null) {
                    startRouteTo(routingState.selectedDestName, destPt, routingState.selectedDestSubtitle, routingState.viaPoints + picked.point)
                } else {
                    beginPinPreview(picked)
                }
            },
            onMapLongPress = { picked ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val slot = pickingFavoriteSlot
                if (slot != null) {
                    savePickedFavoriteSlot(slot, picked)
                    return@InteractiveRouteMap
                }
                closeSearch(clearText = false)
                showSavedDrawer = false
                showAudioPicker = false
                showLoopPicker = false
                beginPinPreview(picked)
            },
            onFavoriteTap = { tappedFav ->
                val fav = tappedFav.place
                if (searchOpen || showSavedDrawer || showAudioPicker || showLoopPicker) {
                    closeSearch(clearText = false)
                    showSavedDrawer = false
                    showAudioPicker = false
                    showLoopPicker = false
                    return@InteractiveRouteMap
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val destPt = routingState.selectedDestPoint
                if (addViaMode && destPt != null) {
                    startRouteTo(routingState.selectedDestName, destPt, routingState.selectedDestSubtitle, routingState.viaPoints + fav.location)
                } else {
                    showSavedDrawer = false
                    showAudioPicker = false
                    previewRequestId += 1
                    previewPicked = null
                    previewFavoriteSlot = tappedFav.slot
                    previewResolving = false
                    previewPlace = PlaceSearchResult(fav.name, fav.subtitle.ifBlank { "Saved favorite" }, fav.location, isOffline = true)
                }
            },
            onFavoriteLongPress = { tappedFav ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                managingFavorite = tappedFav
            },
            onRequestLocationPermission = onRequestLocationPermission,
            modifier = Modifier.fillMaxSize(),
        )

        PlanTopReadabilityVignette(modifier = Modifier.align(Alignment.TopCenter))

        // 2. Top Search Bar, Search Results & Utility Chips Overlay
        PlanSearchOverlay(
            searchQuery = searchQuery,
            searchOpen = searchOpen,
            searchBusy = searchBusy,
            searchResults = searchResults,
            activeCategory = activeCategory,
            pickingFavoriteSlot = pickingFavoriteSlot,
            editingFavorites = editingFavorites,
            selectedDestName = routingState.selectedDestName,
            selectedDestPoint = routingState.selectedDestPoint,
            viaCount = routingState.viaPoints.size,
            addViaMode = addViaMode,
            routingBusy = routingState.busy,
            origin = origin,
            liveGps = liveGps,
            placesMem = placesMem,
            isFavoriteLocation = { container.placesStore.isFavorite(it) },
            savedRides = savedRides,
            showSavedDrawer = showSavedDrawer,
            showAudioPicker = showAudioPicker,
            showLoopPicker = showLoopPicker,
            showBusinesses = prefs.showBusinesses,
            audioStatus = audioStatus,
            missingCurrentRegion = missingCurrentRegion,
            dlProgress = dlProgress,
            onSearchQueryChange = { q ->
                searchQuery = q
                searchOpen = true
                showSavedDrawer = false
                showAudioPicker = false
                showLoopPicker = false
            },
            onOpenSearch = {
                searchOpen = true
                showSavedDrawer = false
                showAudioPicker = false
                showLoopPicker = false
            },
            onCloseSearch = {
                editingFavorites = false
                pickingFavoriteSlot = null
                closeSearch(clearText = true)
            },
            onOpenSettings = {
                closeSearch(clearText = false)
                onOpenSettings(null)
            },
            onCancelFavoriteSlot = { pickingFavoriteSlot = null },
            onSelectCategory = { cat ->
                activeCategory = cat
                if (cat == null) searchResults = emptyList()
            },
            onSelectPlace = { handleSearchSelection(it) },
            onToggleFavorite = { name, subtitle, loc -> container.placesStore.toggleFavorite(name, subtitle, loc) },
            onToggleEditFavorites = { editingFavorites = !editingFavorites },
            onPickFavoriteSlot = { slot -> pickingFavoriteSlot = slot },
            onRouteToSavedPlace = { saved -> startRouteTo(saved.name, saved.location, saved.subtitle) },
            onWalkToParkedBike = { parked -> startRouteTo("Parked Bike", parked.location, parked.subtitle, travelMode = TravelMode.WALK) },
            onParkBikeHere = {
                controller.parkBikeHere(speak = true)
                closeSearch(clearText = false)
            },
            onClearParkedBike = { controller.clearParkedBike() },
            onLongPressFavorite = { tappedFav -> managingFavorite = tappedFav },
            onRemoveFavoriteId = { id -> container.placesStore.removeFavorite(id) },
            onSetHomeHere = {
                liveGps?.let {
                    container.placesStore.setHome(SavedPlace(name = "Home", subtitle = "Current GPS", location = it))
                    editingFavorites = false
                }
            },
            onSetWorkHere = {
                liveGps?.let {
                    container.placesStore.setWork(SavedPlace(name = "Work", subtitle = "Current GPS", location = it))
                    editingFavorites = false
                }
            },
            onClearHome = { container.placesStore.clearHome() },
            onClearWork = { container.placesStore.clearWork() },
            onClearRecents = { container.placesStore.clearRecents() },
            onToggleAudioPicker = {
                val next = !showAudioPicker
                closeSearch(clearText = false)
                showAudioPicker = next
                showSavedDrawer = false
                showLoopPicker = false
            },
            onSelectAudioMode = { mode ->
                controller.setAudioOutputMode(mode)
                showAudioPicker = false
            },
            onTestVoice = { controller.voiceGuidance.speak("In 300 meters, turn right.") },
            onToggleBusinesses = { controller.updatePreferences { it.copy(showBusinesses = !it.showBusinesses) } },
            onToggleSavedDrawer = {
                val next = !showSavedDrawer
                closeSearch(clearText = false)
                showSavedDrawer = next
                showAudioPicker = false
                showLoopPicker = false
            },
            onToggleLoopPicker = {
                val next = !showLoopPicker
                closeSearch(clearText = false)
                showLoopPicker = next
                showSavedDrawer = false
                showAudioPicker = false
            },
            onGenerateLoop = { distKm, headingDeg, dirLabel ->
                showLoopPicker = false
                sheetCollapsed = false
                planner.computeQuickLoop(origin = origin, targetDistanceKm = distKm, headingDegrees = headingDeg, directionLabel = dirLabel)
            },
            onImportGpx = {
                closeSearch(clearText = false)
                gpxPicker.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*"))
            },
            onToggleAddVia = {
                val next = !addViaMode
                if (next) closeSearch(clearText = false)
                addViaMode = next
            },
            onDownloadBorderRegion = { reg -> scope.launch { container.mapPackDownloader.downloadRegion(reg) } },
            onCancelDownload = { container.mapPackDownloader.cancelActiveDownload() },
            onDismissBorderRegion = { id -> dismissedBorderRegionId = id },
            onSelectSavedRide = { saved ->
                showSavedDrawer = false
                sheetCollapsed = false
                planner.selectSavedRoute(saved.title, RouteBenchmark("Saved", 0L, saved))
            },
            onReverseSavedRide = { saved ->
                showSavedDrawer = false
                sheetCollapsed = false
                planner.reverseRoute(saved)
            },
            onDeleteSavedRide = { id -> container.savedRidesStore.delete(id) },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // 3. Bottom Area: Map-Tap/Long-Press Place Preview Card, Active Ride HUD, or Route Command Sheet
        val activePreview = previewPlace
        if (activePreview != null) {
            PlanPlacePreviewModal(
                container = container,
                place = activePreview,
                origin = origin,
                previewFavoriteSlot = previewFavoriteSlot,
                isResolving = previewResolving,
                onClearPreview = { clearPreviewState() },
                onStartRoute = { target, mode -> startRouteTo(target.name, target.location, target.subtitle, travelMode = mode) },
                onPickSlotInSearch = { slotName ->
                    pickingFavoriteSlot = slotName
                    searchOpen = true
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (!hasPlanningSheet && activeRideRoute != null) {
            val activeDest = activeRideRoute.waypoints.lastOrNull() ?: activeRideRoute.geometry.lastOrNull()
            val distToActiveDestM = activeDest?.let { origin.distanceMetersTo(it) } ?: Double.MAX_VALUE
            val canParkAndWalkFinal = !activeRideRoute.profile.isWalking && activeDest != null && distToActiveDestM in 40.0..950.0
            ActiveRideBottomHudCard(
                nav = rideState.nav,
                bikeConnected = rideState.linkStatus == LinkStatus.CONNECTED,
                onOpenLiveRide = onOpenPhoneRideView,
                onOpenCockpit = onRouteReady,
                onParkAndWalkFinal = if (canParkAndWalkFinal) {
                    val targetDest = activeDest!!
                    {
                        controller.parkBikeHere(subtitle = "Parked near ${activeRideRoute.title}", speak = false)
                        startRouteTo(activeRideRoute.title, targetDest, "Final walk", travelMode = TravelMode.WALK)
                    }
                } else null,
                onEndRide = {
                    controller.clearActiveRoute()
                    if (rideState.linkStatus == LinkStatus.DISCONNECTED) {
                        runCatching { RideForegroundService.stop(context) }
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (hasPlanningSheet) {
            RouteCommandBottomSheet(
                routingState = routingState,
                origin = origin,
                bikeTelemetry = rideState.bike,
                bikeConnected = rideState.linkStatus == LinkStatus.CONNECTED,
                addViaMode = addViaMode,
                sheetCollapsed = sheetCollapsed,
                isCurrentStarred = isCurrentStarred,
                isCurrentSaved = isCurrentSaved,
                dlProgress = dlProgress,
                avoidMotorways = prefs.avoidMotorways,
                avoidUnpaved = prefs.avoidUnpaved,
                avoidStairs = prefs.avoidStairs,
                walkPocketHaptics = prefs.walkPocketHaptics,
                camerasEnabled = prefs.camerasEnabled,
                onSwitchTravelMode = { mode -> planner.switchTravelMode(origin, mode) },
                onToggleCollapse = { sheetCollapsed = !sheetCollapsed },
                onToggleStar = {
                    routingState.selectedDestPoint?.let { pt ->
                        container.placesStore.toggleFavorite(
                            routingState.selectedDestName.ifBlank { "Favorite Spot" },
                            routingState.selectedDestSubtitle.ifBlank { "Starred pin" },
                            pt,
                        )
                    }
                },
                onToggleSaveRide = {
                    chosen?.let { bm ->
                        if (isCurrentSaved) container.savedRidesStore.delete(bm.route.id)
                        else container.savedRidesStore.save(bm.route.copy(title = routingState.selectedDestName))
                    }
                },
                onReverseRoute = {
                    chosen?.let { bm ->
                        sheetCollapsed = false
                        planner.reverseRoute(bm.route.copy(title = routingState.selectedDestName.ifBlank { bm.route.title }))
                    }
                },
                onClearRoute = {
                    addViaMode = false
                    planner.clearRoute()
                },
                onCancelRouting = {
                    addViaMode = false
                    planner.clearRoute()
                },
                onDownloadMissingRegion = { missing ->
                    scope.launch {
                        val res = container.mapPackDownloader.downloadRegion(missing)
                        if (res.isSuccess) {
                            planner.clearMissingRegionNudge()
                            routingState.selectedDestPoint?.let { dest ->
                                planner.computeRoutesProgressively(
                                    origin = origin,
                                    destName = routingState.selectedDestName,
                                    dest = dest,
                                    subtitle = routingState.selectedDestSubtitle,
                                    vias = routingState.viaPoints,
                                )
                            }
                        } else {
                            onOpenSettings(missing.id)
                        }
                    }
                },
                onCancelDownload = { container.mapPackDownloader.cancelActiveDownload() },
                onSelectProfile = { idx -> planner.selectProfileIndex(idx) },
                onComputeProfileOnDemand = { profile -> planner.computeSingleProfileOnDemand(origin, profile) },
                onToggleAvoidMotorways = {
                    val nextAvoid = !prefs.avoidMotorways
                    controller.updatePreferences { it.copy(avoidMotorways = nextAvoid) }
                    routingState.selectedDestPoint?.let { dest ->
                        planner.computeRoutesProgressively(origin, routingState.selectedDestName, dest, routingState.selectedDestSubtitle, routingState.viaPoints, avoidMotorways = nextAvoid)
                    }
                },
                onToggleAvoidUnpaved = {
                    val nextAvoid = !prefs.avoidUnpaved
                    controller.updatePreferences { it.copy(avoidUnpaved = nextAvoid) }
                    routingState.selectedDestPoint?.let { dest ->
                        planner.computeRoutesProgressively(origin, routingState.selectedDestName, dest, routingState.selectedDestSubtitle, routingState.viaPoints, avoidUnpaved = nextAvoid)
                    }
                },
                onToggleAvoidStairs = {
                    val nextStairs = !prefs.avoidStairs
                    controller.updatePreferences { it.copy(avoidStairs = nextStairs) }
                    routingState.selectedDestPoint?.let { dest ->
                        planner.computeRoutesProgressively(origin, routingState.selectedDestName, dest, routingState.selectedDestSubtitle, routingState.viaPoints, TravelMode.WALK, avoidStairs = nextStairs)
                    }
                },
                onToggleWalkHaptics = { controller.updatePreferences { it.copy(walkPocketHaptics = !it.walkPocketHaptics) } },
                onToggleCameras = { controller.updatePreferences { it.copy(camerasEnabled = !it.camerasEnabled) } },
                onStartRide = { bm ->
                    controller.applyPlannedRoute(bm.route.copy(title = routingState.selectedDestName), persist = true)
                    runCatching { RideForegroundService.start(context, autoConnectBike = false) }
                    onOpenPhoneRideView()
                },
                onSendToDash = { bm ->
                    controller.applyPlannedRoute(bm.route.copy(title = routingState.selectedDestName), persist = true)
                    onRouteReady()
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        val managed = managingFavorite
        if (managed != null) {
            ManageFavoriteDialog(
                managed = managed,
                onDismiss = { managingFavorite = null },
                onChangeSlot = { slotKey ->
                    managingFavorite = null
                    clearPreviewState()
                    pickingFavoriteSlot = slotKey
                    searchOpen = true
                },
                onRemove = { target ->
                    when (target.slot) {
                        MapFavoriteSlot.HOME -> container.placesStore.clearHome()
                        MapFavoriteSlot.WORK -> container.placesStore.clearWork()
                        MapFavoriteSlot.PARKED_BIKE -> container.placesStore.clearParkedBike()
                        MapFavoriteSlot.STAR -> container.placesStore.removeFavorite(target.place.id)
                    }
                    if (previewFavoriteSlot == target.slot) clearPreviewState()
                    managingFavorite = null
                },
            )
        }
    }
}
