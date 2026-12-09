package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionCatalogTest {

    @Test
    fun detectsPortugalCitiesAccuratelyDespiteSpainBoundingBoxOverlap() {
        val lisbon = GeoPoint(lat = 38.7223, lon = -9.1393)
        val porto = GeoPoint(lat = 41.1579, lon = -8.6291)
        val faro = GeoPoint(lat = 37.0194, lon = -7.9304)
        val covilha = GeoPoint(lat = 40.2806, lon = -7.5043)

        assertEquals("portugal", RegionCatalog.detectRegion(lisbon)?.id)
        assertEquals("portugal", RegionCatalog.detectRegion(porto)?.id)
        assertEquals("portugal", RegionCatalog.detectRegion(faro)?.id)
        assertEquals("portugal", RegionCatalog.detectRegion(covilha)?.id)
    }

    @Test
    fun detectsEuropeanRidingDestinations() {
        assertEquals("spain", RegionCatalog.detectRegion(GeoPoint(40.4168, -3.7038))?.id) // Madrid
        assertEquals("spain", RegionCatalog.detectRegion(GeoPoint(36.7462, -5.1612))?.id) // Ronda
        assertEquals("spain", RegionCatalog.detectRegion(GeoPoint(42.2406, -8.7207))?.id) // Vigo
        assertEquals("france", RegionCatalog.detectRegion(GeoPoint(45.1885, 5.7245))?.id) // Grenoble
        assertEquals("switzerland", RegionCatalog.detectRegion(GeoPoint(46.5726, 8.4150))?.id) // Furka
        assertEquals("italy", RegionCatalog.detectRegion(GeoPoint(46.5286, 10.4530))?.id) // Stelvio
        assertEquals("austria", RegionCatalog.detectRegion(GeoPoint(47.0833, 12.8428))?.id) // Grossglockner
        assertEquals("germany", RegionCatalog.detectRegion(GeoPoint(48.1351, 11.5820))?.id) // Munich
        assertEquals("uk", RegionCatalog.detectRegion(GeoPoint(51.5072, -0.1276))?.id) // London
        assertNull(RegionCatalog.detectRegion(GeoPoint(35.6762, 139.6503))) // Tokyo
    }

    @Test
    fun nearbyRegionsSuggestsSpainFromPortugal() {
        val portugal = RegionCatalog.findById("portugal")!!
        val neighbors = RegionCatalog.nearbyRegions(portugal)
        assertEquals(listOf("spain"), neighbors.map { it.id })
    }

    @Test
    fun regionsCrossedByDetectsLisbonToRondaCrossBorderRoute() {
        val route = listOf(
            GeoPoint(38.7223, -9.1393), // Lisbon (PT)
            GeoPoint(38.5714, -7.9135), // Evora (PT)
            GeoPoint(38.8794, -6.9707), // Badajoz (ES)
            GeoPoint(37.3891, -5.9845), // Seville (ES)
            GeoPoint(36.7462, -5.1612), // Ronda (ES)
        )
        val crossed = RegionCatalog.regionsCrossedBy(route)
        assertEquals(listOf("portugal", "spain"), crossed.map { it.id })
        assertTrue(crossed.all { "iberia" in it.coveredByCompositeIds })
    }
}
