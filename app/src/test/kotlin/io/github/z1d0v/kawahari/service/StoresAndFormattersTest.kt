package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.ManeuverType
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.RouteProfile
import io.github.z1d0v.kawahari.core.model.RouteStep
import io.github.z1d0v.kawahari.ui.common.NavFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StoresAndFormattersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun placesStorePersistsHomeWorkParkedBikeFavoritesAndRecents() {
        val file = tempFolder.newFile("places-memory.json")
        file.delete()

        val store = PlacesStore(file)
        val passPoint = GeoPoint(46.5591, 8.5612)
        val summitPoint = GeoPoint(46.6570, 8.5910)

        store.setHome(SavedPlace(name = "Home", subtitle = "Alpine Base", location = passPoint))
        store.setParkedBike(SavedPlace(name = "Custom", subtitle = "Trailhead", location = summitPoint))
        assertTrue(store.toggleFavorite("Furka Summit", "Mountain Pass", summitPoint))
        store.recordRecent("Furka Summit", "Mountain Pass", summitPoint)

        val reloaded = PlacesStore(file).memory.value
        assertEquals("Home", reloaded.home?.name)
        assertEquals("Parked Bike", reloaded.parkedBike?.name)
        assertEquals(1, reloaded.favorites.size)
        assertEquals("Furka Summit", reloaded.favorites.first().name)
        assertEquals(1, reloaded.recents.size)

        // Second toggle at same coordinates removes the favorite
        val store2 = PlacesStore(file)
        assertFalse(store2.toggleFavorite("Furka Summit", "Mountain Pass", summitPoint))
        assertTrue(store2.memory.value.favorites.isEmpty())
    }

    @Test
    fun planStoreAndSavedRidesStoreRoundTripElevationAndTurnSteps() {
        val planFile = tempFolder.newFile("active-plan.json")
        val ridesFile = tempFolder.newFile("saved-rides.json")
        planFile.delete()
        ridesFile.delete()

        val sampleRoute = PlannedRoute(
            id = "alpine-loop-1",
            title = "Susten - Grimsel Loop",
            profile = RouteProfile.CURVY,
            totalDistanceMeters = 124_500,
            estimatedDurationSec = 7_320,
            geometry = listOf(
                GeoPoint(46.7290, 8.4480, elevationM = 2224f),
                GeoPoint(46.5610, 8.3330, elevationM = 2164f),
            ),
            waypoints = listOf(
                GeoPoint(46.7290, 8.4480, elevationM = 2224f),
                GeoPoint(46.5610, 8.3330, elevationM = 2164f),
            ),
            steps = listOf(
                RouteStep(
                    type = ManeuverType.ROUNDABOUT,
                    distanceFromStartMeters = 1_450,
                    geometryIndex = 1,
                    streetName = "Passstrasse",
                    roundaboutExit = 2,
                ),
            ),
            createdAtMs = 1_700_000_000_000L,
        )

        val planStore = PlanStore(planFile)
        planStore.save(sampleRoute)
        val loadedPlan = planStore.load()
        assertNotNull(loadedPlan)
        assertEquals(sampleRoute.title, loadedPlan?.title)
        assertEquals(RouteProfile.CURVY, loadedPlan?.profile)
        assertEquals(2224f, loadedPlan?.geometry?.first()?.elevationM ?: 0f, 0.01f)
        assertEquals(2, loadedPlan?.steps?.first()?.roundaboutExit)

        planStore.clear()
        assertNull(planStore.load())

        val ridesStore = SavedRidesStore(ridesFile)
        ridesStore.save(sampleRoute)
        val reloadedRides = SavedRidesStore(ridesFile).rides.value
        assertEquals(1, reloadedRides.size)
        assertEquals(2164f, reloadedRides.first().geometry.last().elevationM ?: 0f, 0.01f)
    }

    @Test
    fun navFormattersFormatDistancesDurationsAndStorageDeterministically() {
        assertEquals("450 m", NavFormatters.formatDistanceMeters(450))
        assertEquals("2.4 km", NavFormatters.formatDistanceMeters(2_400))
        assertEquals("42 km", NavFormatters.formatDistanceMeters(41_800))
        assertEquals("14.6 km", NavFormatters.formatPreciseDistanceMeters(14_600))
        assertEquals("1 min", NavFormatters.formatDurationSeconds(20))
        assertEquals("45 min", NavFormatters.formatDurationSeconds(2_700))
        assertEquals("2h 15m", NavFormatters.formatDurationSeconds(8_100))
        assertEquals("512 KB", NavFormatters.formatStorageBytes(512L * 1024L))
        assertEquals("128.0 MB", NavFormatters.formatStorageBytes(128L * 1024L * 1024L))
        assertEquals("—", NavFormatters.formatEtaClock(null))
        assertEquals("Never", NavFormatters.formatSyncTimestamp(0L))
    }
}
