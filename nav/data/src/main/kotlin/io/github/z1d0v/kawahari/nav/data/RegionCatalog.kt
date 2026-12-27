package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlin.math.abs
import kotlin.math.floor

enum class MacroRegion(val label: String) {
    EUROPE("Europe"),
    AMERICAS("Americas"),
    ASIA_PACIFIC("Asia-Pacific"),
    AFRICA_ME("Africa & ME"),
}

/**
 * Global riding region catalog with BRouter 5x5-degree .rd5 segment mappings,
 * composite pack coverage, neighboring border-ride relationships, and automatic
 * planetary 5x5-degree sector generation for any coordinate on Earth.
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
    val macroRegion: MacroRegion = MacroRegion.EUROPE,
    /** Simplified geographic outline as (lon, lat) pairs in counter-clockwise/clockwise order. */
    val outline: List<Pair<Double, Double>> = emptyList(),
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

    private val extraWorldRegions: List<RegionSpec> = listOf(
        RegionSpec(
            id = "benelux",
            displayName = "Benelux",
            countryCode = "BX",
            subtitle = "Ardennes · Spa · Luxembourg",
            minLat = 49.40,
            maxLat = 53.60,
            minLon = 2.50,
            maxLon = 7.25,
            centerLat = 50.85,
            centerLon = 5.10,
            approxFullMb = 980,
            approxRoutingMb = 260,
            neighbors = listOf("france", "germany"),
            rd5Tiles = listOf("E0_N45.rd5", "E0_N50.rd5", "E5_N45.rd5", "E5_N50.rd5"),
            macroRegion = MacroRegion.EUROPE,
        ),
        RegionSpec(
            id = "nordics_south",
            displayName = "Norway & Sweden South",
            countryCode = "NO",
            subtitle = "Trollstigen · Geiranger · Fjords",
            minLat = 55.30,
            maxLat = 64.95,
            minLon = 4.50,
            maxLon = 19.50,
            centerLat = 60.40,
            centerLon = 10.70,
            approxFullMb = 1450,
            approxRoutingMb = 380,
            neighbors = listOf("germany"),
            rd5Tiles = listOf(
                "E5_N55.rd5", "E5_N60.rd5",
                "E10_N55.rd5", "E10_N60.rd5",
                "E15_N55.rd5", "E15_N60.rd5",
            ),
            macroRegion = MacroRegion.EUROPE,
        ),
        RegionSpec(
            id = "central_east_eu",
            displayName = "Czechia, Poland & Slovakia",
            countryCode = "CE",
            subtitle = "High Tatras · Bohemian Forest",
            minLat = 47.70,
            maxLat = 54.85,
            minLon = 12.10,
            maxLon = 24.15,
            centerLat = 50.60,
            centerLon = 18.20,
            approxFullMb = 1900,
            approxRoutingMb = 520,
            neighbors = listOf("germany", "austria"),
            rd5Tiles = listOf("E10_N45.rd5", "E10_N50.rd5", "E15_N45.rd5", "E15_N50.rd5", "E20_N45.rd5", "E20_N50.rd5"),
            macroRegion = MacroRegion.EUROPE,
        ),
        RegionSpec(
            id = "adriatic_greece",
            displayName = "Croatia, Balkans & Greece",
            countryCode = "AD",
            subtitle = "Jadranska Magistrala · Pindus",
            minLat = 35.00,
            maxLat = 46.60,
            minLon = 13.40,
            maxLon = 26.60,
            centerLat = 41.80,
            centerLon = 19.60,
            approxFullMb = 1600,
            approxRoutingMb = 440,
            neighbors = listOf("italy", "austria"),
            rd5Tiles = listOf(
                "E15_N40.rd5", "E15_N45.rd5",
                "E20_N35.rd5", "E20_N40.rd5", "E20_N45.rd5",
                "E25_N35.rd5", "E25_N40.rd5",
            ),
            macroRegion = MacroRegion.EUROPE,
        ),
        RegionSpec(
            id = "usa_west",
            displayName = "USA West Coast & Rockies",
            countryCode = "US-W",
            subtitle = "Pacific Coast Hwy · Sierra · Rockies",
            minLat = 32.50,
            maxLat = 49.00,
            minLon = -124.80,
            maxLon = -104.00,
            centerLat = 39.50,
            centerLon = -116.00,
            approxFullMb = 2900,
            approxRoutingMb = 640,
            neighbors = listOf("usa_east", "canada_south"),
            rd5Tiles = listOf(
                "W125_N30.rd5", "W125_N35.rd5", "W125_N40.rd5", "W125_N45.rd5",
                "W120_N30.rd5", "W120_N35.rd5", "W120_N40.rd5", "W120_N45.rd5",
                "W115_N30.rd5", "W115_N35.rd5", "W115_N40.rd5", "W115_N45.rd5",
                "W110_N30.rd5", "W110_N35.rd5", "W110_N40.rd5", "W110_N45.rd5",
            ),
            macroRegion = MacroRegion.AMERICAS,
        ),
        RegionSpec(
            id = "usa_east",
            displayName = "USA East & Appalachians",
            countryCode = "US-E",
            subtitle = "Tail of the Dragon · Blue Ridge Pkwy",
            minLat = 25.00,
            maxLat = 47.50,
            minLon = -90.00,
            maxLon = -66.90,
            centerLat = 36.80,
            centerLon = -79.50,
            approxFullMb = 3400,
            approxRoutingMb = 780,
            neighbors = listOf("usa_west", "canada_south"),
            rd5Tiles = listOf(
                "W90_N30.rd5", "W90_N35.rd5", "W90_N40.rd5",
                "W85_N25.rd5", "W85_N30.rd5", "W85_N35.rd5", "W85_N40.rd5",
                "W80_N25.rd5", "W80_N30.rd5", "W80_N35.rd5", "W80_N40.rd5",
                "W75_N35.rd5", "W75_N40.rd5", "W70_N40.rd5",
            ),
            macroRegion = MacroRegion.AMERICAS,
        ),
        RegionSpec(
            id = "canada_south",
            displayName = "Canada Touring Belt",
            countryCode = "CA",
            subtitle = "Icefields Pkwy · Cabot Trail · Laurentians",
            minLat = 43.00,
            maxLat = 54.90,
            minLon = -128.00,
            maxLon = -60.00,
            centerLat = 49.20,
            centerLon = -96.00,
            approxFullMb = 1800,
            approxRoutingMb = 420,
            neighbors = listOf("usa_west", "usa_east"),
            rd5Tiles = listOf(
                "W125_N45.rd5", "W125_N50.rd5", "W120_N45.rd5", "W120_N50.rd5",
                "W115_N50.rd5", "W80_N45.rd5", "W75_N45.rd5", "W65_N45.rd5",
            ),
            macroRegion = MacroRegion.AMERICAS,
        ),
        RegionSpec(
            id = "brazil_se",
            displayName = "Brazil Southeast & South",
            countryCode = "BR",
            subtitle = "Serra do Rio do Rastro · Mantiqueira",
            minLat = -30.50,
            maxLat = -19.00,
            minLon = -54.00,
            maxLon = -40.00,
            centerLat = -24.50,
            centerLon = -47.50,
            approxFullMb = 1500,
            approxRoutingMb = 360,
            neighbors = emptyList(),
            rd5Tiles = listOf(
                "W55_S30.rd5", "W55_S25.rd5",
                "W50_S30.rd5", "W50_S25.rd5",
                "W45_S25.rd5", "W45_S20.rd5",
            ),
            macroRegion = MacroRegion.AMERICAS,
        ),
        RegionSpec(
            id = "japan",
            displayName = "Japan",
            countryCode = "JP",
            subtitle = "Izu Skyline · Venus Line · Aso",
            minLat = 30.90,
            maxLat = 45.60,
            minLon = 129.40,
            maxLon = 145.85,
            centerLat = 36.20,
            centerLon = 138.25,
            approxFullMb = 2100,
            approxRoutingMb = 540,
            neighbors = emptyList(),
            rd5Tiles = listOf(
                "E130_N30.rd5", "E130_N35.rd5",
                "E135_N30.rd5", "E135_N35.rd5",
                "E140_N35.rd5", "E140_N40.rd5", "E140_N45.rd5",
            ),
            macroRegion = MacroRegion.ASIA_PACIFIC,
        ),
        RegionSpec(
            id = "australia_se",
            displayName = "Australia Southeast",
            countryCode = "AU",
            subtitle = "Great Ocean Rd · Snowy Mountains",
            minLat = -39.20,
            maxLat = -27.50,
            minLon = 140.90,
            maxLon = 153.65,
            centerLat = -34.80,
            centerLon = 148.20,
            approxFullMb = 1100,
            approxRoutingMb = 260,
            neighbors = listOf("new_zealand"),
            rd5Tiles = listOf(
                "E140_S40.rd5", "E145_S40.rd5", "E145_S35.rd5",
                "E150_S40.rd5", "E150_S35.rd5", "E150_S30.rd5",
            ),
            macroRegion = MacroRegion.ASIA_PACIFIC,
        ),
        RegionSpec(
            id = "new_zealand",
            displayName = "New Zealand",
            countryCode = "NZ",
            subtitle = "Southern Alps · Milford · Coromandel",
            minLat = -47.30,
            maxLat = -34.35,
            minLon = 166.30,
            maxLon = 178.60,
            centerLat = -41.50,
            centerLon = 172.80,
            approxFullMb = 620,
            approxRoutingMb = 145,
            neighbors = listOf("australia_se"),
            rd5Tiles = listOf("E165_S50.rd5", "E170_S45.rd5", "E170_S40.rd5", "E175_S45.rd5", "E175_S40.rd5"),
            macroRegion = MacroRegion.ASIA_PACIFIC,
        ),
        RegionSpec(
            id = "morocco",
            displayName = "Morocco",
            countryCode = "MA",
            subtitle = "High Atlas · Tizi n'Test · Dades",
            minLat = 29.00,
            maxLat = 35.95,
            minLon = -10.50,
            maxLon = -1.00,
            centerLat = 32.20,
            centerLon = -6.50,
            approxFullMb = 580,
            approxRoutingMb = 140,
            neighbors = listOf("spain"),
            rd5Tiles = listOf("W15_N25.rd5", "W10_N30.rd5", "W10_N35.rd5", "W5_N30.rd5", "W5_N35.rd5"),
            macroRegion = MacroRegion.AFRICA_ME,
        ),
        RegionSpec(
            id = "south_africa",
            displayName = "South Africa",
            countryCode = "ZA",
            subtitle = "Chapman's Peak · Route 62 · Drakensberg",
            minLat = -34.85,
            maxLat = -22.10,
            minLon = 16.45,
            maxLon = 32.90,
            centerLat = -30.50,
            centerLon = 24.50,
            approxFullMb = 890,
            approxRoutingMb = 210,
            neighbors = emptyList(),
            rd5Tiles = listOf(
                "E15_S35.rd5", "E20_S35.rd5", "E25_S35.rd5",
                "E25_S30.rd5", "E30_S30.rd5", "E30_S25.rd5",
            ),
            macroRegion = MacroRegion.AFRICA_ME,
        ),
    )

    val worldRegions: List<RegionSpec> = regions + extraWorldRegions

    private val byId: Map<String, RegionSpec> = worldRegions.associateBy { it.id }

    fun findById(id: String): RegionSpec? {
        byId[id.lowercase()]?.let { return it }
        if (id.startsWith("grid_", ignoreCase = true)) {
            return parseGridSectorId(id)
        }
        return null
    }

    /**
     * Computes the exact BRouter 5x5-degree `.rd5` filename (e.g. `E135_N35.rd5`, `W75_N40.rd5`, `E150_S35.rd5`)
     * for any coordinate on Earth.
     */
    fun rd5TileFor(point: GeoPoint): String {
        val lonBase = floor(point.lon / 5.0).toInt() * 5
        val latBase = floor(point.lat / 5.0).toInt() * 5
        return formatRd5TileName(lonBase, latBase)
    }

    /**
     * Returns the primary 5x5-degree `.rd5` tile for [point] plus any immediately adjacent 5x5 tile
     * when [point] sits within ~55 km (`0.55°`) of a 5-degree grid boundary, so local rides never clip.
     */
    fun rd5TilesNear(point: GeoPoint, borderDegrees: Double = 0.55): List<String> {
        val lonBase = floor(point.lon / 5.0).toInt() * 5
        val latBase = floor(point.lat / 5.0).toInt() * 5
        val lons = mutableListOf(lonBase)
        val lats = mutableListOf(latBase)
        if (point.lon - lonBase < borderDegrees && lonBase - 5 >= -180) lons += (lonBase - 5)
        if ((lonBase + 5) - point.lon < borderDegrees && lonBase + 5 < 180) lons += (lonBase + 5)
        if (point.lat - latBase < borderDegrees && latBase - 5 >= -90) lats += (latBase - 5)
        if ((latBase + 5) - point.lat < borderDegrees && latBase + 5 < 90) lats += (latBase + 5)
        return buildList {
            for (lo in lons) {
                for (la in lats) {
                    add(formatRd5TileName(lo, la))
                }
            }
        }.distinct()
    }

    private fun formatRd5TileName(lonBase: Int, latBase: Int): String {
        val lonTag = if (lonBase < 0) "W${abs(lonBase)}" else "E$lonBase"
        val latTag = if (latBase < 0) "S${abs(latBase)}" else "N$latBase"
        return "${lonTag}_$latTag.rd5"
    }

    /**
     * Builds an on-demand 5x5-degree global routing sector for ANY location on Earth not covered
     * by a curated named region, enabling 1-tap planetary offline routing.
     */
    fun globalSectorFor(point: GeoPoint): RegionSpec {
        val lonBase = floor(point.lon / 5.0).toInt() * 5
        val latBase = floor(point.lat / 5.0).toInt() * 5
        val primary = formatRd5TileName(lonBase, latBase).removeSuffix(".rd5")
        val tiles = rd5TilesNear(point)
        val macro = when {
            point.lon in -170.0..-25.0 -> MacroRegion.AMERICAS
            point.lon in -25.0..45.0 && point.lat >= 34.0 -> MacroRegion.EUROPE
            point.lon in -25.0..60.0 -> MacroRegion.AFRICA_ME
            else -> MacroRegion.ASIA_PACIFIC
        }
        return RegionSpec(
            id = "grid_${primary.lowercase()}",
            displayName = "Local Sector ($primary)",
            countryCode = primary,
            subtitle = "5°×5° offline routing grid · ${tiles.size} tile${if (tiles.size > 1) "s" else ""}",
            minLat = latBase.toDouble(),
            maxLat = (latBase + 5).toDouble(),
            minLon = lonBase.toDouble(),
            maxLon = (lonBase + 5).toDouble(),
            centerLat = latBase + 2.5,
            centerLon = lonBase + 2.5,
            approxFullMb = 250,
            approxRoutingMb = 55 * tiles.size,
            neighbors = emptyList(),
            rd5Tiles = tiles,
            macroRegion = macro,
        )
    }

    private fun parseGridSectorId(id: String): RegionSpec? {
        val raw = id.removePrefix("grid_").removePrefix("GRID_").uppercase()
        val parts = raw.split('_')
        if (parts.size != 2) return null
        val lonSign = if (parts[0].startsWith("W")) -1 else if (parts[0].startsWith("E")) 1 else return null
        val latSign = if (parts[1].startsWith("S")) -1 else if (parts[1].startsWith("N")) 1 else return null
        val lonVal = parts[0].drop(1).toIntOrNull()?.times(lonSign) ?: return null
        val latVal = parts[1].drop(1).toIntOrNull()?.times(latSign) ?: return null
        return globalSectorFor(GeoPoint(lat = latVal + 2.5, lon = lonVal + 2.5)).copy(
            rd5Tiles = listOf(formatRd5TileName(lonVal, latVal)),
            approxRoutingMb = 55,
        )
    }

    /**
     * Detects which curated European polygon region contains [point].
     */
    fun detectRegion(point: GeoPoint): RegionSpec? {
        regions.firstOrNull { it.contains(point) }?.let { return it }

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
     * Planetary region resolver: matches curated European polygons first, then curated Americas /
     * Asia-Pacific / Africa regions, and finally falls back to a deterministic 5°×5° global BRouter
     * sector so offline routing works anywhere on Earth.
     */
    fun detectWorldRegion(point: GeoPoint): RegionSpec {
        detectRegion(point)?.let { return it }
        val extraMatches = extraWorldRegions.filter { it.containsBoundingBox(point) }
        if (extraMatches.size == 1) return extraMatches.first()
        if (extraMatches.size > 1) {
            return extraMatches.minByOrNull {
                point.distanceMetersTo(GeoPoint(it.centerLat, it.centerLon))
            }!!
        }
        return globalSectorFor(point)
    }

    /**
     * Returns neighboring riding regions for cross-border trip suggestions.
     */
    fun nearbyRegions(region: RegionSpec): List<RegionSpec> =
        region.neighbors.mapNotNull { byId[it] }

    /**
     * Scans a route polyline and returns all distinct European riding regions crossed in travel order.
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

    /**
     * Planetary version of [regionsCrossedBy] that resolves curated world regions or 5x5 global sectors
     * anywhere on Earth.
     */
    fun worldRegionsCrossedBy(geometry: List<GeoPoint>): List<RegionSpec> {
        if (geometry.isEmpty()) return emptyList()
        val seen = LinkedHashMap<String, RegionSpec>()
        val step = (geometry.size / 120).coerceAtLeast(1)
        var i = 0
        while (i < geometry.size) {
            val reg = detectWorldRegion(geometry[i])
            seen.putIfAbsent(reg.id, reg)
            i += step
        }
        val lastReg = detectWorldRegion(geometry.last())
        seen.putIfAbsent(lastReg.id, lastReg)
        return seen.values.toList()
    }
}
