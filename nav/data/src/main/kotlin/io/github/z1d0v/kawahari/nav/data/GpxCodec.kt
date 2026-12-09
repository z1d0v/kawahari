package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

data class ParsedGpxRoute(
    val name: String,
    val points: List<GeoPoint>,
    val waypoints: List<GeoPoint>,
) {
    /**
     * Picks up to [maxViaPoints] evenly spaced shaping points along the GPX track
     * so BRouter can snap it cleanly onto the offline road graph with turn-by-turn guidance.
     */
    fun extractShapingViaPoints(maxViaPoints: Int = 6): List<GeoPoint> {
        if (waypoints.size >= 3) {
            return waypoints.drop(1).dropLast(1).take(maxViaPoints)
        }
        if (points.size <= 2) return emptyList()
        val count = minOf(maxViaPoints, (points.size / 12).coerceAtLeast(1))
        return List(count) { i ->
            val idx = (((i + 1).toDouble() / (count + 1)) * (points.size - 1)).roundToInt()
                .coerceIn(1, points.lastIndex - 1)
            points[idx]
        }
    }

    /**
     * Converts directly into a playable offline [PlannedRoute] even if BRouter tiles aren't installed yet.
     */
    fun toDirectPlannedRoute(): PlannedRoute {
        var totalM = 0.0
        for (i in 1 until points.size) {
            totalM += points[i - 1].distanceMetersTo(points[i])
        }
        val distInt = totalM.roundToInt()
        val estSec = (totalM / 16.5).roundToInt().coerceAtLeast(60)
        val steps = if (points.size >= 2) {
            listOf(
                RouteStep(
                    type = ManeuverType.ARRIVE,
                    distanceFromStartMeters = distInt,
                    geometryIndex = points.lastIndex,
                    streetName = name,
                ),
            )
        } else emptyList()
        return PlannedRoute(
            id = UUID.randomUUID().toString(),
            title = name,
            profile = RouteProfile.CURVY,
            totalDistanceMeters = distInt,
            estimatedDurationSec = estSec,
            geometry = points,
            waypoints = if (waypoints.isNotEmpty()) waypoints else listOfNotNull(points.lastOrNull()),
            steps = steps,
            createdAtMs = System.currentTimeMillis(),
        )
    }
}

/**
 * Pure-JVM GPX 1.0/1.1 importer & exporter compatible with Kurviger, Calimoto, MyRoute-app, Garmin & Scenic.
 */
object GpxCodec {

    fun parse(input: InputStream, fallbackName: String = "Imported GPX"): ParsedGpxRoute {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val doc = factory.newDocumentBuilder().parse(input)
        doc.documentElement.normalize()

        var routeName = fallbackName
        val nameNodes = doc.getElementsByTagName("name")
        if (nameNodes.length > 0) {
            val text = nameNodes.item(0).textContent?.trim().orEmpty()
            if (text.isNotEmpty()) routeName = text
        }

        fun extractElements(tag: String): List<GeoPoint> {
            val nodes = doc.getElementsByTagName(tag)
            val list = ArrayList<GeoPoint>(nodes.length)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i)
                val attrs = el.attributes ?: continue
                val lat = attrs.getNamedItem("lat")?.nodeValue?.toDoubleOrNull() ?: continue
                val lon = attrs.getNamedItem("lon")?.nodeValue?.toDoubleOrNull() ?: continue
                var elev: Float? = null
                val children = el.childNodes
                for (c in 0 until children.length) {
                    val child = children.item(c)
                    if (child.nodeName.equals("ele", ignoreCase = true)) {
                        elev = child.textContent?.trim()?.toFloatOrNull()
                    }
                }
                list.add(GeoPoint(lat = lat, lon = lon, elevationM = elev))
            }
            return list
        }

        val trkPts = extractElements("trkpt")
        val rtePts = extractElements("rtept")
        val wpts = extractElements("wpt")

        val mainPts = when {
            trkPts.size >= 2 -> trkPts
            rtePts.size >= 2 -> rtePts
            else -> wpts
        }
        return ParsedGpxRoute(
            name = routeName,
            points = mainPts,
            waypoints = wpts.ifEmpty { if (rtePts.size in 2..20) rtePts else emptyList() },
        )
    }

    fun parse(xml: String, fallbackName: String = "Imported GPX"): ParsedGpxRoute =
        parse(xml.byteInputStream(Charsets.UTF_8), fallbackName)

    fun exportGpx(name: String, points: List<GeoPoint>): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val safeName = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Kawahari" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <metadata><name>$safeName</name></metadata>")
            appendLine("  <trk>")
            appendLine("    <name>$safeName</name>")
            appendLine("    <trkseg>")
            for (pt in points) {
                append(String.format(Locale.US, """      <trkpt lat="%.6f" lon="%.6f">""", pt.lat, pt.lon))
                pt.elevationM?.let { append(String.format(Locale.US, "<ele>%.1f</ele>", it)) }
                if (pt.timestampMs > 0L) {
                    append("<time>${iso.format(Date(pt.timestampMs))}</time>")
                }
                appendLine("</trkpt>")
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }
}
