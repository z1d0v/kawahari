package io.github.z1d0v.kawahari.dash.render

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.MenuState
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.RideState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
