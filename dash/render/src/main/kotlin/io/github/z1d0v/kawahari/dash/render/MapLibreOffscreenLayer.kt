package io.github.z1d0v.kawahari.dash.render

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.ViewGroup
import android.widget.FrameLayout
import io.github.z1d0v.kawahari.core.model.DashChromeMode
import io.github.z1d0v.kawahari.core.model.AppLanguage
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.LinkStatus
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
import org.maplibre.android.snapshotter.MapSnapshot
import org.maplibre.android.snapshotter.MapSnapshotter
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

enum class MapRendererBackend(val label: String) {
    MOCK_GRID("Mock Grid"),
    MAPLIBRE_SNAPSHOTTER("MapLibre Snapshotter"),
    MAPLIBRE_VIRTUAL_DISPLAY("MapLibre VirtualDisplay"),
}

data class MapBackendStats(
    val backend: MapRendererBackend = MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY,
    val pmTilesLoaded: Boolean = false,
    val mapRenderMs: Float = 0f,
    val mapFps: Float = 0f,
    val statusNote: String = "MapLibre ready",
)

/**
 * High-FPS offscreen MapLibre GL Native renderer for the 864x320 Kawasaki H2 SX TFT:
 *  - Default [MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY]: keeps ONE persistent GPU MapView
 *    inside a VirtualDisplay + ImageReader (works for BOTH offline PMTiles AND online OpenFreeMap
 *    styles!), updates routes in-place via GeoJsonSource, glides smoothly at 15 FPS between 1 Hz
 *    GPS fixes, reuses double-buffered Bitmaps (zero GC churn), and disables logo/attribution watermarks.
 *  - Locked-screen watchdog: if the ROM suspends VirtualDisplay rendering while the phone screen is
 *    off (>1.6 s with no ImageReader frame), seamlessly fires a padded [MapSnapshotter] frame so
 *    navigation never freezes in a jacket pocket.
 *  - Camera padding (`topPadding = height * 0.52`) + exact `toScreenLocation` / `pixelForLatLng`
 *    locking keeps the route polyline starting directly underneath the mini Kawasaki H2 SX icon.
 */
class MapLibreOffscreenLayer(
    private val appContext: Context,
    private val targetMapFps: Int = 60,
    private val onMapFrameReady: () -> Unit = {},
) : MapLayerSource {

    private data class RenderedMapFrame(
        val bitmap: Bitmap,
        val riderX: Float,
        val riderY: Float,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val readerThread = HandlerThread("kawahari-map-reader").apply { start() }
    private val readerHandler = Handler(readerThread.looper)

    private val fallback = MockRoadMapLayer()
    private val bikeIcon = MiniH2SxIcon()
    private val latestFrame = AtomicReference<RenderedMapFrame?>(null)
    private val snapshotInFlight = AtomicBoolean(false)

    private val _stats = MutableStateFlow(MapBackendStats())
    val stats: StateFlow<MapBackendStats> = _stats

    @Volatile
    private var backend: MapRendererBackend = MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY

    @Volatile
    private var pmTilesFile: File? = null

    @Volatile
    private var lastRideState: RideState? = null

    @Volatile
    private var viewportHeight: Int = DashSpec.HEIGHT

    @Volatile
    private var routeLineHex: String = "#1EA7FF"

    @Volatile
    private var routeCasingHex: String = "#061E3A"

    @Volatile
    private var mapLanguage: AppLanguage = AppLanguage.SYSTEM

    @Volatile
    private var onlineTileJsonUrl: String = OfflineStyleLoader.DEFAULT_ONLINE_TILEJSON_URL

    @Volatile
    private var onlineGlyphsUrl: String = OfflineStyleLoader.DEFAULT_ONLINE_GLYPHS_URL

    @Volatile
    private var streamingActive: Boolean = false

    @Volatile
    private var lastVdFrameNs: Long = 0L

    @Volatile
    private var lastVdFramePoint: GeoPoint? = null

    @Volatile
    private var vdStartedAtNs: Long = 0L

    @Volatile
    private var vdStyleReady: Boolean = false

    @Volatile
    private var vdMapRenderedFrames: Int = 0

    @Volatile
    private var projectedRiderX: Float = DashSpec.WIDTH * 0.50f

    @Volatile
    private var projectedRiderY: Float = DashSpec.HEIGHT * RIDER_Y_FRACTION

    private var lastLoadedTheme: ResolvedTheme? = null
    private var lastLoadedPmTilesPath: String? = null
    private var lastAppliedRouteKey: String? = null
    private var lastAppliedLineHex: String = routeLineHex
    private var lastSnapshotRouteId: String? = null
    private var lastSnapshotTheme: ResolvedTheme? = null
    private var lastRequestNs: Long = 0L
    private var mapFpsWindowStartNs: Long = System.nanoTime()
    private var mapFpsFrames: Int = 0
    private var currentMapFps: Float = 0f

    // Smooth 60 Hz framerate-independent camera glide state (main thread only)
    private var glideLat: Double = Double.NaN
    private var glideLon: Double = Double.NaN
    private var glideBearing: Double = 0.0
    private var glideZoom: Double = 16.0
    private var lastCameraLat: Double = Double.NaN
    private var lastCameraLon: Double = Double.NaN
    private var lastCameraBearing: Double = Double.NaN
    private var lastCameraZoom: Double = Double.NaN
    private var cameraNeedsForceSync: Boolean = true
    private var lastGpsFixMs: Long = 0L
    private var lastGpsFixPoint: GeoPoint? = null
    private var lastGlideTickNs: Long = 0L
    private var glideRunning: Boolean = false

    // Double-buffered reusable Bitmaps for ImageReader (readerThread only)
    private var reusableBufferA: Bitmap? = null
    private var reusableBufferB: Bitmap? = null
    private var scratchPaddedBmp: Bitmap? = null
    private var useBufferA: Boolean = true

    // Option 1: MapSnapshotter (fallback / locked-screen watchdog)
    private var snapshotter: MapSnapshotter? = null

    // Option 2: VirtualDisplay + Presentation + TextureView MapView + ImageReader
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: OffscreenMapPresentation? = null
    private var vdMapLibreMap: MapLibreMap? = null

    // Reusable drawing primitives for bitmap blit
    private val srcRect = Rect()
    private val dstRect = Rect()
    private val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun setStreamingActive(active: Boolean) {
        if (streamingActive == active) return
        streamingActive = active
        mainHandler.post {
            if (active) {
                if (backend == MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY) {
                    if (virtualDisplay == null) {
                        startVirtualDisplay(viewportHeight)
                    }
                    startGlideLoopIfNeeded()
                } else if (backend == MapRendererBackend.MAPLIBRE_SNAPSHOTTER) {
                    lastRideState?.let { triggerSnapshotIfDue(it, force = true) }
                }
            } else {
                stopGlideLoop()
                teardownEngines()
            }
        }
    }

    fun setRouteLineColor(lineHex: String, casingHex: String) {
        routeLineHex = lineHex
        routeCasingHex = casingHex
        lastSnapshotRouteId = null
        mainHandler.post {
            vdMapLibreMap?.style?.let { applyRouteColorsToStyle(it) }
            lastRideState?.let {
                if (backend == MapRendererBackend.MAPLIBRE_SNAPSHOTTER) {
                    triggerSnapshotIfDue(it, force = true)
                }
            }
        }
    }

    fun setMapLanguage(language: AppLanguage) {
        if (mapLanguage == language) return
        mapLanguage = language
        lastLoadedTheme = null
        lastSnapshotTheme = null
        mainHandler.post {
            val map = vdMapLibreMap
            val state = lastRideState
            if (map != null && state != null) {
                applyStyleToMapView(map, state, pmTilesFile)
            }
        }
    }

    fun setOnlineTileEndpoints(tileJsonUrl: String, glyphsUrl: String) {
        onlineTileJsonUrl = tileJsonUrl.ifBlank { OfflineStyleLoader.DEFAULT_ONLINE_TILEJSON_URL }
        onlineGlyphsUrl = glyphsUrl.ifBlank { OfflineStyleLoader.DEFAULT_ONLINE_GLYPHS_URL }
    }

    fun configure(newBackend: MapRendererBackend, tilesFile: File?) {
        val validTiles = tilesFile?.takeIf { it.isFile && it.length() > 0L }
        pmTilesFile = validTiles
        backend = newBackend

        mainHandler.post {
            teardownEngines()
            latestFrame.set(null)
            lastLoadedTheme = null
            lastLoadedPmTilesPath = null
            lastAppliedRouteKey = null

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
                if (newBackend == MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY) {
                    _stats.value = MapBackendStats(
                        backend = MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY,
                        pmTilesLoaded = validTiles != null,
                        statusNote = if (validTiles != null) "GPU ready (${validTiles.name})" else "GPU ready (Online OSM)",
                    )
                    if (streamingActive) {
                        startVirtualDisplay(viewportHeight)
                        startGlideLoopIfNeeded()
                    }
                } else {
                    _stats.value = MapBackendStats(
                        backend = MapRendererBackend.MAPLIBRE_SNAPSHOTTER,
                        pmTilesLoaded = validTiles != null,
                        statusNote = if (validTiles != null) "Snapshot (${validTiles.name})" else "Snapshot (Online OSM)",
                    )
                    if (streamingActive) {
                        lastRideState?.let { triggerSnapshotIfDue(it, force = true) }
                    }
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
        val activeBackend = backend

        if (activeBackend == MapRendererBackend.MOCK_GRID) {
            fallback.drawMap(canvas, width, height, state, palette)
            return
        }

        // Always render full 864x320 clean viewport (H2 SX firmware draws permanent gear/fuel/clock strips)
        val desiredHeight = DashSpec.HEIGHT
        if (desiredHeight != viewportHeight) {
            viewportHeight = desiredHeight
            projectedRiderY = desiredHeight * RIDER_Y_FRACTION
            if (streamingActive && activeBackend == MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY) {
                mainHandler.post {
                    if (!streamingActive) return@post
                    teardownEngines()
                    startVirtualDisplay(desiredHeight)
                }
            }
        }

        if (streamingActive) {
            when (activeBackend) {
                MapRendererBackend.MAPLIBRE_SNAPSHOTTER -> triggerSnapshotIfDue(state, force = false)
                MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY -> {
                    if (!glideRunning) {
                        mainHandler.post { if (streamingActive) startGlideLoopIfNeeded() }
                    }
                    // Locked-screen watchdog: ONLY while actively connected to the H2 SX dash,
                    // if VirtualDisplay never produced a styled MapLibre frame OR the bike is moving
                    // while GPU frames stalled (>2.5 s), fire a throttled CleanMapSnapshotter frame.
                    if (state.linkStatus == LinkStatus.CONNECTED && vdStartedAtNs > 0L) {
                        val nowNs = System.nanoTime()
                        val sinceStart = nowNs - vdStartedAtNs
                        val sinceLastFrame = if (lastVdFrameNs > 0L) nowNs - lastVdFrameNs else sinceStart
                        val loc = resolveRiderLocation(state)
                        val bikeMoving = effectiveSpeedKmh(state, loc) >= 3 ||
                            (lastVdFramePoint != null && lastVdFramePoint!!.distanceMetersTo(loc) > 3.0)
                        val vdNeverRendered = vdMapRenderedFrames == 0
                        val themeStaleOnFallback = vdNeverRendered &&
                            lastSnapshotTheme != null &&
                            state.resolvedTheme != lastSnapshotTheme
                        val needsRescue = (vdNeverRendered && sinceStart > 2_500_000_000L) ||
                            themeStaleOnFallback ||
                            (bikeMoving && sinceLastFrame > VD_WATCHDOG_NS)
                        if (needsRescue) {
                            triggerSnapshotIfDue(state, force = themeStaleOnFallback)
                        }
                    }
                }
                MapRendererBackend.MOCK_GRID -> Unit
            }
        }

        val frame = latestFrame.get()
        if (frame != null && !frame.bitmap.isRecycled) {
            srcRect.set(0, 0, frame.bitmap.width, frame.bitmap.height)
            dstRect.set(0, 0, width, height)
            canvas.drawBitmap(frame.bitmap, srcRect, dstRect, blitPaint)
            val rx = frame.riderX.coerceIn(width * 0.25f, width * 0.75f)
            val ry = frame.riderY.coerceIn(height * 0.35f, height * 0.90f)
            bikeIcon.draw(canvas, cx = rx, cy = ry)
        } else {
            canvas.drawColor(palette.mapBg)
            bikeIcon.draw(canvas, cx = width * 0.50f, cy = height * RIDER_Y_FRACTION)
        }
    }

    fun release() {
        streamingActive = false
        mainHandler.post {
            stopGlideLoop()
            teardownEngines()
        }
        readerThread.quitSafely()
    }

    // ---- Uncapped 60 FPS Smooth Camera Glide Ticker (Main Thread) ----

    private val glideTick = object : Runnable {
        override fun run() {
            if (!glideRunning) return
            val state = lastRideState
            if (state != null && backend == MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY) {
                stepVirtualDisplayCamera(state)
            }
            val intervalMs = (1000L / targetMapFps.coerceIn(5, 60)).coerceAtLeast(16L)
            mainHandler.postDelayed(this, intervalMs)
        }
    }

    private fun startGlideLoopIfNeeded() {
        if (glideRunning || backend != MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY) return
        glideRunning = true
        lastGlideTickNs = System.nanoTime()
        mainHandler.removeCallbacks(glideTick)
        mainHandler.post(glideTick)
    }

    private fun stopGlideLoop() {
        glideRunning = false
        mainHandler.removeCallbacks(glideTick)
    }

    private fun stepVirtualDisplayCamera(state: RideState) {
        val map = vdMapLibreMap ?: return
        val tiles = pmTilesFile
        val tilesPath = tiles?.absolutePath

        // 1. Only reload full MapLibre style when Day/Night theme or PMTiles file actually changes
        val needsStyleReload = state.resolvedTheme != lastLoadedTheme || tilesPath != lastLoadedPmTilesPath
        if (needsStyleReload) {
            lastLoadedTheme = state.resolvedTheme
            lastLoadedPmTilesPath = tilesPath
            lastAppliedRouteKey = null
            applyStyleToMapView(map, state, tiles)
            return
        }

        // 2. Update active route GeoJSON in-place (<1 ms, zero style reload!)
        val style = map.style
        if (style != null && style.isFullyLoaded) {
            updateRouteSourceInPlace(style, state)
        }

        // 3. 60 Hz framerate-independent smoothing + 10 Hz bike ECU wheel-speed dead-reckoning
        val nowNs = System.nanoTime()
        val dtFrameSec = if (lastGlideTickNs > 0L) {
            ((nowNs - lastGlideTickNs) / 1_000_000_000.0).coerceIn(0.008, 0.15)
        } else {
            0.0167
        }
        lastGlideTickNs = nowNs

        val targetLoc = resolveRiderLocation(state)
        val nowMs = System.currentTimeMillis()
        if (lastGpsFixPoint == null ||
            lastGpsFixPoint!!.lat != targetLoc.lat ||
            lastGpsFixPoint!!.lon != targetLoc.lon
        ) {
            lastGpsFixPoint = targetLoc
            lastGpsFixMs = nowMs
        }

        // Fuse 10 Hz H2 SX ECU wheel speed when linked so road scrolls smoothly between 1 Hz GPS fixes
        // and stays rock-steady (zero GPS drift) when stopped at a traffic light!
        val fusedSpeedMps = if (state.bike.timestampMs > 0L) {
            state.bike.wheelSpeedKmh / 3.6
        } else {
            targetLoc.speedMps.toDouble()
        }
        val dtSinceFixSec = ((nowMs - lastGpsFixMs) / 1000.0).coerceIn(0.0, 1.2)
        val extrapLoc = if (fusedSpeedMps > 1.2 && dtSinceFixSec > 0.01) {
            extrapolatePoint(targetLoc, fusedSpeedMps * dtSinceFixSec)
        } else {
            targetLoc
        }

        val targetZoom = resolveTargetZoom(state, targetLoc, nowMs)
        val targetBearing = targetLoc.bearingDeg.toDouble()

        if (glideLat.isNaN() || GeoPoint(glideLat, glideLon).distanceMetersTo(extrapLoc) > 250.0) {
            glideLat = extrapLoc.lat
            glideLon = extrapLoc.lon
            glideBearing = targetBearing
            glideZoom = targetZoom
        } else {
            val posAlpha = 1.0 - exp(-dtFrameSec * 8.5)
            val brgAlpha = 1.0 - exp(-dtFrameSec * 6.5)
            val manualZoomActive = state.mapZoomOffset != 0f && nowMs < state.mapZoomOverrideUntilMs
            val zoomRate = if (manualZoomActive) 10.0 else 4.5
            val zoomAlpha = 1.0 - exp(-dtFrameSec * zoomRate)
            glideLat += (extrapLoc.lat - glideLat) * posAlpha
            glideLon += (extrapLoc.lon - glideLon) * posAlpha
            glideBearing = lerpAngleDeg(glideBearing, targetBearing, alpha = brgAlpha)
            glideZoom += (targetZoom - glideZoom) * zoomAlpha
        }

        val camChanged = cameraNeedsForceSync ||
            lastCameraLat.isNaN() ||
            abs(glideLat - lastCameraLat) > 1e-7 ||
            abs(glideLon - lastCameraLon) > 1e-7 ||
            abs(glideBearing - lastCameraBearing) > 0.05 ||
            abs(glideZoom - lastCameraZoom) > 0.005

        if (camChanged) {
            cameraNeedsForceSync = false
            lastCameraLat = glideLat
            lastCameraLon = glideLon
            lastCameraBearing = glideBearing
            lastCameraZoom = glideZoom

            val cam = buildPaddedCamera(
                lat = glideLat,
                lon = glideLon,
                bearing = glideBearing,
                zoom = glideZoom,
                height = viewportHeight,
            )
            map.moveCamera(CameraUpdateFactory.newCameraPosition(cam))

            // Project the exact eased rider coordinate to screen pixels so the mini H2 SX stays locked on the route!
            runCatching {
                val pt = map.projection.toScreenLocation(LatLng(glideLat, glideLon))
                if (pt.x.isFinite() && pt.y.isFinite() && pt.x > 0f && pt.y > 0f) {
                    projectedRiderX = pt.x
                    projectedRiderY = pt.y
                }
            }
        }
    }

    // ---- VirtualDisplay GPU Engine (Offline PMTiles + Online OpenFreeMap) ----

    private fun startVirtualDisplay(height: Int) {
        val width = DashSpec.WIDTH
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 4)
        imageReader = reader
        vdStartedAtNs = System.nanoTime()
        lastVdFrameNs = 0L
        vdStyleReady = false
        vdMapRenderedFrames = 0
        cameraNeedsForceSync = true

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
                // Never publish or count blank pre-style window clears — wait until MapLibre GL
                // has actually loaded the active Day/Night/Sun style and rendered a real frame.
                if (!vdStyleReady || vdMapRenderedFrames == 0) {
                    return@setOnImageAvailableListener
                }
                val plane = img.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val paddedW = width + rowPadding / pixelStride

                // Double-buffered zero-GC Bitmap reuse
                val targetBmp = acquireReusableBitmap(width, height)
                if (rowPadding == 0) {
                    targetBmp.copyPixelsFromBuffer(plane.buffer)
                } else {
                    val scratch = acquireScratchPaddedBitmap(paddedW, height)
                    scratch.copyPixelsFromBuffer(plane.buffer)
                    val c = Canvas(targetBmp)
                    c.drawBitmap(scratch, Rect(0, 0, width, height), Rect(0, 0, width, height), null)
                }

                val isFirstVdFrame = (lastVdFrameNs == 0L)
                lastVdFrameNs = System.nanoTime()
                lastRideState?.let { lastVdFramePoint = resolveRiderLocation(it) }
                latestFrame.set(
                    RenderedMapFrame(
                        bitmap = targetBmp,
                        riderX = projectedRiderX,
                        riderY = projectedRiderY,
                    ),
                )
                val renderMs = (lastVdFrameNs - startNs) / 1_000_000f
                val srcTag = pmTilesFile?.name ?: "Online OSM"
                if (isFirstVdFrame) {
                    Log.i("Kawahari/Dash", "VirtualDisplay GPU live (${width}x$height, $srcTag, ${"%.1f".format(renderMs)} ms)")
                }
                recordMapFrame(MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY, renderMs, "GPU ${targetMapFps}fps ($srcTag)")
                onMapFrameReady()
            } finally {
                img.close()
            }
        }, readerHandler)

        val state = lastRideState ?: RideState()
        val tiles = pmTilesFile
        lastLoadedTheme = state.resolvedTheme
        lastLoadedPmTilesPath = tiles?.absolutePath
        lastAppliedRouteKey = null

        val displayCtx = appContext.createDisplayContext(vd.display)
        val pres = OffscreenMapPresentation(
            context = displayCtx,
            display = vd.display,
            targetWidth = width,
            targetHeight = height,
            maxFps = targetMapFps,
            initialTheme = state.resolvedTheme,
            initialCamera = buildCameraPosition(state, height),
            onMapReady = { map ->
                vdMapLibreMap = map
                applyStyleToMapView(map, lastRideState ?: state, pmTilesFile)
                _stats.value = MapBackendStats(
                    backend = MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY,
                    pmTilesLoaded = pmTilesFile != null,
                    statusNote = if (pmTilesFile != null) "GPU Offline (${pmTilesFile!!.name})" else "GPU Online OSM",
                )
            },
            onMapRenderedFrame = {
                if (vdStyleReady) {
                    vdMapRenderedFrames++
                }
            },
            onMapLoadFailed = { err ->
                Log.w("Kawahari/Dash", "Dash MapView load warning: $err")
            },
        )
        presentation = pres
        pres.show()
    }

    private fun applyStyleToMapView(map: MapLibreMap, state: RideState, tiles: File?) {
        val targetTheme = state.resolvedTheme
        lastLoadedTheme = targetTheme
        lastLoadedPmTilesPath = tiles?.absolutePath
        lastAppliedRouteKey = null
        vdStyleReady = false
        vdMapRenderedFrames = 0
        cameraNeedsForceSync = true

        val routeGeom = buildDashRouteGeometry(state)
        val effectiveCasing = if (targetTheme == ResolvedTheme.SUN_HIGH_CONTRAST) "#000000" else routeCasingHex
        val styleJson = OfflineStyleLoader.buildDashStyleJson(
            context = appContext,
            theme = targetTheme,
            pmTilesFile = tiles,
            routeGeometry = routeGeom,
            routeLineHex = routeLineHex,
            routeCasingHex = effectiveCasing,
            language = mapLanguage,
            onlineTileJsonUrl = onlineTileJsonUrl,
            onlineGlyphsUrl = onlineGlyphsUrl,
        )
        val styleBuilder = Style.Builder().fromJson(styleJson)

        map.setStyle(styleBuilder) { style ->
            vdStyleReady = true
            applyRouteColorsToStyle(style)
            val latest = lastRideState ?: state
            updateRouteSourceInPlace(style, latest, force = true)
            cameraNeedsForceSync = true
            stepVirtualDisplayCamera(latest)
            map.triggerRepaint()
            Log.i("Kawahari/Dash", "Dash map style loaded (${targetTheme.name}, ${tiles?.name ?: "Online OSM"})")
        }
    }

    private fun applyRouteColorsToStyle(style: Style) {
        lastAppliedLineHex = routeLineHex
        val effectiveCasing = if (lastLoadedTheme == ResolvedTheme.SUN_HIGH_CONTRAST) "#000000" else routeCasingHex
        style.getLayerAs<LineLayer>(ONLINE_ROUTE_CASING_LAYER_ID)?.setProperties(PropertyFactory.lineColor(effectiveCasing))
        style.getLayerAs<LineLayer>(ONLINE_ROUTE_LINE_LAYER_ID)?.setProperties(PropertyFactory.lineColor(routeLineHex))
        style.getLayerAs<LineLayer>("route-casing")?.setProperties(PropertyFactory.lineColor(effectiveCasing))
        style.getLayerAs<LineLayer>("route-line")?.setProperties(PropertyFactory.lineColor(routeLineHex))
    }

    private fun updateRouteSourceInPlace(style: Style, state: RideState, force: Boolean = false) {
        if (lastAppliedLineHex != routeLineHex) {
            applyRouteColorsToStyle(style)
        }
        val route = state.nav.activeRoute
        val rider = resolveRiderLocation(state)
        val key = "${route?.id ?: "none"}:${route?.geometry?.size ?: 0}:${if (state.nav.isOffRoute) 1 else 0}"
        if (!force && key == lastAppliedRouteKey) return
        lastAppliedRouteKey = key

        val geom = buildDashRouteGeometry(state, rider)
        val geoJson = MapGeoJson.buildLineFeatureCollection(geom, maxVertices = 360)
        style.getSourceAs<GeoJsonSource>(ONLINE_ROUTE_SOURCE_ID)?.setGeoJson(geoJson)
        style.getSourceAs<GeoJsonSource>(OFFLINE_ROUTE_SOURCE_ID)?.setGeoJson(geoJson)
    }

    // ---- MapSnapshotter Fallback & Locked-Screen Watchdog ----

    private fun triggerSnapshotIfDue(state: RideState, force: Boolean) {
        if (!streamingActive) return
        val tiles = pmTilesFile
        val routeId = state.nav.activeRoute?.id
        val routeChanged = routeId != lastSnapshotRouteId
        val themeChanged = state.resolvedTheme != lastSnapshotTheme
        val minIntervalNs = if (backend == MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY) {
            WATCHDOG_SNAP_INTERVAL_NS
        } else {
            1_000_000_000L / targetMapFps.coerceIn(1, 5)
        }
        val now = System.nanoTime()
        if (!force && !routeChanged && !themeChanged && (now - lastRequestNs) < minIntervalNs) return
        if (!snapshotInFlight.compareAndSet(false, true)) return
        lastRequestNs = now
        lastSnapshotRouteId = routeId
        val snapTheme = state.resolvedTheme

        val height = viewportHeight
        val riderLoc = resolveRiderLocation(state)
        val routeGeom = buildDashRouteGeometry(state, riderLoc)
        val cam = buildCameraPosition(state, height)

        val lineHex = routeLineHex
        val casingHex = if (snapTheme == ResolvedTheme.SUN_HIGH_CONTRAST) "#000000" else routeCasingHex
        val styleJson = OfflineStyleLoader.buildDashStyleJson(
            context = appContext,
            theme = snapTheme,
            pmTilesFile = tiles,
            routeGeometry = routeGeom,
            routeLineHex = lineHex,
            routeCasingHex = casingHex,
            language = mapLanguage,
            onlineTileJsonUrl = onlineTileJsonUrl,
            onlineGlyphsUrl = onlineGlyphsUrl,
        )

        mainHandler.post {
            val startNs = System.nanoTime()
            try {
                val styleBuilder = Style.Builder().fromJson(styleJson)

                if (!streamingActive) {
                    snapshotInFlight.set(false)
                    return@post
                }
                val options = MapSnapshotter.Options(DashSpec.WIDTH, height)
                    .withStyleBuilder(styleBuilder)
                    .withCameraPosition(cam)
                    .withLogo(false)

                val snap = CleanMapSnapshotter(appContext, options)
                snapshotter = snap
                snap.start(
                    { result ->
                        val renderMs = (System.nanoTime() - startNs) / 1_000_000f
                        val px = runCatching {
                            result.pixelForLatLng(LatLng(riderLoc.lat, riderLoc.lon))
                        }.getOrNull()
                        val rx = px?.x?.takeIf { it.isFinite() && it > 0f } ?: (DashSpec.WIDTH * 0.50f)
                        val ry = px?.y?.takeIf { it.isFinite() && it > 0f } ?: (height * RIDER_Y_FRACTION)
                        lastSnapshotTheme = snapTheme
                        latestFrame.set(RenderedMapFrame(result.bitmap, rx, ry))
                        recordMapFrame(MapRendererBackend.MAPLIBRE_SNAPSHOTTER, renderMs, "Snapshotter OK")
                        snapshotInFlight.set(false)
                        onMapFrameReady()
                    },
                    { error ->
                        Log.w("Kawahari/Dash", "Dash snapshot error: $error")
                        _stats.value = _stats.value.copy(statusNote = "Snapshot error: $error")
                        snapshotInFlight.set(false)
                    },
                )
            } catch (t: Throwable) {
                Log.w("Kawahari/Dash", "Dash snapshot exception: ${t.message}")
                _stats.value = _stats.value.copy(statusNote = "Snapshot exception: ${t.message}")
                snapshotInFlight.set(false)
            }
        }
    }

    // ---- Camera, Route Alignment & Geometry Helpers ----

    private fun resolveRiderLocation(state: RideState): GeoPoint =
        state.nav.snappedLocation
            ?: state.nav.currentLocation
            ?: state.nav.activeRoute?.geometry?.firstOrNull()
            ?: GeoPoint(46.8182, 8.2275)

    private fun effectiveSpeedKmh(state: RideState, loc: GeoPoint): Int =
        if (state.bike.timestampMs > 0L) state.bike.wheelSpeedKmh else (loc.speedMps * 3.6f).toInt()

    /**
     * Prepends the rider's current location onto the start of the displayed route polyline when
     * departing slightly off the nearest routable road node (e.g. driveway/parking lot within 150 m),
     * so the route line visibly begins right under the mini Kawasaki H2 SX icon.
     */
    private fun buildDashRouteGeometry(
        state: RideState,
        riderLoc: GeoPoint = resolveRiderLocation(state),
    ): List<GeoPoint> {
        val geom = state.nav.activeRoute?.geometry.orEmpty()
        if (geom.size < 2) return geom
        val distToStart = riderLoc.distanceMetersTo(geom.first())
        return if (!state.nav.isOffRoute && distToStart in 4.0..150.0) {
            listOf(riderLoc) + geom
        } else {
            geom
        }
    }

    private fun resolveTargetZoom(state: RideState, loc: GeoPoint, nowMs: Long = System.currentTimeMillis()): Double {
        val baseAuto = OfflineStyleLoader.autoZoomFor(
            speedKmh = effectiveSpeedKmh(state, loc),
            distanceToTurnMeters = state.nav.currentManeuver?.distanceMeters,
        )
        val offset = if (state.mapZoomOffset != 0f && nowMs < state.mapZoomOverrideUntilMs) {
            state.mapZoomOffset.toDouble()
        } else {
            0.0
        }
        return (baseAuto + offset).coerceIn(10.5, 18.5)
    }

    private fun buildCameraPosition(state: RideState, height: Int): CameraPosition {
        val loc = resolveRiderLocation(state)
        val zoom = resolveTargetZoom(state, loc)
        return buildPaddedCamera(
            lat = loc.lat,
            lon = loc.lon,
            bearing = loc.bearingDeg.toDouble(),
            zoom = zoom,
            height = height,
        )
    }

    private fun buildPaddedCamera(
        lat: Double,
        lon: Double,
        bearing: Double,
        zoom: Double,
        height: Int,
    ): CameraPosition {
        // topPadding = 0.52 * H places the focal target cleanly at y = (H + 0.52H)/2 = 0.76 * H,
        // giving 76% forward road visibility while locking the route line directly under the bike icon!
        val topPad = height * TOP_PADDING_FRACTION
        return CameraPosition.Builder()
            .target(LatLng(lat, lon))
            .zoom(zoom)
            .bearing(bearing)
            .tilt(35.0)
            .padding(0.0, topPad, 0.0, 0.0)
            .build()
    }

    private fun acquireReusableBitmap(width: Int, height: Int): Bitmap {
        val chosen = if (useBufferA) {
            if (reusableBufferA == null || reusableBufferA!!.width != width || reusableBufferA!!.height != height) {
                reusableBufferA = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            }
            reusableBufferA!!
        } else {
            if (reusableBufferB == null || reusableBufferB!!.width != width || reusableBufferB!!.height != height) {
                reusableBufferB = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            }
            reusableBufferB!!
        }
        useBufferA = !useBufferA
        return chosen
    }

    private fun acquireScratchPaddedBitmap(width: Int, height: Int): Bitmap {
        if (scratchPaddedBmp == null || scratchPaddedBmp!!.width != width || scratchPaddedBmp!!.height != height) {
            scratchPaddedBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }
        return scratchPaddedBmp!!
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
            pmTilesLoaded = pmTilesFile != null,
            mapRenderMs = renderMs,
            mapFps = currentMapFps,
            statusNote = note,
        )
    }

    private fun teardownEngines() {
        snapshotter?.cancel()
        snapshotter = null
        snapshotInFlight.set(false)
        lastSnapshotTheme = null
        lastSnapshotRouteId = null

        vdMapLibreMap = null
        vdStyleReady = false
        vdMapRenderedFrames = 0
        lastVdFrameNs = 0L
        vdStartedAtNs = 0L
        cameraNeedsForceSync = true
        lastCameraLat = Double.NaN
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

    private class CleanMapSnapshotter(
        context: Context,
        options: Options,
    ) : MapSnapshotter(context, options) {
        // OSM / OpenFreeMap copyright is credited in Settings -> About; keep the 864x320 TFT clutter-free.
        override fun addOverlay(mapSnapshot: MapSnapshot) = Unit
    }

    private class OffscreenMapPresentation(
        context: Context,
        display: Display,
        private val targetWidth: Int,
        private val targetHeight: Int,
        private val maxFps: Int,
        private val initialTheme: ResolvedTheme,
        private val initialCamera: CameraPosition,
        private val onMapReady: (MapLibreMap) -> Unit,
        private val onMapRenderedFrame: () -> Unit,
        private val onMapLoadFailed: (String) -> Unit,
    ) : Presentation(context, display) {

        private var mapView: MapView? = null

        override fun onCreate(savedInstanceState: android.os.Bundle?) {
            super.onCreate(savedInstanceState)
            val initialBg = DashPalette.forTheme(initialTheme).mapBg
            window?.setBackgroundDrawable(ColorDrawable(initialBg))

            val options = MapLibreMapOptions.createFromAttributes(context)
                .textureMode(true)
                .foregroundLoadColor(initialBg)
                .logoEnabled(false)
                .attributionEnabled(false)
                .compassEnabled(false)

            // Explicitly use targetWidth/targetHeight (never unqualified width/height inside View.apply,
            // which Kotlin resolves to View.getWidth()/getHeight() == 0!).
            val mv = MapView(context, options)
            mv.layoutParams = FrameLayout.LayoutParams(targetWidth, targetHeight)
            mv.addOnDidFailLoadingMapListener { msg -> onMapLoadFailed(msg) }
            mv.addOnDidFinishRenderingFrameListener(
                MapView.OnDidFinishRenderingFrameListener { _, _, _ ->
                    onMapRenderedFrame()
                },
            )

            val container = FrameLayout(context)
            container.layoutParams = ViewGroup.LayoutParams(targetWidth, targetHeight)
            container.setBackgroundColor(initialBg)
            container.addView(mv)
            setContentView(container)
            window?.setLayout(targetWidth, targetHeight)

            mv.onCreate(null)
            mv.onStart()
            mv.onResume()
            mv.setMaximumFps(maxFps)
            mv.getMapAsync { map ->
                map.uiSettings.isLogoEnabled = false
                map.uiSettings.isAttributionEnabled = false
                map.uiSettings.isCompassEnabled = false
                map.moveCamera(CameraUpdateFactory.newCameraPosition(initialCamera))
                onMapReady(map)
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

    companion object {
        internal const val RIDER_Y_FRACTION = 0.76f
        internal const val TOP_PADDING_FRACTION = 0.52 // (1 + 0.52) / 2 = 0.76
        private const val VD_WATCHDOG_NS = 2_500_000_000L
        private const val WATCHDOG_SNAP_INTERVAL_NS = 1_500_000_000L
        private const val ONLINE_ROUTE_SOURCE_ID = "kawahari-dash-route"
        private const val ONLINE_ROUTE_CASING_LAYER_ID = "kawahari-dash-route-casing"
        private const val ONLINE_ROUTE_LINE_LAYER_ID = "kawahari-dash-route-line"
        private const val OFFLINE_ROUTE_SOURCE_ID = "kawahari-route"

        internal fun lerpAngleDeg(current: Double, target: Double, alpha: Double): Double {
            var delta = (target - current) % 360.0
            if (delta > 180.0) delta -= 360.0
            if (delta < -180.0) delta += 360.0
            return if (abs(delta) < 0.15) target else (current + delta * alpha + 360.0) % 360.0
        }

        internal fun extrapolatePoint(origin: GeoPoint, distanceMeters: Double): GeoPoint {
            val rad = Math.toRadians(origin.bearingDeg.toDouble())
            val dLat = (distanceMeters * cos(rad)) / 111_320.0
            val cosLat = cos(Math.toRadians(origin.lat)).coerceAtLeast(1e-6)
            val dLon = (distanceMeters * sin(rad)) / (111_320.0 * cosLat)
            return origin.copy(lat = origin.lat + dLat, lon = origin.lon + dLon)
        }
    }
}
