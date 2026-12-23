package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.abs

data class SavedPlace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val subtitle: String,
    val location: GeoPoint,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class PlacesMemory(
    val home: SavedPlace? = null,
    val work: SavedPlace? = null,
    val parkedBike: SavedPlace? = null,
    val favorites: List<SavedPlace> = emptyList(),
    val recents: List<SavedPlace> = emptyList(),
)

/**
 * Persistent Waze/CoMaps-style Favorites (Home, Work, starred places) & Recent Picks memory.
 */
class PlacesStore(
    private val file: File,
) {
    private val _memory = MutableStateFlow(load())
    val memory: StateFlow<PlacesMemory> = _memory

    fun setHome(place: SavedPlace) {
        update { it.copy(home = place.copy(updatedAtMs = System.currentTimeMillis())) }
    }

    fun clearHome() {
        update { it.copy(home = null) }
    }

    fun setWork(place: SavedPlace) {
        update { it.copy(work = place.copy(updatedAtMs = System.currentTimeMillis())) }
    }

    fun clearWork() {
        update { it.copy(work = null) }
    }

    fun setParkedBike(place: SavedPlace) {
        update { it.copy(parkedBike = place.copy(name = "Parked Bike", updatedAtMs = System.currentTimeMillis())) }
    }

    fun clearParkedBike() {
        if (_memory.value.parkedBike != null) {
            update { it.copy(parkedBike = null) }
        }
    }

    fun isFavorite(point: GeoPoint): Boolean =
        _memory.value.favorites.any { matchesCoord(it.location, point) }

    fun toggleFavorite(name: String, subtitle: String, point: GeoPoint): Boolean {
        var added = false
        update { cur ->
            val existing = cur.favorites.firstOrNull { matchesCoord(it.location, point) }
            if (existing != null) {
                cur.copy(favorites = cur.favorites.filterNot { it.id == existing.id })
            } else {
                added = true
                val item = SavedPlace(name = name, subtitle = subtitle, location = point)
                cur.copy(favorites = (listOf(item) + cur.favorites).take(24))
            }
        }
        return added
    }

    fun removeFavorite(id: String) {
        update { cur -> cur.copy(favorites = cur.favorites.filterNot { it.id == id }) }
    }

    fun recordRecent(name: String, subtitle: String, point: GeoPoint) {
        update { cur ->
            val filtered = cur.recents.filterNot {
                it.name.equals(name, ignoreCase = true) || matchesCoord(it.location, point)
            }
            val item = SavedPlace(name = name, subtitle = subtitle, location = point)
            cur.copy(recents = (listOf(item) + filtered).take(12))
        }
    }

    fun clearRecents() {
        update { it.copy(recents = emptyList()) }
    }

    private fun update(transform: (PlacesMemory) -> PlacesMemory) {
        val next = transform(_memory.value)
        _memory.value = next
        persist(next)
    }

    private fun matchesCoord(a: GeoPoint, b: GeoPoint): Boolean =
        abs(a.lat - b.lat) < 0.0012 && abs(a.lon - b.lon) < 0.0012

    private fun persist(mem: PlacesMemory) {
        runCatching {
            val root = JSONObject().apply {
                mem.home?.let { put("home", encodePlace(it)) }
                mem.work?.let { put("work", encodePlace(it)) }
                mem.parkedBike?.let { put("parkedBike", encodePlace(it)) }
                put("favorites", JSONArray().apply { mem.favorites.forEach { put(encodePlace(it)) } })
                put("recents", JSONArray().apply { mem.recents.forEach { put(encodePlace(it)) } })
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        }
    }

    private fun load(): PlacesMemory {
        if (!file.isFile) return PlacesMemory()
        return runCatching {
            val root = JSONObject(file.readText())
            PlacesMemory(
                home = root.optJSONObject("home")?.let(::decodePlace),
                work = root.optJSONObject("work")?.let(::decodePlace),
                parkedBike = root.optJSONObject("parkedBike")?.let(::decodePlace),
                favorites = decodeArray(root.optJSONArray("favorites")),
                recents = decodeArray(root.optJSONArray("recents")),
            )
        }.getOrDefault(PlacesMemory())
    }

    private fun encodePlace(p: SavedPlace) = JSONObject().apply {
        put("id", p.id)
        put("name", p.name)
        put("subtitle", p.subtitle)
        put("lat", p.location.lat)
        put("lon", p.location.lon)
        put("ts", p.updatedAtMs)
    }

    private fun decodePlace(o: JSONObject) = SavedPlace(
        id = o.optString("id", UUID.randomUUID().toString()),
        name = o.getString("name"),
        subtitle = o.optString("subtitle", ""),
        location = GeoPoint(lat = o.getDouble("lat"), lon = o.getDouble("lon")),
        updatedAtMs = o.optLong("ts", 0L),
    )

    private fun decodeArray(arr: JSONArray?): List<SavedPlace> {
        if (arr == null) return emptyList()
        return List(arr.length()) { i -> decodePlace(arr.getJSONObject(i)) }
    }
}
