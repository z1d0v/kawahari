package io.github.z1d0v.kawahari.dash.render

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.AppLanguage
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.MenuState
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import io.github.z1d0v.kawahari.core.model.RideState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapGeoJsonTest {

    @Test
    fun emptyInputsReturnCanonicalEmptyFeatureCollection() {
        assertEquals(MapGeoJson.EMPTY_FEATURE_COLLECTION, MapGeoJson.buildPointFeatureCollection(null))
        assertEquals(MapGeoJson.EMPTY_FEATURE_COLLECTION, MapGeoJson.buildPointsFeatureCollection(emptyList()))
        assertEquals(
            MapGeoJson.EMPTY_FEATURE_COLLECTION,
            MapGeoJson.buildLineFeatureCollection(listOf(GeoPoint(46.8182, 8.2275))),
        )
        assertEquals(MapGeoJson.EMPTY_FEATURE_COLLECTION, MapGeoJson.buildMultiLineFeatureCollection(emptyList()))
    }

    @Test
    fun pointAndLineBuildersPreserveLonLatOrderAndEndpoints() {
        val start = GeoPoint(46.6570, 8.5910)
        val end = GeoPoint(46.5590, 8.3410)
        val pointJson = MapGeoJson.buildPointFeatureCollection(start, rotationDeg = 135.5f)
        assertTrue(pointJson.contains("\"rot\":135.5"))
        assertTrue(pointJson.contains("[8.591000,46.657000]"))

        val dense = (0..1000).map { idx ->
            val t = idx / 1000.0
            GeoPoint(
                lat = start.lat + (end.lat - start.lat) * t,
                lon = start.lon + (end.lon - start.lon) * t,
            )
        }
        val lineJson = MapGeoJson.buildLineFeatureCollection(dense, maxVertices = 100)
        assertTrue(lineJson.contains("[8.59100,46.65700]"))
        assertTrue(lineJson.contains("[8.34100,46.55900]"))
    }

    @Test
    fun cameraGlideAngleLerpWrapsCleanlyAcrossNorth() {
        val cw = MapLibreOffscreenLayer.lerpAngleDeg(current = 350.0, target = 10.0, alpha = 0.5)
        assertEquals(0.0, cw, 0.01)

        val ccw = MapLibreOffscreenLayer.lerpAngleDeg(current = 10.0, target = 350.0, alpha = 0.25)
        assertEquals(5.0, ccw, 0.01)

        val snapped = MapLibreOffscreenLayer.lerpAngleDeg(current = 180.0, target = 180.05, alpha = 0.25)
        assertEquals(180.05, snapped, 0.001)
    }

    @Test
    fun deadReckoningExtrapolatesNorthAndEastAccurately() {
        val originNorth = GeoPoint(lat = 46.8000, lon = 8.2000, bearingDeg = 0f, speedMps = 20f)
        val movedNorth = MapLibreOffscreenLayer.extrapolatePoint(originNorth, distanceMeters = 111.32)
        assertEquals(46.8010, movedNorth.lat, 0.0001)
        assertEquals(8.2000, movedNorth.lon, 0.0001)

        val originEast = GeoPoint(lat = 46.8000, lon = 8.2000, bearingDeg = 90f, speedMps = 20f)
        val movedEast = MapLibreOffscreenLayer.extrapolatePoint(originEast, distanceMeters = 100.0)
        assertEquals(46.8000, movedEast.lat, 0.0001)
        assertTrue(movedEast.lon > originEast.lon)
        assertEquals(100.0, originEast.distanceMetersTo(movedEast), 2.5)
    }

    @Test
    fun motionAdaptiveJpegQualityDropsWhenMovingAndSharpensWhenStopped() {
        val movingOnBike = RideState(
            bike = BikeTelemetry(wheelSpeedKmh = 65, timestampMs = 1_000L),
            menu = MenuState(screen = DashScreen.GUIDANCE),
        )
        assertEquals(DashSpec.JPEG_QUALITY_MAP_MOTION, DashFramePipeline.selectJpegQuality(movingOnBike))

        val stoppedAtLight = RideState(
            bike = BikeTelemetry(wheelSpeedKmh = 0, timestampMs = 1_000L),
            nav = NavState(currentLocation = GeoPoint(46.8, 8.2, speedMps = 0f)),
            menu = MenuState(screen = DashScreen.GUIDANCE),
        )
        assertEquals(DashSpec.JPEG_QUALITY_MAP_STATIC, DashFramePipeline.selectJpegQuality(stoppedAtLight))

        val menuScreen = RideState(
            bike = BikeTelemetry(wheelSpeedKmh = 40, timestampMs = 1_000L),
            menu = MenuState(screen = DashScreen.QUICK_ACTIONS),
        )
        assertEquals(DashSpec.JPEG_QUALITY_MENU, DashFramePipeline.selectJpegQuality(menuScreen))
    }

    @Test
    fun bundledDashStyleTemplatesProduceValidOnlineAndOfflineJson() {
        val styleFiles = mapOf(
            ResolvedTheme.DAY to "kawahari-day.json",
            ResolvedTheme.NIGHT to "kawahari-night.json",
            ResolvedTheme.SUN_HIGH_CONTRAST to "kawahari-sun.json",
        )
        val sampleRoute = listOf(GeoPoint(47.3769, 8.5417), GeoPoint(47.3810, 8.5480))
        val assetsDir = File("src/main/assets/styles")

        for ((theme, fileName) in styleFiles) {
            val template = File(assetsDir, fileName).readText()

            // Online mode: OpenFreeMap TileJSON + Noto Sans Bold glyphs + coalesce street/place labels
            val onlineJson = OfflineStyleLoader.transformStyleJson(
                template = template,
                theme = theme,
                pmTilesPath = null,
                routeGeometry = sampleRoute,
                routeLineHex = "#34D844",
                routeCasingHex = "#082910",
            )
            assertFalse("Unreplaced placeholder in $fileName", onlineJson.contains("__PMTILES_PATH__"))
            val onlineRoot = JSONObject(onlineJson)
            assertEquals("https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf", onlineRoot.getString("glyphs"))
            val onlineUrl = onlineRoot.getJSONObject("sources").getJSONObject("openmaptiles").getString("url")
            assertEquals("https://tiles.openfreemap.org/planet", onlineUrl)
            assertTrue("Expected custom route color in $fileName", onlineJson.contains("#34D844"))
            assertTrue("Expected road-label layer in $fileName", onlineJson.contains("\"id\": \"road-label\""))
            assertTrue("Expected coalesce label expression in $fileName", onlineJson.contains("\"coalesce\""))

            // Offline PMTiles mode: preserves pmtiles://file:// scheme cleanly
            val offlineJson = OfflineStyleLoader.transformStyleJson(
                template = template,
                theme = theme,
                pmTilesPath = "/data/packs/sample/map.pmtiles",
                routeGeometry = sampleRoute,
            )
            val offlineRoot = JSONObject(offlineJson)
            val offlineUrl = offlineRoot.getJSONObject("sources").getJSONObject("openmaptiles").getString("url")
            assertEquals("pmtiles://file:///data/packs/sample/map.pmtiles", offlineUrl)
        }

        // Localized Japanese & German labels + custom CDN tile/glyph endpoints
        val dayTemplate = File(assetsDir, "kawahari-day.json").readText()
        val jaJson = OfflineStyleLoader.transformStyleJson(
            template = dayTemplate,
            theme = ResolvedTheme.DAY,
            pmTilesPath = null,
            language = AppLanguage.JA,
            onlineTileJsonUrl = "https://tiles.example.com/planet",
            onlineGlyphsUrl = "https://tiles.example.com/fonts/{fontstack}/{range}.pbf",
        )
        assertTrue(jaJson.contains(""""name:ja""""))
        assertTrue(jaJson.contains("https://tiles.example.com/planet"))
        assertTrue(jaJson.contains("https://tiles.example.com/fonts/{fontstack}/{range}.pbf"))

        val deJson = OfflineStyleLoader.transformStyleJson(
            template = dayTemplate,
            theme = ResolvedTheme.DAY,
            pmTilesPath = null,
            language = AppLanguage.DE,
        )
        assertTrue(deJson.contains(""""name:de""""))
    }
}
