package io.github.z1d0v.kawahari

import android.app.Application
import io.github.z1d0v.kawahari.dash.link.DirectBikeLinkClient
import io.github.z1d0v.kawahari.dash.link.InputMapper
import io.github.z1d0v.kawahari.dash.render.DashCanvasRenderer
import io.github.z1d0v.kawahari.dash.render.DashFramePipeline
import io.github.z1d0v.kawahari.dash.render.MapLibreOffscreenLayer
import io.github.z1d0v.kawahari.dash.render.SpikeTelemetryLogger
import io.github.z1d0v.kawahari.nav.data.BRouterOfflineRouter
import io.github.z1d0v.kawahari.nav.data.FuelStopRepository
import io.github.z1d0v.kawahari.nav.data.HybridOsmGeocoder
import io.github.z1d0v.kawahari.nav.data.MapPackDownloader
import io.github.z1d0v.kawahari.nav.data.MapPackManager
import io.github.z1d0v.kawahari.nav.data.MonodrivePlaceIndex
import io.github.z1d0v.kawahari.nav.data.OfflineGeocoder
import io.github.z1d0v.kawahari.nav.data.OfflineRouter
import io.github.z1d0v.kawahari.nav.data.ParsedGpxRoute
import io.github.z1d0v.kawahari.nav.data.RegionCatalog
import io.github.z1d0v.kawahari.nav.data.ServiceEndpoints
import io.github.z1d0v.kawahari.nav.data.SharedDestination
import io.github.z1d0v.kawahari.nav.data.SqliteFtsGeocoder
import io.github.z1d0v.kawahari.nav.data.SqliteHazardRepository
import io.github.z1d0v.kawahari.nav.engine.GuidanceEngine
import io.github.z1d0v.kawahari.nav.engine.InputController
import io.github.z1d0v.kawahari.service.BikeCompanionHelper
import io.github.z1d0v.kawahari.service.CompassHeadingSource
import io.github.z1d0v.kawahari.service.CrashReportStore
import io.github.z1d0v.kawahari.service.GnssLocationSource
import io.github.z1d0v.kawahari.service.PlacesStore
import io.github.z1d0v.kawahari.service.PlanStore
import io.github.z1d0v.kawahari.service.PreferencesStore
import io.github.z1d0v.kawahari.service.RideRecorder
import io.github.z1d0v.kawahari.service.SavedRidesStore
import io.github.z1d0v.kawahari.service.VoiceGuidanceEngine
import io.github.z1d0v.kawahari.service.WalkHapticCuePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

sealed interface IncomingSharePayload {
    data class Destination(val dest: SharedDestination) : IncomingSharePayload
    data class Gpx(val parsed: ParsedGpxRoute) : IncomingSharePayload
}

class AppContainer(app: Application) {
    private val packsRoot = File(app.filesDir, "packs")

    val serviceEndpoints = ServiceEndpoints(
        photonBaseUrl = BuildConfig.KAWAHARI_PHOTON_URL,
        allowPublicCommunityFallback = BuildConfig.ALLOW_PUBLIC_FALLBACK,
        routingTilesBaseUrl = BuildConfig.KAWAHARI_ROUTING_CDN_URL,
        packCatalogUrl = BuildConfig.KAWAHARI_PACK_CATALOG_URL,
        onlineTileJsonUrl = BuildConfig.KAWAHARI_TILES_URL,
        onlineGlyphsUrl = BuildConfig.KAWAHARI_GLYPHS_URL,
        userAgent = "Kawahari-Android/${BuildConfig.VERSION_NAME} (+https://github.com/z1d0v/kawahari)",
    )

    val dashLink = DirectBikeLinkClient(app)
    val inputMapper = InputMapper()
    val inputController = InputController()
    val guidanceEngine = GuidanceEngine()

    val mapPackManager = MapPackManager(packsRoot)
    val mapPackDownloader = MapPackDownloader(packsRoot, endpoints = serviceEndpoints)
    val preferencesStore = PreferencesStore(app)
    val placesStore = PlacesStore(File(app.filesDir, "places-memory.json"))
    val planStore = PlanStore(File(app.filesDir, "active-plan.json"))
    val savedRidesStore = SavedRidesStore(File(app.filesDir, "saved-rides.json"))
    val rideRecorder = RideRecorder(
        historyFile = File(app.filesDir, "ride-history.json"),
        logsDir = File(app.filesDir, "ride-logs"),
    )
    val pendingShare = MutableStateFlow<IncomingSharePayload?>(null)
    val gnssLocation = GnssLocationSource(app)
    val compassHeading = CompassHeadingSource(app)
    val walkHaptics = WalkHapticCuePlayer(app)
    val voiceGuidance = VoiceGuidanceEngine(app)

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialMapAutoDownloadStarted = AtomicBoolean(false)
    private val bundledPlaceIndexRef = AtomicReference(MonodrivePlaceIndex.empty())
    private val sqliteGeocoder = SqliteFtsGeocoder(
        dbFilesProvider = { mapPackManager.allSearchDbFiles() },
    )

    val offlineRouter: OfflineRouter = BRouterOfflineRouter(
        context = app,
        segmentsDirProvider = { mapPackManager.firstAvailableRoutingDir() },
    )
    val offlineGeocoder: OfflineGeocoder = HybridOsmGeocoder(
        offlineGeocoder = sqliteGeocoder,
        bundledIndexProvider = { bundledPlaceIndexRef.get() },
        hotRingSearch = { q, lim, near, biz -> sqliteGeocoder.searchHotRingInstant(q, lim, near, biz) },
        endpoints = serviceEndpoints,
        languageProvider = { preferencesStore.load().appLanguage },
    )
    val hazardRepository = SqliteHazardRepository(
        dbFilesProvider = { mapPackManager.allHazardsDbFiles() },
    )
    val fuelStopRepository = FuelStopRepository(
        searchDbFilesProvider = { mapPackManager.allSearchDbFiles() },
    )

    lateinit var framePipeline: DashFramePipeline
        private set

    val mapLibreLayer = MapLibreOffscreenLayer(
        appContext = app,
        targetMapFps = 60,
        onMapFrameReady = {
            if (::framePipeline.isInitialized) {
                framePipeline.notifyMapFrameReady()
            }
        },
    )

    init {
        mapLibreLayer.setOnlineTileEndpoints(
            tileJsonUrl = serviceEndpoints.onlineTileJsonUrl,
            glyphsUrl = serviceEndpoints.onlineGlyphsUrl,
        )
        // Re-arm Android CompanionDeviceManager presence observation (if already associated)
        // so the OS wakes Kawahari automatically on ignition even when phone is locked & app closed.
        BikeCompanionHelper.ensureObservingPresence(app)
        // Warm up the in-RAM index holder (populated lazily if a custom place index is loaded)
        framePipeline = DashFramePipeline(
            renderer = DashCanvasRenderer(mapLayer = mapLibreLayer, context = app),
            onEncodedFrame = { jpeg, length -> dashLink.sendFrame(jpeg, length) },
            onActiveChanged = { active -> mapLibreLayer.setStreamingActive(active) },
            onStreamTelemetry = { msg -> dashLink.logDiagnostic(msg) },
        )
        // Fresh-install zero-tap experience: as soon as the first GPS fix identifies the rider's
        // region and no offline routing pack is installed yet, automatically start downloading it.
        backgroundScope.launch {
            gnssLocation.location.filterNotNull().collect { loc ->
                if (initialMapAutoDownloadStarted.get()) return@collect
                if (mapPackManager.firstAvailableRoutingDir() != null) {
                    initialMapAutoDownloadStarted.set(true)
                    return@collect
                }
                val region = RegionCatalog.detectRegion(loc) ?: return@collect
                if (mapPackManager.statusFor(region).hasRouting) {
                    initialMapAutoDownloadStarted.set(true)
                    return@collect
                }
                if (initialMapAutoDownloadStarted.compareAndSet(false, true)) {
                    if (!mapPackDownloader.progress.value.active) {
                        mapPackDownloader.downloadRegion(region)
                    }
                }
            }
        }
    }

    val spikeLogger = SpikeTelemetryLogger(
        context = app,
        metricsProvider = { framePipeline.metrics.value },
        mapStatsProvider = { mapLibreLayer.stats.value },
    )

    val rideController = RideController(
        dashLink = dashLink,
        inputMapper = inputMapper,
        inputController = inputController,
        guidanceEngine = guidanceEngine,
        offlineRouter = offlineRouter,
        hazardRepository = hazardRepository,
        fuelStopRepository = fuelStopRepository,
        gnssLocation = gnssLocation,
        voiceGuidance = voiceGuidance,
        walkHaptics = walkHaptics,
        preferencesStore = preferencesStore,
        placesStore = placesStore,
        planStore = planStore,
        rideRecorder = rideRecorder,
        framePipeline = framePipeline,
        mapLibreLayer = mapLibreLayer,
        mapPackManager = mapPackManager,
        spikeLogger = spikeLogger,
    )
}

class KawahariApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReportStore.install(this)
        container = AppContainer(this)
    }
}
