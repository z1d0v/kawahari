package io.github.z1d0v.kawahari.ui.navigation

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.R
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.GuidanceVoiceStrings
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.dash.render.MapGeoJson
import io.github.z1d0v.kawahari.dash.render.OfflineStyleLoader
import io.github.z1d0v.kawahari.nav.data.RouteOptions
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import io.github.z1d0v.kawahari.ui.map.IMG_COMPASS_CONE
import io.github.z1d0v.kawahari.ui.map.enhanceBuildingVisibility
import io.github.z1d0v.kawahari.ui.map.ensureFavoriteMapLayers
import io.github.z1d0v.kawahari.ui.map.getCachedCompassConeBitmap
import io.github.z1d0v.kawahari.ui.map.updateFavoritesMapSource
import io.github.z1d0v.kawahari.ui.theme.KawahariFonts
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.util.Locale

/**
 * Full-screen heading-up turn-by-turn navigation mode (standalone car/motorcycle/everyday nav).
 * Works directly without a bike as a Waze / Google Maps / Organic Maps replacement while reusing
 * Kawahari's exact live GuidanceEngine state: turn banner, route overview, speed cameras,
 * curve pace-notes, tabular speed/ETA/time-left, voice mute, and direct 2 km detour.
 */
@Composable
fun LiveRideScreen(
    container: AppContainer,
    onBrowseMap: () -> Unit,
    onOpenCockpit: () -> Unit,
    onOpenSettings: () -> Unit,
    onEndNavigation: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val controller = container.rideController
    val state by controller.state.collectAsState()
    val prefs by controller.prefs.collectAsState()
    val placesMem by container.placesStore.memory.collectAsState()
    val audioStatus by controller.voiceGuidance.routeStatus.collectAsState()
    val liveGps by controller.gnssLocation.location.collectAsState()
    val compassAzimuth by container.compassHeading.azimuthDeg.collectAsState()

    val isWalking = state.nav.activeRoute?.profile?.isWalking == true
    val pmTiles = remember { container.mapPackManager.firstAvailablePmTiles() }
    val isDark = KawahariPalette.isDark
    val riderLoc = liveGps ?: state.nav.snappedLocation ?: state.nav.currentLocation ?: GeoPoint(46.8182, 8.2275)

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var followingRider by remember { mutableStateOf(true) }
    var overviewMode by remember { mutableStateOf(false) }
    var compassFollow by remember { mutableStateOf(true) }
    var showNavMenu by remember { mutableStateOf(false) }
    var handoffBannerMsg by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = showNavMenu) { showNavMenu = false }

    DisposableEffect(container.compassHeading) {
        container.compassHeading.acquire()
        onDispose { container.compassHeading.release() }
    }

    LaunchedEffect(handoffBannerMsg) {
        if (handoffBannerMsg != null) {
            delay(3_000L)
            handoffBannerMsg = null
        }
    }

    LaunchedEffect(prefs.routeLineColor, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        style.getLayerAs<LineLayer>("live-route-line")?.setProperties(PropertyFactory.lineColor(prefs.routeLineColor.lineHex))
        style.getLayerAs<LineLayer>("live-route-walk")?.setProperties(PropertyFactory.lineColor(prefs.routeLineColor.lineHex))
        style.getLayerAs<LineLayer>("live-route-casing")?.setProperties(PropertyFactory.lineColor(prefs.routeLineColor.casingHex))
    }

    // Rotate 60 FPS compass viewing-cone smoothly on foot or when stopped
    LaunchedEffect(compassAzimuth, isWalking, riderLoc.speedMps, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val coneLayer = style.getLayerAs<SymbolLayer>("live-rider-cone") ?: return@LaunchedEffect
        val showCone = compassAzimuth != null && (isWalking || riderLoc.speedMps < 3.5f)
        coneLayer.setProperties(
            PropertyFactory.visibility(if (showCone) Property.VISIBLE else Property.NONE),
            PropertyFactory.iconRotate(compassAzimuth ?: 0f),
        )
    }

    // Keep phone screen awake while full-screen phone ride view is open
    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    remember(context) { MapLibre.getInstance(context) }

    val mapView = remember(context) {
        val opts = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .logoEnabled(false)
            .attributionEnabled(false)
            .compassEnabled(false)
        MapView(context, opts).apply {
            onCreate(null)
            getMapAsync { map ->
                mapRef = map
                map.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(riderLoc.lat, riderLoc.lon))
                            .zoom(16.0)
                            .tilt(45.0)
                            .bearing(riderLoc.bearingDeg.toDouble())
                            .build(),
                    ),
                )
                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        followingRider = false
                        overviewMode = false
                    }
                }
            }
        }
    }

    LaunchedEffect(mapRef, pmTiles?.absolutePath, isDark) {
        val map = mapRef ?: return@LaunchedEffect
        styleReady = false
        val offlineFile = pmTiles?.takeIf { it.isFile && it.length() > 0L }
        val builder = if (offlineFile != null) {
            val json = OfflineStyleLoader.buildStyleJson(
                context = context,
                theme = if (isDark) ResolvedTheme.NIGHT else ResolvedTheme.DAY,
                pmTilesFile = offlineFile,
            )
            Style.Builder().fromJson(json)
        } else {
            Style.Builder().fromUri(MapGeoJson.onlineStyleUrl(isDark))
        }
        map.setStyle(builder) { style ->
            enhanceBuildingVisibility(style, isDark)
            ensureLiveNavLayers(style, isDark, prefs.routeLineColor.lineHex, prefs.routeLineColor.casingHex)
            ensureFavoriteMapLayers(style, isDark, showLabels = false, iconScale = 0.68f)
            updateFavoritesMapSource(style, placesMem)
            val vis = if (prefs.showBusinesses) Property.VISIBLE else Property.NONE
            for (layer in style.layers) {
                val id = layer.id.lowercase()
                if (id.contains("poi") || id.contains("shop") || id.contains("amenity") || id.contains("label_other")) {
                    layer.setProperties(PropertyFactory.visibility(vis))
                }
            }
            styleReady = true
        }
    }

    LaunchedEffect(placesMem, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        updateFavoritesMapSource(style, placesMem)
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onStart()
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Update live route line (solid vs dotted walk), heading/compass camera & Route Overview
    val walkBearingKey = if (isWalking && compassFollow) ((compassAzimuth ?: 0f) / 4f).toInt() else -1
    LaunchedEffect(
        riderLoc.lat,
        riderLoc.lon,
        riderLoc.bearingDeg,
        walkBearingKey,
        state.nav.activeRoute?.id,
        isWalking,
        followingRider,
        overviewMode,
        compassFollow,
        styleReady,
    ) {
        val map = mapRef ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        val rawGeom = state.nav.activeRoute?.geometry.orEmpty()
        val activeGeom = if (rawGeom.size >= 2 && !state.nav.isOffRoute && riderLoc.distanceMetersTo(rawGeom.first()) in 4.0..150.0) {
            listOf(riderLoc) + rawGeom
        } else {
            rawGeom
        }
        style.getSourceAs<GeoJsonSource>("live-rider")?.setGeoJson(MapGeoJson.buildPointFeatureCollection(riderLoc))
        style.getSourceAs<GeoJsonSource>("live-route")?.setGeoJson(MapGeoJson.buildLineFeatureCollection(activeGeom, maxVertices = 400))
        style.getLayerAs<LineLayer>("live-route-line")?.setProperties(
            PropertyFactory.visibility(if (isWalking) Property.NONE else Property.VISIBLE),
        )
        style.getLayerAs<LineLayer>("live-route-walk")?.setProperties(
            PropertyFactory.visibility(if (isWalking) Property.VISIBLE else Property.NONE),
        )
        style.getLayerAs<LineLayer>("live-route-casing")?.setProperties(
            PropertyFactory.lineOpacity(if (isWalking) 0.40f else 1.0f),
            PropertyFactory.lineWidth(if (isWalking) 11f else 14f),
        )

        if (overviewMode && activeGeom.size >= 2) {
            runCatching {
                val b = LatLngBounds.Builder().include(LatLng(riderLoc.lat, riderLoc.lon))
                val step = (activeGeom.size / 120).coerceAtLeast(1)
                var i = 0
                while (i < activeGeom.size) {
                    b.include(LatLng(activeGeom[i].lat, activeGeom[i].lon))
                    i += step
                }
                b.include(LatLng(activeGeom.last().lat, activeGeom.last().lon))
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 96, 260, 96, 260), 450)
            }
        } else if (followingRider) {
            val targetZoom = if (isWalking) 17.6 else 16.0
            val targetTilt = if (isWalking) 24.0 else 45.0
            val targetBearing = when {
                isWalking && compassFollow -> (compassAzimuth ?: riderLoc.bearingDeg).toDouble()
                isWalking -> 0.0
                else -> riderLoc.bearingDeg.toDouble()
            }
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(riderLoc.lat, riderLoc.lon))
                        .zoom(targetZoom)
                        .tilt(targetTilt)
                        .bearing(targetBearing)
                        .build(),
                ),
                if (isWalking) 280 else 450,
            )
        }
    }

    val maneuver = state.nav.currentManeuver
    val alert = if (isWalking) null else state.nav.activeAlert?.takeIf { !it.dismissed }
    val curve = if (isWalking) null else state.nav.upcomingCurve
    val activeRoute = state.nav.activeRoute
    val hasActiveRoute = activeRoute != null
    val speedKmh = if (state.bike.timestampMs > 0L) state.bike.wheelSpeedKmh else (riderLoc.speedMps * 3.6f).toInt()
    val etaMs = state.nav.etaEpochMs
    val etaText = NavFormatters.formatEtaClock(etaMs)
    val remMeters = state.nav.remainingDistanceMeters
    val remDistText = NavFormatters.formatPreciseDistanceMeters(remMeters)
    val timeLeftMins = etaMs?.let { ((it - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L) }
    val timeLeftText = timeLeftMins?.let { mins ->
        if (mins >= 60L) "${mins / 60L}h ${String.format(Locale.US, "%02d", mins % 60L)}m" else "$mins min"
    }
    val walkClimbM = remember(activeRoute?.id) {
        if (isWalking && activeRoute != null) estimateWalkClimbMeters(activeRoute.geometry) else 0
    }
    val destPt = activeRoute?.waypoints?.lastOrNull() ?: activeRoute?.geometry?.lastOrNull()
    val distToDestM = destPt?.let { riderLoc.distanceMetersTo(it) } ?: Double.MAX_VALUE
    val showLastMileWalkHandoff = !isWalking && hasActiveRoute && destPt != null && speedKmh < 8 && distToDestM in 40.0..950.0

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // Top HUD Stack: Maneuver Card + Speed Camera + Rally Curve Pace-Note
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.nav.isRerouting) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(KawahariPalette.GlassSurface)
                        .border(1.dp, KawahariPalette.AmberAlert, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(KawahariPalette.AmberAlert),
                    )
                    Text(
                        text = stringResource(R.string.label_recalculating).uppercase(),
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.9.sp,
                        color = KawahariPalette.AmberAlert,
                    )
                }
            }
            if (maneuver != null) {
                val imminent = if (isWalking) maneuver.distanceMeters <= 18 else maneuver.isImminent
                val bannerTextColor = if (imminent) Color.White else KawahariPalette.TextPrimary
                val bannerSubColor = if (imminent) Color(0xFFE4F6E8) else KawahariPalette.TextSecondary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (imminent) KawahariPalette.KawasakiDeep else KawahariPalette.GlassSurface)
                        .border(
                            1.dp,
                            if (imminent) KawahariPalette.KawasakiBright else KawahariPalette.HairlineBorder,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = NavFormatters.maneuverIcon(maneuver.type),
                        contentDescription = null,
                        tint = bannerTextColor,
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = NavFormatters.formatPreciseDistanceMeters(maneuver.distanceMeters),
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Numeric,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 38.sp,
                                    fontFeatureSettings = "tnum",
                                    color = bannerTextColor,
                                ),
                            )
                            if (isWalking) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (imminent) Color(0x28FFFFFF) else KawahariPalette.KawasakiTint)
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.DirectionsWalk,
                                        contentDescription = null,
                                        tint = if (imminent) Color.White else KawahariPalette.KawasakiBright,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "WALK",
                                        fontFamily = KawahariFonts.Display,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp,
                                        color = if (imminent) Color.White else KawahariPalette.KawasakiBright,
                                    )
                                }
                            }
                        }
                        Text(
                            text = maneuver.streetName.ifBlank { activeRoute?.title ?: "Continue" },
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = bannerSubColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        maneuver.thenDistanceMeters?.let { thenM ->
                            Text(
                                text = stringResource(R.string.label_then, NavFormatters.formatPreciseDistanceMeters(thenM, state.displayUnits)),
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Mono,
                                    fontSize = 12.sp,
                                    fontFeatureSettings = "tnum",
                                    color = if (imminent) Color(0xFFD8FFCA) else KawahariPalette.KawasakiBright,
                                ),
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(KawahariPalette.GlassSurface)
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activeRoute?.title ?: "FREE DRIVE",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = KawahariPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "KAWAHARI 川針",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
            }

            LiveRideAlertBadgesRow(
                bikeConnected = state.linkStatus == LinkStatus.CONNECTED,
                alert = alert,
                curve = curve,
                onOpenCockpit = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenCockpit()
                },
            )
        }

        LiveRideBottomTelemetryDeck(
            isWalking = isWalking,
            hasActiveRoute = hasActiveRoute,
            followingRider = followingRider,
            overviewMode = overviewMode,
            compassFollow = compassFollow,
            voiceMuted = state.voiceMuted,
            showNavMenu = showNavMenu,
            speedKmh = speedKmh,
            remMeters = remMeters,
            etaText = etaText,
            remDistText = remDistText,
            timeLeftText = timeLeftText,
            walkClimbM = walkClimbM,
            handoffBannerMsg = handoffBannerMsg,
            lastMileWalkMeters = if (showLastMileWalkHandoff) distToDestM.toInt() else null,
            onParkAndWalkFinal = {
                val targetDest = destPt ?: return@LiveRideBottomTelemetryDeck
                val targetRoute = activeRoute ?: return@LiveRideBottomTelemetryDeck
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                controller.parkBikeHere(subtitle = "Parked near ${targetRoute.title}", speak = false)
                handoffBannerMsg = "Bike parked · switching to walking guidance…"
                scope.launch {
                    runCatching {
                        val bm = container.offlineRouter.computeRoute(
                            origin = riderLoc,
                            destination = targetDest,
                            options = RouteOptions(profile = RouteProfile.WALK_DIRECT, avoidStairs = prefs.avoidStairs),
                        )
                        controller.applyPlannedRoute(bm.route.copy(title = targetRoute.title), persist = true)
                    }
                }
            },
            onRecenter = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); overviewMode = false; followingRider = true },
            onRouteOverview = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); followingRider = false; overviewMode = true },
            onToggleCompassFollow = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); compassFollow = !compassFollow; followingRider = true; overviewMode = false },
            onDetour2Km = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); controller.triggerDetour2Km() },
            onToggleVoiceMute = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); controller.toggleVoiceMuted() },
            onToggleNavMenu = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); showNavMenu = !showNavMenu },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        LiveNavQuickSheet(
            visible = showNavMenu,
            isWalking = isWalking,
            hasActiveRoute = hasActiveRoute,
            activeRouteTitle = activeRoute?.title,
            linkStatus = state.linkStatus,
            audioStatus = audioStatus,
            onDismiss = { showNavMenu = false },
            onSelectAudioMode = { mode -> controller.setAudioOutputMode(mode) },
            onTestVoice = {
                controller.voiceGuidance.speak(
                    GuidanceVoiceStrings.testPrompt(prefs.appLanguage, state.displayUnits),
                )
            },
            onOpenSettings = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); showNavMenu = false; onOpenSettings() },
            onOpenCockpit = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); showNavMenu = false; onOpenCockpit() },
            onBrowseMap = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); showNavMenu = false; onBrowseMap() },
            onParkBikeHere = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                controller.parkBikeHere(speak = true)
                handoffBannerMsg = "Parked Bike pin saved"
                showNavMenu = false
            },
            onEndNavigation = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); showNavMenu = false; onEndNavigation() },
        )
    }
}

private fun ensureLiveNavLayers(
    style: Style,
    isDarkTheme: Boolean = true,
    routeLineHex: String = "#1EA7FF",
    routeCasingHex: String = "#061E3A",
) {
    style.addImage(IMG_COMPASS_CONE, getCachedCompassConeBitmap(isDarkTheme))
    val empty = MapGeoJson.EMPTY_FEATURE_COLLECTION
    if (style.getSource("live-route") == null) {
        style.addSource(GeoJsonSource("live-route", empty))
        style.addLayer(
            LineLayer("live-route-casing", "live-route").withProperties(
                PropertyFactory.lineColor(routeCasingHex),
                PropertyFactory.lineWidth(14f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addLayer(
            LineLayer("live-route-line", "live-route").withProperties(
                PropertyFactory.lineColor(routeLineHex),
                PropertyFactory.lineWidth(8f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addLayer(
            LineLayer("live-route-walk", "live-route").withProperties(
                PropertyFactory.lineColor(routeLineHex),
                PropertyFactory.lineWidth(7.2f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineDasharray(arrayOf(0.18f, 1.9f)),
                PropertyFactory.visibility(Property.NONE),
            ),
        )
    }
    if (style.getSource("live-rider") == null) {
        style.addSource(GeoJsonSource("live-rider", empty))
        style.addLayer(
            SymbolLayer("live-rider-cone", "live-rider").withProperties(
                PropertyFactory.iconImage(IMG_COMPASS_CONE),
                PropertyFactory.iconSize(1.15f),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.visibility(Property.NONE),
            ),
        )
        style.addLayer(
            CircleLayer("live-rider-halo", "live-rider").withProperties(
                PropertyFactory.circleRadius(22f),
                PropertyFactory.circleColor("#39C5F4"),
                PropertyFactory.circleOpacity(0.25f),
            ),
        )
        style.addLayer(
            CircleLayer("live-rider-ring", "live-rider").withProperties(
                PropertyFactory.circleRadius(11f),
                PropertyFactory.circleColor("#FFFFFF"),
            ),
        )
        style.addLayer(
            CircleLayer("live-rider-core", "live-rider").withProperties(
                PropertyFactory.circleRadius(7.5f),
                PropertyFactory.circleColor("#39C5F4"),
            ),
        )
    }
}

private fun estimateWalkClimbMeters(geometry: List<GeoPoint>): Int {
    var climb = 0.0
    for (i in 1 until geometry.size) {
        val a = geometry[i - 1].elevationM
        val b = geometry[i].elevationM
        if (a != null && b != null && b > a) {
            val d = (b - a).toDouble()
            if (d in 0.5..40.0) climb += d
        }
    }
    return climb.toInt()
}
