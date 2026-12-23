package io.github.z1d0v.kawahari.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.IncomingSharePayload
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.TravelMode
import io.github.z1d0v.kawahari.nav.data.BuiltInGazetteer
import io.github.z1d0v.kawahari.nav.data.GpxCodec
import io.github.z1d0v.kawahari.nav.data.PlaceSearchResult
import io.github.z1d0v.kawahari.nav.data.QuickSearchCategory
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import io.github.z1d0v.kawahari.nav.data.SharedDestination
import io.github.z1d0v.kawahari.service.RideForegroundService
import io.github.z1d0v.kawahari.service.SavedPlace
import kotlinx.coroutines.launch
import java.util.Locale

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
    var previewRequestId by remember { mutableStateOf(0) }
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
            if (slot == "HOME") {
                container.placesStore.setHome(SavedPlace(name = "Home", subtitle = place.name, location = place.location))
            } else {
                container.placesStore.setWork(SavedPlace(name = "Work", subtitle = place.name, location = place.location))
            }
            pickingFavoriteSlot = null
            editingFavorites = false
            closeSearch(clearText = true)
        } else {
            startRouteTo(place.name, place.location, place.subtitle)
        }
    }

    val gpxPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val fallback = uri.lastPathSegment?.substringBeforeLast('.') ?: "Imported GPX"
                val parsed = GpxCodec.parse(stream, fallbackName = fallback)
                closeSearch(clearText = false)
                showSavedDrawer = false
                sheetCollapsed = false
                planner.importGpx(parsed)
            }
        }.onFailure { err ->
            planner.setError("Could not import GPX: ${err.message}")
        }
    }

    // Progressive zero-flicker search (only active while searchOpen is true)
    LaunchedEffect(searchQuery, activeCategory, searchOpen, prefs.showBusinesses) {
        if (!searchOpen) {
            searchBusy = false
            return@LaunchedEffect
        }
        val cat = activeCategory
        val q = searchQuery.trim()
        if (cat != null && q.isEmpty()) {
            searchBusy = true
            searchResults = container.offlineGeocoder.searchCategory(cat, near = origin, limit = 8)
            searchBusy = false
            return@LaunchedEffect
        }
        if (q.isEmpty()) {
            searchResults = emptyList()
            searchBusy = false
            return@LaunchedEffect
        }
        activeCategory = null

        val normQ = BuiltInGazetteer.normalize(q)
        val personalMatches = buildList {
            placesMem.home?.let { add(it) }
            placesMem.work?.let { add(it) }
            addAll(placesMem.favorites)
            addAll(placesMem.recents)
        }.filter { p ->
            BuiltInGazetteer.normalize(p.name).contains(normQ) ||
                BuiltInGazetteer.normalize(p.subtitle).contains(normQ)
        }.distinctBy { it.name.lowercase() }.take(3).map { p ->
            PlaceSearchResult(
                name = p.name,
                subtitle = "Saved · ${p.subtitle}",
                location = p.location,
                isOffline = true,
            )
        }
        if (personalMatches.isNotEmpty()) searchResults = personalMatches

        searchBusy = true
        container.offlineGeocoder.searchFlow(
            query = q,
            limit = 8,
            near = origin,
            includeBusinesses = prefs.showBusinesses,
        ).collect { streamed ->
            val merged = (personalMatches + streamed)
                .distinctBy { "${BuiltInGazetteer.normalize(it.name)}|${(it.location.lat * 50).toInt()}" }
                .take(8)
            if (merged.isNotEmpty() || streamed.isEmpty()) {
                searchResults = merged
            }
        }
        searchBusy = false
    }

    fun beginPinPreview(picked: MapPickedLocation) {
        val coordStr = String.format(Locale.US, "%.5f, %.5f", picked.point.lat, picked.point.lon)
        val instantTitle = picked.immediateTitle()
        val instantSubtitle = if (instantTitle != null) {
            listOfNotNull(
                picked.kind?.takeIf { !it.equals(instantTitle, ignoreCase = true) },
                picked.immediateStreetAddress()?.takeIf { !it.equals(instantTitle, ignoreCase = true) },
                picked.placeHint?.takeIf { !it.equals(instantTitle, ignoreCase = true) },
            ).distinct().joinToString(" · ").ifBlank { "Finding full address…" }
        } else {
            "Finding address · $coordStr"
        }
        previewRequestId += 1
        previewPicked = picked
        previewFavoriteSlot = null
        previewResolving = true
        previewPlace = PlaceSearchResult(
            name = instantTitle ?: if (picked.hitBuilding) "Selected Building" else "Locating address…",
            subtitle = instantSubtitle,
            location = picked.point,
            isOffline = false,
        )
    }

    fun savePickedFavoriteSlot(slot: String, picked: MapPickedLocation) {
        val pt = picked.point
        val fallbackLabel = picked.immediateTitle()
            ?: String.format(Locale.US, "%.4f, %.4f", pt.lat, pt.lon)
        val placeTitle = if (slot == "HOME") "Home" else "Work"
        val initialSaved = SavedPlace(name = placeTitle, subtitle = fallbackLabel, location = pt)
        if (slot == "HOME") container.placesStore.setHome(initialSaved)
        else container.placesStore.setWork(initialSaved)
        scope.launch {
            val rev = container.offlineGeocoder.reverseGeocode(pt)
            if (rev != null) {
                val prettyAddr = listOf(rev.name, rev.subtitle)
                    .filter { it.isNotBlank() && it != "OpenStreetMap" }
                    .distinct()
                    .joinToString(" · ")
                    .ifBlank { fallbackLabel }
                val updated = SavedPlace(name = placeTitle, subtitle = prettyAddr, location = rev.location)
                if (slot == "HOME") container.placesStore.setHome(updated)
                else container.placesStore.setWork(updated)
            }
        }
        pickingFavoriteSlot = null
        editingFavorites = false
        closeSearch(clearText = true)
    }

    // Reverse-geocode tapped / long-pressed map pins and merge with instant MapLibre vector-tile hits
    LaunchedEffect(previewRequestId) {
        val picked = previewPicked ?: return@LaunchedEffect
        val reqId = previewRequestId
        val pin = picked.point
        val coordStr = String.format(Locale.US, "%.5f, %.5f", pin.lat, pin.lon)
        val resolved = container.offlineGeocoder.reverseGeocode(pin)
        if (previewRequestId == reqId && previewPlace != null) {
            val tileTitle = picked.immediateTitle()
            val tileHouse = picked.houseNumber?.takeIf { it.isNotBlank() }
            val merged: PlaceSearchResult = when {
                resolved != null && !resolved.isOffline -> {
                    val hasSpecificTilePoi = !picked.primaryName.isNullOrBlank() &&
                        picked.kind != null &&
                        picked.kind != "Street" &&
                        picked.kind != "Area" &&
                        picked.kind != "Building" &&
                        !resolved.name.equals(picked.primaryName, ignoreCase = true) &&
                        !resolved.subtitle.contains(picked.primaryName, ignoreCase = true)
                    // If the map vector tile had the building's house number and reverse-geocode omitted it, keep it!
                    val needsTileHouse = tileHouse != null &&
                        !resolved.name.contains(tileHouse, ignoreCase = true) &&
                        !resolved.subtitle.contains(tileHouse, ignoreCase = true)
                    val resolvedWithHouse = if (needsTileHouse) {
                        if (!resolved.isBusiness) {
                            resolved.copy(name = "${resolved.name} $tileHouse")
                        } else {
                            resolved.copy(subtitle = "$tileHouse · ${resolved.subtitle}")
                        }
                    } else {
                        resolved
                    }
                    if (hasSpecificTilePoi) {
                        resolvedWithHouse.copy(
                            name = picked.primaryName!!,
                            subtitle = listOf(resolvedWithHouse.name, resolvedWithHouse.subtitle)
                                .filter { it.isNotBlank() }
                                .distinct()
                                .joinToString(" · "),
                        )
                    } else {
                        resolvedWithHouse
                    }
                }
                resolved != null && resolved.isOffline -> {
                    if (tileTitle != null && !tileTitle.equals(resolved.name, ignoreCase = true)) {
                        PlaceSearchResult(
                            name = tileTitle,
                            subtitle = listOfNotNull(
                                picked.kind,
                                resolved.name,
                                resolved.subtitle,
                            ).distinct().joinToString(" · "),
                            location = pin,
                            isOffline = true,
                        )
                    } else {
                        resolved
                    }
                }
                tileTitle != null -> {
                    PlaceSearchResult(
                        name = tileTitle,
                        subtitle = listOfNotNull(
                            picked.kind,
                            picked.immediateStreetAddress()?.takeIf { !it.equals(tileTitle, ignoreCase = true) },
                            picked.placeHint?.takeIf { !it.equals(tileTitle, ignoreCase = true) },
                            coordStr,
                        ).distinct().joinToString(" · "),
                        location = pin,
                        isOffline = true,
                    )
                }
                else -> {
                    PlaceSearchResult(
                        name = if (picked.hitBuilding) "Building" else "Dropped Pin",
                        subtitle = coordStr,
                        location = pin,
                        isOffline = true,
                    )
                }
            }
            previewPlace = merged
        }
        if (previewRequestId == reqId) {
            previewResolving = false
        }
    }

    // Border-arrival / first-open local map prompt whenever GPS detects a country without offline routing
    val missingCurrentRegion = remember(liveGps?.lat, liveGps?.lon, dlProgress.active, dismissedBorderRegionId) {
        val loc = liveGps ?: return@remember null
        val reg = RegionCatalog.detectRegion(loc) ?: return@remember null
        if (reg.id == dismissedBorderRegionId) return@remember null
        if (container.mapPackManager.statusFor(reg).hasRouting) null else reg
    }

    // Predictive auto-route: if rider picked a destination while a regional map download was running,
    // automatically compute the route the millisecond that download completes!
    var wasDownloading by remember { mutableStateOf(false) }
    LaunchedEffect(dlProgress.active) {
        if (wasDownloading && !dlProgress.active && dlProgress.error == null) {
            val pendingDest = routingState.selectedDestPoint
            if (pendingDest != null && routingState.missingRegionNudge != null) {
                planner.clearMissingRegionNudge()
                planner.computeRoutesProgressively(
                    origin = origin,
                    destName = routingState.selectedDestName,
                    dest = pendingDest,
                    subtitle = routingState.selectedDestSubtitle,
                    vias = routingState.viaPoints,
                )
            }
        }
        wasDownloading = dlProgress.active
    }

    // Incoming Android Share Sheet / geo: / GPX intents
    LaunchedEffect(pendingShare) {
        val payload = pendingShare ?: return@LaunchedEffect
        container.pendingShare.value = null
        when (payload) {
            is IncomingSharePayload.Gpx -> {
                closeSearch(clearText = false)
                showSavedDrawer = false
                sheetCollapsed = false
                planner.importGpx(payload.parsed)
            }
            is IncomingSharePayload.Destination -> when (val dest = payload.dest) {
                is SharedDestination.Coordinates -> startRouteTo(dest.label, dest.point, "Shared pin")
                is SharedDestination.SearchQuery -> {
                    searchQuery = dest.query
                    searchOpen = true
                    val hits = container.offlineGeocoder.search(dest.query, limit = 6)
                    searchResults = hits
                    if (hits.size == 1) {
                        startRouteTo(hits.first().name, hits.first().location, hits.first().subtitle)
                    }
                }
            }
        }
    }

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
            !hasActiveSheet -> 72.dp
            previewPlace != null -> 182.dp
            !hasPlanningSheet && activeRideRoute != null -> 208.dp
            sheetCollapsed -> 96.dp
            else -> 338.dp
        },
        label = "controls-pad",
    )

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
                val tapped = picked.point
                val slot = pickingFavoriteSlot
                if (slot != null) {
                    savePickedFavoriteSlot(slot, picked)
                    return@InteractiveRouteMap
                }
                if (searchOpen) {
                    closeSearch(clearText = false)
                    return@InteractiveRouteMap
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val destPt = routingState.selectedDestPoint
                if (addViaMode && destPt != null) {
                    startRouteTo(
                        destName = routingState.selectedDestName,
                        dest = destPt,
                        subtitle = routingState.selectedDestSubtitle,
                        vias = routingState.viaPoints + tapped,
                    )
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
                beginPinPreview(picked)
            },
            onFavoriteTap = { tappedFav ->
                val fav = tappedFav.place
                if (searchOpen) {
                    closeSearch(clearText = false)
                    return@InteractiveRouteMap
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val destPt = routingState.selectedDestPoint
                if (addViaMode && destPt != null) {
                    startRouteTo(
                        destName = routingState.selectedDestName,
                        dest = destPt,
                        subtitle = routingState.selectedDestSubtitle,
                        vias = routingState.viaPoints + fav.location,
                    )
                } else {
                    showSavedDrawer = false
                    showAudioPicker = false
                    previewRequestId += 1
                    previewPicked = null
                    previewFavoriteSlot = tappedFav.slot
                    previewResolving = false
                    previewPlace = PlaceSearchResult(
                        name = fav.name,
                        subtitle = fav.subtitle.ifBlank { "Saved favorite" },
                        location = fav.location,
                        isOffline = true,
                    )
                }
            },
            onFavoriteLongPress = { tappedFav ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                managingFavorite = tappedFav
            },
            onRequestLocationPermission = onRequestLocationPermission,
            modifier = Modifier.fillMaxSize(),
        )

        // Top readability vignette
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(KawahariPalette.VoidBlack.copy(alpha = 0.88f), Color.Transparent))),
        )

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
                showLoopPicker = false
            },
            onOpenSearch = { searchOpen = true },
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
            onParkBikeHere = { controller.parkBikeHere(speak = true) },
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
                showAudioPicker = !showAudioPicker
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
                showSavedDrawer = !showSavedDrawer
                showAudioPicker = false
                showLoopPicker = false
            },
            onToggleLoopPicker = {
                showLoopPicker = !showLoopPicker
                showSavedDrawer = false
                showAudioPicker = false
            },
            onGenerateLoop = { distKm, headingDeg, dirLabel ->
                showLoopPicker = false
                sheetCollapsed = false
                planner.computeQuickLoop(
                    origin = origin,
                    targetDistanceKm = distKm,
                    headingDegrees = headingDeg,
                    directionLabel = dirLabel,
                )
            },
            onImportGpx = { gpxPicker.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*")) },
            onToggleAddVia = { addViaMode = !addViaMode },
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

        // 3. Bottom Area: Idle Pill, Map-Tap/Long-Press Place Preview Card, or Route Command Sheet
        val activePreview = previewPlace
        if (!hasActiveSheet) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .clip(CircleShape)
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "LONG-PRESS MAP TO PIN  •  PINCH TO ZOOM",
                    fontFamily = KawahariFonts.Display,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
        } else if (activePreview != null) {
            PlacePreviewBottomCard(
                place = activePreview,
                origin = origin,
                isStarred = container.placesStore.isFavorite(activePreview.location),
                activeFavoriteSlot = previewFavoriteSlot,
                isResolving = previewResolving,
                onClose = {
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                },
                onRoute = {
                    val target = activePreview
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                    startRouteTo(target.name, target.location, target.subtitle, travelMode = TravelMode.RIDE)
                },
                onWalk = {
                    val target = activePreview
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                    startRouteTo(target.name, target.location, target.subtitle, travelMode = TravelMode.WALK)
                },
                onToggleStar = { container.placesStore.toggleFavorite(activePreview.name, activePreview.subtitle, activePreview.location) },
                onSetHome = {
                    val homeSub = listOf(activePreview.name, activePreview.subtitle)
                        .filter { it.isNotBlank() && it != "OpenStreetMap" }
                        .distinct()
                        .joinToString(" · ")
                    container.placesStore.setHome(SavedPlace(name = "Home", subtitle = homeSub, location = activePreview.location))
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                },
                onSetWork = {
                    val workSub = listOf(activePreview.name, activePreview.subtitle)
                        .filter { it.isNotBlank() && it != "OpenStreetMap" }
                        .distinct()
                        .joinToString(" · ")
                    container.placesStore.setWork(SavedPlace(name = "Work", subtitle = workSub, location = activePreview.location))
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                },
                onChangeFavoriteSlot = {
                    val slotName = when (previewFavoriteSlot) {
                        MapFavoriteSlot.HOME -> "HOME"
                        MapFavoriteSlot.WORK -> "WORK"
                        else -> null
                    }
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                    if (slotName != null) {
                        pickingFavoriteSlot = slotName
                        searchOpen = true
                    }
                },
                onRemoveFavoriteSlot = {
                    when (previewFavoriteSlot) {
                        MapFavoriteSlot.HOME -> container.placesStore.clearHome()
                        MapFavoriteSlot.WORK -> container.placesStore.clearWork()
                        MapFavoriteSlot.PARKED_BIKE -> container.placesStore.clearParkedBike()
                        else -> Unit
                    }
                    previewPlace = null
                    previewPicked = null
                    previewFavoriteSlot = null
                    previewResolving = false
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (!hasPlanningSheet && activeRideRoute != null) {
            val activeDest = activeRideRoute.waypoints.lastOrNull() ?: activeRideRoute.geometry.lastOrNull()
            val distToActiveDestM = activeDest?.let { origin.distanceMetersTo(it) } ?: Double.MAX_VALUE
            val canParkAndWalkFinal = !activeRideRoute.profile.isWalking &&
                activeDest != null &&
                distToActiveDestM in 40.0..950.0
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
        } else {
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
                        planner.computeRoutesProgressively(
                            origin = origin,
                            destName = routingState.selectedDestName,
                            dest = dest,
                            subtitle = routingState.selectedDestSubtitle,
                            vias = routingState.viaPoints,
                            avoidMotorways = nextAvoid,
                        )
                    }
                },
                onToggleAvoidUnpaved = {
                    val nextAvoid = !prefs.avoidUnpaved
                    controller.updatePreferences { it.copy(avoidUnpaved = nextAvoid) }
                    routingState.selectedDestPoint?.let { dest ->
                        planner.computeRoutesProgressively(
                            origin = origin,
                            destName = routingState.selectedDestName,
                            dest = dest,
                            subtitle = routingState.selectedDestSubtitle,
                            vias = routingState.viaPoints,
                            avoidUnpaved = nextAvoid,
                        )
                    }
                },
                onToggleAvoidStairs = {
                    val nextStairs = !prefs.avoidStairs
                    controller.updatePreferences { it.copy(avoidStairs = nextStairs) }
                    routingState.selectedDestPoint?.let { dest ->
                        planner.computeRoutesProgressively(
                            origin = origin,
                            destName = routingState.selectedDestName,
                            dest = dest,
                            subtitle = routingState.selectedDestSubtitle,
                            vias = routingState.viaPoints,
                            travelMode = TravelMode.WALK,
                            avoidStairs = nextStairs,
                        )
                    }
                },
                onToggleWalkHaptics = {
                    controller.updatePreferences { it.copy(walkPocketHaptics = !it.walkPocketHaptics) }
                },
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

        // Long-press confirmation dialog for Home, Work, or any Starred Favorite (from map pin or search chip)
        val managed = managingFavorite
        if (managed != null) {
            val slotLabel = when (managed.slot) {
                MapFavoriteSlot.HOME -> "Home"
                MapFavoriteSlot.WORK -> "Work"
                MapFavoriteSlot.PARKED_BIKE -> "Parked Bike"
                MapFavoriteSlot.STAR -> managed.place.name.ifBlank { "Favorite" }
            }
            val addrHint = managed.place.subtitle.takeIf { it.isNotBlank() && !it.equals(slotLabel, ignoreCase = true) }
            AlertDialog(
                onDismissRequest = { managingFavorite = null },
                containerColor = KawahariPalette.CarbonSurface,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text(
                        text = slotLabel,
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = KawahariPalette.TextPrimary,
                    )
                },
                text = {
                    Text(
                        text = if (addrHint != null) {
                            "$addrHint\n\nWould you like to change or remove this saved place?"
                        } else {
                            "Would you like to change or remove this saved place?"
                        },
                        fontSize = 13.sp,
                        color = KawahariPalette.TextSecondary,
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (managed.slot == MapFavoriteSlot.HOME || managed.slot == MapFavoriteSlot.WORK) {
                            TextButton(
                                onClick = {
                                    val slotKey = if (managed.slot == MapFavoriteSlot.HOME) "HOME" else "WORK"
                                    managingFavorite = null
                                    previewPlace = null
                                    previewPicked = null
                                    previewFavoriteSlot = null
                                    pickingFavoriteSlot = slotKey
                                    searchOpen = true
                                },
                            ) {
                                Text(
                                    text = "CHANGE",
                                    fontFamily = KawahariFonts.Display,
                                    fontWeight = FontWeight.Bold,
                                    color = if (managed.slot == MapFavoriteSlot.HOME) KawahariPalette.KawasakiBright else KawahariPalette.RouteCyan,
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                when (managed.slot) {
                                    MapFavoriteSlot.HOME -> container.placesStore.clearHome()
                                    MapFavoriteSlot.WORK -> container.placesStore.clearWork()
                                    MapFavoriteSlot.PARKED_BIKE -> container.placesStore.clearParkedBike()
                                    MapFavoriteSlot.STAR -> container.placesStore.removeFavorite(managed.place.id)
                                }
                                if (previewFavoriteSlot == managed.slot) {
                                    previewPlace = null
                                    previewPicked = null
                                    previewFavoriteSlot = null
                                }
                                managingFavorite = null
                            },
                        ) {
                            Text(
                                text = "REMOVE",
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                color = KawahariPalette.Redline,
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { managingFavorite = null }) {
                        Text(
                            text = "CANCEL",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            color = KawahariPalette.TextMuted,
                        )
                    }
                },
            )
        }
    }
}
