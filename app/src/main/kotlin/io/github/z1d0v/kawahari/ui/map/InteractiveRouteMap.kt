package io.github.z1d0v.kawahari.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.dash.render.MapGeoJson
import io.github.z1d0v.kawahari.dash.render.OfflineStyleLoader
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import io.github.z1d0v.kawahari.service.PlacesMemory
import io.github.z1d0v.kawahari.ui.theme.KawahariPalette
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.util.Locale

/**
 * Full-bleed interactive MapLibre planning map (CoMaps / Waze ergonomics):
 * - Live cyan/white "You Are Here" GPS location pointer updated at 1 Hz.
 * - Floating thumb-reachable Zoom (+ / -), Fit Route, and Recenter-on-Me controls.
 * - Auto-fits a newly computed route ONCE without ever fighting manual pinch-zoom or panning.
 * - Prefers 100% offline local PMTiles when installed; falls back cleanly to dark OSM vector tiles.
 */
@Composable
fun InteractiveRouteMap(
    pmTilesFile: File?,
    userLocation: GeoPoint?,
    compassAzimuthDeg: Float? = null,
    fallbackCenter: GeoPoint,
    routes: List<RouteBenchmark>,
    selectedIndex: Int,
    viaPoints: List<GeoPoint> = emptyList(),
    destinationPin: GeoPoint? = null,
    previewPin: GeoPoint? = null,
    placesMemory: PlacesMemory = PlacesMemory(),
    isDarkTheme: Boolean = true,
    showBusinesses: Boolean = true,
    routeLineHex: String = "#1EA7FF",
    routeCasingHex: String = "#061E3A",
    controlsBottomPadding: Dp = 200.dp,
    onMapTap: (MapPickedLocation) -> Unit,
    onMapLongPress: (MapPickedLocation) -> Unit = onMapTap,
    onFavoriteTap: ((TappedFavorite) -> Unit)? = null,
    onFavoriteLongPress: ((TappedFavorite) -> Unit)? = null,
    onRequestLocationPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val latestOnMapTap by rememberUpdatedState(onMapTap)
    val latestOnMapLongPress by rememberUpdatedState(onMapLongPress)
    val latestOnFavoriteTap by rememberUpdatedState(onFavoriteTap)
    val latestOnFavoriteLongPress by rememberUpdatedState(onFavoriteLongPress)
    val latestPlacesMemory by rememberUpdatedState(placesMemory)
    val offlineFile = pmTilesFile?.takeIf { it.isFile && it.length() > 0L }
    val initialCenter = userLocation ?: fallbackCenter

    remember(context) { MapLibre.getInstance(context) }

    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var isCenteredOnMe by remember { mutableStateOf(userLocation != null) }
    var hasAutoCenteredOnce by remember { mutableStateOf(userLocation != null) }
    var lastFittedRouteKey by remember { mutableStateOf<String?>(null) }
    var lastFramedPinKey by remember { mutableStateOf<String?>(null) }
    var mapBearing by remember { mutableFloatStateOf(0f) }

    fun fitSelectedRoute(map: MapLibreMap, routePts: List<GeoPoint>) {
        if (routePts.size < 2) return
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (p in routePts) {
            if (p.lat < minLat) minLat = p.lat
            if (p.lat > maxLat) maxLat = p.lat
            if (p.lon < minLon) minLon = p.lon
            if (p.lon > maxLon) maxLon = p.lon
        }
        if (maxLat > minLat && maxLon > minLon) {
            val bounds = LatLngBounds.Builder()
                .include(LatLng(minLat, minLon))
                .include(LatLng(maxLat, maxLon))
                .build()
            map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 90, 220, 90, 420), 420)
            isCenteredOnMe = false
        }
    }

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
                map.uiSettings.isRotateGesturesEnabled = true
                map.uiSettings.isTiltGesturesEnabled = false
                map.uiSettings.isZoomGesturesEnabled = true
                map.uiSettings.isScrollGesturesEnabled = true
                map.uiSettings.isDoubleTapGesturesEnabled = true
                map.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(initialCenter.lat, initialCenter.lon))
                            .zoom(if (userLocation != null) 13.0 else 9.5)
                            .build(),
                    ),
                )
                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        isCenteredOnMe = false
                    }
                }
                map.addOnCameraMoveListener {
                    val raw = map.cameraPosition.bearing.toFloat()
                    val normalized = if (kotlin.math.abs(raw) < 0.5f || kotlin.math.abs(raw - 360f) < 0.5f) 0f else raw
                    if (kotlin.math.abs(normalized - mapBearing) >= 1.0f || (normalized == 0f && mapBearing != 0f)) {
                        mapBearing = normalized
                    }
                }
                map.addOnMapClickListener { latLng ->
                    val density = context.resources.displayMetrics.density
                    val favTap = latestOnFavoriteTap
                    if (favTap != null) {
                        val hitFav = findTappedFavorite(map, latLng, density, latestPlacesMemory)
                        if (hitFav != null) {
                            favTap(hitFav)
                            return@addOnMapClickListener true
                        }
                    }
                    val picked = inspectRenderedFeatureAt(map, latLng, density)
                    latestOnMapTap(picked)
                    true
                }
                map.addOnMapLongClickListener { latLng ->
                    val density = context.resources.displayMetrics.density
                    val favLong = latestOnFavoriteLongPress
                    if (favLong != null) {
                        val hitFav = findTappedFavorite(map, latLng, density, latestPlacesMemory)
                        if (hitFav != null) {
                            favLong(hitFav)
                            return@addOnMapLongClickListener true
                        }
                    }
                    val picked = inspectRenderedFeatureAt(map, latLng, density)
                    latestOnMapLongPress(picked)
                    true
                }
            }
        }
    }

    // Load or reload style whenever mapRef, offline PMTiles, or Light/Dark phone theme changes
    LaunchedEffect(mapRef, offlineFile?.absolutePath, isDarkTheme) {
        val map = mapRef ?: return@LaunchedEffect
        styleReady = false
        val builder = if (offlineFile != null) {
            val offlineJson = OfflineStyleLoader.buildStyleJson(
                context = context,
                theme = if (isDarkTheme) ResolvedTheme.NIGHT else ResolvedTheme.DAY,
                pmTilesFile = offlineFile,
            )
            Style.Builder().fromJson(offlineJson)
        } else {
            Style.Builder().fromUri(MapGeoJson.onlineStyleUrl(isDark = isDarkTheme))
        }
        map.setStyle(builder) { style ->
            enhanceBuildingVisibility(style, isDarkTheme)
            ensureOverlayLayers(style, isDarkTheme, routeLineHex, routeCasingHex)
            ensureFavoriteMapLayers(style, isDarkTheme, showLabels = true, iconScale = 0.85f)
            updateFavoritesMapSource(style, latestPlacesMemory)
            applyBusinessPoiVisibility(style, showBusinesses)
            styleReady = true
        }
    }

    // Keep Home, Work & Starred Favorites live on the map whenever the user stars or edits them
    LaunchedEffect(placesMemory, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        updateFavoritesMapSource(style, placesMemory)
    }

    // Update active route line color live when user switches Nav Blue <-> Kawasaki Green in Settings
    LaunchedEffect(routeLineHex, routeCasingHex, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        style.getLayerAs<LineLayer>("layer-sel-route")?.setProperties(PropertyFactory.lineColor(routeLineHex))
        style.getLayerAs<LineLayer>("layer-sel-route-walk")?.setProperties(PropertyFactory.lineColor(routeLineHex))
        style.getLayerAs<LineLayer>("layer-sel-route-casing")?.setProperties(PropertyFactory.lineColor(routeCasingHex))
    }

    // Rotate 60 FPS hardware-compass viewing cone smoothly while standing/walking
    LaunchedEffect(compassAzimuthDeg, userLocation?.speedMps, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val coneLayer = style.getLayerAs<SymbolLayer>("layer-user-compass-cone") ?: return@LaunchedEffect
        val showCone = userLocation != null && compassAzimuthDeg != null && userLocation.speedMps < 3.5f
        coneLayer.setProperties(
            PropertyFactory.visibility(if (showCone) Property.VISIBLE else Property.NONE),
            PropertyFactory.iconRotate(compassAzimuthDeg ?: 0f),
        )
    }

    // Toggle business/POI map layers live without reloading style
    LaunchedEffect(showBusinesses, styleReady) {
        val style = mapRef?.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        applyBusinessPoiVisibility(style, showBusinesses)
    }

    // Update live "You Are Here" GPS puck at 1 Hz + auto-center ONCE when first real GPS fix arrives
    LaunchedEffect(userLocation?.lat, userLocation?.lon, styleReady) {
        val map = mapRef ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        style.getSourceAs<GeoJsonSource>(SRC_USER_LOC)?.setGeoJson(MapGeoJson.buildPointFeatureCollection(userLocation))

        if (userLocation != null && !hasAutoCenteredOnce && routes.isEmpty()) {
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(userLocation.lat, userLocation.lon))
                        .zoom(13.8)
                        .build(),
                ),
                480,
            )
            hasAutoCenteredOnce = true
            isCenteredOnMe = true
        }
    }

    // Update destination, preview & via-point pins; immediately frame origin -> destination while route computes
    LaunchedEffect(destinationPin, previewPin, viaPoints, styleReady) {
        val map = mapRef ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(SRC_DEST_PIN)?.setGeoJson(
            MapGeoJson.buildPointFeatureCollection(destinationPin ?: previewPin),
        )
        style.getSourceAs<GeoJsonSource>(SRC_VIA_PINS)?.setGeoJson(
            MapGeoJson.buildPointsFeatureCollection(viaPoints),
        )

        val pinKey = destinationPin?.let { String.format(Locale.US, "%.4f,%.4f", it.lat, it.lon) }
        if (destinationPin != null && pinKey != lastFramedPinKey && routes.isEmpty()) {
            lastFramedPinKey = pinKey
            val anchor = userLocation ?: fallbackCenter
            val pts = listOf(anchor) + viaPoints + destinationPin
            if (anchor.distanceMetersTo(destinationPin) > 250.0) {
                fitSelectedRoute(map, pts)
            } else {
                map.animateCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(LatLng(destinationPin.lat, destinationPin.lon))
                            .zoom(14.5)
                            .build(),
                    ),
                    360,
                )
            }
        } else if (destinationPin == null) {
            lastFramedPinKey = null
        }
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

    // Update route polylines immediately; only auto-fit bounds ONCE per newly computed route batch so manual zoom is preserved!
    LaunchedEffect(routes, selectedIndex, styleReady) {
        val map = mapRef ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect

        val altGeoJson = MapGeoJson.buildMultiLineFeatureCollection(
            geometries = routes.filterIndexed { i, _ -> i != selectedIndex }.map { it.route.geometry },
            maxVerticesPerLine = 350,
        )
        val selRoute = routes.getOrNull(selectedIndex)
        val selGeoJson = selRoute?.let {
            MapGeoJson.buildLineFeatureCollection(it.route.geometry, maxVertices = 350)
        } ?: MapGeoJson.EMPTY_FEATURE_COLLECTION
        val isWalkRoute = selRoute?.route?.profile?.isWalking == true

        style.getSourceAs<GeoJsonSource>(SRC_ALT_ROUTES)?.setGeoJson(altGeoJson)
        style.getSourceAs<GeoJsonSource>(SRC_SEL_ROUTE)?.setGeoJson(selGeoJson)
        style.getLayerAs<LineLayer>("layer-sel-route")?.setProperties(
            PropertyFactory.visibility(if (isWalkRoute) Property.NONE else Property.VISIBLE),
        )
        style.getLayerAs<LineLayer>("layer-sel-route-casing")?.setProperties(
            PropertyFactory.lineOpacity(if (isWalkRoute) 0.42f else 1.0f),
            PropertyFactory.lineWidth(if (isWalkRoute) 10.5f else 12f),
        )
        style.getLayerAs<LineLayer>("layer-sel-route-walk")?.setProperties(
            PropertyFactory.visibility(if (isWalkRoute) Property.VISIBLE else Property.NONE),
        )

        val destKey = selRoute?.route?.waypoints?.lastOrNull()?.let {
            String.format(Locale.US, "%.4f,%.4f|%d|%b", it.lat, it.lon, viaPoints.size, isWalkRoute)
        } ?: routes.firstOrNull()?.route?.id
        if (destKey != null && destKey != lastFittedRouteKey) {
            lastFittedRouteKey = destKey
            val pts = selRoute?.route?.geometry.orEmpty()
            fitSelectedRoute(map, pts)
        } else if (destKey == null) {
            lastFittedRouteKey = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Right-edge floating CoMaps/Waze Map Controls: Compass (when rotated), Zoom +/-, Fit Route, and Center-on-Me FAB
        val isRotated = kotlin.math.abs(mapBearing) > 2.5f && kotlin.math.abs(mapBearing - 360f) > 2.5f
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = controlsBottomPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Auto-appearing North-Up Compass button (appears only when user rotates the map)
            AnimatedVisibility(visible = isRotated) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KawahariPalette.GlassSurface)
                        .border(1.dp, KawahariPalette.AmberAlert.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            mapRef?.let { m ->
                                m.animateCamera(
                                    CameraUpdateFactory.newCameraPosition(
                                        CameraPosition.Builder(m.cameraPosition)
                                            .bearing(0.0)
                                            .build(),
                                    ),
                                    280,
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Explore,
                        contentDescription = "Reset north up",
                        tint = KawahariPalette.AmberAlert,
                        modifier = Modifier.size(20.dp).rotate(-mapBearing),
                    )
                }
            }
            // Compact machined +/- zoom rocker (glove-friendly!)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(10.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            mapRef?.let { m ->
                                m.animateCamera(CameraUpdateFactory.zoomTo((m.cameraPosition.zoom + 1.2).coerceAtMost(19.0)), 220)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = KawahariPalette.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(width = 42.dp, height = 1.dp)
                        .background(KawahariPalette.HairlineBorder),
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            mapRef?.let { m ->
                                m.animateCamera(CameraUpdateFactory.zoomTo((m.cameraPosition.zoom - 1.2).coerceAtLeast(4.0)), 220)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = KawahariPalette.TextPrimary, modifier = Modifier.size(20.dp))
                }
            }

            // Fit full route button (only shown when a route is plotted)
            val selPts = routes.getOrNull(selectedIndex)?.route?.geometry.orEmpty()
            if (selPts.size >= 2) {
                MapFloatingControlButton(
                    icon = Icons.Rounded.ZoomOutMap,
                    contentDescription = "Fit route",
                    tint = KawahariPalette.KawasakiBright,
                    highlighted = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        mapRef?.let { fitSelectedRoute(it, selPts) }
                    },
                )
            }

            // Recenter on my GPS location FAB
            MapFloatingControlButton(
                icon = when {
                    userLocation == null -> Icons.Rounded.GpsNotFixed
                    isCenteredOnMe -> Icons.Rounded.GpsFixed
                    else -> Icons.Rounded.MyLocation
                },
                contentDescription = "Center on my location",
                tint = when {
                    userLocation == null -> KawahariPalette.AmberAlert
                    isCenteredOnMe -> KawahariPalette.RouteCyan
                    else -> KawahariPalette.TextPrimary
                },
                highlighted = isCenteredOnMe && userLocation != null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (userLocation != null) {
                        mapRef?.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(userLocation.lat, userLocation.lon))
                                    .zoom(14.5)
                                    .build(),
                            ),
                            380,
                        )
                        isCenteredOnMe = true
                    } else {
                        onRequestLocationPermission()
                    }
                },
            )
        }
    }
}

@Composable
private fun MapFloatingControlButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(KawahariPalette.GlassSurface)
            .border(
                1.dp,
                if (highlighted) KawahariPalette.RouteCyan.copy(alpha = 0.8f) else KawahariPalette.HairlineBorder,
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(20.dp))
    }
}
