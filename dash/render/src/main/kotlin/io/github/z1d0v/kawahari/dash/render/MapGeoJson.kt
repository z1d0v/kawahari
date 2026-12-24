package io.github.z1d0v.kawahari.dash.render

import io.github.z1d0v.kawahari.core.model.GeoPoint
import java.util.Locale

/**
 * Canonical MapLibre style URLs and fast, allocation-conscious GeoJSON FeatureCollection builders
 * shared across the H2 SX offscreen renderer, interactive planning map, and live turn-by-turn HUD.
 */
object MapGeoJson {

    const val ONLINE_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
    const val ONLINE_LIGHT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
    const val EMPTY_FEATURE_COLLECTION = """{"type":"FeatureCollection","features":[]}"""

    fun onlineStyleUrl(isDark: Boolean): String =
        if (isDark) ONLINE_DARK_STYLE_URL else ONLINE_LIGHT_STYLE_URL

    fun buildPointFeatureCollection(pt: GeoPoint?, rotationDeg: Float? = null): String {
        if (pt == null) return EMPTY_FEATURE_COLLECTION
        val props = if (rotationDeg != null) {
            String.format(Locale.US, """{"rot":%.1f}""", rotationDeg)
        } else {
            "{}"
        }
        return String.format(
            Locale.US,
            """{"type":"FeatureCollection","features":[{"type":"Feature","properties":%s,"geometry":{"type":"Point","coordinates":[%.6f,%.6f]}}]}""",
            props,
            pt.lon,
            pt.lat,
        )
    }

    fun buildPointsFeatureCollection(pts: List<GeoPoint>): String {
        if (pts.isEmpty()) return EMPTY_FEATURE_COLLECTION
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

    fun buildLineFeatureCollection(geometry: List<GeoPoint>, maxVertices: Int = 400): String {
        if (geometry.size < 2) return EMPTY_FEATURE_COLLECTION
        val coords = encodeDownsampledCoords(geometry, maxVertices)
        return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":$coords}}]}"""
    }

    fun buildMultiLineFeatureCollection(
        geometries: List<List<GeoPoint>>,
        maxVerticesPerLine: Int = 350,
    ): String {
        if (geometries.isEmpty()) return EMPTY_FEATURE_COLLECTION
        val features = geometries.mapNotNull { geom ->
            if (geom.size < 2) return@mapNotNull null
            val coords = encodeDownsampledCoords(geom, maxVerticesPerLine)
            """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":$coords}}"""
        }
        if (features.isEmpty()) return EMPTY_FEATURE_COLLECTION
        return """{"type":"FeatureCollection","features":[${features.joinToString(",")}]}"""
    }

    private fun encodeDownsampledCoords(geometry: List<GeoPoint>, maxVertices: Int): String {
        val step = (geometry.size / maxVertices.coerceAtLeast(2)).coerceAtLeast(1)
        return buildString(geometry.size.coerceAtMost(maxVertices + 2) * 22) {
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
    }
}
