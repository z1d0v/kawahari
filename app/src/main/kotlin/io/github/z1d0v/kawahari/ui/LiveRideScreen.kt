package io.github.z1d0v.kawahari.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import io.github.z1d0v.kawahari.core.model.CurveDirection
import io.github.z1d0v.kawahari.core.model.CurveSeverity
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.dash.render.OfflineStyleLoader
import io.github.z1d0v.kawahari.nav.data.RouteOptions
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
import java.text.SimpleDateFormat
import java.util.Date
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
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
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
            Style.Builder().fromUri(
                if (isDark) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/liberty",
            )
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

        val activeGeom = state.nav.activeRoute?.geometry.orEmpty()
        val ptJson = String.format(
            Locale.US,
            """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[%.6f,%.6f]}}]}""",
            riderLoc.lon,
            riderLoc.lat,
        )
        style.getSourceAs<GeoJsonSource>("live-rider")?.setGeoJson(ptJson)
        style.getSourceAs<GeoJsonSource>("live-route")?.setGeoJson(
            buildSingleRouteGeoJson(activeGeom),
        )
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
                map.animateCamera(
                    CameraUpdateFactory.newLatLngBounds(b.build(), 96, 260, 96, 260),
                    450,
                )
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
    val hasBike = state.bike.timestampMs > 0L
    val speedKmh = if (hasBike) state.bike.wheelSpeedKmh else (riderLoc.speedMps * 3.6f).toInt()
    val nowMs = System.currentTimeMillis()
    val etaMs = state.nav.etaEpochMs
    val etaText = etaMs?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)) } ?: "—"
    val remMeters = state.nav.remainingDistanceMeters
    val remDistText = if (remMeters >= 1000) {
        String.format(Locale.US, "%.1f km", remMeters / 1000.0)
    } else {
        "$remMeters m"
    }
    val timeLeftMins = etaMs?.let { ((it - nowMs) / 60_000L).coerceAtLeast(1L) }
    val timeLeftText = timeLeftMins?.let { mins ->
        if (mins >= 60L) "${mins / 60L}h ${String.format(Locale.US, "%02d", mins % 60L)}m" else "$mins min"
    }
    val walkClimbM = remember(activeRoute?.id) {
        if (isWalking && activeRoute != null) estimateClimbMeters(activeRoute.geometry) else 0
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
            if (maneuver != null) {
                val imminent = if (isWalking) maneuver.distanceMeters <= 18 else maneuver.isImminent
                val bannerTextColor = if (imminent) Color.White else KawahariPalette.TextPrimary
                val bannerSubColor = if (imminent) Color(0xFFE4F6E8) else KawahariPalette.TextSecondary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (imminent) KawahariPalette.KawasakiDeep else KawahariPalette.GlassSurface)
                        .border(
                            1.5.dp,
                            if (imminent) KawahariPalette.KawasakiBright else KawahariPalette.KawasakiGreen,
                            RoundedCornerShape(18.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = maneuverIcon(maneuver.type),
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
                                text = formatNavDist(maneuver.distanceMeters),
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
                                        .clip(CircleShape)
                                        .background(if (imminent) Color(0x33FFFFFF) else KawahariPalette.KawasakiTint)
                                        .border(1.dp, if (imminent) Color(0x66FFFFFF) else KawahariPalette.KawasakiGreen, CircleShape)
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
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
                            text = maneuver.streetName.ifBlank { state.nav.activeRoute?.title ?: "Continue" },
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = bannerSubColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        maneuver.thenDistanceMeters?.let { thenM ->
                            Text(
                                text = "↳ then ${formatNavDist(thenM)}",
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
                        text = state.nav.activeRoute?.title ?: "FREE DRIVE",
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

            // Secondary Alert Row: Live H2 SX Mirror Pill + Speed Camera & Hairpin Pace-Note
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.linkStatus == LinkStatus.CONNECTED) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(KawahariPalette.KawasakiTint)
                            .border(1.2.dp, KawahariPalette.KawasakiBright, RoundedCornerShape(14.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenCockpit()
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(KawahariPalette.KawasakiBright),
                        )
                        Text(
                            text = "H2 SX LIVE",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                            color = KawahariPalette.KawasakiBright,
                        )
                    }
                }
                if (alert != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(KawahariPalette.GlassSurface)
                            .border(2.dp, KawahariPalette.AmberAlert, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = KawahariPalette.AmberAlert, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = buildString {
                                append("CAM ${formatNavDist(alert.distanceMeters)}")
                                alert.enforcedLimitKmh?.let { append(" • $it") }
                            },
                            style = TextStyle(
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                fontFeatureSettings = "tnum",
                                color = KawahariPalette.TextPrimary,
                            ),
                        )
                    }
                }
                if (curve != null) {
                    val isHairpin = curve.severity == CurveSeverity.HAIRPIN
                    val accent = if (isHairpin) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright
                    val dir = if (curve.direction == CurveDirection.RIGHT) "R" else "L"
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(KawahariPalette.GlassSurface)
                            .border(2.dp, accent, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${if (isHairpin) "HAIRPIN" else "SHARP"} $dir • ${formatNavDist(curve.distanceMeters)}",
                            style = TextStyle(
                                fontFamily = KawahariFonts.Display,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                fontFeatureSettings = "tnum",
                                color = accent,
                            ),
                        )
                    }
                }
            }
        }

        // Bottom Deck Column: Hold-to-Exit Hint Pill + Glove-Safe Speed/ETA & Action Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(visible = handoffBannerMsg != null, enter = fadeIn(), exit = fadeOut()) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.dp, KawahariPalette.KawasakiBright, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = handoffBannerMsg.orEmpty(),
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
            }

            // Seamless "Park Bike & Walk Final Stretch" chip when stopped 40..950 m from a Ride destination
            if (showLastMileWalkHandoff) {
                val targetDest = destPt!!
                val targetRoute = activeRoute!!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(KawahariPalette.KawasakiTint)
                        .border(1.2.dp, KawahariPalette.KawasakiBright, RoundedCornerShape(16.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            controller.parkBikeHere(subtitle = "Parked near ${targetRoute.title}", speak = false)
                            handoffBannerMsg = "Bike parked · switching to walking guidance…"
                            scope.launch {
                                runCatching {
                                    val bm = container.offlineRouter.computeRoute(
                                        origin = riderLoc,
                                        destination = targetDest,
                                        options = RouteOptions(
                                            profile = RouteProfile.WALK_DIRECT,
                                            avoidStairs = prefs.avoidStairs,
                                        ),
                                    )
                                    controller.applyPlannedRoute(bm.route.copy(title = targetRoute.title), persist = true)
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.DirectionsWalk, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Park bike & walk final ${distToDestM.toInt()} m ›",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = KawahariPalette.KawasakiBright,
                        )
                    }
                    Icon(Icons.Rounded.LocalParking, contentDescription = null, tint = KawahariPalette.KawasakiBright, modifier = Modifier.size(16.dp))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isWalking) {
                    // Calm Pedestrian HUD: Hero Walk Time Left + Arrival ETA + Distance & Climb (no useless KM/H)
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column {
                            Text(
                                text = timeLeftText ?: "—",
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Numeric,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 34.sp,
                                    fontFeatureSettings = "tnum",
                                    color = KawahariPalette.KawasakiBright,
                                ),
                                maxLines = 1,
                            )
                            Text(
                                text = "WALK LEFT",
                                fontFamily = KawahariFonts.Display,
                                fontSize = 9.sp,
                                letterSpacing = 0.8.sp,
                                color = KawahariPalette.TextSecondary,
                            )
                        }
                        if (remMeters > 0) {
                            Column(modifier = Modifier.padding(bottom = 2.dp)) {
                                Text(
                                    text = etaText,
                                    style = TextStyle(
                                        fontFamily = KawahariFonts.Numeric,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        fontFeatureSettings = "tnum",
                                        color = KawahariPalette.TextPrimary,
                                    ),
                                    maxLines = 1,
                                )
                                val climbTxt = if (walkClimbM >= 8) " · +${walkClimbM}m" else ""
                                Text(
                                    text = "$remDistText$climbTxt",
                                    style = TextStyle(
                                        fontFamily = KawahariFonts.Mono,
                                        fontSize = 11.sp,
                                        fontFeatureSettings = "tnum",
                                        color = KawahariPalette.TextSecondary,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = speedKmh.toString(),
                                style = TextStyle(
                                    fontFamily = KawahariFonts.Numeric,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 40.sp,
                                    fontFeatureSettings = "tnum",
                                    color = KawahariPalette.TextPrimary,
                                ),
                            )
                            Text(
                                text = "KM/H",
                                fontFamily = KawahariFonts.Display,
                                fontSize = 9.sp,
                                color = KawahariPalette.TextSecondary,
                            )
                        }
                        if (remMeters > 0) {
                            Column(modifier = Modifier.padding(bottom = 2.dp)) {
                                Text(
                                    text = etaText,
                                    style = TextStyle(
                                        fontFamily = KawahariFonts.Numeric,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp,
                                        fontFeatureSettings = "tnum",
                                        color = KawahariPalette.KawasakiBright,
                                    ),
                                    maxLines = 1,
                                )
                                Text(
                                    text = listOfNotNull(timeLeftText, remDistText).joinToString(" · "),
                                    style = TextStyle(
                                        fontFamily = KawahariFonts.Mono,
                                        fontSize = 11.sp,
                                        fontFeatureSettings = "tnum",
                                        color = KawahariPalette.TextSecondary,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!followingRider || overviewMode) {
                        LiveRideActionCircle(
                            icon = Icons.Rounded.MyLocation,
                            tint = KawahariPalette.RouteCyan,
                            highlighted = true,
                            desc = "Recenter",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                overviewMode = false
                                followingRider = true
                            },
                        )
                    } else if (hasActiveRoute) {
                        LiveRideActionCircle(
                            icon = Icons.Rounded.Map,
                            tint = KawahariPalette.TextPrimary,
                            desc = "Route overview",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                followingRider = false
                                overviewMode = true
                            },
                        )
                    }
                    if (isWalking) {
                        LiveRideActionCircle(
                            icon = Icons.Rounded.Explore,
                            tint = if (compassFollow) KawahariPalette.RouteCyan else KawahariPalette.TextSecondary,
                            highlighted = compassFollow,
                            desc = if (compassFollow) "Compass-up active (tap for North-up)" else "North-up (tap for Compass-up)",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                compassFollow = !compassFollow
                                followingRider = true
                                overviewMode = false
                            },
                        )
                    } else if (hasActiveRoute) {
                        LiveRideActionCircle(
                            icon = Icons.AutoMirrored.Rounded.AltRoute,
                            tint = KawahariPalette.TextPrimary,
                            desc = "Detour 2 km",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.triggerDetour2Km()
                            },
                        )
                    }
                    LiveRideActionCircle(
                        icon = if (state.voiceMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        tint = if (state.voiceMuted) KawahariPalette.AmberAlert else KawahariPalette.KawasakiBright,
                        desc = "Mute voice",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller.toggleVoiceMuted()
                        },
                    )
                    LiveRideActionCircle(
                        icon = Icons.Rounded.MoreVert,
                        tint = if (showNavMenu) KawahariPalette.KawasakiBright else KawahariPalette.TextPrimary,
                        highlighted = showNavMenu,
                        desc = "Navigation menu, settings & bike link",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showNavMenu = !showNavMenu
                        },
                    )
                }
            }
        }

        // Slide-up Navigation Quick Sheet (Settings, Audio, H2 SX Cockpit, Browse Map, End Navigation)
        AnimatedVisibility(
            visible = showNavMenu,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { showNavMenu = false },
            )
        }

        AnimatedVisibility(
            visible = showNavMenu,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val bikeBadgeLabel = when (state.linkStatus) {
                LinkStatus.CONNECTED -> "H2 SX LIVE"
                LinkStatus.LISTENING_BT, LinkStatus.JOINING_WIFI_DIRECT, LinkStatus.CONNECTING_TCP -> "HANDSHAKING"
                LinkStatus.DISCONNECTED -> "STANDBY"
            }
            val bikeBadgeColor = when (state.linkStatus) {
                LinkStatus.CONNECTED -> KawahariPalette.KawasakiBright
                LinkStatus.LISTENING_BT, LinkStatus.JOINING_WIFI_DIRECT, LinkStatus.CONNECTING_TCP -> KawahariPalette.AmberAlert
                LinkStatus.DISCONNECTED -> KawahariPalette.TextMuted
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(KawahariPalette.CarbonSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(if (isWalking) "Walking Navigation" else "Live Navigation")
                        Text(
                            text = activeRoute?.title ?: "Free Drive",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = KawahariPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { showNavMenu = false }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close menu", tint = KawahariPalette.TextSecondary)
                    }
                }

                // Inline Audio Output switcher (Auto / Helmet BT / Speaker / Muted)
                AudioOutputQuickCard(
                    status = audioStatus,
                    onSelectMode = { mode -> controller.setAudioOutputMode(mode) },
                    onTestVoice = { controller.voiceGuidance.speak("In 200 meters, turn right.") },
                )

                // Structured navigation actions (all keep guidance running live except End Navigation)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KawahariPalette.VoidBlack.copy(alpha = 0.55f))
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp)),
                ) {
                    LiveNavMenuRow(
                        icon = Icons.Rounded.Settings,
                        tint = KawahariPalette.TextPrimary,
                        title = "Settings & Offline Maps",
                        subtitle = "Theme, audio, regions — returns here on Back",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showNavMenu = false
                            onOpenSettings()
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                    LiveNavMenuRow(
                        icon = Icons.Rounded.Speed,
                        tint = bikeBadgeColor,
                        title = "H2 SX Cockpit & Bike Link",
                        subtitle = if (state.linkStatus == LinkStatus.CONNECTED) {
                            "Streaming this route to 864×320 TFT"
                        } else {
                            "Connect bike or view 864×320 dash mirror"
                        },
                        badgeText = bikeBadgeLabel,
                        badgeColor = bikeBadgeColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showNavMenu = false
                            onOpenCockpit()
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                    LiveNavMenuRow(
                        icon = Icons.Rounded.Search,
                        tint = KawahariPalette.RouteCyan,
                        title = "Browse Map & Search",
                        subtitle = "Minimize live view — voice & route stay active",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showNavMenu = false
                            onBrowseMap()
                        },
                    )
                    if (!isWalking) {
                        HorizontalDivider(thickness = 1.dp, color = KawahariPalette.HairlineBorder)
                        LiveNavMenuRow(
                            icon = Icons.Rounded.LocalParking,
                            tint = KawahariPalette.KawasakiBright,
                            title = "Drop Parked Bike Pin Here",
                            subtitle = "Save spot for 1-tap walking return later",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.parkBikeHere(speak = true)
                                handoffBannerMsg = "Parked Bike pin saved"
                                showNavMenu = false
                            },
                        )
                    }
                }

                // Clearly separated End / Exit action so minimizing vs stopping is never ambiguous
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(KawahariPalette.Redline.copy(alpha = 0.16f))
                        .border(1.dp, KawahariPalette.Redline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showNavMenu = false
                            onEndNavigation()
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = KawahariPalette.Redline, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (hasActiveRoute) "END NAVIGATION" else "EXIT LIVE VIEW",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.0.sp,
                        color = KawahariPalette.Redline,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveNavMenuRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color = KawahariPalette.KawasakiBright,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = KawahariPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = KawahariPalette.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.14f))
                    .border(1.dp, badgeColor.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = badgeText,
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    letterSpacing = 0.7.sp,
                    color = badgeColor,
                )
            }
        }
    }
}

@Composable
private fun LiveRideActionCircle(
    icon: ImageVector,
    tint: Color,
    desc: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (highlighted) KawahariPalette.KawasakiTint else KawahariPalette.ElevatedSlate)
            .border(
                1.dp,
                if (highlighted) tint.copy(alpha = 0.7f) else KawahariPalette.HairlineBorder,
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(22.dp))
    }
}

private fun maneuverIcon(type: ManeuverType): ImageVector = when (type) {
    ManeuverType.LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.UTURN -> Icons.Rounded.UTurnLeft
    ManeuverType.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
    ManeuverType.ARRIVE -> Icons.Rounded.Flag
    ManeuverType.STRAIGHT -> Icons.Rounded.Straight
}

private fun formatNavDist(meters: Int): String =
    if (meters >= 1000) String.format(Locale.US, "%.1f km", meters / 1000f) else "$meters m"

private fun ensureLiveNavLayers(
    style: Style,
    isDarkTheme: Boolean = true,
    routeLineHex: String = "#1EA7FF",
    routeCasingHex: String = "#061E3A",
) {
    style.addImage(IMG_COMPASS_CONE, getCachedCompassConeBitmap(isDarkTheme))
    val empty = """{"type":"FeatureCollection","features":[]}"""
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

private fun buildSingleRouteGeoJson(geom: List<GeoPoint>): String {
    if (geom.size < 2) return """{"type":"FeatureCollection","features":[]}"""
    val step = (geom.size / 400).coerceAtLeast(1)
    val coords = buildString {
        append('[')
        var first = true
        var i = 0
        while (i < geom.size) {
            if (!first) append(',')
            first = false
            append(String.format(Locale.US, "[%.5f,%.5f]", geom[i].lon, geom[i].lat))
            i += step
        }
        if ((geom.size - 1) % step != 0) {
            val last = geom.last()
            append(String.format(Locale.US, ",[%.5f,%.5f]", last.lon, last.lat))
        }
        append(']')
    }
    return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":$coords}}]}"""
}
