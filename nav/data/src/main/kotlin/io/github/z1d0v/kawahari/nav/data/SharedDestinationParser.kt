package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import java.net.URLDecoder

sealed interface SharedDestination {
    data class Coordinates(val point: GeoPoint, val label: String) : SharedDestination
    data class SearchQuery(val query: String) : SharedDestination
}

/**
 * Parses incoming Android Share Sheet text & URIs from Google Maps, Apple Maps,
 * OpenStreetMap, WhatsApp pins, and `geo:` links into offline-routable destinations.
 */
object SharedDestinationParser {

    private val GEO_URI = Regex("""geo:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)(?:\?q=(.+))?""", RegexOption.IGNORE_CASE)
    private val AT_COORDS = Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)""")
    private val BANG_COORDS = Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)""")
    private val QUERY_COORDS = Regex("""(?:[?&](?:q|ll|query|destination)=)(-?\d+\.\d+),(-?\d+\.\d+)""")
    private val OSM_HASH = Regex("""#map=\d+/(-?\d+\.\d+)/(-?\d+\.\d+)""")
    private val PLAIN_COORDS = Regex("""(-?\d{1,2}\.\d{3,}),\s*(-?\d{1,3}\.\d{3,})""")
    private val GMAPS_PLACE = Regex("""/maps/place/([^/@?]+)""")

    fun parse(rawInput: String): SharedDestination? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null

        // 1. geo:lat,lon?q=Label
        GEO_URI.find(text)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLon(lat, lon)) {
                val rawQ = m.groupValues[3]
                val label = decodeLabel(rawQ)
                    .replace(PLAIN_COORDS, "")
                    .trim('(', ')', ' ', ',', '+')
                    .ifBlank { "Shared Pin" }
                return SharedDestination.Coordinates(GeoPoint(lat!!, lon!!), label)
            }
        }

        // 2. Google Maps !3d<lat>!4d<lon> (exact pin, higher accuracy than viewport @lat,lon)
        BANG_COORDS.find(text)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLon(lat, lon)) {
                return SharedDestination.Coordinates(GeoPoint(lat!!, lon!!), extractTitleFromMapsUrl(text))
            }
        }

        // 3. Query params ?q=lat,lon or ?ll=lat,lon
        QUERY_COORDS.find(text)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLon(lat, lon)) {
                return SharedDestination.Coordinates(GeoPoint(lat!!, lon!!), extractTitleFromMapsUrl(text))
            }
        }

        // 4. Google Maps @lat,lon
        AT_COORDS.find(text)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLon(lat, lon)) {
                return SharedDestination.Coordinates(GeoPoint(lat!!, lon!!), extractTitleFromMapsUrl(text))
            }
        }

        // 5. OpenStreetMap #map=15/lat/lon
        OSM_HASH.find(text)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLon(lat, lon)) {
                return SharedDestination.Coordinates(GeoPoint(lat!!, lon!!), "OSM Pin")
            }
        }

        // 6. Plain coordinates in shared text
        PLAIN_COORDS.find(text)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (isValidLatLon(lat, lon)) {
                return SharedDestination.Coordinates(GeoPoint(lat!!, lon!!), "Shared Pin")
            }
        }

        // 7. Google Maps /maps/place/<Name> or plain text place name -> offline FTS search!
        GMAPS_PLACE.find(text)?.let { m ->
            val place = decodeLabel(m.groupValues[1]).replace('+', ' ').trim()
            if (place.length >= 2) return SharedDestination.SearchQuery(place)
        }

        // Strip URLs if Google Maps shared "Cabo da Roca\nhttps://maps.app.goo.gl/..."
        val firstNonUrlLine = text.lines()
            .map { it.trim() }
            .firstOrNull { it.length >= 2 && !it.startsWith("http", ignoreCase = true) }
        if (firstNonUrlLine != null) {
            return SharedDestination.SearchQuery(firstNonUrlLine)
        }
        return null
    }

    private fun extractTitleFromMapsUrl(url: String): String {
        GMAPS_PLACE.find(url)?.let { m ->
            val decoded = decodeLabel(m.groupValues[1]).replace('+', ' ').trim()
            if (decoded.isNotEmpty()) return decoded
        }
        val firstLine = url.lines().firstOrNull { !it.trim().startsWith("http", ignoreCase = true) && it.trim().length >= 2 }
        return firstLine?.trim() ?: "Shared Pin"
    }

    private fun decodeLabel(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    private fun isValidLatLon(lat: Double?, lon: Double?): Boolean =
        lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0
}
