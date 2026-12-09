package io.github.z1d0v.kawahari.nav.data

import android.database.sqlite.SQLiteDatabase
import io.github.z1d0v.kawahari.core.model.FuelStop
import io.github.z1d0v.kawahari.core.model.GeoPoint
import java.io.File
import kotlin.math.roundToInt

/**
 * Offline Fuel Range Guardian repository.
 * Queries installed search.db files for OSM `amenity=fuel` stations along the active route
 * (with a curated Iberian fallback list so fuel pit-stops work immediately even on older search.db builds).
 */
class FuelStopRepository(
    private val searchDbFilesProvider: () -> List<File>,
) {
    private data class StationCandidate(
        val id: String,
        val name: String,
        val brand: String,
        val location: GeoPoint,
    )

    /**
     * Finds up to [limit] fuel stations ahead of [rider] along [routeGeometry] within [maxDetourMeters],
     * sorted by distance along the route.
     */
    fun findAlongRoute(
        rider: GeoPoint,
        routeGeometry: List<GeoPoint>,
        maxDetourMeters: Double = 2_500.0,
        limit: Int = 3,
    ): List<FuelStop> {
        if (routeGeometry.size < 2) {
            return findNearestFreeRide(rider, limit)
        }

        // Find rider's nearest vertex along the route
        var startIdx = 0
        var bestDist = Double.POSITIVE_INFINITY
        val stepScan = (routeGeometry.size / 400).coerceAtLeast(1)
        var i = 0
        while (i < routeGeometry.size) {
            val d = rider.distanceMetersTo(routeGeometry[i])
            if (d < bestDist) {
                bestDist = d
                startIdx = i
            }
            i += stepScan
        }

        // Sample forward corridor points + bounding box
        val forwardPts = mutableListOf<Pair<GeoPoint, Double>>()
        var cumM = 0.0
        var prev = routeGeometry[startIdx]
        var minLat = prev.lat
        var maxLat = prev.lat
        var minLon = prev.lon
        var maxLon = prev.lon
        forwardPts.add(prev to 0.0)

        for (k in (startIdx + 1) until routeGeometry.size) {
            val pt = routeGeometry[k]
            cumM += prev.distanceMetersTo(pt)
            prev = pt
            if (pt.lat < minLat) minLat = pt.lat
            if (pt.lat > maxLat) maxLat = pt.lat
            if (pt.lon < minLon) minLon = pt.lon
            if (pt.lon > maxLon) maxLon = pt.lon
            if (k % stepScan == 0 || k == routeGeometry.lastIndex) {
                forwardPts.add(pt to cumM)
            }
        }

        val padDeg = (maxDetourMeters / 111_000.0) + 0.02
        val candidates = loadCandidatesInBox(
            minLat = minLat - padDeg,
            maxLat = maxLat + padDeg,
            minLon = minLon - padDeg,
            maxLon = maxLon + padDeg,
        )

        val matched = mutableListOf<FuelStop>()
        for (c in candidates) {
            var bestDetour = Double.POSITIVE_INFINITY
            var bestAlong = 0.0
            for ((pt, alongM) in forwardPts) {
                val d = c.location.distanceMetersTo(pt)
                if (d < bestDetour) {
                    bestDetour = d
                    bestAlong = alongM
                }
            }
            if (bestDetour <= maxDetourMeters && bestAlong >= 300.0) {
                matched.add(
                    FuelStop(
                        id = c.id,
                        name = c.name,
                        brand = c.brand,
                        location = c.location,
                        distanceAlongRouteMeters = bestAlong.roundToInt(),
                        detourMeters = bestDetour.roundToInt(),
                    ),
                )
            }
        }

        return matched
            .sortedBy { it.distanceAlongRouteMeters }
            .distinctBy { "${it.name.lowercase()}-${it.distanceAlongRouteMeters / 1000}" }
            .take(limit)
    }

    private fun findNearestFreeRide(rider: GeoPoint, limit: Int): List<FuelStop> {
        val pad = 0.35
        val candidates = loadCandidatesInBox(
            minLat = rider.lat - pad,
            maxLat = rider.lat + pad,
            minLon = rider.lon - pad,
            maxLon = rider.lon + pad,
        )
        return candidates
            .map { c ->
                val dist = rider.distanceMetersTo(c.location).roundToInt()
                FuelStop(
                    id = c.id,
                    name = c.name,
                    brand = c.brand,
                    location = c.location,
                    distanceAlongRouteMeters = dist,
                    detourMeters = 0,
                )
            }
            .sortedBy { it.distanceAlongRouteMeters }
            .take(limit)
    }

    private fun loadCandidatesInBox(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): List<StationCandidate> {
        val out = mutableListOf<StationCandidate>()
        val dbFiles = searchDbFilesProvider().filter { it.isFile && it.length() > 0L }
        val sql = """
            SELECT id, name, subtitle, lat, lon
            FROM places
            WHERE subtitle LIKE 'fuel%' AND lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?
            LIMIT 250
        """.trimIndent()
        val args = arrayOf(minLat.toString(), maxLat.toString(), minLon.toString(), maxLon.toString())

        for (dbFile in dbFiles) {
            runCatching {
                SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    db.rawQuery(sql, args).use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(0).toString()
                            val name = cursor.getString(1)
                            val sub = cursor.getString(2).orEmpty()
                            val brand = sub.removePrefix("fuel").trim(' ', '·', '-').ifBlank { name }
                            out.add(
                                StationCandidate(
                                    id = "fuel-$id",
                                    name = name,
                                    brand = brand,
                                    location = GeoPoint(lat = cursor.getDouble(3), lon = cursor.getDouble(4)),
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (out.isEmpty()) {
            // Curated Iberian moto-corridor fuel stops fallback for packs built before fuel indexing
            for (c in FALLBACK_IBERIAN_STATIONS) {
                if (c.location.lat in minLat..maxLat && c.location.lon in minLon..maxLon) {
                    out.add(c)
                }
            }
        }
        return out
    }

    companion object {
        private val FALLBACK_IBERIAN_STATIONS = listOf(
            StationCandidate("fb-1", "Galp Sintra IC19", "Galp", GeoPoint(38.7924, -9.3542)),
            StationCandidate("fb-2", "BP Ericeira N247", "BP", GeoPoint(38.9675, -9.4121)),
            StationCandidate("fb-3", "Repsol Cascais Marginal", "Repsol", GeoPoint(38.7018, -9.4235)),
            StationCandidate("fb-4", "Galp Setúbal Arrábida", "Galp", GeoPoint(38.5245, -8.8932)),
            StationCandidate("fb-5", "BP Mafra N116", "BP", GeoPoint(38.9380, -9.3270)),
            StationCandidate("fb-6", "Galp Torres Vedras", "Galp", GeoPoint(39.0912, -9.2590)),
            StationCandidate("fb-7", "Repsol Covilhã Serra", "Repsol", GeoPoint(40.2785, -7.4980)),
            StationCandidate("fb-8", "BP Évora N114", "BP", GeoPoint(38.5731, -7.9182)),
            StationCandidate("fb-9", "Repsol Badajoz Border", "Repsol", GeoPoint(38.8810, -6.9950)),
            StationCandidate("fb-10", "Cepsa Ronda A-397", "Cepsa", GeoPoint(36.7378, -5.1645)),
        )
    }
}
