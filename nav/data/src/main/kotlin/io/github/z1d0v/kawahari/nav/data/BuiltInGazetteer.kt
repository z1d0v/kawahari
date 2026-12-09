package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import java.text.Normalizer

/**
 * Zero-latency (< 1 ms) bilingual (English + local) European & Iberian riding gazetteer.
 * Guarantees instant first-keystroke matches for major cities, towns, and iconic motorcycle passes
 * even before an offline search.db is synced or while online OSM business search is in flight.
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
        // Portugal — Cities, Coast & Iconic Moto Roads
        Entry("Lisboa (Lisbon)", listOf("Lisbon", "Lisboa"), "Capital · Portugal", GeoPoint(38.7223, -9.1393), 100),
        Entry("Porto (Oporto)", listOf("Porto", "Oporto"), "City · Portugal", GeoPoint(41.1579, -8.6291), 95),
        Entry("Sintra", listOf("Sintra", "Serra de Sintra"), "Town · Lisboa, Portugal", GeoPoint(38.7979, -9.3906), 88),
        Entry("Cabo da Roca", listOf("Cabo da Roca", "Cape Roca"), "Viewpoint · Sintra, Portugal", GeoPoint(38.7804, -9.4989), 86),
        Entry("Ericeira", listOf("Ericeira"), "Coastal Town · Mafra, Portugal", GeoPoint(38.9638, -9.4156), 85),
        Entry("Cascais", listOf("Cascais", "Estoril"), "Coastal Town · Lisboa, Portugal", GeoPoint(38.6979, -9.4215), 85),
        Entry("Mafra", listOf("Mafra"), "Town · Lisboa, Portugal", GeoPoint(38.9369, -9.3275), 76),
        Entry("Setúbal", listOf("Setubal", "Setúbal"), "City · Portugal", GeoPoint(38.5244, -8.8882), 84),
        Entry("Serra da Arrábida", listOf("Arrabida", "Arrábida", "Portinho da Arrabida"), "Scenic Pass · Setúbal, Portugal", GeoPoint(38.4814, -8.9838), 86),
        Entry("Sesimbra", listOf("Sesimbra", "Cabo Espichel"), "Coastal Town · Setúbal, Portugal", GeoPoint(38.4445, -9.1014), 78),
        Entry("Óbidos", listOf("Obidos", "Óbidos"), "Historic Town · Leiria, Portugal", GeoPoint(39.3606, -9.1568), 78),
        Entry("Nazaré", listOf("Nazare", "Nazaré"), "Coastal Town · Leiria, Portugal", GeoPoint(39.6012, -9.0710), 80),
        Entry("Peniche", listOf("Peniche"), "Coastal Town · Leiria, Portugal", GeoPoint(39.3558, -9.3811), 76),
        Entry("Torres Vedras", listOf("Torres Vedras"), "Town · Lisboa, Portugal", GeoPoint(39.0911, -9.2586), 74),
        Entry("Santarém", listOf("Santarem", "Santarém"), "City · Portugal", GeoPoint(39.2362, -8.6859), 76),
        Entry("Tomar", listOf("Tomar"), "City · Santarém, Portugal", GeoPoint(39.6020, -8.4092), 75),
        Entry("Fátima", listOf("Fatima", "Fátima"), "Town · Santarém, Portugal", GeoPoint(39.6207, -8.6524), 76),
        Entry("Leiria", listOf("Leiria"), "City · Portugal", GeoPoint(39.7436, -8.8071), 80),
        Entry("Coimbra", listOf("Coimbra"), "City · Portugal", GeoPoint(40.2033, -8.4103), 88),
        Entry("Aveiro", listOf("Aveiro"), "City · Portugal", GeoPoint(40.6405, -8.6538), 84),
        Entry("Braga", listOf("Braga"), "City · Portugal", GeoPoint(41.5454, -8.4265), 86),
        Entry("Guimarães", listOf("Guimaraes", "Guimarães"), "City · Braga, Portugal", GeoPoint(41.4425, -8.2918), 80),
        Entry("Viana do Castelo", listOf("Viana do Castelo"), "City · Portugal", GeoPoint(41.6918, -8.8344), 78),
        Entry("Vila Real", listOf("Vila Real"), "City · Douro, Portugal", GeoPoint(41.3006, -7.7441), 76),
        Entry("Peso da Régua", listOf("Regua", "Régua", "Peso da Regua", "N222"), "Douro Valley · Portugal", GeoPoint(41.1636, -7.7866), 82),
        Entry("Chaves", listOf("Chaves", "N2 North"), "City · N2 Start, Portugal", GeoPoint(41.7402, -7.4688), 78),
        Entry("Bragança", listOf("Braganca", "Bragança"), "City · Portugal", GeoPoint(41.8061, -6.7567), 76),
        Entry("Viseu", listOf("Viseu"), "City · Portugal", GeoPoint(40.6566, -7.9125), 80),
        Entry("Guarda", listOf("Guarda"), "City · Portugal", GeoPoint(40.5373, -7.2676), 76),
        Entry("Covilhã", listOf("Covilha", "Covilhã"), "City · Serra da Estrela, Portugal", GeoPoint(40.2806, -7.5043), 80),
        Entry("Serra da Estrela (Torre)", listOf("Serra da Estrela", "Torre", "Estrela"), "Mountain Pass 1993m · Portugal", GeoPoint(40.3219, -7.6130), 88),
        Entry("Castelo Branco", listOf("Castelo Branco"), "City · Portugal", GeoPoint(39.8222, -7.4909), 76),
        Entry("Évora", listOf("Evora", "Évora"), "City · Alentejo, Portugal", GeoPoint(38.5714, -7.9135), 84),
        Entry("Elvas", listOf("Elvas"), "Border Town · Alentejo, Portugal", GeoPoint(38.8814, -7.1631), 74),
        Entry("Beja", listOf("Beja"), "City · Alentejo, Portugal", GeoPoint(38.0151, -7.8632), 75),
        Entry("Sines", listOf("Sines", "Porto Covo"), "Coastal Town · Alentejo, Portugal", GeoPoint(37.9562, -8.8698), 74),
        Entry("Faro", listOf("Faro", "N2 South"), "City · Algarve, Portugal", GeoPoint(37.0194, -7.9304), 88),
        Entry("Lagos", listOf("Lagos"), "Coastal Town · Algarve, Portugal", GeoPoint(37.1028, -8.6730), 82),
        Entry("Portimão", listOf("Portimao", "Portimão", "Autodromo do Algarve"), "City · Algarve, Portugal", GeoPoint(37.1362, -8.5377), 82),
        Entry("Albufeira", listOf("Albufeira"), "Coastal Town · Algarve, Portugal", GeoPoint(37.0891, -8.2479), 80),
        Entry("Tavira", listOf("Tavira"), "Town · Algarve, Portugal", GeoPoint(37.1273, -7.6486), 76),
        Entry("Sagres", listOf("Sagres", "Cabo de Sao Vicente"), "Cape · Algarve, Portugal", GeoPoint(37.0086, -8.9431), 80),
        Entry("Monchique (Fóia)", listOf("Monchique", "Foia", "Fóia"), "Mountain Pass · Algarve, Portugal", GeoPoint(37.3168, -8.5553), 82),

        // Spain — Cities & Moto Legends
        Entry("Madrid", listOf("Madrid"), "Capital · Spain", GeoPoint(40.4168, -3.7038), 100),
        Entry("Barcelona", listOf("Barcelona"), "City · Catalonia, Spain", GeoPoint(41.3874, 2.1686), 98),
        Entry("Sevilla (Seville)", listOf("Seville", "Sevilla"), "City · Andalusia, Spain", GeoPoint(37.3891, -5.9845), 92),
        Entry("Ronda", listOf("Ronda", "A-397"), "Mountain Town · Andalusia, Spain", GeoPoint(36.7462, -5.1612), 88),
        Entry("Málaga", listOf("Malaga", "Málaga"), "City · Andalusia, Spain", GeoPoint(36.7213, -4.4214), 90),
        Entry("Granada", listOf("Granada", "Sierra Nevada"), "City · Andalusia, Spain", GeoPoint(37.1773, -3.5986), 88),
        Entry("Córdoba (Cordoba)", listOf("Cordoba", "Córdoba"), "City · Andalusia, Spain", GeoPoint(37.8882, -4.7794), 84),
        Entry("Cádiz (Cadiz)", listOf("Cadiz", "Cádiz"), "City · Andalusia, Spain", GeoPoint(36.5271, -6.2886), 82),
        Entry("Tarifa", listOf("Tarifa"), "Coastal Town · Spain", GeoPoint(36.0143, -5.6044), 78),
        Entry("Valencia", listOf("Valencia"), "City · Spain", GeoPoint(39.4699, -0.3763), 92),
        Entry("Alicante", listOf("Alicante"), "City · Spain", GeoPoint(38.3452, -0.4810), 84),
        Entry("Zaragoza", listOf("Zaragoza", "Saragossa"), "City · Spain", GeoPoint(41.6488, -0.8891), 84),
        Entry("Bilbao", listOf("Bilbao"), "City · Basque Country, Spain", GeoPoint(43.2630, -2.9350), 88),
        Entry("San Sebastián (Donostia)", listOf("San Sebastian", "Donostia"), "City · Basque Country, Spain", GeoPoint(43.3183, -1.9812), 86),
        Entry("Pamplona", listOf("Pamplona"), "City · Pyrenees, Spain", GeoPoint(42.8125, -1.6458), 82),
        Entry("Santander", listOf("Santander"), "City · Cantabria, Spain", GeoPoint(43.4623, -3.8099), 84),
        Entry("Picos de Europa (Potes)", listOf("Picos de Europa", "Potes"), "Mountain Pass · Cantabria, Spain", GeoPoint(43.1537, -4.6234), 86),
        Entry("Oviedo", listOf("Oviedo"), "City · Asturias, Spain", GeoPoint(43.3619, -5.8494), 82),
        Entry("Vigo", listOf("Vigo"), "City · Galicia, Spain", GeoPoint(42.2406, -8.7207), 85),
        Entry("Santiago de Compostela", listOf("Santiago de Compostela", "Santiago"), "City · Galicia, Spain", GeoPoint(42.8782, -8.5448), 86),
        Entry("A Coruña", listOf("A Coruna", "Coruna", "La Coruna"), "City · Galicia, Spain", GeoPoint(43.3623, -8.4115), 82),
        Entry("Salamanca", listOf("Salamanca"), "City · Spain", GeoPoint(40.9701, -5.6635), 84),
        Entry("Toledo", listOf("Toledo"), "City · Spain", GeoPoint(39.8628, -4.0273), 84),
        Entry("Segovia", listOf("Segovia"), "City · Spain", GeoPoint(40.9429, -4.1088), 80),
        Entry("Ávila", listOf("Avila", "Ávila"), "City · Spain", GeoPoint(40.6567, -4.6812), 78),
        Entry("Badajoz", listOf("Badajoz"), "Border City · Extremadura, Spain", GeoPoint(38.8794, -6.9707), 82),
        Entry("Mérida", listOf("Merida", "Mérida"), "City · Extremadura, Spain", GeoPoint(38.9161, -6.3437), 78),
        Entry("Andorra la Vella", listOf("Andorra", "Andorra la Vella"), "Pyrenees · Andorra", GeoPoint(42.5063, 1.5218), 84),

        // Europe — Major Riding Hubs & Alpine Passes
        Entry("Paris", listOf("Paris"), "Capital · France", GeoPoint(48.8566, 2.3522), 98),
        Entry("Lyon", listOf("Lyon"), "City · France", GeoPoint(45.7640, 4.8357), 88),
        Entry("Nice", listOf("Nice", "Route des Grandes Alpes"), "City · Côte d'Azur, France", GeoPoint(43.7102, 7.2620), 88),
        Entry("Chamonix", listOf("Chamonix", "Mont Blanc"), "Alps · France", GeoPoint(45.9237, 6.8694), 84),
        Entry("Grenoble", listOf("Grenoble"), "Alps · France", GeoPoint(45.1885, 5.7245), 82),
        Entry("Toulouse", listOf("Toulouse"), "City · Pyrenees, France", GeoPoint(43.6047, 1.4442), 85),
        Entry("Bordeaux", listOf("Bordeaux"), "City · France", GeoPoint(44.8378, -0.5792), 85),
        Entry("Genève (Geneva)", listOf("Geneva", "Geneve", "Genève"), "City · Switzerland", GeoPoint(46.2044, 6.1432), 88),
        Entry("Zürich (Zurich)", listOf("Zurich", "Zürich"), "City · Switzerland", GeoPoint(47.3769, 8.5417), 90),
        Entry("Furka Pass", listOf("Furka", "Furkapass", "Grimsel", "Susten"), "Alpine Pass 2429m · Switzerland", GeoPoint(46.5726, 8.4150), 86),
        Entry("Milano (Milan)", listOf("Milan", "Milano"), "City · Italy", GeoPoint(45.4642, 9.1900), 94),
        Entry("Torino (Turin)", listOf("Turin", "Torino"), "City · Italy", GeoPoint(45.0703, 7.6869), 86),
        Entry("Passo dello Stelvio (Stelvio Pass)", listOf("Stelvio", "Passo dello Stelvio", "Stilfser Joch"), "Alpine Pass 2757m · Italy", GeoPoint(46.5286, 10.4530), 88),
        Entry("Cortina d'Ampezzo", listOf("Cortina", "Dolomites", "Dolomiti"), "Dolomites · Italy", GeoPoint(46.5405, 12.1357), 85),
        Entry("Roma (Rome)", listOf("Rome", "Roma"), "Capital · Italy", GeoPoint(41.9028, 12.4964), 96),
        Entry("Firenze (Florence)", listOf("Florence", "Firenze"), "City · Italy", GeoPoint(43.7696, 11.2558), 88),
        Entry("Innsbruck", listOf("Innsbruck", "Tyrol"), "Alps · Austria", GeoPoint(47.2692, 11.4041), 86),
        Entry("Grossglockner High Alpine Road", listOf("Grossglockner", "Großglockner"), "Alpine Pass 2504m · Austria", GeoPoint(47.0833, 12.8428), 86),
        Entry("Wien (Vienna)", listOf("Vienna", "Wien"), "Capital · Austria", GeoPoint(48.2082, 16.3738), 92),
        Entry("München (Munich)", listOf("Munich", "Munchen", "München"), "City · Germany", GeoPoint(48.1351, 11.5820), 94),
        Entry("London", listOf("London"), "Capital · United Kingdom", GeoPoint(51.5072, -0.1276), 96),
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
