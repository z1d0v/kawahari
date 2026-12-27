package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionCatalogTest {

    @Test
    fun detectsEuropeanRidingDestinationsAccurately() {
        assertEquals("france", RegionCatalog.detectRegion(GeoPoint(45.1885, 5.7245))?.id) // Grenoble
        assertEquals("switzerland", RegionCatalog.detectRegion(GeoPoint(46.5726, 8.4150))?.id) // Furka
        assertEquals("italy", RegionCatalog.detectRegion(GeoPoint(46.5286, 10.4530))?.id) // Stelvio
        assertEquals("austria", RegionCatalog.detectRegion(GeoPoint(47.0833, 12.8428))?.id) // Grossglockner
        assertEquals("germany", RegionCatalog.detectRegion(GeoPoint(48.1351, 11.5820))?.id) // Munich
        assertEquals("spain", RegionCatalog.detectRegion(GeoPoint(40.4168, -3.7038))?.id) // Madrid
        assertEquals("uk", RegionCatalog.detectRegion(GeoPoint(51.5072, -0.1276))?.id) // London
        assertNull(RegionCatalog.detectRegion(GeoPoint(35.6762, 139.6503))) // Tokyo
    }

    @Test
    fun nearbyRegionsSuggestsBorderingAlpineCountries() {
        val switzerland = RegionCatalog.findById("switzerland")!!
        val neighbors = RegionCatalog.nearbyRegions(switzerland).map { it.id }
        assertTrue("Expected italy in $neighbors", "italy" in neighbors)
        assertTrue("Expected austria in $neighbors", "austria" in neighbors)
    }

    @Test
    fun regionsCrossedByDetectsCrossBorderAlpineRoute() {
        val route = listOf(
            GeoPoint(47.3769, 8.5417), // Zurich (CH)
            GeoPoint(46.5726, 8.4150), // Furka (CH)
            GeoPoint(46.5286, 10.4530), // Stelvio (IT)
            GeoPoint(47.2692, 11.4041), // Innsbruck (AT)
        )
        val crossed = RegionCatalog.regionsCrossedBy(route)
        assertEquals(listOf("switzerland", "italy", "austria"), crossed.map { it.id })
    }

    @Test
    fun detectWorldRegionResolvesGlobalCountriesAnd5x5PlanetarySectors() {
        assertEquals("japan", RegionCatalog.detectWorldRegion(GeoPoint(35.6762, 139.6503)).id) // Tokyo -> Japan
        assertEquals("usa_west", RegionCatalog.detectWorldRegion(GeoPoint(36.6002, -121.8947)).id) // Monterey -> USA West
        assertEquals("australia_se", RegionCatalog.detectWorldRegion(GeoPoint(-33.8688, 151.2093)).id) // Sydney -> Australia SE

        // Reykjavik, Iceland (outside named presets -> falls back cleanly to planetary 5x5 BRouter sector W25_N60)
        val iceland = RegionCatalog.detectWorldRegion(GeoPoint(64.1466, -21.9426))
        assertEquals("grid_w25_n60", iceland.id)
        assertTrue(iceland.rd5Tiles.contains("W25_N60.rd5"))
    }
}
