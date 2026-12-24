package io.github.z1d0v.kawahari.ui.map

import io.github.z1d0v.kawahari.dash.render.MapGeoJson
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

internal const val SRC_ALT_ROUTES = "kawahari-alt-routes"
internal const val SRC_SEL_ROUTE = "kawahari-sel-route"
internal const val SRC_USER_LOC = "kawahari-user-loc"
internal const val SRC_DEST_PIN = "kawahari-dest-pin"
internal const val SRC_VIA_PINS = "kawahari-via-pins"

internal fun ensureOverlayLayers(
    style: Style,
    isDarkTheme: Boolean = true,
    routeLineHex: String = "#1EA7FF",
    routeCasingHex: String = "#061E3A",
) {
    style.addImage(IMG_COMPASS_CONE, getCachedCompassConeBitmap(isDarkTheme))
    if (style.getSource(SRC_ALT_ROUTES) == null) {
        style.addSource(GeoJsonSource(SRC_ALT_ROUTES, MapGeoJson.EMPTY_FEATURE_COLLECTION))
        style.addLayer(
            LineLayer("layer-alt-routes", SRC_ALT_ROUTES).withProperties(
                PropertyFactory.lineColor("#6D8FA8"),
                PropertyFactory.lineOpacity(0.55f),
                PropertyFactory.lineWidth(4.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getSource(SRC_SEL_ROUTE) == null) {
        style.addSource(GeoJsonSource(SRC_SEL_ROUTE, MapGeoJson.EMPTY_FEATURE_COLLECTION))
        style.addLayer(
            LineLayer("layer-sel-route-casing", SRC_SEL_ROUTE).withProperties(
                PropertyFactory.lineColor(routeCasingHex),
                PropertyFactory.lineWidth(12f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        style.addLayer(
            LineLayer("layer-sel-route", SRC_SEL_ROUTE).withProperties(
                PropertyFactory.lineColor(routeLineHex),
                PropertyFactory.lineWidth(6.8f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
        // Spaced luminous rounded dots/capsules for pedestrian routes (instant visual distinction from Ride)
        style.addLayer(
            LineLayer("layer-sel-route-walk", SRC_SEL_ROUTE).withProperties(
                PropertyFactory.lineColor(routeLineHex),
                PropertyFactory.lineWidth(6.2f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                PropertyFactory.lineDasharray(arrayOf(0.18f, 1.9f)),
                PropertyFactory.visibility(Property.NONE),
            ),
        )
    }
    if (style.getSource(SRC_VIA_PINS) == null) {
        style.addSource(GeoJsonSource(SRC_VIA_PINS, MapGeoJson.EMPTY_FEATURE_COLLECTION))
        style.addLayer(
            CircleLayer("layer-via-pins", SRC_VIA_PINS).withProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleColor("#E4902F"),
                PropertyFactory.circleStrokeWidth(2.5f),
                PropertyFactory.circleStrokeColor("#05080B"),
            ),
        )
    }
    if (style.getSource(SRC_DEST_PIN) == null) {
        style.addSource(GeoJsonSource(SRC_DEST_PIN, MapGeoJson.EMPTY_FEATURE_COLLECTION))
        style.addLayer(
            CircleLayer("layer-dest-pin-glow", SRC_DEST_PIN).withProperties(
                PropertyFactory.circleRadius(14f),
                PropertyFactory.circleColor("#79F247"),
                PropertyFactory.circleOpacity(0.28f),
            ),
        )
        style.addLayer(
            CircleLayer("layer-dest-pin", SRC_DEST_PIN).withProperties(
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleColor("#79F247"),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor("#05080B"),
            ),
        )
    }
    if (style.getSource(SRC_USER_LOC) == null) {
        style.addSource(GeoJsonSource(SRC_USER_LOC, MapGeoJson.EMPTY_FEATURE_COLLECTION))
        style.addLayer(
            SymbolLayer("layer-user-compass-cone", SRC_USER_LOC).withProperties(
                PropertyFactory.iconImage(IMG_COMPASS_CONE),
                PropertyFactory.iconSize(1.05f),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
                PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.visibility(Property.NONE),
            ),
        )
        style.addLayer(
            CircleLayer("layer-user-halo", SRC_USER_LOC).withProperties(
                PropertyFactory.circleRadius(20f),
                PropertyFactory.circleColor("#39C5F4"),
                PropertyFactory.circleOpacity(0.22f),
            ),
        )
        style.addLayer(
            CircleLayer("layer-user-ring", SRC_USER_LOC).withProperties(
                PropertyFactory.circleRadius(9.5f),
                PropertyFactory.circleColor("#FFFFFF"),
            ),
        )
        style.addLayer(
            CircleLayer("layer-user-dot", SRC_USER_LOC).withProperties(
                PropertyFactory.circleRadius(6.5f),
                PropertyFactory.circleColor("#39C5F4"),
            ),
        )
    }
}

fun enhanceBuildingVisibility(style: Style, isDarkTheme: Boolean) {
    val fillHex = if (isDarkTheme) "#24303E" else "#D8CFC7"
    val outlineHex = if (isDarkTheme) "#3A4D63" else "#B4A89D"
    val existing = style.getLayerAs<FillLayer>("building")
    if (existing != null) {
        existing.setMinZoom(13f)
        existing.setProperties(
            PropertyFactory.visibility(Property.VISIBLE),
            PropertyFactory.fillColor(fillHex),
            PropertyFactory.fillOutlineColor(outlineHex),
            PropertyFactory.fillOpacity(0.92f),
            PropertyFactory.fillAntialias(true),
        )
        return
    }
    // If a custom style lacks a building layer, add one from openmaptiles cleanly below road overlays
    if (style.getSource("openmaptiles") != null) {
        val layer = FillLayer("kawahari-buildings", "openmaptiles").apply {
            sourceLayer = "building"
            minZoom = 13f
            setProperties(
                PropertyFactory.fillColor(fillHex),
                PropertyFactory.fillOutlineColor(outlineHex),
                PropertyFactory.fillOpacity(0.92f),
                PropertyFactory.fillAntialias(true),
            )
        }
        val firstRoadId = style.layers.firstOrNull {
            val id = it.id.lowercase()
            id.contains("road") || id.contains("highway") || id.contains("tunnel") || id.contains("bridge")
        }?.id
        if (firstRoadId != null) {
            style.addLayerBelow(layer, firstRoadId)
        } else {
            style.addLayer(layer)
        }
    }
}

internal fun applyBusinessPoiVisibility(style: Style, showBusinesses: Boolean) {
    val vis = if (showBusinesses) Property.VISIBLE else Property.NONE
    for (layer in style.layers) {
        val id = layer.id.lowercase()
        if (id.contains("poi") ||
            id.contains("shop") ||
            id.contains("amenity") ||
            id.contains("business") ||
            id.contains("commercial") ||
            id.contains("label_other")
        ) {
            layer.setProperties(PropertyFactory.visibility(vis))
        }
    }
}
