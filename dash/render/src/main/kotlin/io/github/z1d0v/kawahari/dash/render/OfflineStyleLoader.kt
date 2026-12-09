package io.github.z1d0v.kawahari.dash.render

import android.content.Context
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import java.io.File
import java.util.Locale

/**
 * Loads bundled offline MapLibre style JSONs (Day / Night / Sun) and binds them to a local
 * PMTiles file plus an optional active route GeoJSON polyline. Zero network access required.
 */
object OfflineStyleLoader {

    fun buildStyleJson(
        context: Context,
        theme: ResolvedTheme,
        pmTilesFile: File,
        routeGeometry: List<GeoPoint> = emptyList(),
    ): String {
        val assetName = when (theme) {
            ResolvedTheme.NIGHT -> "styles/kawahari-night.json"
            ResolvedTheme.DAY -> "styles/kawahari-day.json"
            ResolvedTheme.SUN_HIGH_CONTRAST -> "styles/kawahari-sun.json"
        }
        val template = context.assets.open(assetName).bufferedReader().use { it.readText() }
        var json = template.replace("__PMTILES_PATH__", pmTilesFile.absolutePath)

        if (routeGeometry.size >= 2) {
            val coords = routeGeometry.joinToString(",") { pt ->
                String.format(Locale.US, "[%.6f,%.6f]", pt.lon, pt.lat)
            }
            val geoJson =
                """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[$coords]}}]}"""
            json = json.replace(
                """{ "type": "FeatureCollection", "features": [] }""",
                geoJson,
            )
        }
        return json
    }

    /**
     * Auto-zoom curve from handover Section 6.9:
     *   > 90 km/h -> 14.0, 50..90 -> 15.0, < 50 -> 16.0, approaching turn (<= 150 m) -> 17.0.
     */
    fun autoZoomFor(speedKmh: Int, distanceToTurnMeters: Int?): Double {
        val base = when {
            speedKmh > 90 -> 14.0
            speedKmh >= 50 -> 15.0
            else -> 16.0
        }
        return if (distanceToTurnMeters != null && distanceToTurnMeters <= 150) {
            maxOf(base, 17.0)
        } else {
            base
        }
    }
}
