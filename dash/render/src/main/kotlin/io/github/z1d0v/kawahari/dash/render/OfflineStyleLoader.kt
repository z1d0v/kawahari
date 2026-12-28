package io.github.z1d0v.kawahari.dash.render

import android.content.Context
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ResolvedTheme
import java.io.File

/**
 * Builds Kawahari's automotive TFT-calibrated MapLibre style JSONs (Day / Night / Sun) for BOTH:
 *  - Offline local `.pmtiles` (`pmtiles://file://...`, zero network required), AND
 *  - Online OpenFreeMap planet vector tiles (`https://tiles.openfreemap.org/planet` + Noto Sans Bold glyphs).
 *
 * Ensures Day never clips to white, Night renders luminous cased streets against midnight navy,
 * and Sun delivers a distinct direct-sunlight high-contrast chart.
 */
object OfflineStyleLoader {

    private const val ONLINE_TILEJSON_URL = "https://tiles.openfreemap.org/planet"
    private const val ONLINE_GLYPHS_URL = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"

    fun buildStyleJson(
        context: Context,
        theme: ResolvedTheme,
        pmTilesFile: File,
        routeGeometry: List<GeoPoint> = emptyList(),
    ): String = buildDashStyleJson(context, theme, pmTilesFile, routeGeometry)

    fun buildDashStyleJson(
        context: Context,
        theme: ResolvedTheme,
        pmTilesFile: File?,
        routeGeometry: List<GeoPoint> = emptyList(),
        routeLineHex: String? = null,
        routeCasingHex: String? = null,
    ): String {
        val assetName = when (theme) {
            ResolvedTheme.NIGHT -> "styles/kawahari-night.json"
            ResolvedTheme.DAY -> "styles/kawahari-day.json"
            ResolvedTheme.SUN_HIGH_CONTRAST -> "styles/kawahari-sun.json"
        }
        val template = context.assets.open(assetName).bufferedReader().use { it.readText() }
        return transformStyleJson(
            template = template,
            theme = theme,
            pmTilesPath = pmTilesFile?.absolutePath,
            routeGeometry = routeGeometry,
            routeLineHex = routeLineHex,
            routeCasingHex = routeCasingHex,
        )
    }

    internal fun transformStyleJson(
        template: String,
        theme: ResolvedTheme,
        pmTilesPath: String?,
        routeGeometry: List<GeoPoint> = emptyList(),
        routeLineHex: String? = null,
        routeCasingHex: String? = null,
    ): String {
        var json = if (pmTilesPath != null) {
            template.replace("__PMTILES_PATH__", pmTilesPath)
        } else {
            injectOnlineVectorSourceAndLabels(template, theme)
        }

        if (routeGeometry.size >= 2) {
            val geoJson = MapGeoJson.buildLineFeatureCollection(routeGeometry, maxVertices = 600)
            json = json.replace(
                """{ "type": "FeatureCollection", "features": [] }""",
                geoJson,
            )
        }
        if (routeLineHex != null) {
            json = json
                .replace("\"line-color\": \"#1EA7FF\"", "\"line-color\": \"$routeLineHex\"")
                .replace("\"line-color\": \"#2DB8FF\"", "\"line-color\": \"$routeLineHex\"")
                .replace("\"line-color\": \"#00B4FF\"", "\"line-color\": \"$routeLineHex\"")
        }
        if (routeCasingHex != null) {
            json = json
                .replace("\"line-color\": \"#061E3A\"", "\"line-color\": \"$routeCasingHex\"")
                .replace("\"line-color\": \"#041528\"", "\"line-color\": \"$routeCasingHex\"")
        }
        return json
    }

    private fun injectOnlineVectorSourceAndLabels(template: String, theme: ResolvedTheme): String {
        val (textColor, haloColor) = when (theme) {
            ResolvedTheme.NIGHT -> "#E6F0FA" to "#08101A"
            ResolvedTheme.DAY -> "#1D2A38" to "#F5F8FB"
            ResolvedTheme.SUN_HIGH_CONTRAST -> "#0A1016" to "#FFFFFF"
        }
        val onlineLabelLayers = """
    {
      "id": "road-label",
      "type": "symbol",
      "source": "openmaptiles",
      "source-layer": "transportation_name",
      "minzoom": 13,
      "layout": {
        "symbol-placement": "line",
        "text-field": ["coalesce", ["get", "name:latin"], ["get", "name"]],
        "text-font": ["Noto Sans Bold"],
        "text-size": ["interpolate", ["linear"], ["zoom"], 13, 12, 16, 15],
        "text-rotation-alignment": "map"
      },
      "paint": {
        "text-color": "$textColor",
        "text-halo-color": "$haloColor",
        "text-halo-width": 2.0
      }
    },
    {
      "id": "place-label",
      "type": "symbol",
      "source": "openmaptiles",
      "source-layer": "place",
      "filter": ["in", "class", "city", "town", "village", "suburb", "neighbourhood"],
      "layout": {
        "text-field": ["coalesce", ["get", "name:latin"], ["get", "name"]],
        "text-font": ["Noto Sans Bold"],
        "text-size": ["interpolate", ["linear"], ["zoom"], 8, 13, 15, 17],
        "text-max-width": 8
      },
      "paint": {
        "text-color": "$textColor",
        "text-halo-color": "$haloColor",
        "text-halo-width": 2.2
      }
    },"""

        return template
            .replace("pmtiles://file://__PMTILES_PATH__", ONLINE_TILEJSON_URL)
            .replaceFirst(
                "\"sources\": {",
                "\"glyphs\": \"$ONLINE_GLYPHS_URL\",\n  \"sources\": {",
            )
            .replaceFirst(
                "    {\n      \"id\": \"route-casing\",",
                "$onlineLabelLayers\n    {\n      \"id\": \"route-casing\",",
            )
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
