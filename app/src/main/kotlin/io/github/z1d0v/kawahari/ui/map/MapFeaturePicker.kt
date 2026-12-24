package io.github.z1d0v.kawahari.ui.map

import android.graphics.RectF
import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.geojson.Feature
import org.maplibre.geojson.MultiPolygon
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/**
 * Instant 0-ms map hit-test result extracted from the rendered MapLibre vector tiles
 * right under the rider's finger (works 100% offline with PMTiles and online with OpenFreeMap).
 */
data class MapPickedLocation(
    val point: GeoPoint,
    val primaryName: String? = null,
    val streetName: String? = null,
    val houseNumber: String? = null,
    val placeHint: String? = null,
    val kind: String? = null,
    val hitBuilding: Boolean = false,
) {
    fun immediateTitle(): String? = when {
        !primaryName.isNullOrBlank() -> primaryName
        !streetName.isNullOrBlank() && !houseNumber.isNullOrBlank() -> "$streetName $houseNumber"
        !streetName.isNullOrBlank() -> streetName
        !placeHint.isNullOrBlank() -> placeHint
        else -> null
    }

    fun immediateStreetAddress(): String? = when {
        !streetName.isNullOrBlank() && !houseNumber.isNullOrBlank() -> "$streetName $houseNumber"
        !streetName.isNullOrBlank() -> streetName
        else -> null
    }
}

private val ROAD_CLASSES = setOf(
    "motorway", "trunk", "primary", "secondary", "tertiary", "minor",
    "service", "street", "residential", "pedestrian", "track", "path",
    "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link",
    "bridge", "tunnel", "pier", "raceway",
)

private val PLACE_CLASSES = setOf(
    "neighbourhood", "neighborhood", "suburb", "quarter", "hamlet",
    "village", "town", "city", "island", "park", "state",
)

private fun Feature.firstNonBlankProp(vararg keys: String): String? {
    val props = properties() ?: return null
    for (k in keys) {
        if (!props.has(k)) continue
        val el = props.get(k) ?: continue
        if (!el.isJsonPrimitive) continue
        val v = runCatching { el.asString }.getOrNull()?.trim()
        if (!v.isNullOrBlank()) return v
    }
    return null
}

private fun ringCentroid(ring: List<Point>): GeoPoint? {
    if (ring.isEmpty()) return null
    val n = if (ring.size > 1 && ring.first() == ring.last()) ring.size - 1 else ring.size
    if (n <= 0) return null
    if (n < 3) {
        val avgLat = ring.take(n).map { it.latitude() }.average()
        val avgLon = ring.take(n).map { it.longitude() }.average()
        return GeoPoint(lat = avgLat, lon = avgLon)
    }
    var signedArea2 = 0.0
    var cx = 0.0
    var cy = 0.0
    for (i in 0 until n) {
        val p0 = ring[i]
        val p1 = ring[(i + 1) % n]
        val x0 = p0.longitude()
        val y0 = p0.latitude()
        val x1 = p1.longitude()
        val y1 = p1.latitude()
        val cross = x0 * y1 - x1 * y0
        signedArea2 += cross
        cx += (x0 + x1) * cross
        cy += (y0 + y1) * cross
    }
    if (kotlin.math.abs(signedArea2) < 1e-12) {
        val avgLat = ring.take(n).map { it.latitude() }.average()
        val avgLon = ring.take(n).map { it.longitude() }.average()
        return GeoPoint(lat = avgLat, lon = avgLon)
    }
    val factor = 1.0 / (3.0 * signedArea2)
    return GeoPoint(lat = cy * factor, lon = cx * factor)
}

private fun extractFeatureCenter(feature: Feature, tapPoint: GeoPoint, maxSnapMeters: Double): GeoPoint? {
    val candidate = when (val geom = feature.geometry()) {
        is Point -> GeoPoint(lat = geom.latitude(), lon = geom.longitude())
        is Polygon -> geom.outer()?.coordinates()?.let { ringCentroid(it) }
        is MultiPolygon -> {
            geom.polygons()
                .mapNotNull { poly -> poly.outer()?.coordinates()?.let { ringCentroid(it) } }
                .minByOrNull { tapPoint.distanceMetersTo(it) }
        }
        else -> null
    } ?: return null
    return candidate.takeIf { tapPoint.distanceMetersTo(it) <= maxSnapMeters }
}

internal fun inspectRenderedFeatureAt(
    map: MapLibreMap,
    latLng: LatLng,
    density: Float,
): MapPickedLocation {
    val tapPoint = GeoPoint(lat = latLng.latitude, lon = latLng.longitude)
    val screen = runCatching { map.projection.toScreenLocation(latLng) }.getOrNull()
        ?: return MapPickedLocation(point = tapPoint)

    val d = density.coerceAtLeast(1f)
    // Pass 1: Razor-tight hit test directly under the finger for the exact building footprint or POI
    val directR = 6f * d
    val directBox = RectF(screen.x - directR, screen.y - directR, screen.x + directR, screen.y + directR)
    val directFeatures = runCatching { map.queryRenderedFeatures(directBox) }.getOrDefault(emptyList())

    val tightR = 22f * d
    val tightBox = RectF(screen.x - tightR, screen.y - tightR, screen.x + tightR, screen.y + tightR)
    val tightFeatures = runCatching { map.queryRenderedFeatures(tightBox) }.getOrDefault(emptyList())

    var poiName: String? = null
    var poiKind: String? = null
    var poiCenter: GeoPoint? = null
    var buildingCenter: GeoPoint? = null
    var houseCenter: GeoPoint? = null
    var streetName: String? = null
    var houseNumber: String? = null
    var placeHint: String? = null
    var hitBuilding = false

    fun isBuildingFeature(f: Feature, cls: String): Boolean =
        cls == "building" || f.hasProperty("render_height") || f.hasProperty("render_min_height") || f.hasProperty("building")

    fun scanFeatures(features: List<Feature>, allowPoi: Boolean, allowBuildingSnap: Boolean) {
        for (f in features) {
            val props = f.properties() ?: continue
            if (props.size() == 0) continue

            val cls = f.firstNonBlankProp("class", "type")?.lowercase().orEmpty()
            val sub = f.firstNonBlankProp("subclass", "amenity", "shop", "tourism", "leisure", "office")?.lowercase().orEmpty()
            val name = f.firstNonBlankProp("name", "name:en", "name:latin", "name_en")
            val ref = f.firstNonBlankProp("ref")
            val house = f.firstNonBlankProp("housenumber", "addr:housenumber", "house_number")
            val addrStreet = f.firstNonBlankProp("addr:street")

            if (houseNumber == null && !house.isNullOrBlank()) {
                houseNumber = house
                if (houseCenter == null) {
                    houseCenter = extractFeatureCenter(f, tapPoint, maxSnapMeters = 45.0)
                }
            }
            if (streetName == null && !addrStreet.isNullOrBlank()) {
                streetName = addrStreet
            }
            if (isBuildingFeature(f, cls)) {
                hitBuilding = true
                if (allowBuildingSnap && buildingCenter == null) {
                    buildingCenter = extractFeatureCenter(f, tapPoint, maxSnapMeters = 55.0)
                }
                if (allowPoi && poiName == null && !name.isNullOrBlank()) {
                    poiName = name
                    poiKind = "Building"
                    poiCenter = buildingCenter ?: extractFeatureCenter(f, tapPoint, maxSnapMeters = 55.0)
                }
                continue
            }

            if (cls in ROAD_CLASSES || f.hasProperty("highway")) {
                if (streetName == null) {
                    streetName = name ?: ref
                }
                continue
            }

            if (cls in PLACE_CLASSES) {
                if (placeHint == null && !name.isNullOrBlank()) {
                    placeHint = name
                }
                continue
            }

            if (allowPoi && poiName == null && !name.isNullOrBlank() && (sub.isNotBlank() || cls.isNotBlank())) {
                if (cls !in setOf("ocean", "sea", "water", "country", "continent", "boundary", "landcover", "landuse")) {
                    poiName = name
                    val rawKind = sub.ifBlank { cls }
                    poiKind = rawKind.replace('_', ' ')
                        .takeIf { it.isNotBlank() && it != "yes" }
                        ?.replaceFirstChar { it.uppercase() }
                    poiCenter = extractFeatureCenter(f, tapPoint, maxSnapMeters = 45.0)
                }
            }
        }
    }

    // Direct tap first so building polygon snapping locks onto the exact building under the finger
    scanFeatures(directFeatures, allowPoi = true, allowBuildingSnap = true)
    scanFeatures(tightFeatures, allowPoi = true, allowBuildingSnap = buildingCenter == null)

    // If a building polygon was tapped, also inspect around its geometric center to pick up
    // the OpenMapTiles housenumber label & POI icon centered on that building!
    val centerToInspect = buildingCenter ?: poiCenter
    if (centerToInspect != null && (houseNumber == null || poiName == null)) {
        val centerPx = runCatching {
            map.projection.toScreenLocation(LatLng(centerToInspect.lat, centerToInspect.lon))
        }.getOrNull()
        if (centerPx != null) {
            val bR = 26f * d
            val bBox = RectF(centerPx.x - bR, centerPx.y - bR, centerPx.x + bR, centerPx.y + bR)
            val centerFeatures = runCatching { map.queryRenderedFeatures(bBox) }.getOrDefault(emptyList())
            scanFeatures(centerFeatures, allowPoi = poiName == null, allowBuildingSnap = false)
        }
    }

    // Widen slightly for adjacent street name / neighborhood if still missing
    if (streetName == null || placeHint == null) {
        val wideR = 54f * d
        val wideBox = RectF(screen.x - wideR, screen.y - wideR, screen.x + wideR, screen.y + wideR)
        val wideFeatures = runCatching { map.queryRenderedFeatures(wideBox) }.getOrDefault(emptyList())
        scanFeatures(wideFeatures, allowPoi = false, allowBuildingSnap = false)
    }

    val snappedPoint = poiCenter ?: buildingCenter ?: houseCenter ?: tapPoint

    val primary = poiName
        ?: when {
            streetName != null && houseNumber != null -> "$streetName $houseNumber"
            streetName != null -> streetName
            else -> placeHint
        }

    val kind = poiKind
        ?: when {
            hitBuilding -> "Building"
            streetName != null -> "Street"
            placeHint != null -> "Area"
            else -> null
        }

    return MapPickedLocation(
        point = snappedPoint,
        primaryName = primary,
        streetName = streetName,
        houseNumber = houseNumber,
        placeHint = placeHint,
        kind = kind,
        hitBuilding = hitBuilding,
    )
}
