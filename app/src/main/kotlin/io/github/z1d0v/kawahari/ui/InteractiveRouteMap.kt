package io.github.z1d0v.kawahari.ui

import android.graphics.RectF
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.dash.render.OfflineStyleLoader
import io.github.z1d0v.kawahari.nav.data.RouteBenchmark
import io.github.z1d0v.kawahari.service.PlacesMemory
import io.github.z1d0v.kawahari.service.SavedPlace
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
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import java.io.File
import java.util.Locale

private const val ONLINE_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
private const val ONLINE_LIGHT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/**
 * Instant 0-ms map hit-test result extracted from the rendered MapLibre vector tiles
 * right under the rider's finger (works 100% offline with PMTiles and online with OpenFreeMap).
 */
data class MapPickedLocation(
    val point: GeoPoint,
    val primaryName: String? = null,
    val streetName: String? = null,
    val houseNumber: String? = null,
    val placeHint: String? = null,
    val kind: String? = null,
    val hitBuilding: Boolean = false,
) {
    fun immediateTitle(): String? = when {
        !primaryName.isNullOrBlank() -> primaryName
        !streetName.isNullOrBlank() && !houseNumber.isNullOrBlank() -> "$streetName $houseNumber"
        !streetName.isNullOrBlank() -> streetName
        !placeHint.isNullOrBlank() -> placeHint
        else -> null
    }

    fun immediateStreetAddress(): String? = when {
        !streetName.isNullOrBlank() && !houseNumber.isNullOrBlank() -> "$streetName $houseNumber"
        !streetName.isNullOrBlank() -> streetName
        else -> null
    }
}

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
    val hasOfflineTiles = offlineFile != null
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
            Style.Builder().fromUri(if (isDarkTheme) ONLINE_DARK_STYLE_URL else ONLINE_LIGHT_STYLE_URL)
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

        style.getSourceAs<GeoJsonSource>(SRC_USER_LOC)?.setGeoJson(buildPointGeoJson(userLocation))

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
        style.getSourceAs<GeoJsonSource>(SRC_DEST_PIN)?.setGeoJson(buildPointGeoJson(destinationPin ?: previewPin))
        style.getSourceAs<GeoJsonSource>(SRC_VIA_PINS)?.setGeoJson(buildPointsCollection(viaPoints))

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

        val altGeoJson = buildRoutesFeatureCollection(routes.filterIndexed { i, _ -> i != selectedIndex })
        val selRoute = routes.getOrNull(selectedIndex)
        val selGeoJson = buildRoutesFeatureCollection(listOfNotNull(selRoute))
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
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(KawahariPalette.GlassSurface)
                        .border(1.2.dp, KawahariPalette.AmberAlert, CircleShape)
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
                        modifier = Modifier.size(22.dp).rotate(-mapBearing),
                    )
                }
            }
            // Compact machined +/- zoom rocker (glove-friendly!)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, RoundedCornerShape(14.dp)),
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

        // Subtle offline indicator only when online fallback is active
        if (!hasOfflineTiles) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = controlsBottomPadding)
                    .clip(CircleShape)
                    .background(KawahariPalette.GlassSurface)
                    .border(1.dp, KawahariPalette.HairlineBorder, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    "ONLINE MAP",
                    fontFamily = KawahariFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    letterSpacing = 0.9.sp,
                    color = KawahariPalette.TextSecondary,
                )
            }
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
            .size(44.dp)
            .clip(CircleShape)
            .background(KawahariPalette.GlassSurface)
            .border(
                1.2.dp,
                if (highlighted) KawahariPalette.RouteCyan else KawahariPalette.HairlineBorder,
                CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(21.dp))
    }
}

private const val SRC_ALT_ROUTES = "kawahari-alt-routes"
private const val SRC_SEL_ROUTE = "kawahari-sel-route"
private const val SRC_USER_LOC = "kawahari-user-loc"
private const val SRC_DEST_PIN = "kawahari-dest-pin"
private const val SRC_VIA_PINS = "kawahari-via-pins"

private fun ensureOverlayLayers(
    style: Style,
    isDarkTheme: Boolean = true,
    routeLineHex: String = "#1EA7FF",
    routeCasingHex: String = "#061E3A",
) {
    style.addImage(IMG_COMPASS_CONE, getCachedCompassConeBitmap(isDarkTheme))
    if (style.getSource(SRC_ALT_ROUTES) == null) {
        style.addSource(GeoJsonSource(SRC_ALT_ROUTES, EMPTY_FC))
        style.addLayer(
            LineLayer("layer-alt-routes", SRC_ALT_ROUTES).withProperties(
                PropertyFactory.lineColor("#6D8FA8"),
                PropertyFactory.lineOpacity(0.55f),
                PropertyFactory.lineWidth(4.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getSource(SRC_SEL_ROUTE) == null) {
        style.addSource(GeoJsonSource(SRC_SEL_ROUTE, EMPTY_FC))
        style.addLayer(
            LineLayer("layer-sel-route-casing", SRC_SEL_ROUTE).withProperties(
                PropertyFactory.lineColor(routeCasingHex),
                PropertyFactory.lineWidth(12f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addLayer(
            LineLayer("layer-sel-route", SRC_SEL_ROUTE).withProperties(
                PropertyFactory.lineColor(routeLineHex),
                PropertyFactory.lineWidth(6.8f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        // Spaced luminous rounded dots/capsules for pedestrian routes (instant visual distinction from Ride)
        style.addLayer(
            LineLayer("layer-sel-route-walk", SRC_SEL_ROUTE).withProperties(
                PropertyFactory.lineColor(routeLineHex),
                PropertyFactory.lineWidth(6.2f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineDasharray(arrayOf(0.18f, 1.9f)),
                PropertyFactory.visibility(Property.NONE),
            ),
        )
    }
    if (style.getSource(SRC_VIA_PINS) == null) {
        style.addSource(GeoJsonSource(SRC_VIA_PINS, EMPTY_FC))
        style.addLayer(
            CircleLayer("layer-via-pins", SRC_VIA_PINS).withProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleColor("#E4902F"),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor("#05080B"),
            ),
        )
    }
    if (style.getSource(SRC_DEST_PIN) == null) {
        style.addSource(GeoJsonSource(SRC_DEST_PIN, EMPTY_FC))
        style.addLayer(
            CircleLayer("layer-dest-pin-glow", SRC_DEST_PIN).withProperties(
                PropertyFactory.circleRadius(14f),
                PropertyFactory.circleColor("#79F247"),
                PropertyFactory.circleOpacity(0.28f),
            ),
        )
        style.addLayer(
            CircleLayer("layer-dest-pin", SRC_DEST_PIN).withProperties(
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleColor("#79F247"),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor("#05080B"),
            ),
        )
    }
    if (style.getSource(SRC_USER_LOC) == null) {
        style.addSource(GeoJsonSource(SRC_USER_LOC, EMPTY_FC))
        style.addLayer(
            SymbolLayer("layer-user-compass-cone", SRC_USER_LOC).withProperties(
                PropertyFactory.iconImage(IMG_COMPASS_CONE),
                PropertyFactory.iconSize(1.05f),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.visibility(Property.NONE),
            ),
        )
        style.addLayer(
            CircleLayer("layer-user-halo", SRC_USER_LOC).withProperties(
                PropertyFactory.circleRadius(20f),
                PropertyFactory.circleColor("#39C5F4"),
                PropertyFactory.circleOpacity(0.22f),
            ),
        )
        style.addLayer(
            CircleLayer("layer-user-ring", SRC_USER_LOC).withProperties(
                PropertyFactory.circleRadius(9.5f),
                PropertyFactory.circleColor("#FFFFFF"),
            ),
        )
        style.addLayer(
            CircleLayer("layer-user-dot", SRC_USER_LOC).withProperties(
                PropertyFactory.circleRadius(6.5f),
                PropertyFactory.circleColor("#39C5F4"),
            ),
        )
    }
}

internal fun enhanceBuildingVisibility(style: Style, isDarkTheme: Boolean) {
    val fillHex = if (isDarkTheme) "#24303E" else "#D8CFC7"
    val outlineHex = if (isDarkTheme) "#3A4D63" else "#B4A89D"
    val existing = style.getLayerAs<FillLayer>("building")
    if (existing != null) {
        existing.setMinZoom(13f)
        existing.setProperties(
            PropertyFactory.visibility(Property.VISIBLE),
            PropertyFactory.fillColor(fillHex),
            PropertyFactory.fillOutlineColor(outlineHex),
            PropertyFactory.fillOpacity(0.92f),
            PropertyFactory.fillAntialias(true),
        )
        return
    }
    // If a custom style lacks a building layer, add one from openmaptiles cleanly below road overlays
    if (style.getSource("openmaptiles") != null) {
        val layer = FillLayer("kawahari-buildings", "openmaptiles").apply {
            sourceLayer = "building"
            minZoom = 13f
            setProperties(
                PropertyFactory.fillColor(fillHex),
                PropertyFactory.fillOutlineColor(outlineHex),
                PropertyFactory.fillOpacity(0.92f),
                PropertyFactory.fillAntialias(true),
            )
        }
        val firstRoadId = style.layers.firstOrNull {
            val id = it.id.lowercase()
            id.contains("road") || id.contains("highway") || id.contains("tunnel") || id.contains("bridge")
        }?.id
        if (firstRoadId != null) {
            style.addLayerBelow(layer, firstRoadId)
        } else {
            style.addLayer(layer)
        }
    }
}

private fun applyBusinessPoiVisibility(style: Style, showBusinesses: Boolean) {
    val vis = if (showBusinesses) Property.VISIBLE else Property.NONE
    for (layer in style.layers) {
        val id = layer.id.lowercase()
        if (id.contains("poi") ||
            id.contains("shop") ||
            id.contains("amenity") ||
            id.contains("business") ||
            id.contains("commercial") ||
            id.contains("label_other")
        ) {
            layer.setProperties(PropertyFactory.visibility(vis))
        }
    }
}

private const val EMPTY_FC = """{"type":"FeatureCollection","features":[]}"""

private fun buildPointGeoJson(pt: GeoPoint?): String {
    if (pt == null) return EMPTY_FC
    return String.format(
        Locale.US,
        """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[%.6f,%.6f]}}]}""",
        pt.lon,
        pt.lat,
    )
}

private fun buildPointsCollection(pts: List<GeoPoint>): String {
    if (pts.isEmpty()) return EMPTY_FC
    val features = pts.joinToString(",") { pt ->
        String.format(
            Locale.US,
            """{"type":"Feature","properties":{},"geometry":{"type":"Point","coordinates":[%.6f,%.6f]}}""",
            pt.lon,
            pt.lat,
        )
    }
    return """{"type":"FeatureCollection","features":[$features]}"""
}

private fun buildRoutesFeatureCollection(list: List<RouteBenchmark>): String {
    if (list.isEmpty()) return EMPTY_FC
    val features = list.mapNotNull { bm ->
        val geom = bm.route.geometry
        if (geom.size < 2) return@mapNotNull null
        val step = (geom.size / 350).coerceAtLeast(1)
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
        """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":$coords}}"""
    }
    return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
}

private val ROAD_CLASSES = setOf(
    "motorway", "trunk", "primary", "secondary", "tertiary", "minor",
    "service", "street", "residential", "pedestrian", "track", "path",
    "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link",
    "bridge", "tunnel", "pier", "raceway",
)

private val PLACE_CLASSES = setOf(
    "neighbourhood", "neighborhood", "suburb", "quarter", "hamlet",
    "village", "town", "city", "island", "park", "state",
)

private fun Feature.firstNonBlankProp(vararg keys: String): String? {
    val props = properties() ?: return null
    for (k in keys) {
        if (!props.has(k)) continue
        val el = props.get(k) ?: continue
        if (!el.isJsonPrimitive) continue
        val v = runCatching { el.asString }.getOrNull()?.trim()
        if (!v.isNullOrBlank()) return v
    }
    return null
}

private fun ringCentroid(ring: List<Point>): GeoPoint? {
    if (ring.isEmpty()) return null
    val n = if (ring.size > 1 && ring.first() == ring.last()) ring.size - 1 else ring.size
    if (n <= 0) return null
    if (n < 3) {
        val avgLat = ring.take(n).map { it.latitude() }.average()
        val avgLon = ring.take(n).map { it.longitude() }.average()
        return GeoPoint(lat = avgLat, lon = avgLon)
    }
    var signedArea2 = 0.0
    var cx = 0.0
    var cy = 0.0
    for (i in 0 until n) {
        val p0 = ring[i]
        val p1 = ring[(i + 1) % n]
        val x0 = p0.longitude()
        val y0 = p0.latitude()
        val x1 = p1.longitude()
        val y1 = p1.latitude()
        val cross = x0 * y1 - x1 * y0
        signedArea2 += cross
        cx += (x0 + x1) * cross
        cy += (y0 + y1) * cross
    }
    if (kotlin.math.abs(signedArea2) < 1e-12) {
        val avgLat = ring.take(n).map { it.latitude() }.average()
        val avgLon = ring.take(n).map { it.longitude() }.average()
        return GeoPoint(lat = avgLat, lon = avgLon)
    }
    val factor = 1.0 / (3.0 * signedArea2)
    return GeoPoint(lat = cy * factor, lon = cx * factor)
}

private fun extractFeatureCenter(feature: Feature, tapPoint: GeoPoint, maxSnapMeters: Double): GeoPoint? {
    val candidate = when (val geom = feature.geometry()) {
        is Point -> GeoPoint(lat = geom.latitude(), lon = geom.longitude())
        is Polygon -> geom.outer()?.coordinates()?.let { ringCentroid(it) }
        is MultiPolygon -> {
            geom.polygons()
                .mapNotNull { poly -> poly.outer()?.coordinates()?.let { ringCentroid(it) } }
                .minByOrNull { tapPoint.distanceMetersTo(it) }
        }
        else -> null
    } ?: return null
    return candidate.takeIf { tapPoint.distanceMetersTo(it) <= maxSnapMeters }
}

private fun inspectRenderedFeatureAt(
    map: MapLibreMap,
    latLng: LatLng,
    density: Float,
): MapPickedLocation {
    val tapPoint = GeoPoint(lat = latLng.latitude, lon = latLng.longitude)
    val screen = runCatching { map.projection.toScreenLocation(latLng) }.getOrNull()
        ?: return MapPickedLocation(point = tapPoint)

    val d = density.coerceAtLeast(1f)
    // Pass 1: Razor-tight hit test directly under the finger for the exact building footprint or POI
    val directR = 6f * d
    val directBox = RectF(screen.x - directR, screen.y - directR, screen.x + directR, screen.y + directR)
    val directFeatures = runCatching { map.queryRenderedFeatures(directBox) }.getOrDefault(emptyList())

    val tightR = 22f * d
    val tightBox = RectF(screen.x - tightR, screen.y - tightR, screen.x + tightR, screen.y + tightR)
    val tightFeatures = runCatching { map.queryRenderedFeatures(tightBox) }.getOrDefault(emptyList())

    var poiName: String? = null
    var poiKind: String? = null
    var poiCenter: GeoPoint? = null
    var buildingCenter: GeoPoint? = null
    var houseCenter: GeoPoint? = null
    var streetName: String? = null
    var houseNumber: String? = null
    var placeHint: String? = null
    var hitBuilding = false

    fun isBuildingFeature(f: Feature, cls: String): Boolean =
        cls == "building" || f.hasProperty("render_height") || f.hasProperty("render_min_height") || f.hasProperty("building")

    fun scanFeatures(features: List<Feature>, allowPoi: Boolean, allowBuildingSnap: Boolean) {
        for (f in features) {
            val props = f.properties() ?: continue
            if (props.size() == 0) continue

            val cls = f.firstNonBlankProp("class", "type")?.lowercase().orEmpty()
            val sub = f.firstNonBlankProp("subclass", "amenity", "shop", "tourism", "leisure", "office")?.lowercase().orEmpty()
            val name = f.firstNonBlankProp("name", "name:en", "name:latin", "name_en")
            val ref = f.firstNonBlankProp("ref")
            val house = f.firstNonBlankProp("housenumber", "addr:housenumber", "house_number")
            val addrStreet = f.firstNonBlankProp("addr:street")

            if (houseNumber == null && !house.isNullOrBlank()) {
                houseNumber = house
                if (houseCenter == null) {
                    houseCenter = extractFeatureCenter(f, tapPoint, maxSnapMeters = 45.0)
                }
            }
            if (streetName == null && !addrStreet.isNullOrBlank()) {
                streetName = addrStreet
            }
            if (isBuildingFeature(f, cls)) {
                hitBuilding = true
                if (allowBuildingSnap && buildingCenter == null) {
                    buildingCenter = extractFeatureCenter(f, tapPoint, maxSnapMeters = 55.0)
                }
                if (allowPoi && poiName == null && !name.isNullOrBlank()) {
                    poiName = name
                    poiKind = "Building"
                    poiCenter = buildingCenter ?: extractFeatureCenter(f, tapPoint, maxSnapMeters = 55.0)
                }
                continue
            }

            if (cls in ROAD_CLASSES || f.hasProperty("highway")) {
                if (streetName == null) {
                    streetName = name ?: ref
                }
                continue
            }

            if (cls in PLACE_CLASSES) {
                if (placeHint == null && !name.isNullOrBlank()) {
                    placeHint = name
                }
                continue
            }

            if (allowPoi && poiName == null && !name.isNullOrBlank() && (sub.isNotBlank() || cls.isNotBlank())) {
                if (cls !in setOf("ocean", "sea", "water", "country", "continent", "boundary", "landcover", "landuse")) {
                    poiName = name
                    val rawKind = sub.ifBlank { cls }
                    poiKind = rawKind.replace('_', ' ')
                        .takeIf { it.isNotBlank() && it != "yes" }
                        ?.replaceFirstChar { it.uppercase() }
                    poiCenter = extractFeatureCenter(f, tapPoint, maxSnapMeters = 45.0)
                }
            }
        }
    }

    // Direct tap first so building polygon snapping locks onto the exact building under the finger
    scanFeatures(directFeatures, allowPoi = true, allowBuildingSnap = true)
    scanFeatures(tightFeatures, allowPoi = true, allowBuildingSnap = buildingCenter == null)

    // If a building polygon was tapped, also inspect around its geometric center to pick up
    // the OpenMapTiles housenumber label & POI icon centered on that building!
    val centerToInspect = buildingCenter ?: poiCenter
    if (centerToInspect != null && (houseNumber == null || poiName == null)) {
        val centerPx = runCatching {
            map.projection.toScreenLocation(LatLng(centerToInspect.lat, centerToInspect.lon))
        }.getOrNull()
        if (centerPx != null) {
            val bR = 26f * d
            val bBox = RectF(centerPx.x - bR, centerPx.y - bR, centerPx.x + bR, centerPx.y + bR)
            val centerFeatures = runCatching { map.queryRenderedFeatures(bBox) }.getOrDefault(emptyList())
            scanFeatures(centerFeatures, allowPoi = poiName == null, allowBuildingSnap = false)
        }
    }

    // Widen slightly for adjacent street name / neighborhood if still missing
    if (streetName == null || placeHint == null) {
        val wideR = 54f * d
        val wideBox = RectF(screen.x - wideR, screen.y - wideR, screen.x + wideR, screen.y + wideR)
        val wideFeatures = runCatching { map.queryRenderedFeatures(wideBox) }.getOrDefault(emptyList())
        scanFeatures(wideFeatures, allowPoi = false, allowBuildingSnap = false)
    }

    val snappedPoint = poiCenter ?: buildingCenter ?: houseCenter ?: tapPoint

    val primary = poiName
        ?: when {
            streetName != null && houseNumber != null -> "$streetName $houseNumber"
            streetName != null -> streetName
            else -> placeHint
        }

    val kind = poiKind
        ?: when {
            hitBuilding -> "Building"
            streetName != null -> "Street"
            placeHint != null -> "Area"
            else -> null
        }

    return MapPickedLocation(
        point = snappedPoint,
        primaryName = primary,
        streetName = streetName,
        houseNumber = houseNumber,
        placeHint = placeHint,
        kind = kind,
        hitBuilding = hitBuilding,
    )
}
