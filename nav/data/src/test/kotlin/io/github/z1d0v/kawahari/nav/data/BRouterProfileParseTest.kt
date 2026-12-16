package io.github.z1d0v.kawahari.nav.data

import btools.expressions.BExpressionContextNode
import btools.expressions.BExpressionContextWay
import btools.expressions.BExpressionMetaData
import io.github.z1d0v.kawahari.core.model.ManeuverType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Validates all bundled motorcycle .brf profiles against the real BRouter lookups.dat
 * and verifies road label extraction.
 */
class BRouterProfileParseTest {

    @Test
    fun `all bundled motorcycle brf profiles parse cleanly against lookups_dat`() {
        val routingAssets = File("src/main/assets/routing")
        val lookupsFile = File(routingAssets, "lookups.dat")
        assertTrue("lookups.dat missing at ${lookupsFile.absolutePath}", lookupsFile.isFile)

        val profiles = listOf(
            "motorcycle-fastest.brf",
            "motorcycle-curvy.brf",
            "motorcycle-extra-curvy.brf",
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
    }
}
