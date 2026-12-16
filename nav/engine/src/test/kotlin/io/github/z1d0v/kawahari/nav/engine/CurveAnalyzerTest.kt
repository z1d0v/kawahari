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
            GeoPoint(46.5000, 8.4000, elevationM = 1200f),
            GeoPoint(46.5006, 8.4000, elevationM = 1208f),
            GeoPoint(46.5012, 8.4000, elevationM = 1216f),
            GeoPoint(46.5018, 8.4000, elevationM = 1224f),
            GeoPoint(46.5021, 8.4002, elevationM = 1232f),
            GeoPoint(46.5019, 8.4006, elevationM = 1240f),
            GeoPoint(46.5013, 8.4008, elevationM = 1248f),
            GeoPoint(46.5007, 8.4010, elevationM = 1256f),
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
            GeoPoint(46.5000 + i * 0.0005, 8.4000, elevationM = 500f)
        }
        assertNull(CurveAnalyzer.detectUpcomingCurve(straight, currentIndex = 0))
    }
}
