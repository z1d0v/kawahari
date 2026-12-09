package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxAndShareParserTest {

    @Test
    fun roundTripsGpxTrackWithElevation() {
        val pts = listOf(
            GeoPoint(38.7223, -9.1393, elevationM = 35f, timestampMs = 1_700_000_000_000L),
            GeoPoint(38.7979, -9.3906, elevationM = 412f, timestampMs = 1_700_000_600_000L),
            GeoPoint(38.9638, -9.4156, elevationM = 48f, timestampMs = 1_700_001_200_000L),
        )
        val xml = GpxCodec.exportGpx("Sintra & Ericeira", pts)
        val parsed = GpxCodec.parse(xml)

        assertEquals("Sintra & Ericeira", parsed.name)
        assertEquals(3, parsed.points.size)
        assertEquals(38.7979, parsed.points[1].lat, 1e-4)
        assertEquals(412f, parsed.points[1].elevationM!!, 0.5f)
        assertTrue(parsed.toDirectPlannedRoute().totalDistanceMeters > 35_000)
    }

    @Test
    fun parsesGoogleMapsGeoAndPlainShareIntents() {
        val gmaps = SharedDestinationParser.parse(
            "https://www.google.com/maps/place/Cabo+da+Roca/@38.7804,-9.4989,15z/data=!3m1!4b1!4m6!3d38.780432!4d-9.498891",
        ) as SharedDestination.Coordinates
        assertEquals("Cabo da Roca", gmaps.label)
        assertEquals(38.780432, gmaps.point.lat, 1e-5)
        assertEquals(-9.498891, gmaps.point.lon, 1e-5)

        val geo = SharedDestinationParser.parse("geo:36.7462,-5.1612?q=Ronda") as SharedDestination.Coordinates
        assertEquals("Ronda", geo.label)
        assertEquals(36.7462, geo.point.lat, 1e-4)

        val shortShare = SharedDestinationParser.parse("Serra da Estrela\nhttps://maps.app.goo.gl/xyz123")
        assertEquals(SharedDestination.SearchQuery("Serra da Estrela"), shortShare)
    }
}
