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
import io.github.z1d0v.kawahari.nav.data.SharedDestination
import io.github.z1d0v.kawahari.nav.data.SqliteFtsGeocoder
import io.github.z1d0v.kawahari.nav.data.SqliteHazardRepository
import io.github.z1d0v.kawahari.nav.engine.GuidanceEngine
import io.github.z1d0v.kawahari.nav.engine.InputController
import io.github.z1d0v.kawahari.service.AppUpdateManager
import io.github.z1d0v.kawahari.service.GnssLocationSource
import io.github.z1d0v.kawahari.service.PlacesStore
import io.github.z1d0v.kawahari.service.PlanStore
import io.github.z1d0v.kawahari.service.PreferencesStore
import io.github.z1d0v.kawahari.service.RideRecorder
import io.github.z1d0v.kawahari.service.SavedRidesStore
import io.github.z1d0v.kawahari.service.VoiceGuidanceEngine
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicReference

sealed interface IncomingSharePayload {
    data class Destination(val dest: SharedDestination) : IncomingSharePayload
    data class Gpx(val parsed: ParsedGpxRoute) : IncomingSharePayload
}

class AppContainer(app: Application) {
    private val packsRoot = File(app.filesDir, "packs")

    val dashLink = DirectBikeLinkClient(app)
    val inputMapper = InputMapper()
    val inputController = InputController()
    val guidanceEngine = GuidanceEngine()

    val mapPackManager = MapPackManager(packsRoot)
    val mapPackDownloader = MapPackDownloader(packsRoot)
    val appUpdateManager = AppUpdateManager(app)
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
    val voiceGuidance = VoiceGuidanceEngine(app)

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
        targetMapFps = 5,
        onMapFrameReady = {
            if (::framePipeline.isInitialized) {
                framePipeline.notifyMapFrameReady()
            }
        },
    )

    init {
        // Warm up the bundled 22,907-place Monodrive in-RAM index asynchronously (~25 ms) at launch
        Thread({
            bundledPlaceIndexRef.set(MonodrivePlaceIndex.loadFromAsset(app))
        }, "kawahari-monodrive-idx").apply {
            isDaemon = true
            start()
        }
        framePipeline = DashFramePipeline(
            renderer = DashCanvasRenderer(mapLayer = mapLibreLayer, context = app),
            onEncodedFrame = { jpeg, length -> dashLink.sendFrame(jpeg, length) },
        )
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
        container = AppContainer(this)
    }
}
