package io.github.z1d0v.kawahari.nav.data

import android.database.sqlite.SQLiteDatabase
import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Multi-pack offline SQLite FTS5 geocoder with persistent cached read-only DB connections
 * (~2-4 ms per keystroke instead of reopening SQLite on every letter).
 */
class SqliteFtsGeocoder(
    private val dbFilesProvider: () -> List<File>,
) : OfflineGeocoder {

    private data class CachedDb(val lastModified: Long, val db: SQLiteDatabase)
    private data class RankedResult(
        val place: PlaceSearchResult,
        val importance: Int,
        val rank: Double,
        val distanceKm: Double,
    )

    private val dbPoolLock = Any()
    private val dbPool = LinkedHashMap<String, CachedDb>()

    private fun getOrOpenDb(file: File): SQLiteDatabase? = synchronized(dbPoolLock) {
        val key = file.absolutePath
        val mod = file.lastModified()
        val existing = dbPool[key]
        if (existing != null && existing.lastModified == mod && existing.db.isOpen) {
            return existing.db
        }
        existing?.let { runCatching { it.db.close() } }
        return runCatching {
            val opened = SQLiteDatabase.openDatabase(key, null, SQLiteDatabase.OPEN_READONLY)
            dbPool[key] = CachedDb(mod, opened)
            opened
        }.getOrNull()
    }

    override suspend fun search(
        query: String,
        limit: Int,
        near: GeoPoint?,
        includeBusinesses: Boolean,
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val clean = query.trim().replace(Regex("[^\\p{L}\\p{N}\\s-]"), " ").trim()
        if (clean.isEmpty()) return@withContext emptyList()

        val dbFiles = dbFilesProvider().filter { it.isFile && it.length() > 0L }
        if (dbFiles.isEmpty()) return@withContext emptyList()

        val ftsQuery = clean.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { "$it*" }
        val ranked = mutableListOf<RankedResult>()
        val fetchLimit = (limit * 3).coerceAtLeast(18)

        val sql = """
            SELECT p.name, p.subtitle, p.lat, p.lon, p.importance, bm25(places_fts) AS score
            FROM places_fts f
            JOIN places p ON p.id = f.rowid
            WHERE places_fts MATCH ?
            ORDER BY p.importance DESC, score
            LIMIT ?
        """.trimIndent()

        for (dbFile in dbFiles) {
            val db = getOrOpenDb(dbFile) ?: continue
            runCatching {
                db.rawQuery(sql, arrayOf(ftsQuery, fetchLimit.toString())).use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0)
                        val subtitle = cursor.getString(1) ?: ""
                        val loc = GeoPoint(lat = cursor.getDouble(2), lon = cursor.getDouble(3))
                        val isBiz = isBusinessSubtitle(subtitle)
                        if (!includeBusinesses && isBiz) continue

                        val distKm = near?.let { it.distanceMetersTo(loc) / 1000.0 } ?: 0.0
                        ranked.add(
                            RankedResult(
                                place = PlaceSearchResult(
                                    name = name,
                                    subtitle = subtitle,
                                    location = loc,
                                    isBusiness = isBiz,
                                    isOffline = true,
                                ),
                                importance = cursor.getInt(4),
                                rank = cursor.getDouble(5),
                                distanceKm = distKm,
                            ),
                        )
                    }
                }
            }
        }

        val seen = HashSet<String>()
        ranked
            .sortedWith(
                compareByDescending<RankedResult> { r ->
                    val proximityBoost = if (near != null) (40.0 / (1.0 + r.distanceKm / 15.0)) else 0.0
                    r.importance + proximityBoost
                }.thenBy { it.rank },
            )
            .map { it.place }
            .filter { place ->
                val key = "${place.name.lowercase()}|${(place.location.lat * 100).roundToInt()}|${(place.location.lon * 100).roundToInt()}"
                seen.add(key)
            }
            .take(limit)
    }

    override suspend fun searchCategory(
        category: QuickSearchCategory,
        near: GeoPoint,
        limit: Int,
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val dbFiles = dbFilesProvider().filter { it.isFile && it.length() > 0L }
        if (dbFiles.isEmpty()) return@withContext emptyList()

        val radiusDeg = 0.25
        val lonRadius = radiusDeg / cos(Math.toRadians(near.lat)).coerceAtLeast(0.2)
        val sql = """
            SELECT name, subtitle, lat, lon
            FROM places
            WHERE subtitle LIKE ? AND lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?
            LIMIT 120
        """.trimIndent()
        val args = arrayOf(
            "${category.sqlSubtitlePrefix}%",
            (near.lat - radiusDeg).toString(),
            (near.lat + radiusDeg).toString(),
            (near.lon - lonRadius).toString(),
            (near.lon + lonRadius).toString(),
        )

        val found = mutableListOf<Pair<PlaceSearchResult, Double>>()
        for (dbFile in dbFiles) {
            val db = getOrOpenDb(dbFile) ?: continue
            runCatching {
                db.rawQuery(sql, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0)
                        val sub = cursor.getString(1) ?: category.label
                        val loc = GeoPoint(lat = cursor.getDouble(2), lon = cursor.getDouble(3))
                        found.add(
                            PlaceSearchResult(
                                name = name,
                                subtitle = sub,
                                location = loc,
                                isBusiness = category != QuickSearchCategory.FUEL && category != QuickSearchCategory.PARKING,
                                isOffline = true,
                            ) to near.distanceMetersTo(loc),
                        )
                    }
                }
            }
        }
        found.sortedBy { it.second }.map { it.first }.take(limit)
    }

    override suspend fun reverseGeocode(point: GeoPoint): PlaceSearchResult? = withContext(Dispatchers.IO) {
        val dbFiles = dbFilesProvider().filter { it.isFile && it.length() > 0L }
        if (dbFiles.isEmpty()) return@withContext null

        val pad = 0.04
        val sql = """
            SELECT name, subtitle, lat, lon
            FROM places
            WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?
            LIMIT 80
        """.trimIndent()
        val args = arrayOf(
            (point.lat - pad).toString(),
            (point.lat + pad).toString(),
            (point.lon - pad).toString(),
            (point.lon + pad).toString(),
        )

        var best: PlaceSearchResult? = null
        var bestDist = Double.POSITIVE_INFINITY
        for (dbFile in dbFiles) {
            val db = getOrOpenDb(dbFile) ?: continue
            runCatching {
                db.rawQuery(sql, args).use { cursor ->
                    while (cursor.moveToNext()) {
                        val loc = GeoPoint(lat = cursor.getDouble(2), lon = cursor.getDouble(3))
                        val d = point.distanceMetersTo(loc)
                        if (d < bestDist) {
                            bestDist = d
                            best = PlaceSearchResult(
                                name = cursor.getString(0),
                                subtitle = cursor.getString(1) ?: "Nearby place",
                                location = point,
                                isOffline = true,
                            )
                        }
                    }
                }
            }
        }
        best?.takeIf { bestDist <= 3_500.0 }
    }

    companion object {
        private val BUSINESS_PREFIXES = listOf(
            "shop", "restaurant", "cafe", "bar", "pub", "hotel", "motel", "guest_house",
            "pharmacy", "supermarket", "bakery", "commercial", "business", "mall", "cinema",
            "fast_food", "motorcycle", "dealer", "building",
        )

        fun isBusinessSubtitle(subtitle: String): Boolean {
            val low = subtitle.lowercase()
            if (low.startsWith("fuel")) return false
            return BUSINESS_PREFIXES.any { low.startsWith(it) || low.contains("· $it") }
        }
    }
}
