package io.github.z1d0v.kawahari.nav.data

import btools.expressions.BExpressionContextNode
import btools.expressions.BExpressionContextWay
import btools.expressions.BExpressionMetaData
import btools.router.OsmNodeNamed
import btools.router.RoutingContext
import btools.router.RoutingEngine
import io.github.z1d0v.kawahari.core.model.ManeuverType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Validates all bundled motorcycle .brf profiles against the real BRouter lookups.dat
 * AND (when local Iberia .rd5 segments exist) runs real end-to-end Lisbon -> Ericeira routes.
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
    fun `lisbon to ericeira computes cleanly across all three profiles when iberia pack exists`() {
        val iberiaRouting = File("../../tools/map-pipeline/out/iberia/routing")
        if (!iberiaRouting.isDirectory || !File(iberiaRouting, "W10_N35.rd5").isFile) {
            return
        }

        val routingAssets = File("src/main/assets/routing")
        val profiles = listOf(
            "motorcycle-fastest.brf",
            "motorcycle-curvy.brf",
            "motorcycle-extra-curvy.brf",
        )

        val distances = mutableMapOf<String, Int>()
        for (name in profiles) {
            val profileFile = File(routingAssets, name)
            val rc = RoutingContext().apply {
                localFunction = profileFile.absolutePath
                turnInstructionMode = 2
            }
            val start = OsmNodeNamed().apply {
                this.name = "Lisbon"
                ilon = BRouterOfflineRouter.toBRouterLon(-9.1393)
                ilat = BRouterOfflineRouter.toBRouterLat(38.7223)
            }
            val end = OsmNodeNamed().apply {
                this.name = "Ericeira"
                ilon = BRouterOfflineRouter.toBRouterLon(-9.4156)
                ilat = BRouterOfflineRouter.toBRouterLat(38.9638)
            }
            val engine = RoutingEngine(
                null,
                null,
                iberiaRouting,
                listOf(start, end),
                rc,
                RoutingEngine.BROUTER_ENGINEMODE_ROUTING,
            )
            engine.doRun(30_000L)
            assertNull("Profile $name failed: ${engine.errorMessage}", engine.errorMessage)
            val track = engine.foundTrack
            assertTrue("Profile $name returned empty track", track != null && track.distance > 30_000)
            distances[name] = track!!.distance
            println("[brouter-test] $name -> ${track.distance / 1000.0} km, ${track.nodes.size} pts")
        }
        assertTrue(
            "Expected all 3 profiles to produce valid distances: $distances",
            distances.size == 3,
        )
    }

    @Test
    fun `avoid_motorways keyValue changes route on lisbon to ericeira when iberia pack exists`() {
        val iberiaRouting = File("../../tools/map-pipeline/out/iberia/routing")
        if (!iberiaRouting.isDirectory || !File(iberiaRouting, "W10_N35.rd5").isFile) {
            return
        }
        val profileFile = File("src/main/assets/routing/motorcycle-fastest.brf")
        val start = OsmNodeNamed().apply {
            name = "Lisbon"
            ilon = BRouterOfflineRouter.toBRouterLon(-9.1393)
            ilat = BRouterOfflineRouter.toBRouterLat(38.7223)
        }
        val end = OsmNodeNamed().apply {
            name = "Ericeira"
            ilon = BRouterOfflineRouter.toBRouterLon(-9.4156)
            ilat = BRouterOfflineRouter.toBRouterLat(38.9638)
        }

        fun runWithAvoid(avoidMway: Boolean): Int {
            val rc = RoutingContext().apply {
                localFunction = profileFile.absolutePath
                turnInstructionMode = 2
                memoryclass = 256
                carMode = true
                keyValues = hashMapOf(
                    "avoid_motorways" to if (avoidMway) "1" else "0",
                    "avoid_unpaved" to "1",
                )
            }
            val t0 = System.nanoTime()
            val engine = RoutingEngine(null, null, iberiaRouting, listOf(start, end), rc, RoutingEngine.BROUTER_ENGINEMODE_ROUTING)
            engine.doRun(20_000L)
            val ms = (System.nanoTime() - t0) / 1_000_000L
            assertNull("BRouter failed (avoid=$avoidMway): ${engine.errorMessage}", engine.errorMessage)
            println("[brouter-bench] Lisbon->Ericeira fastest avoidMway=$avoidMway -> ${engine.foundTrack!!.distance / 1000.0} km in ${ms} ms")
            return engine.foundTrack!!.distance
        }

        val withHighway = runWithAvoid(false)
        val withoutHighway = runWithAvoid(true)
        assertTrue("withHighway=$withHighway, withoutHighway=$withoutHighway", withHighway > 30_000 && withoutHighway > 30_000)
        assertNotEquals("avoid_motorways=1 should compute a different route than motorway-allowed fastest", withHighway, withoutHighway)
    }

    @Test
    fun `long Portugal routes compute quickly without pass0 timeout when iberia pack exists`() {
        val iberiaRouting = File("../../tools/map-pipeline/out/iberia/routing")
        if (!iberiaRouting.isDirectory || !File(iberiaRouting, "W10_N35.rd5").isFile || !File(iberiaRouting, "W10_N40.rd5").isFile) {
            return
        }
        val lisbon = OsmNodeNamed().apply {
            name = "Lisbon"
            ilon = BRouterOfflineRouter.toBRouterLon(-9.1393)
            ilat = BRouterOfflineRouter.toBRouterLat(38.7223)
        }
        val porto = OsmNodeNamed().apply {
            name = "Porto"
            ilon = BRouterOfflineRouter.toBRouterLon(-8.6291)
            ilat = BRouterOfflineRouter.toBRouterLat(41.1579)
        }
        val faro = OsmNodeNamed().apply {
            name = "Faro"
            ilon = BRouterOfflineRouter.toBRouterLon(-7.9304)
            ilat = BRouterOfflineRouter.toBRouterLat(37.0194)
        }
        val cases = listOf(
            Triple("Lisbon->Porto", porto, "motorcycle-fastest.brf"),
            Triple("Lisbon->Porto", porto, "motorcycle-curvy.brf"),
            Triple("Lisbon->Faro", faro, "motorcycle-fastest.brf"),
            Triple("Lisbon->Faro", faro, "motorcycle-curvy.brf"),
        )
        for ((label, dest, profileName) in cases) {
            val rc = RoutingContext().apply {
                localFunction = File("src/main/assets/routing/$profileName").absolutePath
                turnInstructionMode = 2
                memoryclass = 256
                carMode = true
                keyValues = hashMapOf("avoid_motorways" to "0", "avoid_unpaved" to "1")
            }
            val t0 = System.nanoTime()
            val engine = RoutingEngine(null, null, iberiaRouting, listOf(lisbon, dest), rc, RoutingEngine.BROUTER_ENGINEMODE_ROUTING)
            engine.doRun(25_000L)
            val ms = (System.nanoTime() - t0) / 1_000_000L
            assertNull("$label ($profileName) failed after ${ms}ms: ${engine.errorMessage}", engine.errorMessage)
            val km = engine.foundTrack!!.distance / 1000.0
            println("[brouter-bench] $label ($profileName) -> $km km in ${ms} ms")
            assertTrue("$label ($profileName) took too long: ${ms}ms", ms < 15_000L)
        }
    }

    @Test
    fun `formatRoadLabel extracts explicit road refs and clean road class fallbacks`() {
        assertEquals("N247", BRouterOfflineRouter.formatRoadLabel(ManeuverType.RIGHT, 0, "highway=secondary ref=N247 surface=asphalt"))
        assertEquals("Exit 2 • N247", BRouterOfflineRouter.formatRoadLabel(ManeuverType.ROUNDABOUT, 2, "highway=secondary ref=N247"))
        assertEquals("Motorway (Toll)", BRouterOfflineRouter.formatRoadLabel(ManeuverType.SLIGHT_RIGHT, 0, "highway=motorway toll=yes"))
        assertEquals("Exit 3 • Secondary road", BRouterOfflineRouter.formatRoadLabel(ManeuverType.ROUNDABOUT, 3, "highway=secondary"))
        assertEquals("Back road", BRouterOfflineRouter.formatRoadLabel(ManeuverType.LEFT, 0, "highway=tertiary"))
    }
}
