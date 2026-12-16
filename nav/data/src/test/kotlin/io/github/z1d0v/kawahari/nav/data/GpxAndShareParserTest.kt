package io.github.z1d0v.kawahari.nav.data

import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxAndShareParserTest {

    @Test
    fun roundTripsGpxTrackWithElevation() {
        val pts = listOf(
            GeoPoint(46.5726, 8.4150, elevationM = 2429f, timestampMs = 1_700_000_000_000L),
            GeoPoint(46.6300, 8.5950, elevationM = 1440f, timestampMs = 1_700_000_600_000L),
            GeoPoint(46.7290, 8.4450, elevationM = 2224f, timestampMs = 1_700_001_200_000L),
        )
        val xml = GpxCodec.exportGpx("Furka & Susten", pts)
        val parsed = GpxCodec.parse(xml)

        assertEquals("Furka & Susten", parsed.name)
        assertEquals(3, parsed.points.size)
        assertEquals(46.6300, parsed.points[1].lat, 1e-4)
        assertEquals(1440f, parsed.points[1].elevationM!!, 0.5f)
        assertTrue(parsed.toDirectPlannedRoute().totalDistanceMeters > 25_000)
    }

    @Test
    fun parsesGoogleMapsGeoAndPlainShareIntents() {
        val gmaps = SharedDestinationParser.parse(
            "https://www.google.com/maps/place/Stelvio+Pass/@46.5286,10.4530,15z/data=!3m1!4b1!4m6!3d46.528611!4d10.453022",
        ) as SharedDestination.Coordinates
        assertEquals("Stelvio Pass", gmaps.label)
        assertEquals(46.528611, gmaps.point.lat, 1e-5)
        assertEquals(10.453022, gmaps.point.lon, 1e-5)

        val geo = SharedDestinationParser.parse("geo:47.0833,12.8428?q=Grossglockner") as SharedDestination.Coordinates
        assertEquals("Grossglockner", geo.label)
        assertEquals(47.0833, geo.point.lat, 1e-4)

        val shortShare = SharedDestinationParser.parse("Furka Pass\nhttps://maps.app.goo.gl/xyz123")
        assertEquals(SharedDestination.SearchQuery("Furka Pass"), shortShare)
    }
}
