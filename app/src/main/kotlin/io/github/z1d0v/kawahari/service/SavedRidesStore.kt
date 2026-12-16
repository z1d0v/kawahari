package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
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
                arr.put(
                    JSONObject().apply {
                        put("id", route.id)
                        put("title", route.title)
                        put("profile", route.profile.name)
                        put("totalDistanceMeters", route.totalDistanceMeters)
                        put("estimatedDurationSec", route.estimatedDurationSec)
                        put("createdAtMs", route.createdAtMs)
                        put("geometry", JSONArray().apply {
                            route.geometry.forEach { pt ->
                                put(JSONArray().put(pt.lat).put(pt.lon).apply {
                                    pt.elevationM?.let { put(it.toDouble()) }
                                })
                            }
                        })
                        put("waypoints", JSONArray().apply {
                            route.waypoints.forEach { pt ->
                                put(JSONArray().put(pt.lat).put(pt.lon))
                            }
                        })
                        put("steps", JSONArray().apply {
                            route.steps.forEach { st ->
                                put(
                                    JSONObject().apply {
                                        put("type", st.type.name)
                                        put("dist", st.distanceFromStartMeters)
                                        put("idx", st.geometryIndex)
                                        put("street", st.streetName)
                                        if (st.roundaboutExit != null) put("exit", st.roundaboutExit)
                                    },
                                )
                            }
                        })
                    },
                )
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
                val root = arr.getJSONObject(idx)
                val geomArr = root.getJSONArray("geometry")
                val geom = List(geomArr.length()) { i ->
                    val p = geomArr.getJSONArray(i)
                    GeoPoint(
                        lat = p.getDouble(0),
                        lon = p.getDouble(1),
                        elevationM = if (p.length() >= 3) p.getDouble(2).toFloat() else null,
                    )
                }
                val wpArr = root.optJSONArray("waypoints")
                val wps = if (wpArr != null) {
                    List(wpArr.length()) { i ->
                        val p = wpArr.getJSONArray(i)
                        GeoPoint(lat = p.getDouble(0), lon = p.getDouble(1))
                    }
                } else emptyList()
                val stepsArr = root.optJSONArray("steps")
                val steps = if (stepsArr != null) {
                    List(stepsArr.length()) { i ->
                        val o = stepsArr.getJSONObject(i)
                        RouteStep(
                            type = runCatching { ManeuverType.valueOf(o.getString("type")) }.getOrDefault(ManeuverType.STRAIGHT),
                            distanceFromStartMeters = o.getInt("dist"),
                            geometryIndex = o.getInt("idx"),
                            streetName = o.optString("street", ""),
                            roundaboutExit = if (o.has("exit")) o.getInt("exit") else null,
                        )
                    }
                } else emptyList()
                PlannedRoute(
                    id = root.getString("id"),
                    title = root.getString("title"),
                    profile = runCatching { RouteProfile.valueOf(root.getString("profile")) }.getOrDefault(RouteProfile.CURVY),
                    totalDistanceMeters = root.getInt("totalDistanceMeters"),
                    estimatedDurationSec = root.getInt("estimatedDurationSec"),
                    geometry = geom,
                    waypoints = wps,
                    steps = steps,
                    createdAtMs = root.optLong("createdAtMs", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }
}
