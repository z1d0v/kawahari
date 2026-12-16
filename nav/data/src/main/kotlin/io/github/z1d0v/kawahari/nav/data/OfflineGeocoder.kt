package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class PlaceSearchResult(
    val name: String,
    val subtitle: String,
    val location: GeoPoint,
    val isBusiness: Boolean = false,
    val isOffline: Boolean = true,
)

enum class QuickSearchCategory(
    val label: String,
    val queryTerm: String,
    val osmTagFilter: String,
    val sqlSubtitlePrefix: String,
) {
    FUEL("Fuel", "fuel", "amenity:fuel", "fuel"),
    VIEWPOINTS("Viewpoints", "viewpoint", "tourism:viewpoint", "viewpoint"),
    CAFES("Cafés", "cafe", "amenity:cafe", "cafe"),
    PARKING("Parking", "parking", "amenity:parking", "parking"),
    RESTAURANTS("Food", "restaurant", "amenity:restaurant", "restaurant"),
}

/**
 * Progressive offline-first OpenStreetMap place, street, building, category & reverse-geocode search.
 */
interface OfflineGeocoder {
    suspend fun search(
        query: String,
        limit: Int = 10,
        near: GeoPoint? = null,
        includeBusinesses: Boolean = true,
    ): List<PlaceSearchResult>

    /**
     * Progressive streaming search: emits instant 0 ms local/cached matches immediately,
     * then smoothly enriches with live parallel OSM results as they arrive.
     */
    fun searchFlow(
        query: String,
        limit: Int = 8,
        near: GeoPoint? = null,
        includeBusinesses: Boolean = true,
    ): Flow<List<PlaceSearchResult>> = flow {
        emit(search(query, limit, near, includeBusinesses))
    }

    suspend fun searchCategory(
        category: QuickSearchCategory,
        near: GeoPoint,
        limit: Int = 8,
    ): List<PlaceSearchResult> = emptyList()

    suspend fun reverseGeocode(point: GeoPoint): PlaceSearchResult? = null
}
