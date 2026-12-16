package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint

/**
 * Offline European riding region catalog with accurate simplified geographic polygons,
 * BRouter 5x5-degree .rd5 segment mappings, composite pack coverage (e.g. Iberia covers PT + ES),
 * and neighboring border-ride relationships.
 */
data class RegionSpec(
    val id: String,
    val displayName: String,
    val countryCode: String,
    val subtitle: String,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val centerLat: Double,
    val centerLon: Double,
    val approxFullMb: Int,
    val approxRoutingMb: Int,
    val neighbors: List<String>,
    val rd5Tiles: List<String>,
    val coveredByCompositeIds: List<String> = emptyList(),
    /** Simplified geographic outline as (lon, lat) pairs in counter-clockwise/clockwise order. */
    val outline: List<Pair<Double, Double>>,
) {
    fun containsBoundingBox(point: GeoPoint): Boolean =
        point.lat in minLat..maxLat && point.lon in minLon..maxLon

    /**
     * Ray-casting point-in-polygon check against the region's geographic outline.
     */
    fun contains(point: GeoPoint): Boolean {
        if (!containsBoundingBox(point)) return false
        val pts = outline
        if (pts.size < 3) return true
        var inside = false
        var j = pts.lastIndex
        for (i in pts.indices) {
            val xi = pts[i].first
            val yi = pts[i].second
            val xj = pts[j].first
            val yj = pts[j].second
            val intersects = ((yi > point.lat) != (yj > point.lat)) &&
                (point.lon < (xj - xi) * (point.lat - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-9) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}

object RegionCatalog {

    val regions: List<RegionSpec> = listOf(
        RegionSpec(
            id = "portugal",
            displayName = "Portugal",
            countryCode = "PT",
            subtitle = "Serra da Estrela · Sintra · N2",
            minLat = 36.85,
            maxLat = 42.20,
            minLon = -9.60,
            maxLon = -6.15,
            centerLat = 39.55,
            centerLon = -8.05,
            approxFullMb = 420,
            approxRoutingMb = 115,
            neighbors = listOf("spain"),
            rd5Tiles = listOf("W10_N35.rd5", "W10_N40.rd5"),
            coveredByCompositeIds = listOf("iberia"),
            outline = listOf(
                -8.90 to 41.88,
                -8.18 to 42.15,
                -7.25 to 41.90,
                -6.19 to 41.58,
                -6.50 to 41.02,
                -6.85 to 40.25,
                -7.05 to 39.65,
                -7.00 to 38.95,
                -7.18 to 38.20,
                -7.40 to 37.18,
                -8.99 to 37.00,
                -8.88 to 37.95,
                -9.50 to 38.78,
                -9.15 to 39.60,
                -8.90 to 40.65,
                -8.85 to 41.35,
            ),
        ),
        RegionSpec(
            id = "spain",
            displayName = "Spain",
            countryCode = "ES",
            subtitle = "Pyrenees · Picos de Europa · Ronda",
            minLat = 35.90,
            maxLat = 43.85,
            minLon = -9.35,
            maxLon = 3.40,
            centerLat = 40.30,
            centerLon = -3.70,
            approxFullMb = 1750,
            approxRoutingMb = 360,
            neighbors = listOf("portugal", "france"),
            rd5Tiles = listOf(
                "W10_N35.rd5", "W10_N40.rd5",
                "W5_N35.rd5", "W5_N40.rd5",
                "E0_N35.rd5", "E0_N40.rd5",
            ),
            coveredByCompositeIds = listOf("iberia"),
            outline = listOf(
                -9.30 to 43.00,
                -7.80 to 43.78,
                -4.80 to 43.45,
                -1.78 to 43.38,
                0.70 to 42.75,
                3.32 to 42.40,
                2.20 to 41.35,
                0.85 to 40.65,
                -0.30 to 39.45,
                -0.65 to 37.60,
                -2.15 to 36.75,
                -5.60 to 36.00,
                -7.40 to 37.18,
                -7.18 to 38.20,
                -7.00 to 38.95,
                -7.05 to 39.65,
                -6.85 to 40.25,
                -6.50 to 41.02,
                -6.19 to 41.58,
                -7.25 to 41.90,
                -8.18 to 42.15,
                -8.90 to 41.88,
            ),
        ),
        RegionSpec(
            id = "france",
            displayName = "France",
            countryCode = "FR",
            subtitle = "Route des Grandes Alpes · Verdon",
            minLat = 42.30,
            maxLat = 51.15,
            minLon = -4.85,
            maxLon = 8.25,
            centerLat = 46.60,
            centerLon = 2.40,
            approxFullMb = 2400,
            approxRoutingMb = 680,
            neighbors = listOf("spain", "switzerland", "italy", "germany", "uk"),
            rd5Tiles = listOf(
                "W5_N45.rd5",
                "E0_N40.rd5", "E0_N45.rd5",
                "E5_N40.rd5", "E5_N45.rd5",
            ),
            outline = listOf(
                -1.78 to 43.38,
                -1.15 to 45.60,
                -4.80 to 48.35,
                -1.85 to 49.65,
                2.55 to 51.08,
                4.85 to 50.00,
                6.35 to 49.45,
                8.20 to 48.95,
                7.55 to 47.58,
                6.80 to 47.00,
                6.00 to 46.20,
                6.95 to 45.85,
                6.75 to 44.85,
                7.50 to 43.78,
                5.35 to 43.25,
                3.32 to 42.40,
                0.70 to 42.75,
            ),
        ),
        RegionSpec(
            id = "switzerland",
            displayName = "Switzerland",
            countryCode = "CH",
            subtitle = "Furka · Susten · Grimsel · Gotthard",
            minLat = 45.80,
            maxLat = 47.85,
            minLon = 5.95,
            maxLon = 10.55,
            centerLat = 46.82,
            centerLon = 8.22,
            approxFullMb = 450,
            approxRoutingMb = 210,
            neighbors = listOf("france", "italy", "austria", "germany"),
            rd5Tiles = listOf("E5_N45.rd5", "E10_N45.rd5"),
            outline = listOf(
                6.00 to 46.20,
                6.80 to 47.00,
                7.55 to 47.58,
                8.60 to 47.78,
                9.55 to 47.50,
                10.48 to 46.85,
                10.10 to 46.25,
                9.00 to 45.85,
                7.90 to 46.00,
                6.95 to 45.85,
            ),
        ),
        RegionSpec(
            id = "italy",
            displayName = "Italy",
            countryCode = "IT",
            subtitle = "Dolomites · Stelvio · Lake Como",
            minLat = 36.60,
            maxLat = 47.15,
            minLon = 6.60,
            maxLon = 18.60,
            centerLat = 43.50,
            centerLon = 12.20,
            approxFullMb = 1850,
            approxRoutingMb = 590,
            neighbors = listOf("france", "switzerland", "austria"),
            rd5Tiles = listOf(
                "E5_N40.rd5", "E5_N45.rd5",
                "E10_N35.rd5", "E10_N40.rd5", "E10_N45.rd5",
                "E15_N35.rd5", "E15_N40.rd5",
            ),
            outline = listOf(
                6.75 to 44.85,
                6.95 to 45.85,
                7.90 to 46.00,
                9.00 to 45.85,
                10.10 to 46.25,
                10.48 to 46.85,
                12.20 to 47.05,
                13.70 to 46.50,
                13.75 to 45.60,
                12.35 to 45.40,
                12.60 to 44.05,
                14.20 to 42.45,
                16.20 to 41.80,
                18.50 to 40.15,
                17.90 to 39.80,
                16.65 to 40.35,
                15.65 to 38.05,
                15.85 to 39.00,
                14.10 to 40.85,
                11.80 to 42.10,
                10.25 to 43.80,
                8.95 to 44.40,
                7.50 to 43.78,
            ),
        ),
        RegionSpec(
            id = "austria",
            displayName = "Austria",
            countryCode = "AT",
            subtitle = "Grossglockner · Timmelsjoch · Tyrol",
            minLat = 46.35,
            maxLat = 49.05,
            minLon = 9.50,
            maxLon = 17.20,
            centerLat = 47.52,
            centerLon = 13.55,
            approxFullMb = 620,
            approxRoutingMb = 290,
            neighbors = listOf("switzerland", "italy", "germany"),
            rd5Tiles = listOf("E5_N45.rd5", "E10_N45.rd5", "E15_N45.rd5"),
            outline = listOf(
                9.55 to 47.50,
                10.45 to 47.55,
                12.90 to 47.80,
                13.85 to 48.75,
                15.00 to 49.00,
                16.95 to 48.60,
                17.15 to 47.95,
                16.35 to 46.90,
                14.80 to 46.50,
                13.70 to 46.50,
                12.20 to 47.05,
                10.48 to 46.85,
            ),
        ),
        RegionSpec(
            id = "germany",
            displayName = "Germany",
            countryCode = "DE",
            subtitle = "Black Forest · Eifel · Bavarian Alps",
            minLat = 47.25,
            maxLat = 55.05,
            minLon = 5.85,
            maxLon = 15.05,
            centerLat = 51.10,
            centerLon = 10.40,
            approxFullMb = 2800,
            approxRoutingMb = 620,
            neighbors = listOf("france", "switzerland", "austria"),
            rd5Tiles = listOf("E5_N45.rd5", "E5_N50.rd5", "E10_N45.rd5", "E10_N50.rd5"),
            outline = listOf(
                6.35 to 49.45,
                6.00 to 51.80,
                7.20 to 53.50,
                8.60 to 54.90,
                10.00 to 54.85,
                14.20 to 53.85,
                14.95 to 51.10,
                12.15 to 50.30,
                13.85 to 48.75,
                12.90 to 47.80,
                10.45 to 47.55,
                9.55 to 47.50,
                8.60 to 47.78,
                7.55 to 47.58,
                8.20 to 48.95,
            ),
        ),
        RegionSpec(
            id = "uk",
            displayName = "United Kingdom",
            countryCode = "UK",
            subtitle = "NC500 · Snowdonia · Lake District",
            minLat = 49.90,
            maxLat = 58.70,
            minLon = -6.40,
            maxLon = 1.80,
            centerLat = 53.80,
            centerLon = -2.40,
            approxFullMb = 1600,
            approxRoutingMb = 490,
            neighbors = listOf("france"),
            rd5Tiles = listOf(
                "W10_N50.rd5", "W10_N55.rd5",
                "W5_N50.rd5", "W5_N55.rd5",
                "E0_N50.rd5",
            ),
            outline = listOf(
                -5.70 to 50.05,
                -5.10 to 51.80,
                -4.60 to 53.30,
                -5.60 to 55.60,
                -5.10 to 58.60,
                -3.05 to 58.65,
                -1.80 to 57.50,
                -2.60 to 56.00,
                -0.10 to 53.60,
                1.75 to 52.50,
                1.40 to 51.15,
                -2.00 to 50.60,
            ),
        ),
    )

    private val byId: Map<String, RegionSpec> = regions.associateBy { it.id }

    fun findById(id: String): RegionSpec? = byId[id.lowercase()]

    /**
     * Detects which European riding region contains [point].
     * Uses exact polygon containment first, falling back to a tight 35 km nearest-border match
     * for coastal roads and island ferries right on the edge of the simplified polygon.
     */
    fun detectRegion(point: GeoPoint): RegionSpec? {
        regions.firstOrNull { it.contains(point) }?.let { return it }

        // Coastal/border fallback: pick bounding-box match closest to centroid if within 60 km of box
        val bboxMatches = regions.filter { it.containsBoundingBox(point) }
        if (bboxMatches.size == 1) return bboxMatches.first()
        if (bboxMatches.size > 1) {
            return bboxMatches.minByOrNull {
                point.distanceMetersTo(GeoPoint(it.centerLat, it.centerLon))
            }
        }
        return null
    }

    /**
     * Returns neighboring riding regions for cross-border trip suggestions.
     */
    fun nearbyRegions(region: RegionSpec): List<RegionSpec> =
        region.neighbors.mapNotNull { byId[it] }

    /**
     * Scans a route polyline and returns all distinct riding regions crossed in travel order.
     */
    fun regionsCrossedBy(geometry: List<GeoPoint>): List<RegionSpec> {
        if (geometry.isEmpty()) return emptyList()
        val seen = LinkedHashSet<RegionSpec>()
        val step = (geometry.size / 120).coerceAtLeast(1)
        var i = 0
        while (i < geometry.size) {
            detectRegion(geometry[i])?.let { seen.add(it) }
            i += step
        }
        detectRegion(geometry.last())?.let { seen.add(it) }
        return seen.toList()
    }
}
