package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists the rider's planned route to local JSON so plans survive app close and phone reboot.
 */
class PlanStore(
    private val file: File,
) {
    fun save(route: PlannedRoute) {
        val root = JSONObject().apply {
            put("id", route.id)
            put("title", route.title)
            put("profile", route.profile.name)
            put("totalDistanceMeters", route.totalDistanceMeters)
            put("estimatedDurationSec", route.estimatedDurationSec)
            put("createdAtMs", route.createdAtMs)
            put("geometry", JSONArray().apply {
                route.geometry.forEach { pt ->
                    put(JSONArray().put(pt.lat).put(pt.lon))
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
        }
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(file)
    }

    fun load(): PlannedRoute? {
        if (!file.isFile) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val geomArr = root.getJSONArray("geometry")
            val geom = List(geomArr.length()) { i ->
                val pair = geomArr.getJSONArray(i)
                GeoPoint(lat = pair.getDouble(0), lon = pair.getDouble(1))
            }
            val wpArr = root.optJSONArray("waypoints")
            val wps = if (wpArr != null) {
                List(wpArr.length()) { i ->
                    val pair = wpArr.getJSONArray(i)
                    GeoPoint(lat = pair.getDouble(0), lon = pair.getDouble(1))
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
        }.getOrNull()
    }

    fun clear() {
        if (file.exists()) file.delete()
    }

    companion object {
        const val STALE_PLAN_MS = 12 * 60 * 60 * 1000L
    }
}
