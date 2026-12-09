package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.ActiveAlert
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.DirtyFlags
import io.github.z1d0v.kawahari.core.model.HazardType
import io.github.z1d0v.kawahari.core.model.MenuState
import io.github.z1d0v.kawahari.core.model.NavState
import io.github.z1d0v.kawahari.core.model.RideState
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
    fun `ok during guidance dismisses active alert first then repeats voice`() {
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
        assertEquals(DirtyFlags.HUD, firstOk.dirtyFlags)

        val secondOk = controller.onAction(firstOk.newState, DashAction.OK, 2500L)
        assertEquals(InputSideEffect.RepeatLastVoiceCue, secondOk.sideEffect)
    }

    @Test
    fun `rapid double back is debounced`() {
        val controller = InputController(backDebounceMs = 350L)
        val guidance = RideState(menu = MenuState(screen = DashScreen.GUIDANCE))

        val firstBack = controller.onAction(guidance, DashAction.BACK, 1000L)
        assertEquals(DashScreen.READY, firstBack.newState.menu.screen)

        val quickLoop = firstBack.newState.copy(menu = MenuState(screen = DashScreen.QUICK_LOOP))
        val debouncedBack = controller.onAction(quickLoop, DashAction.BACK, 1150L)
        assertEquals(DashScreen.QUICK_LOOP, debouncedBack.newState.menu.screen)
        assertEquals(DirtyFlags.NONE, debouncedBack.dirtyFlags)
    }

    @Test
    fun `up during guidance opens quick actions and down opens fuel stops`() {
        val controller = InputController()
        val guidance = RideState(menu = MenuState(screen = DashScreen.GUIDANCE))

        val quick = controller.onAction(guidance, DashAction.UP, 1000L)
        assertEquals(DashScreen.QUICK_ACTIONS, quick.newState.menu.screen)
        assertEquals(DirtyFlags.MENU, quick.dirtyFlags)

        val detour = controller.onAction(quick.newState, DashAction.OK, 1200L)
        assertEquals(DashScreen.GUIDANCE, detour.newState.menu.screen)
        assertEquals(InputSideEffect.Detour2Km, detour.sideEffect)

        val fuel = controller.onAction(guidance, DashAction.DOWN, 1600L)
        assertEquals(DashScreen.FUEL_STOPS, fuel.newState.menu.screen)
        assertEquals(InputSideEffect.OpenFuelStops, fuel.sideEffect)
    }
}
