package io.github.z1d0v.kawahari.dash.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.z1d0v.kawahari.core.model.DashThemeMode
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.LinkStatus
import io.github.z1d0v.kawahari.core.model.Maneuver
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.core.model.RideState
import io.github.z1d0v.kawahari.core.model.RouteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/**
 * On-device GPU regression test for the 864x320 Kawasaki H2 SX TFT VirtualDisplay renderer:
 * verifies MapView renders full-size (never 0x0), switches cleanly across Day / Night / Sun
 * while stationary at 0 km/h (even with phone locked), and never falls back to a blank window.
 */
@RunWith(AndroidJUnit4::class)
class DashMapRendererInstrumentedTest {

    private val tag = "KawahariDashGpuTest"

    @Test
    fun virtualDisplayRendersDistinctDayNightSunMapsWhileStationary() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val framesReady = AtomicInteger(0)
        val layer = MapLibreOffscreenLayer(
            appContext = ctx,
            targetMapFps = 60,
            onMapFrameReady = { framesReady.incrementAndGet() },
        )
        val renderer = DashCanvasRenderer(mapLayer = layer, context = ctx)

        // Zurich city center route (0 km/h parked)
        val route = PlannedRoute(
            id = "verify-route-1",
            title = "Bahnhofstrasse",
            profile = RouteProfile.FASTEST,
            waypoints = listOf(GeoPoint(47.3769, 8.5417), GeoPoint(47.3815, 8.5485)),
            geometry = listOf(
                GeoPoint(47.3769, 8.5417),
                GeoPoint(47.3782, 8.5435),
                GeoPoint(47.3798, 8.5460),
                GeoPoint(47.3815, 8.5485),
            ),
            steps = emptyList(),
            totalDistanceMeters = 7200,
            estimatedDurationSec = 540,
        )
        val baseNav = NavState(
            activeRoute = route,
            currentLocation = GeoPoint(47.3769, 8.5417, bearingDeg = 42f, speedMps = 0f),
            snappedLocation = GeoPoint(47.3769, 8.5417, bearingDeg = 42f, speedMps = 0f),
            currentManeuver = Maneuver(
                type = ManeuverType.LEFT,
                distanceMeters = 120,
                streetName = "Bahnhofstrasse",
                thenDistanceMeters = 60,
            ),
            remainingDistanceMeters = 7200,
            etaEpochMs = System.currentTimeMillis() + 540_000L,
        )

        layer.configure(MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY, null)
        layer.setStreamingActive(true)

        val mapBmp = Bitmap.createBitmap(DashSpec.WIDTH, DashSpec.HEIGHT, Bitmap.Config.ARGB_8888)
        val mapCanvas = Canvas(mapBmp)
        val hudBmp = Bitmap.createBitmap(DashSpec.WIDTH, DashSpec.HEIGHT, Bitmap.Config.ARGB_8888)
        val hudCanvas = Canvas(hudBmp)

        fun renderAndMeasure(name: String, mode: DashThemeMode, resolved: ResolvedTheme): Pair<Int, Double> {
            val state = RideState(
                linkStatus = LinkStatus.CONNECTED,
                nav = baseNav,
                themeMode = mode,
                resolvedTheme = resolved,
            )
            val palette = DashPalette.forTheme(resolved)
            layer.drawMap(mapCanvas, DashSpec.WIDTH, DashSpec.HEIGHT, state, palette)
            // Wait up to 4.5 s for VirtualDisplay GPU tiles + labels to settle
            Thread.sleep(4500)
            layer.drawMap(mapCanvas, DashSpec.WIDTH, DashSpec.HEIGHT, state, palette)
            renderer.render(hudCanvas, state)

            val (uniq, luma) = measureBitmap(mapBmp)
            Log.i(tag, "$name => backend=${layer.stats.value.backend} frames=${framesReady.get()} uniq=$uniq luma=${"%.1f".format(luma)}")
            return uniq to luma
        }

        val (nightUniq, nightLuma) = renderAndMeasure("night", DashThemeMode.NIGHT, ResolvedTheme.NIGHT)
        val (dayUniq, dayLuma) = renderAndMeasure("day", DashThemeMode.DAY, ResolvedTheme.DAY)
        val (sunUniq, sunLuma) = renderAndMeasure("sun", DashThemeMode.SUN_HIGH_CONTRAST, ResolvedTheme.SUN_HIGH_CONTRAST)

        val finalBackend = layer.stats.value.backend
        layer.release()
        mapBmp.recycle()
        hudBmp.recycle()

        assertEquals("Expected live VirtualDisplay GPU backend (not Snapshotter fallback)", MapRendererBackend.MAPLIBRE_VIRTUAL_DISPLAY, finalBackend)
        assertTrue("Expected rich Night vector map (uniq=$nightUniq)", nightUniq >= 15)
        assertTrue("Expected rich Day vector map (uniq=$dayUniq)", dayUniq >= 15)
        assertTrue("Expected rich Sun vector map (uniq=$sunUniq)", sunUniq >= 15)
        assertTrue("Expected Day ($dayLuma) clearly brighter than Night ($nightLuma)", dayLuma > nightLuma + 60.0)
        assertTrue("Expected Sun ($sunLuma) clearly brighter than Night ($nightLuma)", sunLuma > nightLuma + 60.0)
    }

    private fun measureBitmap(bmp: Bitmap): Pair<Int, Double> {
        val uniq = HashSet<Int>()
        var sumLuma = 0.0
        var count = 0
        val stepX = (bmp.width / 36).coerceAtLeast(1)
        val stepY = (bmp.height / 16).coerceAtLeast(1)
        for (y in 0 until bmp.height step stepY) {
            for (x in 0 until bmp.width step stepX) {
                val px = bmp.getPixel(x, y)
                uniq.add(px)
                sumLuma += 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
                count++
            }
        }
        return uniq.size to (sumLuma / count.coerceAtLeast(1))
    }
}
