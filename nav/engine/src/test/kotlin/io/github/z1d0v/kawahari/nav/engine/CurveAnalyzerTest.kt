package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.CurveDirection
import io.github.z1d0v.kawahari.core.model.CurveSeverity
import io.github.z1d0v.kawahari.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurveAnalyzerTest {

    @Test
    fun detectsRightHandHairpinAheadWithinLookahead() {
        // Straight north for ~220 m, then tight 160-degree right hairpin heading SSE
        val geom = listOf(
            GeoPoint(38.7000, -9.1000, elevationM = 100f),
            GeoPoint(38.7006, -9.1000, elevationM = 108f),
            GeoPoint(38.7012, -9.1000, elevationM = 116f),
            GeoPoint(38.7018, -9.1000, elevationM = 124f),
            GeoPoint(38.7021, -9.0998, elevationM = 132f),
            GeoPoint(38.7019, -9.0994, elevationM = 140f),
            GeoPoint(38.7013, -9.0992, elevationM = 148f),
            GeoPoint(38.7007, -9.0990, elevationM = 156f),
        )

        val warning = CurveAnalyzer.detectUpcomingCurve(geom, currentIndex = 0)
        assertNotNull(warning)
        assertEquals(CurveSeverity.HAIRPIN, warning!!.severity)
        assertEquals(CurveDirection.RIGHT, warning.direction)
        assertTrue(warning.distanceMeters in 140..280)

        val metrics = CurveAnalyzer.analyzeRoute(geom)
        assertTrue(metrics.hasElevationData)
        assertTrue(metrics.elevationGainM >= 50)
        assertTrue(metrics.hairpinCount >= 1)
        assertEquals(44, metrics.twistinessSamples.size)
    }

    @Test
    fun straightHighwayProducesNoCurveWarning() {
        val straight = List(12) { i ->
            GeoPoint(38.7000 + i * 0.0005, -9.1000, elevationM = 50f)
        }
        assertNull(CurveAnalyzer.detectUpcomingCurve(straight, currentIndex = 0))
    }
}
