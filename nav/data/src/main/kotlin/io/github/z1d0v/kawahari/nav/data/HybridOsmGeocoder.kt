package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Ultra-responsive progressive multilingual OpenStreetMap geocoder:
 *
 * - Wave 1 (0 ms, zero debounce): Local SQLite FTS5 pool + Bilingual BuiltInGazetteer +
 *   LRU exact/prefix-refined cache so keystrokes respond instantaneously without flicker.
 * - Wave 2 (parallel, HTTP/2 keep-alive): Fires Open-Meteo (0.17 ms server autocomplete)
 *   and OpenStreetMap Nominatim (multilingual English + local names, businesses, streets,
 *   buildings) in parallel after a compact 180 ms typing debounce, streaming results as each lands.
 */
class HybridOsmGeocoder(
    private val offlineGeocoder: OfflineGeocoder,
    private val bundledIndexProvider: () -> MonodrivePlaceIndex = { MonodrivePlaceIndex.empty() },
    private val hotRingSearch: (query: String, limit: Int, near: GeoPoint?, includeBusinesses: Boolean) -> List<PlaceSearchResult> = { _, _, _, _ -> emptyList() },
) : OfflineGeocoder {

    private data class CacheEntry(
        val results: List<PlaceSearchResult>,
        val savedAtMs: Long,
    )

    private val httpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val cacheLock = Any()
    private val searchCache = object : LinkedHashMap<String, CacheEntry>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean = size > 128
    }
    private val reverseCache = object : LinkedHashMap<String, PlaceSearchResult>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlaceSearchResult>?): Boolean = size > 64
    }

    override fun searchFlow(
        query: String,
        limit: Int,
        near: GeoPoint?,
        includeBusinesses: Boolean,
    ): Flow<List<PlaceSearchResult>> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            emit(emptyList())
            return@flow
        }

        val normKey = cacheKey(trimmed, near, includeBusinesses)

        // 0 ms: Exact LRU cache hit -> return immediately, zero network traffic!
        getFreshCache(normKey)?.let { cached ->
            emit(cached.take(limit))
            return@flow
        }

        // Wave 0 (< 1 ms, pure RAM, zero disk/network):
        // Bilingual BuiltInGazetteer + bundled 22,907-place MonodrivePlaceIndex + preloaded local GPS POI ring + LRU prefix cache!
        val builtIn = BuiltInGazetteer.search(trimmed, near, limit)
        val bundledHits = bundledIndexProvider().search(trimmed, limit = limit, near = near, includeBusinesses = includeBusinesses)
        val hotRingHits = hotRingSearch(trimmed, limit, near, includeBusinesses)
        val prefixSeed = findPrefixRefinedCache(trimmed, near, includeBusinesses)

        val ramInstant = mergeAndDedupe(builtIn + hotRingHits + bundledHits + prefixSeed, limit)
        if (ramInstant.isNotEmpty()) {
            emit(ramInstant)
        }

        // Wave 1 (~2-4 ms): Full multi-pack SQLite FTS5 search.db (1M+ businesses & streets beyond the 22 km RAM ring)
        val localFts = offlineGeocoder.search(trimmed, limit, near, includeBusinesses)
        val localMerged = mergeAndDedupe(builtIn + localFts + hotRingHits + bundledHits + prefixSeed, limit)
        if (localMerged.isNotEmpty() && localMerged != ramInstant) {
            emit(localMerged)
        }

        // If full local offline FTS5 already filled all slots, no need to wait on network!
        if (localFts.size >= limit || trimmed.length < 2) {
            return@flow
        }

        // Compact debounce strictly for remote network calls so rapid typing never hits Nominatim rate limits
        delay(180L)

        // Wave 2: Parallel Open-Meteo (fast prefix cities) + OSM Nominatim (full multilingual POIs/businesses/streets)
        coroutineScope {
            val meteoDeferred = if (!trimmed.contains(' ')) {
                async { queryOpenMeteoPrefix(trimmed, count = 6, near = near) }
            } else null

            val nominatimDeferred = async {
                queryNominatimSearch(
                    query = trimmed,
                    limit = (limit * 2).coerceAtLeast(10),
                    near = near,
                    includeBusinesses = includeBusinesses,
                    bounded = false,
                )
            }

            // Stream Open-Meteo as soon as it lands (~80-120 ms) if it adds new hits
            val meteoHits = meteoDeferred?.await().orEmpty()
            if (meteoHits.isNotEmpty()) {
                val wave2 = mergeAndDedupe(builtIn + localFts + hotRingHits + bundledHits + meteoHits, limit)
                if (wave2 != localMerged) {
                    emit(wave2)
                }
            }

            // Stream Nominatim full OSM businesses, streets & English/local names (~250-400 ms)
            val nomHits = nominatimDeferred.await()
            val finalMerged = mergeAndDedupe(builtIn + localFts + nomHits + hotRingHits + bundledHits + meteoHits, limit)
            if (finalMerged.isNotEmpty()) {
                putCache(normKey, finalMerged)
            }
            emit(finalMerged)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun search(
        query: String,
        limit: Int,
        near: GeoPoint?,
        includeBusinesses: Boolean,
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        var latest = emptyList<PlaceSearchResult>()
        searchFlow(query, limit, near, includeBusinesses).collect { latest = it }
        latest
    }

    override suspend fun searchCategory(
        category: QuickSearchCategory,
        near: GeoPoint,
        limit: Int,
    ): List<PlaceSearchResult> = withContext(Dispatchers.IO) {
        val key = "cat:${category.name}|${gridBucket(near)}"
        getFreshCache(key)?.let { return@withContext it.take(limit) }

        val local = offlineGeocoder.searchCategory(category, near, limit)
        if (local.size >= limit) {
            putCache(key, local)
            return@withContext local
        }

        val remote = queryNominatimSearch(
            query = category.queryTerm,
            limit = (limit * 2).coerceAtLeast(10),
            near = near,
            includeBusinesses = true,
            bounded = true,
        )

        val merged = mergeAndDedupe(local + remote, limit * 2)
            .sortedBy { near.distanceMetersTo(it.location) }
            .take(limit)
        if (merged.isNotEmpty()) putCache(key, merged)
        merged
    }

    override suspend fun reverseGeocode(point: GeoPoint): PlaceSearchResult? = withContext(Dispatchers.IO) {
        val rKey = String.format(Locale.US, "%.4f,%.4f", point.lat, point.lon)
        synchronized(cacheLock) { reverseCache[rKey] }?.let { return@withContext it }

        val online = runCatching {
            val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrl().newBuilder()
                .addQueryParameter("lat", String.format(Locale.US, "%.6f", point.lat))
                .addQueryParameter("lon", String.format(Locale.US, "%.6f", point.lon))
                .addQueryParameter("format", "jsonv2")
                .addQueryParameter("addressdetails", "1")
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", ACCEPT_LANGUAGES)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                parseNominatimSingle(JSONObject(body), overridePoint = point)
            }
        }.getOrNull()

        val resolved = online ?: offlineGeocoder.reverseGeocode(point)
        if (resolved != null) {
            synchronized(cacheLock) { reverseCache[rKey] = resolved }
        }
        resolved
    }

    private fun queryNominatimSearch(
        query: String,
        limit: Int,
        near: GeoPoint?,
        includeBusinesses: Boolean,
        bounded: Boolean,
    ): List<PlaceSearchResult> = runCatching {
        val urlBuilder = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("limit", limit.toString())

        if (near != null) {
            val dLon = if (bounded) 0.22 else 2.2
            val dLat = if (bounded) 0.18 else 1.9
            val viewbox = String.format(
                Locale.US,
                "%.4f,%.4f,%.4f,%.4f",
                near.lon - dLon,
                near.lat + dLat,
                near.lon + dLon,
                near.lat - dLat,
            )
            urlBuilder.addQueryParameter("viewbox", viewbox)
            if (bounded) urlBuilder.addQueryParameter("bounded", "1")
        }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", ACCEPT_LANGUAGES)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            parseNominatimArray(body, includeBusinesses)
        }
    }.getOrDefault(emptyList())

    private fun queryOpenMeteoPrefix(query: String, count: Int, near: GeoPoint?): List<PlaceSearchResult> = runCatching {
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", query)
            .addQueryParameter("count", count.toString())
            .addQueryParameter("format", "json")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val parsed = parseOpenMeteoJson(body)
            if (near != null) parsed.sortedBy { near.distanceMetersTo(it.location) } else parsed
        }
    }.getOrDefault(emptyList())

    private fun cacheKey(query: String, near: GeoPoint?, includeBusinesses: Boolean): String =
        "${BuiltInGazetteer.normalize(query)}|$includeBusinesses|${gridBucket(near)}"

    private fun gridBucket(near: GeoPoint?): String =
        if (near == null) "any" else "${(near.lat * 2).roundToInt()},${(near.lon * 2).roundToInt()}"

    private fun getFreshCache(key: String): List<PlaceSearchResult>? = synchronized(cacheLock) {
        val entry = searchCache[key] ?: return null
        if ((System.currentTimeMillis() - entry.savedAtMs) > CACHE_TTL_MS) {
            searchCache.remove(key)
            return null
        }
        entry.results
    }

    private fun putCache(key: String, results: List<PlaceSearchResult>) = synchronized(cacheLock) {
        searchCache[key] = CacheEntry(results, System.currentTimeMillis())
    }

    /**
     * Instant prefix-refinement cache: if the user already searched "pingo" and now typed "pingo d",
     * immediately filter the cached parent results in < 0.1 ms while the refined network call runs.
     */
    private fun findPrefixRefinedCache(
        query: String,
        near: GeoPoint?,
        includeBusinesses: Boolean,
    ): List<PlaceSearchResult> {
        val norm = BuiltInGazetteer.normalize(query)
        if (norm.length < 3) return emptyList()
        val bucket = gridBucket(near)
        val suffix = "|$includeBusinesses|$bucket"
        synchronized(cacheLock) {
            for (len in (norm.length - 1) downTo 2) {
                val parentKey = "${norm.substring(0, len)}$suffix"
                val parent = searchCache[parentKey] ?: continue
                if ((System.currentTimeMillis() - parent.savedAtMs) > CACHE_TTL_MS) continue
                val filtered = parent.results.filter { r ->
                    BuiltInGazetteer.normalize(r.name).contains(norm) ||
                        BuiltInGazetteer.normalize(r.subtitle).contains(norm)
                }
                if (filtered.isNotEmpty()) return filtered
            }
        }
        return emptyList()
    }

    private fun mergeAndDedupe(items: List<PlaceSearchResult>, limit: Int): List<PlaceSearchResult> {
        val seen = HashSet<String>()
        return items.filter { place ->
            val key = "${BuiltInGazetteer.normalize(place.name)}|${(place.location.lat * 50).roundToInt()}|${(place.location.lon * 50).roundToInt()}"
            seen.add(key)
        }.take(limit)
    }

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private const val USER_AGENT = "Kawahari-Android/0.9 (contact@kawahari.app)"
        private const val ACCEPT_LANGUAGES = "en,pt,es,fr,de,it"
        private val BUSINESS_CATEGORIES = setOf("shop", "amenity", "tourism", "leisure", "office", "craft", "building", "landuse")

        fun parseNominatimArray(jsonText: String, includeBusinesses: Boolean = true): List<PlaceSearchResult> {
            val arr = JSONArray(jsonText)
            val out = mutableListOf<PlaceSearchResult>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = parseNominatimSingle(obj, overridePoint = null) ?: continue
                if (!includeBusinesses && parsed.isBusiness) continue
                out.add(parsed)
            }
            return out
        }

        fun parseNominatimSingle(obj: JSONObject, overridePoint: GeoPoint?): PlaceSearchResult? {
            val lat = overridePoint?.lat ?: obj.optString("lat", "").toDoubleOrNull() ?: return null
            val lon = overridePoint?.lon ?: obj.optString("lon", "").toDoubleOrNull() ?: return null

            val category = obj.optString("category", "").lowercase()
            val type = obj.optString("type", "").lowercase()
            val isBusiness = category in BUSINESS_CATEGORIES &&
                type !in setOf("fuel", "parking", "motorcycle_parking", "residential")

            val addr = obj.optJSONObject("address")
            val road = addr?.optString("road", "").orEmpty()
            val house = addr?.optString("house_number", "").orEmpty()
            val streetFull = listOf(road, house).filter { it.isNotBlank() }.joinToString(" ")
            val city = addr?.optString("city", "").orEmpty()
                .ifBlank { addr?.optString("town", "").orEmpty() }
                .ifBlank { addr?.optString("village", "").orEmpty() }
                .ifBlank { addr?.optString("municipality", "").orEmpty() }
            val country = addr?.optString("country", "").orEmpty()

            val rawName = obj.optString("name", "").trim()
            val displayName = obj.optString("display_name", "").trim()
            val name = rawName
                .ifBlank { streetFull }
                .ifBlank { displayName.substringBefore(',').trim() }
            if (name.isBlank()) return null

            val kindLabel = type.replace('_', ' ')
                .takeIf { it.isNotBlank() && it != "administrative" && it != "yes" }
                ?.replaceFirstChar { it.uppercase() }

            val subtitle = buildList {
                if (kindLabel != null) add(kindLabel)
                if (streetFull.isNotBlank() && !streetFull.equals(name, ignoreCase = true)) add(streetFull)
                if (city.isNotBlank() && !city.equals(name, ignoreCase = true)) add(city)
                if (country.isNotBlank()) add(country)
            }.joinToString(" · ").ifBlank { displayName.substringAfter(',', "").trim().take(60) }

            return PlaceSearchResult(
                name = name,
                subtitle = subtitle.ifBlank { "OpenStreetMap" },
                location = GeoPoint(lat = lat, lon = lon),
                isBusiness = isBusiness,
                isOffline = false,
            )
        }

        fun parseOpenMeteoJson(jsonText: String): List<PlaceSearchResult> {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<PlaceSearchResult>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                val lat = o.optDouble("latitude", Double.NaN)
                val lon = o.optDouble("longitude", Double.NaN)
                if (name.isBlank() || lat.isNaN() || lon.isNaN()) continue

                val admin1 = o.optString("admin1", "")
                val country = o.optString("country", "")
                val subtitle = listOf(admin1, country).filter { it.isNotBlank() }.joinToString(" · ")
                out.add(
                    PlaceSearchResult(
                        name = name,
                        subtitle = subtitle.ifBlank { "City / Town" },
                        location = GeoPoint(lat = lat, lon = lon),
                        isBusiness = false,
                        isOffline = false,
                    ),
                )
            }
            return out
        }
    }
}
