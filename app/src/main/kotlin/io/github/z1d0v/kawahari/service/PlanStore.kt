package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.PlannedRoute
import org.json.JSONObject
import java.io.File

/**
 * Persists the rider's planned route to local JSON so plans survive app close and phone reboot.
 */
class PlanStore(
    private val file: File,
) {
    fun save(route: PlannedRoute) {
        val root = PlannedRouteJsonCodec.encode(route)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(file)
    }

    fun load(): PlannedRoute? {
        if (!file.isFile) return null
        return runCatching {
            PlannedRouteJsonCodec.decode(JSONObject(file.readText()))
        }.getOrNull()
    }

    fun clear() {
        if (file.exists()) file.delete()
    }

    companion object {
        const val STALE_PLAN_MS = 12 * 60 * 60 * 1000L
    }
}
