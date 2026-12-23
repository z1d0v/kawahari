package io.github.z1d0v.kawahari.nav.data

import android.content.Context
import btools.router.KawahariVoiceHintReader
import btools.router.OsmNodeNamed
import btools.router.RoutingContext
import btools.router.RoutingEngine
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Embedded offline motorcycle router backed by BRouter (brouter-core).
 * Uses .rd5 segment tiles + lookups.dat inside a region pack's routing/ directory
 * and Kawahari's bundled motorcycle-{fastest,curvy,extra-curvy}.brf profiles.
 */
class BRouterOfflineRouter(
    private val context: Context,
    private val segmentsDirProvider: () -> File?,
) : OfflineRouter {

    override val engineName: String = "BRouter (embedded)"

    private val profilesDir: File by lazy {
        File(context.filesDir, "routing-profiles").apply { mkdirs() }
    }

    private val extractedProfiles = ConcurrentHashMap<RouteProfile, File>()

    // 32-entry LRU cache so repeated route calculations & profile switches return in 0 ms
    private val routeCacheLock = Any()
    private val routeCache = object : LinkedHashMap<String, RouteBenchmark>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RouteBenchmark>?): Boolean = size > 32
    }

    override suspend fun computeRoute(
        origin: GeoPoint,
        destination: GeoPoint,
        viaPoints: List<GeoPoint>,
        options: RouteOptions,
    ): RouteBenchmark = withContext(Dispatchers.IO) {
        val segDir = segmentsDirProvider()
            ?: error("No offline routing segments installed. Download routing data in Settings -> Offline Maps.")
        require(segDir.isDirectory && segDir.listFiles { f -> f.extension == "rd5" }?.isNotEmpty() == true) {
            "No .rd5 segment files found in ${segDir.absolutePath}"
        }

        val cacheKey = buildCacheKey(origin, destination, viaPoints, options)
        synchronized(routeCacheLock) { routeCache[cacheKey] }?.let { cached ->
            return@withContext cached.copy(computeMs = 0L)
        }

        val profileFile = ensureProfileFile(options.profile)
        val startNs = System.nanoTime()

        val isWalking = options.profile.isWalking
        val rc = RoutingContext().apply {
            localFunction = profileFile.absolutePath
            turnInstructionMode = 2
            memoryclass = 256
            carMode = !isWalking
            keyValues = hashMapOf(
                "avoid_motorways" to if (options.avoidMotorways) "1" else "0",
                "avoid_unpaved" to if (options.avoidUnpaved) "1" else "0",
                "avoid_stairs" to if (options.avoidStairs) "1" else "0",
            )
        }

        val waypoints = buildList {
            add(toOsmNode(origin, "from"))
            viaPoints.forEachIndexed { idx, pt -> add(toOsmNode(pt, "via_$idx")) }
            add(toOsmNode(destination, "to"))
        }

        val timeoutMs = when (options.profile) {
            RouteProfile.FASTEST -> 25_000L
            RouteProfile.CURVY -> 30_000L
            RouteProfile.EXTRA_CURVY -> 30_000L
            RouteProfile.WALK_DIRECT -> 20_000L
            RouteProfile.WALK_SCENIC -> 25_000L
        }

        val engine = RoutingEngine(null, null, segDir, waypoints, rc, RoutingEngine.BROUTER_ENGINEMODE_ROUTING)
        val track = suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                runCatching { engine.terminate() }
            }
            val worker = Thread({
                try {
                    engine.doRun(timeoutMs)
                    val err = engine.errorMessage
                    val found = engine.foundTrack
                    if (!cont.isActive) return@Thread
                    when {
                        !err.isNullOrBlank() -> cont.resumeWithException(IllegalStateException("BRouter: $err"))
                        found == null -> cont.resumeWithException(IllegalStateException("BRouter returned no route"))
                        else -> cont.resume(found)
                    }
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resumeWithException(t)
                }
            }, "kawahari-brouter-${options.profile.name.lowercase()}")
            worker.isDaemon = true
            worker.start()
        }
        val computeMs = (System.nanoTime() - startNs) / 1_000_000L

        val geometry = track.nodes.map { node ->
            val rawElev = node.getSElev()
            GeoPoint(
                lat = fromBRouterLat(node.getILat()),
                lon = fromBRouterLon(node.getILon()),
                elevationM = if (rawElev != Short.MIN_VALUE) node.getElev().toFloat() else null,
            )
        }

        val cumDist = DoubleArray(geometry.size)
        for (i in 1 until geometry.size) {
            cumDist[i] = cumDist[i - 1] + geometry[i - 1].distanceMetersTo(geometry[i])
        }

        val rawHints = KawahariVoiceHintReader.extractHints(track)
        val steps = buildList {
            for (h in rawHints) {
                val idx = h.indexInTrack.coerceIn(0, (geometry.size - 1).coerceAtLeast(0))
                val type = mapVoiceHintCmd(h.cmd)
                if (type == ManeuverType.STRAIGHT) continue
                add(
                    RouteStep(
                        type = type,
                        distanceFromStartMeters = cumDist.getOrElse(idx) { 0.0 }.toInt(),
                        geometryIndex = idx,
                        streetName = formatRoadLabel(type, h.roundaboutExit, h.wayKeyValues),
                        roundaboutExit = h.roundaboutExit.takeIf { it > 0 },
                    ),
                )
            }
            if (geometry.isNotEmpty()) {
                add(
                    RouteStep(
                        type = ManeuverType.ARRIVE,
                        distanceFromStartMeters = track.distance,
                        geometryIndex = geometry.lastIndex,
                        streetName = "Destination",
                    ),
                )
            }
        }

        val distanceM = track.distance
        // Walking uses realistic pedestrian flat + climb timing (Tobler-style ~4.85 km/h + climb);
        // motorcycling uses BRouter totalSeconds with sensible fallback.
        val durationSec = if (isWalking) {
            estimateWalkingDurationSec(distanceM, geometry)
        } else if (track.totalSeconds > 0) {
            track.totalSeconds
        } else {
            val avgSpeedMps = when (options.profile) {
                RouteProfile.FASTEST -> 22.0
                RouteProfile.CURVY -> 16.5
                RouteProfile.EXTRA_CURVY -> 14.0
                RouteProfile.WALK_DIRECT, RouteProfile.WALK_SCENIC -> 1.35
            }
            (distanceM / avgSpeedMps).toInt()
        }

        val titleDist = if (distanceM < 1000) "${distanceM} m" else String.format(Locale.US, "%.1f km", distanceM / 1000.0)
        val result = RouteBenchmark(
            engineName = engineName,
            computeMs = computeMs,
            route = PlannedRoute(
                id = UUID.randomUUID().toString(),
                title = "${options.profile.label} ($titleDist)",
                profile = options.profile,
                totalDistanceMeters = distanceM,
                estimatedDurationSec = durationSec,
                geometry = geometry,
                waypoints = viaPoints + destination,
                steps = steps,
                createdAtMs = System.currentTimeMillis(),
            ),
        )
        synchronized(routeCacheLock) { routeCache[cacheKey] = result }
        result
    }

    private fun buildCacheKey(
        origin: GeoPoint,
        destination: GeoPoint,
        viaPoints: List<GeoPoint>,
        options: RouteOptions,
    ): String {
        val viaPart = viaPoints.joinToString(";") {
            String.format(Locale.US, "%.4f,%.4f", it.lat, it.lon)
        }
        return String.format(
            Locale.US,
            "%.4f,%.4f>%.4f,%.4f|%s|%s|%b|%b|%b",
            origin.lat,
            origin.lon,
            destination.lat,
            destination.lon,
            viaPart,
            options.profile.name,
            options.avoidMotorways,
            options.avoidUnpaved,
            options.avoidStairs,
        )
    }

    override suspend fun computeQuickLoop(
        origin: GeoPoint,
        targetDistanceKm: Int,
        headingDegrees: Float?,
        options: RouteOptions,
    ): RouteBenchmark {
        val baseBearing = headingDegrees?.toDouble() ?: 0.0
        // Triangular loop geometry: two anchor points at ~0.32 * total loop length, +/- 35 deg around heading
        val legRadiusMeters = (targetDistanceKm * 1000.0) * 0.30
        val via1 = offsetPoint(origin, legRadiusMeters, (baseBearing - 35.0 + 360.0) % 360.0)
        val via2 = offsetPoint(origin, legRadiusMeters, (baseBearing + 35.0) % 360.0)
        return computeRoute(
            origin = origin,
            destination = origin,
            viaPoints = listOf(via1, via2),
            options = options,
        )
    }

    private fun ensureProfileFile(profile: RouteProfile): File {
        extractedProfiles[profile]?.takeIf { it.isFile }?.let { return it }
        val filename = when (profile) {
            RouteProfile.FASTEST -> "motorcycle-fastest.brf"
            RouteProfile.CURVY -> "motorcycle-curvy.brf"
            RouteProfile.EXTRA_CURVY -> "motorcycle-extra-curvy.brf"
            RouteProfile.WALK_DIRECT -> "walk-direct.brf"
            RouteProfile.WALK_SCENIC -> "walk-scenic.brf"
        }
        val dest = File(profilesDir, filename)
        context.assets.open("routing/$filename").use { input ->
            dest.outputStream().use { out -> input.copyTo(out) }
        }
        // BRouter expects lookups.dat alongside profile/segments; copy from segments or bundled asset
        val dstLookups = File(profilesDir, "lookups.dat")
        val srcLookups = segmentsDirProvider()?.let { File(it, "lookups.dat") }?.takeIf { it.isFile }
        if (srcLookups != null) {
            if (!dstLookups.isFile || dstLookups.length() != srcLookups.length()) {
                srcLookups.copyTo(dstLookups, overwrite = true)
            }
        } else if (!dstLookups.isFile) {
            context.assets.open("routing/lookups.dat").use { input ->
                dstLookups.outputStream().use { out -> input.copyTo(out) }
            }
        }
        extractedProfiles[profile] = dest
        return dest
    }

    companion object {
        fun mapVoiceHintCmd(cmd: Int): ManeuverType = when (cmd) {
            2 -> ManeuverType.LEFT
            3, 8, 17 -> ManeuverType.SLIGHT_LEFT
            4 -> ManeuverType.SHARP_LEFT
            5 -> ManeuverType.RIGHT
            6, 9, 18 -> ManeuverType.SLIGHT_RIGHT
            7 -> ManeuverType.SHARP_RIGHT
            10, 11, 15 -> ManeuverType.UTURN
            13, 14 -> ManeuverType.ROUNDABOUT
            100 -> ManeuverType.ARRIVE
            else -> ManeuverType.STRAIGHT
        }

        internal fun formatRoadLabel(type: ManeuverType, exit: Int, wayKeyValues: String): String {
            val tags = parseWayTags(wayKeyValues)
            val explicitName = tags["ref"]?.takeIf { it.isNotBlank() }
                ?: tags["name"]?.replace('_', ' ')?.takeIf { it.isNotBlank() }
            if (explicitName != null) {
                return if (type == ManeuverType.ROUNDABOUT && exit > 0) "Exit $exit • $explicitName" else explicitName
            }
            val highway = tags["highway"].orEmpty()
            val tollSuffix = if (tags["toll"] == "yes") " (Toll)" else ""
            val roadClass = when {
                highway.startsWith("motorway") -> "Motorway$tollSuffix"
                highway.startsWith("trunk") -> "Expressway$tollSuffix"
                highway.startsWith("primary") -> "Main road"
                highway.startsWith("secondary") -> "Secondary road"
                highway.startsWith("tertiary") -> "Back road"
                highway == "unclassified" -> "Country road"
                highway == "residential" || highway == "living_street" -> "Local street"
                highway == "footway" -> "Footpath"
                highway == "pedestrian" -> "Pedestrian street"
                highway == "path" -> "Path"
                highway == "steps" -> "Stairs"
                highway == "cycleway" -> "Shared path"
                else -> null
            }
            if (type == ManeuverType.ROUNDABOUT && exit > 0) {
                return if (roadClass != null) "Exit $exit • $roadClass" else "Exit $exit"
            }
            return roadClass ?: maneuverDefaultLabel(type, exit)
        }

        private fun parseWayTags(wayKeyValues: String): Map<String, String> {
            if (wayKeyValues.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            wayKeyValues.split(' ').forEach { token ->
                val eq = token.indexOf('=')
                if (eq > 0 && eq < token.length - 1) {
                    out[token.substring(0, eq)] = token.substring(eq + 1)
                }
            }
            return out
        }

        private fun maneuverDefaultLabel(type: ManeuverType, exit: Int): String = when (type) {
            ManeuverType.ROUNDABOUT -> if (exit > 0) "Exit $exit" else "Roundabout"
            ManeuverType.LEFT -> "Turn left"
            ManeuverType.SHARP_LEFT -> "Sharp left"
            ManeuverType.SLIGHT_LEFT -> "Keep left"
            ManeuverType.RIGHT -> "Turn right"
            ManeuverType.SHARP_RIGHT -> "Sharp right"
            ManeuverType.SLIGHT_RIGHT -> "Keep right"
            ManeuverType.UTURN -> "U-turn"
            ManeuverType.ARRIVE -> "Destination"
            ManeuverType.STRAIGHT -> "Continue"
        }

        internal fun estimateWalkingDurationSec(distanceMeters: Int, geometry: List<GeoPoint>): Int {
            var climbM = 0.0
            for (i in 1 until geometry.size) {
                val prev = geometry[i - 1].elevationM
                val cur = geometry[i].elevationM
                if (prev != null && cur != null && cur > prev) {
                    val delta = (cur - prev).toDouble()
                    if (delta in 0.3..40.0) climbM += delta
                }
            }
            // Naismith/Tobler urban-trail hybrid: 1.35 m/s (~4.86 km/h) + ~8 s per vertical meter climbed
            val baseSec = distanceMeters / 1.35
            val climbSec = climbM * 8.0
            return (baseSec + climbSec).toInt().coerceAtLeast(30)
        }

        fun toBRouterLon(lonDeg: Double): Int = ((lonDeg + 180.0) * 1_000_000.0 + 0.5).toInt()
        fun toBRouterLat(latDeg: Double): Int = ((latDeg + 90.0) * 1_000_000.0 + 0.5).toInt()
        fun fromBRouterLon(ilon: Int): Double = (ilon / 1_000_000.0) - 180.0
        fun fromBRouterLat(ilat: Int): Double = (ilat / 1_000_000.0) - 90.0

        private fun toOsmNode(point: GeoPoint, label: String): OsmNodeNamed {
            return OsmNodeNamed().apply {
                name = label
                ilon = toBRouterLon(point.lon)
                ilat = toBRouterLat(point.lat)
            }
        }

        fun offsetPoint(origin: GeoPoint, distanceMeters: Double, bearingDeg: Double): GeoPoint {
            val angularDist = distanceMeters / GeoPoint.EARTH_RADIUS_M
            val bearingRad = Math.toRadians(bearingDeg)
            val lat1 = Math.toRadians(origin.lat)
            val lon1 = Math.toRadians(origin.lon)

            val lat2 = asin(
                sin(lat1) * cos(angularDist) + cos(lat1) * sin(angularDist) * cos(bearingRad),
            )
            val lon2 = lon1 + atan2(
                sin(bearingRad) * sin(angularDist) * cos(lat1),
                cos(angularDist) - sin(lat1) * sin(lat2),
            )
            return GeoPoint(lat = Math.toDegrees(lat2), lon = Math.toDegrees(lon2))
        }
    }
}
