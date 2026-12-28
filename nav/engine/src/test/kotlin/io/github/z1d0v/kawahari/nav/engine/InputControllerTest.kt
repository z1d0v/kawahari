package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.DashFavorite
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.DirtyFlags
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.core.model.HazardType
import io.github.z1d0v.kawahari.core.model.MenuState
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.PlannedRoute
import io.github.z1d0v.kawahari.core.model.QuickActionItem
import io.github.z1d0v.kawahari.core.model.RideState
import io.github.z1d0v.kawahari.core.model.RouteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InputControllerTest {

    @Test
    fun `menus rotate smoothly from first to last and last to first`() {
        val controller = InputController()
        val state = RideState(menu = MenuState(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0))
        val items = QuickActionItem.visibleFor(state)

        // UP from first item rotates straight to last ("Back to map")
        val wrappedUp = controller.onAction(state, DashAction.UP, 1000L)
        assertEquals(items.lastIndex, wrappedUp.newState.menu.focusedIndex)
        assertEquals(DirtyFlags.MENU, wrappedUp.dirtyFlags)

        // DOWN from last item rotates back to first (0)
        val wrappedDown = controller.onAction(wrappedUp.newState, DashAction.DOWN, 1100L)
        assertEquals(0, wrappedDown.newState.menu.focusedIndex)
        assertEquals(DirtyFlags.MENU, wrappedDown.dirtyFlags)
    }

    @Test
    fun `up and down on map zoom in and out and back resets to auto zoom`() {
        val controller = InputController()
        val guidance = RideState(menu = MenuState(screen = DashScreen.GUIDANCE))

        val zoomedIn = controller.onAction(guidance, DashAction.UP, 10_000L)
        assertEquals(DashScreen.GUIDANCE, zoomedIn.newState.menu.screen)
        assertEquals(InputController.ZOOM_STEP, zoomedIn.newState.mapZoomOffset, 0.001f)
        assertEquals(10_000L + InputController.ZOOM_OVERRIDE_HOLD_MS, zoomedIn.newState.mapZoomOverrideUntilMs)
        assertEquals(DirtyFlags.MAP or DirtyFlags.HUD, zoomedIn.dirtyFlags)

        val zoomedOut = controller.onAction(zoomedIn.newState, DashAction.DOWN, 11_000L)
        assertEquals(0f, zoomedOut.newState.mapZoomOffset, 0.001f)

        val furtherOut = controller.onAction(zoomedOut.newState, DashAction.DOWN, 12_000L)
        assertEquals(-InputController.ZOOM_STEP, furtherOut.newState.mapZoomOffset, 0.001f)

        // BACK snaps back to Auto-Zoom without leaving the map
        val reset = controller.onAction(furtherOut.newState, DashAction.BACK, 13_000L)
        assertEquals(DashScreen.GUIDANCE, reset.newState.menu.screen)
        assertEquals(0f, reset.newState.mapZoomOffset, 0.001f)
        assertEquals(0L, reset.newState.mapZoomOverrideUntilMs)

        // BACK again when already on Auto-Zoom repeats the last voice instruction
        val repeatVoice = controller.onAction(reset.newState, DashAction.BACK, 14_000L)
        assertEquals(DashScreen.GUIDANCE, repeatVoice.newState.menu.screen)
        assertEquals(InputSideEffect.RepeatLastVoiceCue, repeatVoice.sideEffect)
    }

    @Test
    fun `select on map dismisses active alert first then opens quick menu`() {
        val controller = InputController()
        val initial = RideState(
            menu = MenuState(screen = DashScreen.GUIDANCE),
            nav = NavState(
                activeAlert = ActiveAlert(
                    id = "cam-1",
                    type = HazardType.FIXED_SPEED_CAMERA,
                    distanceMeters = 300,
                    enforcedLimitKmh = 80,
                ),
            ),
        )

        val firstOk = controller.onAction(initial, DashAction.OK, 2000L)
        assertTrue(firstOk.newState.nav.activeAlert!!.dismissed)
        assertEquals(DashScreen.GUIDANCE, firstOk.newState.menu.screen)
        assertEquals(DirtyFlags.HUD, firstOk.dirtyFlags)

        val secondOk = controller.onAction(firstOk.newState, DashAction.OK, 2500L)
        assertEquals(DashScreen.QUICK_ACTIONS, secondOk.newState.menu.screen)
        assertEquals(0, secondOk.newState.menu.focusedIndex)
        assertEquals(DirtyFlags.MENU, secondOk.dirtyFlags)
    }

    @Test
    fun `favorites menu lists home and starred places rotates and routes on select`() {
        val controller = InputController()
        val favs = listOf(
            DashFavorite("home", "Home", "Home", GeoPoint(47.37, 8.54)),
            DashFavorite("work", "Work", "Work", GeoPoint(47.39, 8.51)),
            DashFavorite("fav-1", "Mountain Pass", "Scenic", GeoPoint(46.55, 8.34)),
        )
        val quickMenu = RideState(
            menu = MenuState(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0),
            nav = NavState(favoriteDestinations = favs),
        )
        assertEquals(QuickActionItem.FAVORITES, QuickActionItem.visibleFor(quickMenu).first())

        // Selecting row 0 ("Favorites") opens DashScreen.FAVORITES
        val openFavs = controller.onAction(quickMenu, DashAction.OK, 1000L)
        assertEquals(DashScreen.FAVORITES, openFavs.newState.menu.screen)
        assertEquals(0, openFavs.newState.menu.focusedIndex)

        // UP from Home (0) wraps to "Back to map" (index 3)
        val wrapToBack = controller.onAction(openFavs.newState, DashAction.UP, 1100L)
        assertEquals(3, wrapToBack.newState.menu.focusedIndex)

        // UP again highlights "Mountain Pass" (index 2); SELECT triggers SelectFavorite(2)
        val onPass = controller.onAction(wrapToBack.newState, DashAction.UP, 1200L)
        assertEquals(2, onPass.newState.menu.focusedIndex)
        val routeToPass = controller.onAction(onPass.newState, DashAction.OK, 1300L)
        assertEquals(DashScreen.GUIDANCE, routeToPass.newState.menu.screen)
        assertEquals(InputSideEffect.SelectFavorite(2), routeToPass.sideEffect)
    }

    @Test
    fun `quick menu works both while navigating and free riding and exits cleanly`() {
        val controller = InputController()
        val sampleRoute = PlannedRoute(
            id = "r1",
            title = "Pass",
            profile = RouteProfile.CURVY,
            waypoints = listOf(GeoPoint(47.0, 8.0)),
            geometry = listOf(GeoPoint(47.0, 8.0), GeoPoint(47.1, 8.1)),
            steps = emptyList(),
            totalDistanceMeters = 10_000,
            estimatedDurationSec = 600,
        )

        val navState = RideState(
            menu = MenuState(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0),
            nav = NavState(activeRoute = sampleRoute),
        )
        assertEquals(
            listOf(
                QuickActionItem.FAVORITES,
                QuickActionItem.NEXT_FUEL,
                QuickActionItem.DETOUR_2KM,
                QuickActionItem.CYCLE_THEME,
                QuickActionItem.TOGGLE_VOICE,
                QuickActionItem.END_ROUTE,
                QuickActionItem.BACK_TO_MAP,
            ),
            QuickActionItem.visibleFor(navState),
        )

        val freeState = RideState(menu = MenuState(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0))
        assertEquals(
            listOf(
                QuickActionItem.FAVORITES,
                QuickActionItem.NEXT_FUEL,
                QuickActionItem.QUICK_LOOP,
                QuickActionItem.CYCLE_THEME,
                QuickActionItem.TOGGLE_VOICE,
                QuickActionItem.BACK_TO_MAP,
            ),
            QuickActionItem.visibleFor(freeState),
        )

        // 1 tap UP from row 0 wraps directly to "Back to map", then SELECT exits to map
        val wrapped = controller.onAction(navState, DashAction.UP, 1000L)
        val exited = controller.onAction(wrapped.newState, DashAction.OK, 1100L)
        assertEquals(DashScreen.GUIDANCE, exited.newState.menu.screen)
    }

    @Test
    fun `rapid double back is debounced`() {
        val controller = InputController(backDebounceMs = 350L)
        val quickMenu = RideState(menu = MenuState(screen = DashScreen.QUICK_ACTIONS))

        val firstBack = controller.onAction(quickMenu, DashAction.BACK, 1000L)
        assertEquals(DashScreen.GUIDANCE, firstBack.newState.menu.screen)

        val debouncedBack = controller.onAction(firstBack.newState, DashAction.BACK, 1150L)
        assertEquals(DirtyFlags.NONE, debouncedBack.dirtyFlags)
        assertEquals(null, debouncedBack.sideEffect)
    }
}
