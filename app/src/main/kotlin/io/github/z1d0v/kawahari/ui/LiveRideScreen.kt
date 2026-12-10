package io.github.z1d0v.kawahari.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.z1d0v.kawahari.AppContainer
import io.github.z1d0v.kawahari.core.model.CurveDirection
import io.github.z1d0v.kawahari.core.model.CurveSeverity
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.dash.render.OfflineStyleLoader
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen heading-up standalone phone motorcycle navigation mode (for bar-mount or second bike).
 * Reuses the exact live GuidanceEngine state: turn banner, speed cameras, hairpin pace-notes,
 * real speed/ETA, voice mute, and 1-tap detour.
 */
@Composable
fun LiveRideScreen(
    container: AppContainer,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val controller = container.rideController
    val state by controller.state.collectAsState()
    val prefs by controller.prefs.collectAsState()
    val placesMem by container.placesStore.memory.collectAsState()
    val liveGps by controller.gnssLocation.location.collectAsState()

    val pmTiles = remember { container.mapPackManager.firstAvailablePmTiles() }
    val isDark = KawahariPalette.isDark
    val riderLoc = liveGps ?: state.nav.snappedLocation ?: state.nav.currentLocation ?: GeoPoint(38.7223, -9.1393)

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var followingRider by remember { mutableStateOf(true) }

    LaunchedEffect(prefs.routeLineColor, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        style.getLayerAs<LineLayer>("live-route-line")?.setProperties(PropertyFactory.lineColor(prefs.routeLineColor.lineHex))
        style.getLayerAs<LineLayer>("live-route-casing")?.setProperties(PropertyFactory.lineColor(prefs.routeLineColor.casingHex))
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
            ensureLiveNavLayers(style)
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

    // Update live route line & heading-up rider camera at 1 Hz
    LaunchedEffect(riderLoc.lat, riderLoc.lon, riderLoc.bearingDeg, state.nav.activeRoute?.id, followingRider, styleReady) {
        val map = mapRef ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        val ptJson = String.format(
            Locale.US,
            """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[%.6f,%.6f]}}]}""",
            riderLoc.lon,
            riderLoc.lat,
        )
        style.getSourceAs<GeoJsonSource>("live-rider")?.setGeoJson(ptJson)
        style.getSourceAs<GeoJsonSource>("live-route")?.setGeoJson(
            buildSingleRouteGeoJson(state.nav.activeRoute?.geometry.orEmpty()),
        )

        if (followingRider) {
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(riderLoc.lat, riderLoc.lon))
                        .zoom(16.0)
                        .tilt(45.0)
                        .bearing(riderLoc.bearingDeg.toDouble())
                        .build(),
                ),
                450,
            )
        }
    }

    val maneuver = state.nav.currentManeuver
    val alert = state.nav.activeAlert?.takeIf { !it.dismissed }
    val curve = state.nav.upcomingCurve
    val hasBike = state.bike.timestampMs > 0L
    val speedKmh = if (hasBike) state.bike.wheelSpeedKmh else (riderLoc.speedMps * 3.6f).toInt()
    val etaText = state.nav.etaEpochMs?.let { SimpleDateFormat("HH:mm", Locale.US).format(Date(it)) } ?: "—"
    val remKm = (state.nav.remainingDistanceMeters + 500) / 1000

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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (maneuver.isImminent) KawahariPalette.KawasakiDeep else Color(0xEC070C11))
                        .border(
                            1.5.dp,
                            if (maneuver.isImminent) KawahariPalette.KawasakiBright else KawahariPalette.KawasakiGreen,
                            RoundedCornerShape(18.dp),
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = maneuverIcon(maneuver.type),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatNavDist(maneuver.distanceMeters),
                            fontFamily = KawahariFonts.Numeric,
                            fontWeight = FontWeight.Bold,
                            fontSize = 38.sp,
                            color = Color.White,
                        )
                        Text(
                            text = maneuver.streetName.ifBlank { state.nav.activeRoute?.title ?: "Continue" },
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = Color(0xFFDCE7F0),
                            maxLines = 1,
                        )
                        maneuver.thenDistanceMeters?.let { thenM ->
                            Text(
                                text = "↳ then ${formatNavDist(thenM)}",
                                fontFamily = KawahariFonts.Mono,
                                fontSize = 12.sp,
                                color = KawahariPalette.KawasakiBright,
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xE8070C11))
                        .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.nav.activeRoute?.title ?: "FREE RIDE",
                        fontFamily = KawahariFonts.Display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White,
                    )
                    Text(
                        text = "KAWAHARI 川針",
                        fontFamily = KawahariFonts.Display,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = KawahariPalette.KawasakiBright,
                    )
                }
            }

            // Secondary Alert Row: Speed Camera & Hairpin Pace-Note
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (alert != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xEE070A0D))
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
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Color.White,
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
                            .background(Color(0xEE070A0D))
                            .border(2.dp, accent, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${if (isHairpin) "HAIRPIN" else "SHARP"} $dir • ${formatNavDist(curve.distanceMeters)}",
                            fontFamily = KawahariFonts.Display,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = accent,
                        )
                    }
                }
            }
        }

        // Bottom Live Speed, ETA & Glove-Friendly Controls Deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF0070C11))
                .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = speedKmh.toString(),
                        fontFamily = KawahariFonts.Numeric,
                        fontWeight = FontWeight.Bold,
                        fontSize = 42.sp,
                        color = Color.White,
                    )
                    Text("KM/H", fontFamily = KawahariFonts.Display, fontSize = 9.sp, color = Color(0xFF93A5B7))
                }
                if (state.nav.remainingDistanceMeters > 0) {
                    Column {
                        Text(
                            text = etaText,
                            fontFamily = KawahariFonts.Numeric,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            color = KawahariPalette.KawasakiBright,
                        )
                        Text(
                            text = "$remKm km left",
                            fontFamily = KawahariFonts.Mono,
                            fontSize = 11.sp,
                            color = Color(0xFF93A5B7),
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!followingRider) {
                    LiveRideActionCircle(
                        icon = Icons.Rounded.MyLocation,
                        tint = KawahariPalette.RouteCyan,
                        desc = "Recenter",
                        onClick = { followingRider = true },
                    )
                }
                LiveRideActionCircle(
                    icon = Icons.AutoMirrored.Rounded.AltRoute,
                    tint = Color.White,
                    desc = "Detour 2 km",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.dispatchAction(DashAction.UP)
                        controller.dispatchAction(DashAction.OK)
                    },
                )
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
                    icon = Icons.Rounded.Close,
                    tint = KawahariPalette.Redline,
                    desc = "Exit live ride",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onExit()
                    },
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
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0xFF131D27))
            .border(1.dp, Color(0xFF283949), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(20.dp))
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

private fun ensureLiveNavLayers(style: Style) {
    val empty = """{"type":"FeatureCollection","features":[]}"""
    if (style.getSource("live-route") == null) {
        style.addSource(GeoJsonSource("live-route", empty))
        style.addLayer(
            LineLayer("live-route-casing", "live-route").withProperties(
                PropertyFactory.lineColor("#061E3A"),
                PropertyFactory.lineWidth(14f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addLayer(
            LineLayer("live-route-line", "live-route").withProperties(
                PropertyFactory.lineColor("#1EA7FF"),
                PropertyFactory.lineWidth(8f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getSource("live-rider") == null) {
        style.addSource(GeoJsonSource("live-rider", empty))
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
