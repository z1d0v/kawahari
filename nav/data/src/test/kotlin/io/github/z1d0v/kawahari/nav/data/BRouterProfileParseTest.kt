package io.github.z1d0v.kawahari.nav.data

import btools.expressions.BExpressionContextNode
import btools.expressions.BExpressionContextWay
import btools.expressions.BExpressionMetaData
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Validates all bundled motorcycle & walking .brf profiles against the real BRouter lookups.dat
 * and verifies road label extraction and pedestrian duration estimation.
 */
class BRouterProfileParseTest {

    @Test
    fun `all bundled motorcycle and walking brf profiles parse cleanly against lookups_dat`() {
        val routingAssets = File("src/main/assets/routing")
        val lookupsFile = File(routingAssets, "lookups.dat")
        assertTrue("lookups.dat missing at ${lookupsFile.absolutePath}", lookupsFile.isFile)

        val profiles = listOf(
            "motorcycle-fastest.brf",
            "motorcycle-curvy.brf",
            "motorcycle-extra-curvy.brf",
            "walk-direct.brf",
            "walk-scenic.brf",
        )

        for (name in profiles) {
            val profileFile = File(routingAssets, name)
            assertTrue("$name missing", profileFile.isFile)

            val meta = BExpressionMetaData()
            val expWay = BExpressionContextWay(meta)
            val expNode = BExpressionContextNode(meta)
            meta.readMetaData(lookupsFile)

            expWay.parseFile(profileFile, "global", HashMap())
            expNode.parseFile(profileFile, "global", HashMap())
        }
    }

    @Test
    fun `formatRoadLabel extracts explicit road refs and clean road class fallbacks`() {
        assertEquals("SS38", BRouterOfflineRouter.formatRoadLabel(ManeuverType.RIGHT, 0, "highway=secondary ref=SS38 surface=asphalt"))
        assertEquals("Exit 2 • SS38", BRouterOfflineRouter.formatRoadLabel(ManeuverType.ROUNDABOUT, 2, "highway=secondary ref=SS38"))
        assertEquals("Motorway (Toll)", BRouterOfflineRouter.formatRoadLabel(ManeuverType.SLIGHT_RIGHT, 0, "highway=motorway toll=yes"))
        assertEquals("Exit 3 • Secondary road", BRouterOfflineRouter.formatRoadLabel(ManeuverType.ROUNDABOUT, 3, "highway=secondary"))
        assertEquals("Back road", BRouterOfflineRouter.formatRoadLabel(ManeuverType.LEFT, 0, "highway=tertiary"))
        assertEquals("Footpath", BRouterOfflineRouter.formatRoadLabel(ManeuverType.LEFT, 0, "highway=footway"))
        assertEquals("Pedestrian street", BRouterOfflineRouter.formatRoadLabel(ManeuverType.RIGHT, 0, "highway=pedestrian"))
        assertEquals("Stairs", BRouterOfflineRouter.formatRoadLabel(ManeuverType.STRAIGHT, 0, "highway=steps"))
    }

    @Test
    fun `estimateWalkingDurationSec accounts for realistic walking pace and uphill climb`() {
        val flat = listOf(
            GeoPoint(47.3000, 8.5400, elevationM = 400f),
            GeoPoint(47.3090, 8.5400, elevationM = 400f),
        )
        val uphill = listOf(
            GeoPoint(47.3000, 8.5400, elevationM = 400f),
            GeoPoint(47.3045, 8.5400, elevationM = 425f),
            GeoPoint(47.3090, 8.5400, elevationM = 450f),
        )
        val flatSec = BRouterOfflineRouter.estimateWalkingDurationSec(1000, flat)
        val uphillSec = BRouterOfflineRouter.estimateWalkingDurationSec(1000, uphill)
        // 1 km flat at ~4.86 km/h ~= 740 s (~12 min); +50 m climb adds ~400 s
        assertTrue("flatSec=$flatSec expected 650..850", flatSec in 650..850)
        assertTrue("uphillSec=$uphillSec should exceed flatSec=$flatSec by >300s", uphillSec > flatSec + 300)
    }
}
