package io.github.z1d0v.kawahari.dash.render

import io.github.z1d0v.kawahari.core.model.GeoPoint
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
}
