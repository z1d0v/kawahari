package io.github.z1d0v.kawahari.nav.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotonParserTest {

    private val sampleNominatimJson = """
        [
          {
            "lat": "47.3769",
            "lon": "8.5417",
            "category": "boundary",
            "type": "administrative",
            "name": "Zürich",
            "display_name": "Zürich, Switzerland",
            "address": { "city": "Zürich", "country": "Switzerland" }
          },
          {
            "lat": "47.3712",
            "lon": "8.5389",
            "category": "shop",
            "type": "supermarket",
            "name": "Migros City",
            "display_name": "Migros City, Zürich, Switzerland",
            "address": { "city": "Zürich", "country": "Switzerland" }
          },
          {
            "lat": "47.3902",
            "lon": "8.5158",
            "category": "amenity",
            "type": "fuel",
            "name": "Shell Limmat",
            "display_name": "Shell Limmat, Zürich, Switzerland",
            "address": { "city": "Zürich", "country": "Switzerland" }
          }
        ]
    """.trimIndent()

    private val sampleOpenMeteoJson = """
        {
          "results": [
            { "name": "Innsbruck", "latitude": 47.2692, "longitude": 11.4041, "admin1": "Tyrol", "country": "Austria" }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesMultilingualNominatimAndFiltersBusinessesWhenDisabled() {
        val withBiz = HybridOsmGeocoder.parseNominatimArray(sampleNominatimJson, includeBusinesses = true)
        assertEquals(3, withBiz.size)
        assertEquals("Zürich", withBiz[0].name)
        assertFalse(withBiz[0].isBusiness)
        assertEquals("Migros City", withBiz[1].name)
        assertTrue(withBiz[1].isBusiness)
        assertEquals("Shell Limmat", withBiz[2].name)
        assertFalse(withBiz[2].isBusiness)

        val withoutBiz = HybridOsmGeocoder.parseNominatimArray(sampleNominatimJson, includeBusinesses = false)
        assertEquals(listOf("Zürich", "Shell Limmat"), withoutBiz.map { it.name })
    }

    @Test
    fun parsesOpenMeteoPrefixResults() {
        val hits = HybridOsmGeocoder.parseOpenMeteoJson(sampleOpenMeteoJson)
        assertEquals(1, hits.size)
        assertEquals("Innsbruck", hits.first().name)
        assertEquals("Tyrol · Austria", hits.first().subtitle)
    }

    @Test
    fun builtInGazetteerMatchesEnglishLocalAndDiacriticFreeInstantly() {
        val zurich = io.github.z1d0v.kawahari.core.model.GeoPoint(47.3769, 8.5417)
        assertEquals("Zürich (Zurich)", BuiltInGazetteer.search("Zuri", near = zurich).first().name)
        assertEquals("München (Munich)", BuiltInGazetteer.search("Munich", near = zurich).first().name)
        assertEquals("Milano (Milan)", BuiltInGazetteer.search("Milan", near = zurich).first().name)
        assertEquals("Genève (Geneva)", BuiltInGazetteer.search("Genev", near = zurich).first().name)
        assertEquals("Passo dello Stelvio (Stelvio Pass)", BuiltInGazetteer.search("Stelvio", near = zurich).first().name)
    }

    @Test
    fun parsesNominatimAndPhotonReverseGeocodeDownToBuildingAndStreet() {
        val pt = io.github.z1d0v.kawahari.core.model.GeoPoint(47.3717, 8.5386)
        val nominatimBuilding = org.json.JSONObject(
            """
            {
              "lat": "47.3717",
              "lon": "8.5386",
              "category": "amenity",
              "type": "cafe",
              "name": "Café Odeon",
              "display_name": "Café Odeon, 2, Limmatquai, Altstadt, Zürich, 8001, Switzerland",
              "address": {
                "amenity": "Café Odeon",
                "house_number": "2",
                "road": "Limmatquai",
                "neighbourhood": "Altstadt",
                "city": "Zürich",
                "postcode": "8001",
                "country": "Switzerland"
              }
            }
            """.trimIndent(),
        )
        val nomHit = HybridOsmGeocoder.parseNominatimSingle(nominatimBuilding, overridePoint = pt)
        assertEquals("Café Odeon", nomHit?.name)
        assertTrue("Expected full street in subtitle: ${nomHit?.subtitle}", nomHit!!.subtitle.contains("Limmatquai 2"))
        assertTrue("Expected postcode + city in subtitle: ${nomHit.subtitle}", nomHit.subtitle.contains("8001 Zürich"))

        val photonReverse = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [8.5390, 47.3720] },
                  "properties": {
                    "street": "Bahnhofstrasse",
                    "housenumber": "42",
                    "postcode": "8001",
                    "city": "Zürich",
                    "country": "Switzerland",
                    "osm_key": "building",
                    "osm_value": "yes"
                  }
                }
              ]
            }
        """.trimIndent()
        val phHit = HybridOsmGeocoder.parsePhotonReverseJson(photonReverse, overridePoint = pt)
        assertEquals("Bahnhofstrasse 42", phHit?.name)
        assertEquals("8001 Zürich · Switzerland", phHit?.subtitle)

        // Verify building-center snap + Photon house-number rescue when Nominatim only returns the street
        val tapNearBuilding = io.github.z1d0v.kawahari.core.model.GeoPoint(47.37192, 8.53895)
        val nomStreetOnly = org.json.JSONObject(
            """
            {
              "lat": "47.37240",
              "lon": "8.53910",
              "category": "highway",
              "type": "pedestrian",
              "name": "Bahnhofstrasse",
              "display_name": "Bahnhofstrasse, Altstadt, Zürich, Switzerland",
              "address": {
                "road": "Bahnhofstrasse",
                "city": "Zürich",
                "country": "Switzerland"
              }
            }
            """.trimIndent(),
        )
        val nomCand = HybridOsmGeocoder.parseNominatimReverseCandidate(nomStreetOnly, tapPoint = tapNearBuilding)
        val phCand = HybridOsmGeocoder.parsePhotonReverseCandidate(photonReverse, tapPoint = tapNearBuilding)
        val merged = HybridOsmGeocoder.mergeReverseCandidates(nomCand, phCand)
        assertEquals("Bahnhofstrasse 42", merged?.name)
        assertEquals(47.3720, merged!!.location.lat, 1e-5)
        assertEquals(8.5390, merged.location.lon, 1e-5)
    }

    @Test
    fun parsesDedicatedPhotonSearchAndHostedPackCatalog() {
        val photonSearchJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [10.4530, 46.5286] },
                  "properties": {
                    "name": "Passo dello Stelvio",
                    "city": "Stelvio",
                    "country": "Italy",
                    "osm_key": "mountain_pass",
                    "osm_value": "yes"
                  }
                },
                {
                  "type": "Feature",
                  "geometry": { "type": "Point", "coordinates": [10.4540, 46.5290] },
                  "properties": {
                    "name": "Alpine Coffee",
                    "city": "Stelvio",
                    "country": "Italy",
                    "osm_key": "amenity",
                    "osm_value": "cafe"
                  }
                }
              ]
            }
        """.trimIndent()
        val allHits = HybridOsmGeocoder.parsePhotonSearchJson(photonSearchJson, includeBusinesses = true)
        assertEquals(2, allHits.size)
        assertEquals("Passo dello Stelvio", allHits[0].name)
        val noBizHits = HybridOsmGeocoder.parsePhotonSearchJson(photonSearchJson, includeBusinesses = false)
        assertEquals(1, noBizHits.size)

        val catalogJson = """
            {
              "version": 1,
              "base_url": "https://packs.example.com",
              "regions": {
                "switzerland": {
                  "manifest": "switzerland/manifest.json",
                  "total_bytes": 512000000,
                  "updated_at": "2026-12-28T00:00:00Z"
                },
                "japan": {
                  "manifest": "https://jp-cdn.example.com/japan/manifest.json",
                  "total_bytes": 1024000000
                }
              }
            }
        """.trimIndent()
        val catalog = MapPackDownloader.parseCatalogJson(catalogJson, fallbackBaseUrl = "https://fallback.example.com")
        assertEquals(2, catalog.regions.size)
        assertEquals("https://packs.example.com/switzerland/manifest.json", catalog.regions["switzerland"]?.manifestUrl)
        assertEquals("https://jp-cdn.example.com/japan/manifest.json", catalog.regions["japan"]?.manifestUrl)
    }
}
