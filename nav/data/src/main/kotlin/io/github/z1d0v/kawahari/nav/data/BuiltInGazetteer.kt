package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import java.text.Normalizer

/**
 * Zero-latency (< 1 ms) bilingual (English + local) pan-European riding gazetteer.
 * Guarantees instant first-keystroke matches for major cities and iconic motorcycle passes
 * across Europe even before an offline search.db is synced or while online OSM search is in flight.
 */
object BuiltInGazetteer {

    private data class Entry(
        val displayName: String,
        val aliases: List<String>,
        val subtitle: String,
        val location: GeoPoint,
        val importance: Int,
    ) {
        val searchTokens: List<String> = (listOf(displayName) + aliases).map { normalize(it) }
    }

    private val entries: List<Entry> = listOf(
        // Alps & Central Europe
        Entry("Zürich (Zurich)", listOf("Zurich", "Zürich"), "City · Switzerland", GeoPoint(47.3769, 8.5417), 96),
        Entry("Genève (Geneva)", listOf("Geneva", "Geneve", "Genève"), "City · Switzerland", GeoPoint(46.2044, 6.1432), 92),
        Entry("Bern", listOf("Bern", "Berne"), "Capital · Switzerland", GeoPoint(46.9480, 7.4474), 90),
        Entry("Furka Pass", listOf("Furka", "Furkapass", "Grimsel", "Susten"), "Alpine Pass 2429m · Switzerland", GeoPoint(46.5726, 8.4150), 88),
        Entry("München (Munich)", listOf("Munich", "Munchen", "München"), "City · Germany", GeoPoint(48.1351, 11.5820), 96),
        Entry("Berlin", listOf("Berlin"), "Capital · Germany", GeoPoint(52.5200, 13.4050), 98),
        Entry("Frankfurt", listOf("Frankfurt", "Frankfurt am Main"), "City · Germany", GeoPoint(50.1109, 8.6821), 92),
        Entry("Freiburg (Black Forest)", listOf("Freiburg", "Black Forest", "Schwarzwald"), "Black Forest · Germany", GeoPoint(47.9990, 7.8421), 86),
        Entry("Wien (Vienna)", listOf("Vienna", "Wien"), "Capital · Austria", GeoPoint(48.2082, 16.3738), 96),
        Entry("Innsbruck", listOf("Innsbruck", "Tyrol"), "Alps · Austria", GeoPoint(47.2692, 11.4041), 88),
        Entry("Salzburg", listOf("Salzburg"), "City · Austria", GeoPoint(47.8095, 13.0550), 88),
        Entry("Grossglockner High Alpine Road", listOf("Grossglockner", "Großglockner"), "Alpine Pass 2504m · Austria", GeoPoint(47.0833, 12.8428), 88),

        // Italy
        Entry("Roma (Rome)", listOf("Rome", "Roma"), "Capital · Italy", GeoPoint(41.9028, 12.4964), 98),
        Entry("Milano (Milan)", listOf("Milan", "Milano"), "City · Italy", GeoPoint(45.4642, 9.1900), 96),
        Entry("Torino (Turin)", listOf("Turin", "Torino"), "City · Italy", GeoPoint(45.0703, 7.6869), 88),
        Entry("Firenze (Florence)", listOf("Florence", "Firenze"), "City · Italy", GeoPoint(43.7696, 11.2558), 90),
        Entry("Bologna", listOf("Bologna"), "City · Emilia-Romagna, Italy", GeoPoint(44.4949, 11.3426), 88),
        Entry("Passo dello Stelvio (Stelvio Pass)", listOf("Stelvio", "Passo dello Stelvio", "Stilfser Joch"), "Alpine Pass 2757m · Italy", GeoPoint(46.5286, 10.4530), 88),
        Entry("Cortina d'Ampezzo", listOf("Cortina", "Dolomites", "Dolomiti"), "Dolomites · Italy", GeoPoint(46.5405, 12.1357), 86),

        // France
        Entry("Paris", listOf("Paris"), "Capital · France", GeoPoint(48.8566, 2.3522), 100),
        Entry("Lyon", listOf("Lyon"), "City · France", GeoPoint(45.7640, 4.8357), 90),
        Entry("Nice", listOf("Nice", "Route des Grandes Alpes"), "City · Côte d'Azur, France", GeoPoint(43.7102, 7.2620), 90),
        Entry("Chamonix", listOf("Chamonix", "Mont Blanc"), "Alps · France", GeoPoint(45.9237, 6.8694), 86),
        Entry("Grenoble", listOf("Grenoble"), "Alps · France", GeoPoint(45.1885, 5.7245), 84),
        Entry("Toulouse", listOf("Toulouse"), "City · Pyrenees, France", GeoPoint(43.6047, 1.4442), 88),
        Entry("Bordeaux", listOf("Bordeaux"), "City · France", GeoPoint(44.8378, -0.5792), 88),
        Entry("Col du Galibier", listOf("Galibier", "Col du Galibier"), "Alpine Pass 2642m · France", GeoPoint(45.0641, 6.4077), 85),

        // Spain & Portugal
        Entry("Madrid", listOf("Madrid"), "Capital · Spain", GeoPoint(40.4168, -3.7038), 98),
        Entry("Barcelona", listOf("Barcelona"), "City · Catalonia, Spain", GeoPoint(41.3874, 2.1686), 96),
        Entry("Sevilla (Seville)", listOf("Seville", "Sevilla"), "City · Andalusia, Spain", GeoPoint(37.3891, -5.9845), 90),
        Entry("Valencia", listOf("Valencia"), "City · Spain", GeoPoint(39.4699, -0.3763), 90),
        Entry("Bilbao", listOf("Bilbao"), "City · Basque Country, Spain", GeoPoint(43.2630, -2.9350), 88),
        Entry("Ronda", listOf("Ronda", "A-397"), "Mountain Town · Andalusia, Spain", GeoPoint(36.7462, -5.1612), 86),
        Entry("Picos de Europa (Potes)", listOf("Picos de Europa", "Potes"), "Mountain Pass · Cantabria, Spain", GeoPoint(43.1537, -4.6234), 85),
        Entry("Andorra la Vella", listOf("Andorra", "Andorra la Vella"), "Pyrenees · Andorra", GeoPoint(42.5063, 1.5218), 84),
        Entry("Lisboa (Lisbon)", listOf("Lisbon", "Lisboa"), "Capital · Portugal", GeoPoint(38.7223, -9.1393), 96),
        Entry("Porto (Oporto)", listOf("Porto", "Oporto"), "City · Portugal", GeoPoint(41.1579, -8.6291), 92),
        Entry("Coimbra", listOf("Coimbra"), "City · Portugal", GeoPoint(40.2033, -8.4103), 86),
        Entry("Faro", listOf("Faro"), "City · Algarve, Portugal", GeoPoint(37.0194, -7.9304), 86),
        Entry("Serra da Estrela (Torre)", listOf("Serra da Estrela", "Torre"), "Mountain Pass 1993m · Portugal", GeoPoint(40.3219, -7.6130), 85),
        Entry("Évora", listOf("Evora", "Évora"), "City · Alentejo, Portugal", GeoPoint(38.5714, -7.9135), 84),

        // United Kingdom & Northern Europe
        Entry("London", listOf("London"), "Capital · United Kingdom", GeoPoint(51.5072, -0.1276), 98),
        Entry("Edinburgh", listOf("Edinburgh", "NC500"), "Scotland · United Kingdom", GeoPoint(55.9533, -3.1883), 90),
        Entry("Amsterdam", listOf("Amsterdam"), "Capital · Netherlands", GeoPoint(52.3676, 4.9041), 94),
        Entry("Bruxelles (Brussels)", listOf("Brussels", "Bruxelles"), "Capital · Belgium", GeoPoint(50.8503, 4.3517), 92),
        Entry("Edinburgh", listOf("Edinburgh"), "City · Scotland, UK", GeoPoint(55.9533, -3.1883), 88),
    )

    fun search(query: String, near: GeoPoint? = null, limit: Int = 8): List<PlaceSearchResult> {
        val norm = normalize(query)
        if (norm.isEmpty()) return emptyList()

        return entries
            .mapNotNull { entry ->
                val prefixMatch = entry.searchTokens.any { it.startsWith(norm) }
                val wordMatch = !prefixMatch && entry.searchTokens.any { token ->
                    token.split(' ').any { it.startsWith(norm) }
                }
                val containsMatch = !prefixMatch && !wordMatch && norm.length >= 3 &&
                    entry.searchTokens.any { it.contains(norm) }
                if (!prefixMatch && !wordMatch && !containsMatch) return@mapNotNull null

                val matchBonus = when {
                    prefixMatch -> 120.0
                    wordMatch -> 85.0
                    else -> 40.0
                }
                val distKm = near?.let { it.distanceMetersTo(entry.location) / 1000.0 } ?: 500.0
                val proximityBonus = 65.0 / (1.0 + distKm / 60.0)
                val score = matchBonus + entry.importance + proximityBonus
                entry to score
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { (e, _) ->
                PlaceSearchResult(
                    name = e.displayName,
                    subtitle = e.subtitle,
                    location = e.location,
                    isBusiness = false,
                    isOffline = true,
                )
            }
    }

    fun normalize(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
