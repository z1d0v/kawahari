package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared JSON serializer/deserializer for [PlannedRoute] (geometry with optional SRTM elevation,
 * waypoints, and turn steps), used by both [PlanStore] and [SavedRidesStore].
 */
internal object PlannedRouteJsonCodec {

    fun encode(route: PlannedRoute): JSONObject = JSONObject().apply {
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
                put(JSONArray().put(pt.lat).put(pt.lon).apply {
                    pt.elevationM?.let { put(it.toDouble()) }
                })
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

    fun decode(root: JSONObject): PlannedRoute {
        val geom = decodePoints(root.getJSONArray("geometry"))
        val wps = root.optJSONArray("waypoints")?.let(::decodePoints).orEmpty()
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
        } else {
            emptyList()
        }

        return PlannedRoute(
            id = root.getString("id"),
            title = root.getString("title"),
            profile = runCatching { RouteProfile.valueOf(root.getString("profile")) }.getOrDefault(RouteProfile.FASTEST),
            totalDistanceMeters = root.getInt("totalDistanceMeters"),
            estimatedDurationSec = root.getInt("estimatedDurationSec"),
            geometry = geom,
            waypoints = wps,
            steps = steps,
            createdAtMs = root.optLong("createdAtMs", 0L),
        )
    }

    private fun decodePoints(arr: JSONArray): List<GeoPoint> = List(arr.length()) { i ->
        val p = arr.getJSONArray(i)
        GeoPoint(
            lat = p.getDouble(0),
            lon = p.getDouble(1),
            elevationM = if (p.length() >= 3) p.getDouble(2).toFloat() else null,
        )
    }
}
