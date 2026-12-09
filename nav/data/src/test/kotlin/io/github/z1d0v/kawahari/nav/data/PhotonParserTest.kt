package io.github.z1d0v.kawahari.nav.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotonParserTest {

    private val sampleNominatimJson = """
        [
          {
            "lat": "38.7077507",
            "lon": "-9.1365919",
            "category": "boundary",
            "type": "administrative",
            "name": "Lisboa",
            "display_name": "Lisboa, Portugal",
            "address": { "city": "Lisboa", "country": "Portugal" }
          },
          {
            "lat": "38.5270130",
            "lon": "-9.0025118",
            "category": "shop",
            "type": "supermarket",
            "name": "Pingo Doce",
            "display_name": "Pingo Doce, Setúbal, Portugal",
            "address": { "city": "Setúbal", "country": "Portugal" }
          },
          {
            "lat": "38.7924",
            "lon": "-9.3542",
            "category": "amenity",
            "type": "fuel",
            "name": "Galp IC19",
            "display_name": "Galp IC19, Sintra, Portugal",
            "address": { "town": "Sintra", "country": "Portugal" }
          }
        ]
    """.trimIndent()

    private val sampleOpenMeteoJson = """
        {
          "results": [
            { "name": "Sintra", "latitude": 38.80097, "longitude": -9.37826, "admin1": "Lisbon District", "country": "Portugal" }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesMultilingualNominatimAndFiltersBusinessesWhenDisabled() {
        val withBiz = HybridOsmGeocoder.parseNominatimArray(sampleNominatimJson, includeBusinesses = true)
        assertEquals(3, withBiz.size)
        assertEquals("Lisboa", withBiz[0].name)
        assertFalse(withBiz[0].isBusiness)
        assertEquals("Pingo Doce", withBiz[1].name)
        assertTrue(withBiz[1].isBusiness)
        assertEquals("Galp IC19", withBiz[2].name)
        assertFalse(withBiz[2].isBusiness)

        val withoutBiz = HybridOsmGeocoder.parseNominatimArray(sampleNominatimJson, includeBusinesses = false)
        assertEquals(listOf("Lisboa", "Galp IC19"), withoutBiz.map { it.name })
    }

    @Test
    fun parsesOpenMeteoPrefixResults() {
        val hits = HybridOsmGeocoder.parseOpenMeteoJson(sampleOpenMeteoJson)
        assertEquals(1, hits.size)
        assertEquals("Sintra", hits.first().name)
        assertEquals("Lisbon District · Portugal", hits.first().subtitle)
    }

    @Test
    fun builtInGazetteerMatchesEnglishLocalAndDiacriticFreeInstantly() {
        val lisbon = io.github.z1d0v.kawahari.core.model.GeoPoint(38.7223, -9.1393)
        assertEquals("Lisboa (Lisbon)", BuiltInGazetteer.search("Lisb", near = lisbon).first().name)
        assertEquals("Lisboa (Lisbon)", BuiltInGazetteer.search("Lisbon", near = lisbon).first().name)
        assertEquals("Porto (Oporto)", BuiltInGazetteer.search("Opor", near = lisbon).first().name)
        assertEquals("Évora", BuiltInGazetteer.search("Evor", near = lisbon).first().name)
        assertEquals("Serra da Arrábida", BuiltInGazetteer.search("Arrab", near = lisbon).first().name)
    }

    @Test
    fun parsesNominatimAndPhotonReverseGeocodeDownToBuildingAndStreet() {
        val pt = io.github.z1d0v.kawahari.core.model.GeoPoint(38.7106, -9.1422)
        val nominatimBuilding = org.json.JSONObject(
            """
            {
              "lat": "38.7106",
              "lon": "-9.1422",
              "category": "amenity",
              "type": "cafe",
              "name": "A Brasileira",
              "display_name": "A Brasileira, 120, Rua Garrett, Chiado, Lisboa, 1200-205, Portugal",
              "address": {
                "amenity": "A Brasileira",
                "house_number": "120",
                "road": "Rua Garrett",
                "neighbourhood": "Chiado",
                "city": "Lisboa",
                "postcode": "1200-205",
                "country": "Portugal"
              }
            }
            """.trimIndent(),
        )
        val nomHit = HybridOsmGeocoder.parseNominatimSingle(nominatimBuilding, overridePoint = pt)
        assertEquals("A Brasileira", nomHit?.name)
        assertTrue("Expected full street in subtitle: ${nomHit?.subtitle}", nomHit!!.subtitle.contains("Rua Garrett 120"))
        assertTrue("Expected postcode + city in subtitle: ${nomHit.subtitle}", nomHit.subtitle.contains("1200-205 Lisboa"))

        val photonReverse = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [-9.1370, 38.7115] },
                  "properties": {
                    "street": "Rua Augusta",
                    "housenumber": "112",
                    "postcode": "1100-053",
                    "city": "Lisboa",
                    "country": "Portugal",
                    "osm_key": "building",
                    "osm_value": "yes"
                  }
                }
              ]
            }
        """.trimIndent()
        val phHit = HybridOsmGeocoder.parsePhotonReverseJson(photonReverse, overridePoint = pt)
        assertEquals("Rua Augusta 112", phHit?.name)
        assertEquals("1100-053 Lisboa · Portugal", phHit?.subtitle)

        // Verify building-center snap + Photon house-number rescue when Nominatim only returns the street!
        val tapNearBuilding = io.github.z1d0v.kawahari.core.model.GeoPoint(38.71142, -9.13695)
        val nomStreetOnly = org.json.JSONObject(
            """
            {
              "lat": "38.71190",
              "lon": "-9.13710",
              "category": "highway",
              "type": "pedestrian",
              "name": "Rua Augusta",
              "display_name": "Rua Augusta, Baixa, Lisboa, Portugal",
              "address": {
                "road": "Rua Augusta",
                "city": "Lisboa",
                "country": "Portugal"
              }
            }
            """.trimIndent(),
        )
        val nomCand = HybridOsmGeocoder.parseNominatimReverseCandidate(nomStreetOnly, tapPoint = tapNearBuilding)
        val phCand = HybridOsmGeocoder.parsePhotonReverseCandidate(photonReverse, tapPoint = tapNearBuilding)
        val merged = HybridOsmGeocoder.mergeReverseCandidates(nomCand, phCand)
        assertEquals("Rua Augusta 112", merged?.name)
        assertEquals(38.7115, merged!!.location.lat, 1e-5)
        assertEquals(-9.1370, merged.location.lon, 1e-5)
    }
}
