package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.DashAction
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
    fun `ready menu does not wrap at top or bottom`() {
        val controller = InputController()
        var state = RideState(menu = MenuState(screen = DashScreen.READY, focusedIndex = 0))

        val upAtTop = controller.onAction(state, DashAction.UP, 1000L)
        assertEquals(0, upAtTop.newState.menu.focusedIndex)
        assertEquals(DirtyFlags.NONE, upAtTop.dirtyFlags)

        repeat(10) { i ->
            state = controller.onAction(state, DashAction.DOWN, 1100L + i * 100L).newState
        }
        assertEquals(3, state.menu.focusedIndex)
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
    fun `quick menu adapts to active route vs free ride and always exits via select on last row`() {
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

        // Active route menu includes Detour + End route + Back to map
        val navState = RideState(
            menu = MenuState(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0),
            nav = NavState(activeRoute = sampleRoute),
        )
        val navItems = QuickActionItem.visibleFor(navState)
        assertTrue(QuickActionItem.CYCLE_THEME in navItems)
        assertTrue(QuickActionItem.DETOUR_2KM in navItems)
        assertTrue(QuickActionItem.END_ROUTE in navItems)
        assertEquals(QuickActionItem.BACK_TO_MAP, navItems.last())

        // Selecting theme stays in Quick Menu and fires CycleDashTheme
        val themeClick = controller.onAction(navState, DashAction.OK, 1000L)
        assertEquals(DashScreen.QUICK_ACTIONS, themeClick.newState.menu.screen)
        assertEquals(InputSideEffect.CycleDashTheme, themeClick.sideEffect)

        // Scrolling to bottom ("Back to map") and pressing SELECT returns cleanly to map
        var s = navState
        repeat(10) { i -> s = controller.onAction(s, DashAction.DOWN, 1200L + i * 50L).newState }
        assertEquals(navItems.lastIndex, s.menu.focusedIndex)
        val exited = controller.onAction(s, DashAction.OK, 2000L)
        assertEquals(DashScreen.GUIDANCE, exited.newState.menu.screen)

        // Free-ride menu offers Route home + Quick loop instead of Detour / End route
        val freeState = RideState(menu = MenuState(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0))
        val freeItems = QuickActionItem.visibleFor(freeState)
        assertTrue(QuickActionItem.ROUTE_HOME in freeItems)
        assertTrue(QuickActionItem.QUICK_LOOP in freeItems)
        assertEquals(QuickActionItem.BACK_TO_MAP, freeItems.last())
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
