package io.github.z1d0v.kawahari.dash.render

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Display
import android.view.ViewGroup
import android.widget.FrameLayout
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.core.model.RideState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class MapRendererBackend(val label: String) {
    MOCK_GRID("Mock Grid"),
    MAPLIBRE_SNAPSHOTTER("MapLibre Snapshotter"),
    MAPLIBRE_VIRTUAL_DISPLAY("MapLibre VirtualDisplay"),
}

data class MapBackendStats(
    val backend: MapRendererBackend = MapRendererBackend.MAPLIBRE_SNAPSHOTTER,
    val pmTilesLoaded: Boolean = false,
    val mapRenderMs: Float = 0f,
    val mapFps: Float = 0f,
    val statusNote: String = "MapLibre ready",
)

/**
 * Phase 0.5 Spike A: Head-to-head offscreen MapLibre renderer supporting both:
 *  - [MapRendererBackend.MAPLIBRE_SNAPSHOTTER]: offscreen GL framebuffer, zero WindowManager/Choreographer.
 *  - [MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY]: continuous TextureView MapView inside VirtualDisplay + ImageReader.
 *
 * Runs at a capped map cadence (default 5 fps) while [DashCanvasRenderer] composites sharp 60/10 Hz HUD
 * overlays and the rider chevron on top of the latest cached map Bitmap.
 */
class MapLibreOffscreenLayer(
    private val appContext: Context,
    private val targetMapFps: Int = 5,
    private val onMapFrameReady: () -> Unit = {},
) : MapLayerSource {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val readerThread = HandlerThread("kawahari-map-reader").apply { start() }
    private val readerHandler = Handler(readerThread.looper)

    private val fallback = MockRoadMapLayer()
    private val latestMapBitmap = AtomicReference<Bitmap?>(null)
    private val snapshotInFlight = AtomicBoolean(false)

    private val _stats = MutableStateFlow(MapBackendStats())
    val stats: StateFlow<MapBackendStats> = _stats

    @Volatile
    private var backend: MapRendererBackend = MapRendererBackend.MAPLIBRE_SNAPSHOTTER

    @Volatile
    private var pmTilesFile: File? = null

    @Volatile
    private var lastRideState: RideState? = null

    @Volatile
    private var routeLineHex: String = "#1EA7FF"

    @Volatile
    private var routeCasingHex: String = "#061E3A"

    fun setRouteLineColor(lineHex: String, casingHex: String) {
        routeLineHex = lineHex
        routeCasingHex = casingHex
        lastSnapshotRouteId = null
        lastRideState?.let { triggerSnapshotIfDue(it, force = true) }
    }

    private var lastLoadedTheme: ResolvedTheme? = null
    private var lastLoadedRouteId: String? = null
    private var lastSnapshotRouteId: String? = null
    private var lastRequestNs: Long = 0L
    private var mapFpsWindowStartNs: Long = System.nanoTime()
    private var mapFpsFrames: Int = 0
    private var currentMapFps: Float = 0f

    // Option 1: MapSnapshotter
    private var snapshotter: MapSnapshotter? = null

    // Option 2: VirtualDisplay + Presentation + TextureView MapView + ImageReader
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: OffscreenMapPresentation? = null
    private var vdMapLibreMap: MapLibreMap? = null

    // Reusable drawing primitives for rider chevron + bitmap blit
    private val srcRect = Rect()
    private val dstRect = Rect()
    private val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DashSpec.COLOR_ROUTE_CYAN
        style = Paint.Style.FILL
    }
    private val arrowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = DashSpec.COLOR_ROUTE_CASING
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val arrowPath = Path()

    fun configure(newBackend: MapRendererBackend, tilesFile: File?) {
        val validTiles = tilesFile?.takeIf { it.isFile && it.length() > 0L }
        pmTilesFile = validTiles
        backend = newBackend

        mainHandler.post {
            teardownEngines()
            latestMapBitmap.set(null)
            lastLoadedTheme = null
            lastLoadedRouteId = null

            if (newBackend == MapRendererBackend.MOCK_GRID) {
                _stats.value = MapBackendStats(
                    backend = newBackend,
                    pmTilesLoaded = false,
                    statusNote = "Bench grid",
                )
                onMapFrameReady()
                return@post
            }

            try {
                MapLibre.getInstance(appContext)
                if (newBackend == MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY && validTiles != null) {
                    startVirtualDisplay(validTiles)
                } else {
                    _stats.value = MapBackendStats(
                        backend = MapRendererBackend.MAPLIBRE_SNAPSHOTTER,
                        pmTilesLoaded = validTiles != null,
                        statusNote = if (validTiles != null) "Offline (${validTiles.name})" else "Online OSM tiles",
                    )
                    lastRideState?.let { triggerSnapshotIfDue(it, force = true) }
                }
            } catch (t: Throwable) {
                _stats.value = MapBackendStats(
                    backend = newBackend,
                    pmTilesLoaded = false,
                    statusNote = "MapLibre init failed: ${t.message}",
                )
            }
        }
    }

    override fun drawMap(canvas: Canvas, width: Int, height: Int, state: RideState, palette: DashPalette) {
        lastRideState = state
        val tiles = pmTilesFile
        val activeBackend = backend

        if (activeBackend == MapRendererBackend.MOCK_GRID) {
            fallback.drawMap(canvas, width, height, state, palette)
            return
        }

        // Kick off or update camera on real MapLibre (offline PMTiles or online OSM fallback) at capped rate
        when (activeBackend) {
            MapRendererBackend.MAPLIBRE_SNAPSHOTTER -> triggerSnapshotIfDue(state, force = false)
            MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY -> {
                if (tiles != null) updateVirtualDisplayCameraIfDue(state)
                else triggerSnapshotIfDue(state, force = false)
            }
            MapRendererBackend.MOCK_GRID -> Unit
        }

        val mapBmp = latestMapBitmap.get()
        if (mapBmp != null && !mapBmp.isRecycled) {
            srcRect.set(0, 0, mapBmp.width, mapBmp.height)
            dstRect.set(0, 0, width, height)
            canvas.drawBitmap(mapBmp, srcRect, dstRect, blitPaint)
            drawRiderChevron(canvas, cx = width * 0.50f, cy = height * 0.80f)
        } else {
            // Clean solid dark/light backdrop while first real MapLibre frame renders (zero fake grid lines!)
            canvas.drawColor(palette.mapBg)
            drawRiderChevron(canvas, cx = width * 0.50f, cy = height * 0.80f)
        }
    }

    fun release() {
        mainHandler.post { teardownEngines() }
        readerThread.quitSafely()
    }

    private fun triggerSnapshotIfDue(state: RideState, force: Boolean) {
        val tiles = pmTilesFile
        val routeId = state.nav.activeRoute?.id
        val routeChanged = routeId != lastSnapshotRouteId
        val minIntervalNs = 1_000_000_000L / targetMapFps.coerceIn(1, 15)
        val now = System.nanoTime()
        if (!force && !routeChanged && (now - lastRequestNs) < minIntervalNs) return
        if (!snapshotInFlight.compareAndSet(false, true)) return
        lastRequestNs = now
        lastSnapshotRouteId = routeId

        val routeGeom = state.nav.activeRoute?.geometry.orEmpty()
        val cam = buildCameraPosition(state)
        // Precompute plain JSON strings off the UI thread; construct MapLibre Style/Source/Layer strictly on mainHandler!
        val offlineStyleJson = if (tiles != null) {
            OfflineStyleLoader.buildStyleJson(
                context = appContext,
                theme = state.resolvedTheme,
                pmTilesFile = tiles,
                routeGeometry = routeGeom,
            )
        } else null
        val onlineStyleUrl = if (tiles == null) {
            if (state.resolvedTheme == ResolvedTheme.NIGHT) {
                "https://tiles.openfreemap.org/styles/dark"
            } else {
                "https://tiles.openfreemap.org/styles/liberty"
            }
        } else null
        val routeGeoJson = if (tiles == null && routeGeom.size >= 2) buildDashRouteGeoJson(routeGeom) else null
        val lineHex = routeLineHex
        val casingHex = routeCasingHex

        mainHandler.post {
            val startNs = System.nanoTime()
            try {
                val styleBuilder = if (offlineStyleJson != null) {
                    Style.Builder().fromJson(offlineStyleJson)
                } else {
                    val builder = Style.Builder().fromUri(onlineStyleUrl!!)
                    if (routeGeoJson != null) {
                        builder
                            .withSource(GeoJsonSource("kawahari-dash-route", routeGeoJson))
                            .withLayer(
                                LineLayer("kawahari-dash-route-casing", "kawahari-dash-route").withProperties(
                                    PropertyFactory.lineColor(casingHex),
                                    PropertyFactory.lineWidth(13f),
                                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                                ),
                            )
                            .withLayer(
                                LineLayer("kawahari-dash-route-line", "kawahari-dash-route").withProperties(
                                    PropertyFactory.lineColor(lineHex),
                                    PropertyFactory.lineWidth(7.5f),
                                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                                ),
                            )
                    }
                    builder
                }

                snapshotter?.cancel()
                val options = MapSnapshotter.Options(DashSpec.WIDTH, DashSpec.MAP_HEIGHT_WITH_BAR)
                    .withStyleBuilder(styleBuilder)
                    .withCameraPosition(cam)
                    .withLogo(false)

                val snap = MapSnapshotter(appContext, options)
                snapshotter = snap
                snap.start(
                    { result ->
                        val renderMs = (System.nanoTime() - startNs) / 1_000_000f
                        latestMapBitmap.set(result.bitmap)
                        recordMapFrame(MapRendererBackend.MAPLIBRE_SNAPSHOTTER, renderMs, "Snapshotter OK")
                        snapshotInFlight.set(false)
                        onMapFrameReady()
                    },
                    { error ->
                        _stats.value = _stats.value.copy(statusNote = "Snapshot error: $error")
                        snapshotInFlight.set(false)
                    },
                )
            } catch (t: Throwable) {
                _stats.value = _stats.value.copy(statusNote = "Snapshot exception: ${t.message}")
                snapshotInFlight.set(false)
            }
        }
    }

    private fun startVirtualDisplay(tiles: File) {
        val width = DashSpec.WIDTH
        val height = DashSpec.MAP_HEIGHT_WITH_BAR
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        val dm = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val vd = dm.createVirtualDisplay(
            "kawahari-map-vd",
            width,
            height,
            160,
            reader.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
        )
        virtualDisplay = vd

        reader.setOnImageAvailableListener({ r ->
            val startNs = System.nanoTime()
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val plane = img.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val bmp = Bitmap.createBitmap(
                    width + rowPadding / pixelStride,
                    height,
                    Bitmap.Config.ARGB_8888,
                )
                bmp.copyPixelsFromBuffer(plane.buffer)
                val cropped = if (rowPadding == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, width, height)
                latestMapBitmap.set(cropped)
                val renderMs = (System.nanoTime() - startNs) / 1_000_000f
                recordMapFrame(MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY, renderMs, "VirtualDisplay OK")
                onMapFrameReady()
            } finally {
                img.close()
            }
        }, readerHandler)

        val state = lastRideState ?: RideState()
        val styleJson = OfflineStyleLoader.buildStyleJson(
            context = appContext,
            theme = state.resolvedTheme,
            pmTilesFile = tiles,
            routeGeometry = state.nav.activeRoute?.geometry.orEmpty(),
        )
        lastLoadedTheme = state.resolvedTheme
        lastLoadedRouteId = state.nav.activeRoute?.id

        val displayCtx = appContext.createDisplayContext(vd.display)
        val pres = OffscreenMapPresentation(
            context = displayCtx,
            display = vd.display,
            width = width,
            height = height,
            maxFps = targetMapFps,
            initialStyleJson = styleJson,
            initialCamera = buildCameraPosition(state),
            onMapReady = { map ->
                vdMapLibreMap = map
                _stats.value = MapBackendStats(
                    backend = MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY,
                    pmTilesLoaded = true,
                    statusNote = "VirtualDisplay active (${tiles.name})",
                )
            },
        )
        presentation = pres
        pres.show()
    }

    private fun updateVirtualDisplayCameraIfDue(state: RideState) {
        val map = vdMapLibreMap ?: return
        val tiles = pmTilesFile ?: return
        val minIntervalNs = 1_000_000_000L / targetMapFps.coerceIn(1, 15)
        val now = System.nanoTime()
        if ((now - lastRequestNs) < minIntervalNs) return
        lastRequestNs = now

        val needsStyleReload = state.resolvedTheme != lastLoadedTheme ||
            state.nav.activeRoute?.id != lastLoadedRouteId
        val cam = buildCameraPosition(state)

        mainHandler.post {
            if (needsStyleReload) {
                lastLoadedTheme = state.resolvedTheme
                lastLoadedRouteId = state.nav.activeRoute?.id
                val styleJson = OfflineStyleLoader.buildStyleJson(
                    context = appContext,
                    theme = state.resolvedTheme,
                    pmTilesFile = tiles,
                    routeGeometry = state.nav.activeRoute?.geometry.orEmpty(),
                )
                map.setStyle(Style.Builder().fromJson(styleJson))
            }
            map.moveCamera(CameraUpdateFactory.newCameraPosition(cam))
        }
    }

    private fun buildCameraPosition(state: RideState): CameraPosition {
        val loc = state.nav.snappedLocation
            ?: state.nav.currentLocation
            ?: state.nav.activeRoute?.geometry?.firstOrNull()
            ?: GeoPoint(38.7223, -9.1393)
        val zoom = OfflineStyleLoader.autoZoomFor(
            speedKmh = state.bike.wheelSpeedKmh,
            distanceToTurnMeters = state.nav.currentManeuver?.distanceMeters,
        )
        return CameraPosition.Builder()
            .target(LatLng(loc.lat, loc.lon))
            .zoom(zoom)
            .bearing(loc.bearingDeg.toDouble())
            .tilt(35.0)
            .build()
    }

    private fun buildDashRouteGeoJson(geometry: List<GeoPoint>): String {
        val step = (geometry.size / 300).coerceAtLeast(1)
        val coords = buildString {
            append('[')
            var first = true
            var i = 0
            while (i < geometry.size) {
                if (!first) append(',')
                first = false
                append(String.format(Locale.US, "[%.5f,%.5f]", geometry[i].lon, geometry[i].lat))
                i += step
            }
            if ((geometry.size - 1) % step != 0) {
                val last = geometry.last()
                append(String.format(Locale.US, ",[%.5f,%.5f]", last.lon, last.lat))
            }
            append(']')
        }
        return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":$coords}}]}"""
    }

    private fun recordMapFrame(activeBackend: MapRendererBackend, renderMs: Float, note: String) {
        mapFpsFrames++
        val now = System.nanoTime()
        val elapsed = now - mapFpsWindowStartNs
        if (elapsed >= 1_000_000_000L) {
            currentMapFps = mapFpsFrames * 1_000_000_000f / elapsed
            mapFpsFrames = 0
            mapFpsWindowStartNs = now
        }
        _stats.value = MapBackendStats(
            backend = activeBackend,
            pmTilesLoaded = true,
            mapRenderMs = renderMs,
            mapFps = currentMapFps,
            statusNote = note,
        )
    }

    private fun drawRiderChevron(canvas: Canvas, cx: Float, cy: Float) {
        arrowPath.reset()
        arrowPath.moveTo(cx, cy - 22f)
        arrowPath.lineTo(cx + 16f, cy + 16f)
        arrowPath.lineTo(cx, cy + 8f)
        arrowPath.lineTo(cx - 16f, cy + 16f)
        arrowPath.close()
        canvas.drawPath(arrowPath, arrowFillPaint)
        canvas.drawPath(arrowPath, arrowStrokePaint)
    }

    private fun teardownEngines() {
        snapshotter?.cancel()
        snapshotter = null
        snapshotInFlight.set(false)

        vdMapLibreMap = null
        try {
            presentation?.dismiss()
        } catch (_: Exception) {
        }
        presentation = null
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null
    }

    private class OffscreenMapPresentation(
        context: Context,
        display: Display,
        private val width: Int,
        private val height: Int,
        private val maxFps: Int,
        private val initialStyleJson: String,
        private val initialCamera: CameraPosition,
        private val onMapReady: (MapLibreMap) -> Unit,
    ) : Presentation(context, display) {

        private var mapView: MapView? = null

        override fun onCreate(savedInstanceState: android.os.Bundle?) {
            super.onCreate(savedInstanceState)
            val options = MapLibreMapOptions.createFromAttributes(context)
                .textureMode(true)
                .logoEnabled(false)
                .attributionEnabled(false)
                .compassEnabled(false)

            val mv = MapView(context, options).apply {
                layoutParams = FrameLayout.LayoutParams(width, height)
            }
            val container = FrameLayout(context).apply {
                layoutParams = ViewGroup.LayoutParams(width, height)
                addView(mv)
            }
            setContentView(container)

            mv.onCreate(null)
            mv.onStart()
            mv.onResume()
            mv.setMaximumFps(maxFps)
            mv.getMapAsync { map ->
                map.setStyle(Style.Builder().fromJson(initialStyleJson)) {
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(initialCamera))
                    onMapReady(map)
                }
            }
            mapView = mv
        }

        override fun onStop() {
            mapView?.onPause()
            mapView?.onStop()
            mapView?.onDestroy()
            mapView = null
            super.onStop()
        }
    }
}
