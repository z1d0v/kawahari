package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.PlannedRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.io.File

/**
 * Local library of rider-saved routes and imported GPX rides (<filesDir>/saved-rides.json).
 */
class SavedRidesStore(
    private val file: File,
) {
    private val _rides = MutableStateFlow(loadAll())
    val rides: StateFlow<List<PlannedRoute>> = _rides

    fun save(route: PlannedRoute) {
        val updated = (_rides.value.filterNot { it.id == route.id } + route)
            .sortedByDescending { it.createdAtMs }
            .take(40)
        _rides.value = updated
        persist(updated)
    }

    fun delete(routeId: String) {
        val updated = _rides.value.filterNot { it.id == routeId }
        _rides.value = updated
        persist(updated)
    }

    private fun persist(list: List<PlannedRoute>) {
        runCatching {
            val arr = JSONArray()
            for (route in list) {
                arr.put(PlannedRouteJsonCodec.encode(route))
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(file)
        }
    }

    private fun loadAll(): List<PlannedRoute> {
        if (!file.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            List(arr.length()) { idx ->
                PlannedRouteJsonCodec.decode(arr.getJSONObject(idx))
            }
        }.getOrDefault(emptyList())
    }
}
