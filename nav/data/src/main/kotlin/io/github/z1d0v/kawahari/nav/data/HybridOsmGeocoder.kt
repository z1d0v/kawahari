package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.AppLanguage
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
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Ultra-responsive progressive multilingual OpenStreetMap geocoder:
 *
 * - Wave 1 (0 ms, zero debounce): Local SQLite FTS5 pool + Bilingual BuiltInGazetteer +
 *   LRU exact/prefix-refined cache so keystrokes respond instantaneously without flicker.
 * - Wave 2 (configured backend first):
 *   - If [endpoints.photonBaseUrl] is configured (self-hosted Photon for commercial/Play scale),
 *     queries dedicated Photon `/api` & `/reverse` directly with zero public Nominatim hits.
 *   - Otherwise (FOSS / community mode), fires Open-Meteo prefix + strictly rate-limited OSM Nominatim.
 */
class HybridOsmGeocoder(
    private val offlineGeocoder: OfflineGeocoder,
    private val bundledIndexProvider: () -> MonodrivePlaceIndex = { MonodrivePlaceIndex.empty() },
    private val hotRingSearch: (query: String, limit: Int, near: GeoPoint?, includeBusinesses: Boolean) -> List<PlaceSearchResult> = { _, _, _, _ -> emptyList() },
    private val endpoints: ServiceEndpoints = ServiceEndpoints(),
    private val languageProvider: () -> AppLanguage = { AppLanguage.SYSTEM },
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

    private val lastPublicNominatimMs = AtomicLong(0L)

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

        // Compact debounce strictly for remote network calls
        delay(if (endpoints.hasDedicatedGeocoder) 140L else 220L)

        // Wave 2: Dedicated self-hosted Photon primary mode OR community fallback
        if (endpoints.hasDedicatedGeocoder) {
            val photonHits = queryPhotonSearch(
                baseUrl = endpoints.photonBaseUrl,
                query = trimmed,
                limit = (limit * 2).coerceAtLeast(10),
                near = near,
                includeBusinesses = includeBusinesses,
            )
            val finalMerged = mergeAndDedupe(builtIn + localFts + photonHits + hotRingHits + bundledHits, limit)
            if (finalMerged.isNotEmpty()) {
                putCache(normKey, finalMerged)
                emit(finalMerged)
            }
            if (photonHits.isNotEmpty() || !endpoints.allowPublicCommunityFallback) {
                return@flow
            }
        }

        if (!endpoints.allowPublicCommunityFallback) {
            return@flow
        }

        // Community mode: Parallel Open-Meteo (fast prefix cities) + rate-limited OSM Nominatim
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

        val remote = if (endpoints.hasDedicatedGeocoder) {
            queryPhotonSearch(
                baseUrl = endpoints.photonBaseUrl,
                query = category.queryTerm,
                limit = (limit * 2).coerceAtLeast(10),
                near = near,
                includeBusinesses = true,
            )
        } else if (endpoints.allowPublicCommunityFallback) {
            queryNominatimSearch(
                query = category.queryTerm,
                limit = (limit * 2).coerceAtLeast(10),
                near = near,
                includeBusinesses = true,
                bounded = true,
            )
        } else {
            emptyList()
        }

        val merged = mergeAndDedupe(local + remote, limit * 2)
            .sortedBy { near.distanceMetersTo(it.location) }
            .take(limit)
        if (merged.isNotEmpty()) putCache(key, merged)
        merged
    }

    override suspend fun reverseGeocode(point: GeoPoint): PlaceSearchResult? = withContext(Dispatchers.IO) {
        val rKey = String.format(Locale.US, "%.5f,%.5f", point.lat, point.lon)
        synchronized(cacheLock) { reverseCache[rKey] }?.let { return@withContext it }

        // Tier 1: Dedicated self-hosted Photon OR community parallel Nominatim + Photon
        val online = if (endpoints.hasDedicatedGeocoder) {
            queryPhotonReverse(endpoints.photonBaseUrl, point)?.place
                ?: if (endpoints.allowPublicCommunityFallback) {
                    queryPublicReversePair(point)
                } else null
        } else if (endpoints.allowPublicCommunityFallback) {
            queryPublicReversePair(point)
        } else {
            null
        }

        // Tier 2: 100% offline SQLite FTS -> bundled place index nearest lookup
        val resolved = online
            ?: offlineGeocoder.reverseGeocode(point)
            ?: bundledIndexProvider().nearest(point, maxDistanceMeters = 18_000.0)

        if (resolved != null) {
            synchronized(cacheLock) { reverseCache[rKey] = resolved }
        }
        resolved
    }

    private suspend fun queryPublicReversePair(point: GeoPoint): PlaceSearchResult? = coroutineScope {
        val nomDeferred = async {
            if (!acquirePublicNominatimSlot()) return@async null
            runCatching {
                val url = "${endpoints.nominatimBaseUrl.trimEnd('/')}/reverse".toHttpUrl().newBuilder()
                    .addQueryParameter("lat", String.format(Locale.US, "%.6f", point.lat))
                    .addQueryParameter("lon", String.format(Locale.US, "%.6f", point.lon))
                    .addQueryParameter("zoom", "18")
                    .addQueryParameter("format", "jsonv2")
                    .addQueryParameter("addressdetails", "1")
                    .addQueryParameter("namedetails", "1")
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", endpoints.userAgent)
                    .header("Accept-Language", activeAcceptLanguage())
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    parseNominatimReverseCandidate(JSONObject(body), tapPoint = point)
                }
            }.getOrNull()
        }
        val photonDeferred = async {
            queryPhotonReverse(endpoints.publicPhotonBaseUrl, point)
        }
        mergeReverseCandidates(nomDeferred.await(), photonDeferred.await())
    }

    private fun queryPhotonReverse(baseUrl: String, point: GeoPoint): ReverseCandidate? = runCatching {
        val url = "${baseUrl.trimEnd('/')}/reverse".toHttpUrl().newBuilder()
            .addQueryParameter("lat", String.format(Locale.US, "%.6f", point.lat))
            .addQueryParameter("lon", String.format(Locale.US, "%.6f", point.lon))
            .addQueryParameter("limit", "5")
            .addQueryParameter("radius", "0.06")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", endpoints.userAgent)
            .header("Accept-Language", activeAcceptLanguage())
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string() ?: return@use null
            parsePhotonReverseCandidate(body, tapPoint = point)
        }
    }.getOrNull()

    private fun queryPhotonSearch(
        baseUrl: String,
        query: String,
        limit: Int,
        near: GeoPoint?,
        includeBusinesses: Boolean,
    ): List<PlaceSearchResult> = runCatching {
        val lang = languageProvider().resolve()
        val photonLang = when (lang) {
            AppLanguage.DE -> "de"
            AppLanguage.FR -> "fr"
            AppLanguage.IT -> "it"
            else -> "en"
        }
        val urlBuilder = "${baseUrl.trimEnd('/')}/api".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("lang", photonLang)
        if (near != null) {
            urlBuilder
                .addQueryParameter("lat", String.format(Locale.US, "%.5f", near.lat))
                .addQueryParameter("lon", String.format(Locale.US, "%.5f", near.lon))
        }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", endpoints.userAgent)
            .header("Accept-Language", activeAcceptLanguage())
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            parsePhotonSearchJson(body, includeBusinesses)
        }
    }.getOrDefault(emptyList())

    private fun acquirePublicNominatimSlot(): Boolean {
        val now = System.currentTimeMillis()
        val prev = lastPublicNominatimMs.get()
        if (now - prev < PUBLIC_NOMINATIM_MIN_SPACING_MS) return false
        return lastPublicNominatimMs.compareAndSet(prev, now)
    }

    private fun activeAcceptLanguage(): String =
        languageProvider().resolve().acceptLanguageHeader

    private fun queryNominatimSearch(
        query: String,
        limit: Int,
        near: GeoPoint?,
        includeBusinesses: Boolean,
        bounded: Boolean,
    ): List<PlaceSearchResult> {
        if (!acquirePublicNominatimSlot()) return emptyList()
        return runCatching {
            val urlBuilder = "${endpoints.nominatimBaseUrl.trimEnd('/')}/search".toHttpUrl().newBuilder()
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
                .header("User-Agent", endpoints.userAgent)
                .header("Accept-Language", activeAcceptLanguage())
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                parseNominatimArray(body, includeBusinesses)
            }
        }.getOrDefault(emptyList())
    }

    private fun queryOpenMeteoPrefix(query: String, count: Int, near: GeoPoint?): List<PlaceSearchResult> = runCatching {
        val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", query)
            .addQueryParameter("count", count.toString())
            .addQueryParameter("format", "json")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", endpoints.userAgent)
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
        private const val PUBLIC_NOMINATIM_MIN_SPACING_MS = 1_100L
        private val BUSINESS_CATEGORIES = setOf("shop", "amenity", "tourism", "leisure", "office", "craft", "building", "landuse")

        fun parsePhotonSearchJson(jsonText: String, includeBusinesses: Boolean = true): List<PlaceSearchResult> {
            val root = JSONObject(jsonText)
            val features = root.optJSONArray("features") ?: return emptyList()
            val out = mutableListOf<PlaceSearchResult>()
            for (i in 0 until features.length()) {
                val feat = features.optJSONObject(i) ?: continue
                val props = feat.optJSONObject("properties") ?: continue
                val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue

                val osmKey = props.optString("osm_key", "").lowercase()
                val osmValue = props.optString("osm_value", "").lowercase()
                val isBusiness = osmKey in BUSINESS_CATEGORIES &&
                    osmValue !in setOf("fuel", "parking", "motorcycle_parking", "residential")
                if (!includeBusinesses && isBusiness) continue

                val street = props.optString("street", "").trim()
                val house = props.optString("housenumber", "").trim()
                val streetFull = listOf(street, house).filter { it.isNotBlank() }.joinToString(" ")
                val rawName = props.optString("name", "").trim()
                val city = props.optString("city", "").trim()
                    .ifBlank { props.optString("county", "").trim() }
                    .ifBlank { props.optString("state", "").trim() }
                val country = props.optString("country", "").trim()
                val postcode = props.optString("postcode", "").trim()
                val name = rawName.ifBlank { streetFull }.ifBlank { city }
                if (name.isBlank()) continue

                val cityWithPost = listOf(postcode, city).filter { it.isNotBlank() }.joinToString(" ")
                val subtitle = buildList {
                    if (streetFull.isNotBlank() && !streetFull.equals(name, ignoreCase = true)) add(streetFull)
                    if (cityWithPost.isNotBlank() && !city.equals(name, ignoreCase = true)) add(cityWithPost)
                    if (country.isNotBlank() && size < 3) add(country)
                }.joinToString(" · ")

                out.add(
                    PlaceSearchResult(
                        name = name,
                        subtitle = subtitle.ifBlank { "OpenStreetMap" },
                        location = GeoPoint(lat = lat, lon = lon),
                        isBusiness = isBusiness,
                        isOffline = false,
                    ),
                )
            }
            return out
        }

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

        private const val OBJECT_SNAP_MAX_METERS = 45.0
        private val SNAPPABLE_OBJECT_CATEGORIES = setOf(
            "building", "place", "amenity", "shop", "tourism", "leisure", "office", "craft", "historic", "man_made", "healthcare",
        )

        internal data class ReverseCandidate(
            val place: PlaceSearchResult,
            val houseNumber: String?,
            val street: String?,
            val snappedToObject: Boolean,
            val hasNamedPoi: Boolean,
        )

        internal fun mergeReverseCandidates(
            nominatim: ReverseCandidate?,
            photon: ReverseCandidate?,
        ): PlaceSearchResult? {
            if (nominatim == null) return photon?.place
            if (photon == null) return nominatim.place

            // If Nominatim already has the building house number, prefer it (preserving snapped center)
            if (!nominatim.houseNumber.isNullOrBlank()) {
                return if (!nominatim.snappedToObject && photon.snappedToObject) {
                    nominatim.place.copy(location = photon.place.location)
                } else {
                    nominatim.place
                }
            }

            // Photon rescued the exact building house number!
            if (!photon.houseNumber.isNullOrBlank()) {
                val snappedLoc = if (photon.snappedToObject) photon.place.location else nominatim.place.location
                return if (nominatim.hasNamedPoi && !photon.hasNamedPoi) {
                    val fullStreet = listOfNotNull(
                        photon.street?.takeIf { it.isNotBlank() } ?: nominatim.street?.takeIf { it.isNotBlank() },
                        photon.houseNumber,
                    ).joinToString(" ")
                    val baseSub = nominatim.place.subtitle
                    val enrichedSub = when {
                        fullStreet.isBlank() -> baseSub
                        !nominatim.street.isNullOrBlank() && baseSub.contains(nominatim.street, ignoreCase = true) ->
                            baseSub.replace(nominatim.street, fullStreet, ignoreCase = true)
                        baseSub.contains(fullStreet, ignoreCase = true) -> baseSub
                        else -> listOf(fullStreet, baseSub).filter { it.isNotBlank() }.joinToString(" · ")
                    }
                    nominatim.place.copy(subtitle = enrichedSub, location = snappedLoc)
                } else {
                    photon.place.copy(location = snappedLoc)
                }
            }

            // Neither has a house number: prefer Nominatim's richer address, adopting Photon's snapped building center if available
            return if (!nominatim.snappedToObject && photon.snappedToObject) {
                nominatim.place.copy(location = photon.place.location)
            } else {
                nominatim.place
            }
        }

        internal fun parseNominatimReverseCandidate(obj: JSONObject, tapPoint: GeoPoint): ReverseCandidate? {
            val objLat = obj.optString("lat", "").toDoubleOrNull()
            val objLon = obj.optString("lon", "").toDoubleOrNull()
            val category = obj.optString("category", "").lowercase()
            val type = obj.optString("type", "").lowercase()
            val addr = obj.optJSONObject("address")
            val house = addr?.optString("house_number", "").orEmpty().trim()
            val road = addr?.optString("road", "").orEmpty()
                .ifBlank { addr?.optString("pedestrian", "").orEmpty() }
                .ifBlank { addr?.optString("footway", "").orEmpty() }
                .ifBlank { addr?.optString("cycleway", "").orEmpty() }
                .ifBlank { addr?.optString("path", "").orEmpty() }
                .ifBlank { addr?.optString("square", "").orEmpty() }
                .trim()

            val objPt = if (objLat != null && objLon != null) GeoPoint(objLat, objLon) else null
            val isSnappableObject = house.isNotBlank() ||
                category in SNAPPABLE_OBJECT_CATEGORIES ||
                type == "house" || type == "yes" || type == "apartments" || type == "commercial"
            val snappedPt = if (objPt != null && isSnappableObject && tapPoint.distanceMetersTo(objPt) <= OBJECT_SNAP_MAX_METERS) {
                objPt
            } else {
                null
            }

            val parsed = parseNominatimSingle(obj, overridePoint = snappedPt ?: tapPoint) ?: return null
            val rawName = obj.optString("name", "").trim()
            val hasNamedPoi = rawName.isNotBlank() && !rawName.equals(road, ignoreCase = true)
            return ReverseCandidate(
                place = parsed,
                houseNumber = house.takeIf { it.isNotBlank() },
                street = road.takeIf { it.isNotBlank() },
                snappedToObject = snappedPt != null,
                hasNamedPoi = hasNamedPoi,
            )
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
                .ifBlank { addr?.optString("pedestrian", "").orEmpty() }
                .ifBlank { addr?.optString("footway", "").orEmpty() }
                .ifBlank { addr?.optString("cycleway", "").orEmpty() }
                .ifBlank { addr?.optString("path", "").orEmpty() }
                .ifBlank { addr?.optString("square", "").orEmpty() }
            val house = addr?.optString("house_number", "").orEmpty()
            val streetFull = listOf(road, house).filter { it.isNotBlank() }.joinToString(" ")
            val neighbourhood = addr?.optString("neighbourhood", "").orEmpty()
                .ifBlank { addr?.optString("suburb", "").orEmpty() }
                .ifBlank { addr?.optString("quarter", "").orEmpty() }
            val postcode = addr?.optString("postcode", "").orEmpty()
            val city = addr?.optString("city", "").orEmpty()
                .ifBlank { addr?.optString("town", "").orEmpty() }
                .ifBlank { addr?.optString("village", "").orEmpty() }
                .ifBlank { addr?.optString("municipality", "").orEmpty() }
            val country = addr?.optString("country", "").orEmpty()

            val buildingOrPoi = addr?.optString("amenity", "").orEmpty()
                .ifBlank { addr?.optString("shop", "").orEmpty() }
                .ifBlank { addr?.optString("tourism", "").orEmpty() }
                .ifBlank { addr?.optString("building", "").orEmpty() }
                .ifBlank { addr?.optString("office", "").orEmpty() }
                .ifBlank { addr?.optString("leisure", "").orEmpty() }

            val rawName = obj.optString("name", "").trim()
            val displayName = obj.optString("display_name", "").trim()
            val name = rawName
                .ifBlank { buildingOrPoi }
                .ifBlank { streetFull }
                .ifBlank { neighbourhood }
                .ifBlank { city }
                .ifBlank { displayName.substringBefore(',').trim() }
            if (name.isBlank()) return null

            val kindLabel = type.replace('_', ' ')
                .takeIf { it.isNotBlank() && it != "administrative" && it != "yes" && it != "house" && it != "unclassified" }
                ?.replaceFirstChar { it.uppercase() }

            val cityWithPost = listOf(postcode, city).filter { it.isNotBlank() }.joinToString(" ")
            val subtitle = buildList {
                if (streetFull.isNotBlank() && !streetFull.equals(name, ignoreCase = true)) add(streetFull)
                if (neighbourhood.isNotBlank() && !neighbourhood.equals(name, ignoreCase = true) && !neighbourhood.equals(city, ignoreCase = true)) {
                    add(neighbourhood)
                }
                if (cityWithPost.isNotBlank() && !city.equals(name, ignoreCase = true)) add(cityWithPost)
                if (country.isNotBlank() && size < 3) add(country)
                if (isEmpty() && kindLabel != null) add(kindLabel)
            }.joinToString(" · ").ifBlank { displayName.substringAfter(',', "").trim().take(64) }

            return PlaceSearchResult(
                name = name,
                subtitle = subtitle.ifBlank { "OpenStreetMap" },
                location = GeoPoint(lat = lat, lon = lon),
                isBusiness = isBusiness,
                isOffline = false,
            )
        }

        internal fun parsePhotonReverseCandidate(jsonText: String, tapPoint: GeoPoint): ReverseCandidate? {
            val root = JSONObject(jsonText)
            val features = root.optJSONArray("features") ?: return null
            if (features.length() == 0) return null

            var bestCandidate: ReverseCandidate? = null
            var bestScore = Double.NEGATIVE_INFINITY

            for (i in 0 until features.length()) {
                val feat = features.optJSONObject(i) ?: continue
                val props = feat.optJSONObject("properties") ?: continue
                val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates")
                val featPt = if (coords != null && coords.length() >= 2) {
                    val fLon = coords.optDouble(0, Double.NaN)
                    val fLat = coords.optDouble(1, Double.NaN)
                    if (!fLat.isNaN() && !fLon.isNaN()) GeoPoint(lat = fLat, lon = fLon) else null
                } else {
                    null
                }
                val distMeters = featPt?.let { tapPoint.distanceMetersTo(it) } ?: 999.0

                val rawName = props.optString("name", "").trim()
                val street = props.optString("street", "").trim()
                val house = props.optString("housenumber", "").trim()
                val streetFull = listOf(street, house).filter { it.isNotBlank() }.joinToString(" ")
                val district = props.optString("district", "").trim()
                    .ifBlank { props.optString("locality", "").trim() }
                val postcode = props.optString("postcode", "").trim()
                val city = props.optString("city", "").trim()
                    .ifBlank { props.optString("county", "").trim() }
                val country = props.optString("country", "").trim()
                val osmKey = props.optString("osm_key", "").lowercase()
                val osmValue = props.optString("osm_value", "").lowercase()
                val type = props.optString("type", "").lowercase()

                val primary = rawName
                    .ifBlank { streetFull }
                    .ifBlank { district }
                    .ifBlank { city }
                if (primary.isBlank()) continue

                val isSnappableObject = house.isNotBlank() ||
                    type == "house" ||
                    osmKey in SNAPPABLE_OBJECT_CATEGORIES
                val snappedPt = if (featPt != null && isSnappableObject && distMeters <= OBJECT_SNAP_MAX_METERS) {
                    featPt
                } else {
                    null
                }

                // Rank closest building/house-number or POI highest
                var score = 100.0 - distMeters
                if (house.isNotBlank() && distMeters <= OBJECT_SNAP_MAX_METERS) score += 85.0
                if (rawName.isNotBlank() && osmKey in SNAPPABLE_OBJECT_CATEGORIES && distMeters <= 35.0) score += 50.0
                if (street.isNotBlank()) score += 15.0

                if (score > bestScore) {
                    bestScore = score
                    val cityWithPost = listOf(postcode, city).filter { it.isNotBlank() }.joinToString(" ")
                    val subtitle = buildList {
                        if (streetFull.isNotBlank() && !streetFull.equals(primary, ignoreCase = true)) add(streetFull)
                        if (district.isNotBlank() && !district.equals(primary, ignoreCase = true) && !district.equals(city, ignoreCase = true)) {
                            add(district)
                        }
                        if (cityWithPost.isNotBlank() && !city.equals(primary, ignoreCase = true)) add(cityWithPost)
                        if (country.isNotBlank() && size < 3) add(country)
                    }.joinToString(" · ")

                    val isBusiness = osmKey in BUSINESS_CATEGORIES &&
                        osmValue !in setOf("fuel", "parking", "motorcycle_parking", "residential")

                    bestCandidate = ReverseCandidate(
                        place = PlaceSearchResult(
                            name = primary,
                            subtitle = subtitle.ifBlank { "OpenStreetMap" },
                            location = snappedPt ?: tapPoint,
                            isBusiness = isBusiness,
                            isOffline = false,
                        ),
                        houseNumber = house.takeIf { it.isNotBlank() },
                        street = street.takeIf { it.isNotBlank() },
                        snappedToObject = snappedPt != null,
                        hasNamedPoi = rawName.isNotBlank() && !rawName.equals(street, ignoreCase = true),
                    )
                }
            }
            return bestCandidate
        }

        fun parsePhotonReverseJson(jsonText: String, overridePoint: GeoPoint): PlaceSearchResult? =
            parsePhotonReverseCandidate(jsonText, tapPoint = overridePoint)?.place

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
