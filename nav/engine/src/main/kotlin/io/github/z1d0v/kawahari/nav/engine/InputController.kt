package io.github.z1d0v.kawahari.nav.engine

import io.github.z1d0v.kawahari.core.model.ArrivalMenuItem
import io.github.z1d0v.kawahari.core.model.DashAction
import io.github.z1d0v.kawahari.core.model.DashScreen
import io.github.z1d0v.kawahari.core.model.DirtyFlags
import io.github.z1d0v.kawahari.core.model.QuickActionItem
import io.github.z1d0v.kawahari.core.model.QuickLoopRow
import io.github.z1d0v.kawahari.core.model.ReadyMenuItem
import io.github.z1d0v.kawahari.core.model.RideState
import io.github.z1d0v.kawahari.core.model.RouteProfile

sealed interface InputSideEffect {
    data object RepeatLastVoiceCue : InputSideEffect
    data object StartHomeRoute : InputSideEffect
    data object StartQuickLoop : InputSideEffect
    data object SaveRide : InputSideEffect
    data object SaveParkingLocation : InputSideEffect
    data object Detour2Km : InputSideEffect
    data object OpenFuelStops : InputSideEffect
    data class AddFuelStop(val index: Int) : InputSideEffect
    data object SkipNextWaypoint : InputSideEffect
    data object ToggleVoiceMuted : InputSideEffect
    data object CycleDashTheme : InputSideEffect
}

data class InputTransition(
    val newState: RideState,
    val dirtyFlags: Int,
    val sideEffect: InputSideEffect? = null,
)

/**
 * Pure handlebar input state machine.
 * Matches Kawasaki H2 SX menu ergonomics: non-wrapping lists, shallow screens,
 * instant state flips (no animation frames), 1-click Quick Actions / Fuel Pit-Stops during guidance,
 * and double-Back debouncing.
 */
class InputController(
    private val backDebounceMs: Long = 350L,
) {
    private var lastBackMs: Long = Long.MIN_VALUE

    fun onAction(state: RideState, action: DashAction, nowMs: Long): InputTransition {
        if (action == DashAction.BACK) {
            if (lastBackMs != Long.MIN_VALUE && (nowMs - lastBackMs) < backDebounceMs) {
                return InputTransition(state, DirtyFlags.NONE)
            }
            lastBackMs = nowMs
        }

        return when (state.menu.screen) {
            DashScreen.READY -> handleReady(state, action)
            DashScreen.QUICK_LOOP -> handleQuickLoop(state, action)
            DashScreen.GUIDANCE -> handleGuidance(state, action)
            DashScreen.QUICK_ACTIONS -> handleQuickActions(state, action)
            DashScreen.FUEL_STOPS -> handleFuelStops(state, action)
            DashScreen.ARRIVAL -> handleArrival(state, action)
        }
    }

    private fun handleReady(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu.copy(autoResumeCountdownSec = null)
        val maxIdx = ReadyMenuItem.entries.lastIndex
        return when (action) {
            DashAction.UP -> {
                val next = (menu.focusedIndex - 1).coerceAtLeast(0)
                if (next == state.menu.focusedIndex && state.menu.autoResumeCountdownSec == null) {
                    InputTransition(state, DirtyFlags.NONE)
                } else {
                    InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
                }
            }
            DashAction.DOWN -> {
                val next = (menu.focusedIndex + 1).coerceAtMost(maxIdx)
                if (next == state.menu.focusedIndex && state.menu.autoResumeCountdownSec == null) {
                    InputTransition(state, DirtyFlags.NONE)
                } else {
                    InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
                }
            }
            DashAction.OK -> when (ReadyMenuItem.entries[menu.focusedIndex.coerceIn(0, maxIdx)]) {
                ReadyMenuItem.RESUME, ReadyMenuItem.FREE_RIDE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                )
                ReadyMenuItem.HOME -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.StartHomeRoute,
                )
                ReadyMenuItem.QUICK_LOOP -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.QUICK_LOOP, focusedIndex = 0, editingRow = false)),
                    DirtyFlags.MENU,
                )
            }
            DashAction.BACK -> InputTransition(state.copy(menu = menu), DirtyFlags.NONE)
        }
    }

    private fun handleQuickLoop(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val maxIdx = QuickLoopRow.entries.lastIndex
        val row = QuickLoopRow.entries[menu.focusedIndex.coerceIn(0, maxIdx)]

        if (menu.editingRow) {
            return when (action) {
                DashAction.UP -> InputTransition(
                    state.copy(menu = menu.copy(quickLoop = stepQuickLoop(menu.quickLoop, row, +1))),
                    DirtyFlags.MENU,
                )
                DashAction.DOWN -> InputTransition(
                    state.copy(menu = menu.copy(quickLoop = stepQuickLoop(menu.quickLoop, row, -1))),
                    DirtyFlags.MENU,
                )
                DashAction.OK, DashAction.BACK -> InputTransition(
                    state.copy(menu = menu.copy(editingRow = false)),
                    DirtyFlags.MENU,
                )
            }
        }

        return when (action) {
            DashAction.UP -> {
                val next = (menu.focusedIndex - 1).coerceAtLeast(0)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.DOWN -> {
                val next = (menu.focusedIndex + 1).coerceAtMost(maxIdx)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.OK -> if (row == QuickLoopRow.START) {
                InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0, editingRow = false)),
                    DirtyFlags.ALL,
                    InputSideEffect.StartQuickLoop,
                )
            } else {
                InputTransition(state.copy(menu = menu.copy(editingRow = true)), DirtyFlags.MENU)
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.READY, focusedIndex = ReadyMenuItem.QUICK_LOOP.ordinal, editingRow = false)),
                DirtyFlags.MENU,
            )
        }
    }

    private fun handleGuidance(state: RideState, action: DashAction): InputTransition = when (action) {
        DashAction.OK -> {
            val alert = state.nav.activeAlert
            if (alert != null && !alert.dismissed) {
                InputTransition(
                    state.copy(nav = state.nav.copy(activeAlert = alert.copy(dismissed = true))),
                    DirtyFlags.HUD,
                )
            } else {
                InputTransition(state, DirtyFlags.NONE, InputSideEffect.RepeatLastVoiceCue)
            }
        }
        DashAction.UP -> InputTransition(
            state.copy(menu = state.menu.copy(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0)),
            DirtyFlags.MENU,
        )
        DashAction.DOWN -> InputTransition(
            state.copy(menu = state.menu.copy(screen = DashScreen.FUEL_STOPS, focusedIndex = 0)),
            DirtyFlags.MENU,
            InputSideEffect.OpenFuelStops,
        )
        DashAction.BACK -> InputTransition(
            state.copy(menu = state.menu.copy(screen = DashScreen.READY, focusedIndex = 0, autoResumeCountdownSec = null)),
            DirtyFlags.MENU,
        )
    }

    private fun handleQuickActions(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val maxIdx = QuickActionItem.entries.lastIndex
        return when (action) {
            DashAction.UP -> {
                val next = (menu.focusedIndex - 1).coerceAtLeast(0)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.DOWN -> {
                val next = (menu.focusedIndex + 1).coerceAtMost(maxIdx)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.OK -> when (QuickActionItem.entries[menu.focusedIndex.coerceIn(0, maxIdx)]) {
                QuickActionItem.DETOUR_2KM -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.Detour2Km,
                )
                QuickActionItem.NEXT_FUEL -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.FUEL_STOPS, focusedIndex = 0)),
                    DirtyFlags.MENU,
                    InputSideEffect.OpenFuelStops,
                )
                QuickActionItem.SKIP_WAYPOINT -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.SkipNextWaypoint,
                )
                QuickActionItem.TOGGLE_VOICE -> InputTransition(
                    state,
                    DirtyFlags.MENU,
                    InputSideEffect.ToggleVoiceMuted,
                )
                QuickActionItem.CYCLE_THEME -> InputTransition(
                    state,
                    DirtyFlags.MENU or DirtyFlags.THEME,
                    InputSideEffect.CycleDashTheme,
                )
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                DirtyFlags.ALL,
            )
        }
    }

    private fun handleFuelStops(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val maxIdx = (state.nav.nearbyFuelStops.size - 1).coerceAtLeast(0)
        return when (action) {
            DashAction.UP -> {
                val next = (menu.focusedIndex - 1).coerceAtLeast(0)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.DOWN -> {
                val next = (menu.focusedIndex + 1).coerceAtMost(maxIdx)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.OK -> {
                if (state.nav.nearbyFuelStops.isEmpty()) {
                    InputTransition(
                        state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                        DirtyFlags.ALL,
                    )
                } else {
                    val idx = menu.focusedIndex.coerceIn(0, maxIdx)
                    InputTransition(
                        state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                        DirtyFlags.ALL,
                        InputSideEffect.AddFuelStop(idx),
                    )
                }
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                DirtyFlags.ALL,
            )
        }
    }

    private fun handleArrival(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val maxIdx = ArrivalMenuItem.entries.lastIndex
        return when (action) {
            DashAction.UP -> {
                val next = (menu.focusedIndex - 1).coerceAtLeast(0)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.DOWN -> {
                val next = (menu.focusedIndex + 1).coerceAtMost(maxIdx)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (next != menu.focusedIndex) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.OK -> when (ArrivalMenuItem.entries[menu.focusedIndex.coerceIn(0, maxIdx)]) {
                ArrivalMenuItem.SAVE_RIDE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.READY, focusedIndex = 0)),
                    DirtyFlags.MENU,
                    InputSideEffect.SaveRide,
                )
                ArrivalMenuItem.PARK_HERE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.READY, focusedIndex = 0)),
                    DirtyFlags.MENU,
                    InputSideEffect.SaveParkingLocation,
                )
                ArrivalMenuItem.HOME -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.StartHomeRoute,
                )
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.READY, focusedIndex = 0)),
                DirtyFlags.MENU,
            )
        }
    }

    private fun stepQuickLoop(
        cfg: io.github.z1d0v.kawahari.core.model.QuickLoopConfig,
        row: QuickLoopRow,
        delta: Int,
    ) = when (row) {
        QuickLoopRow.LENGTH -> cfg.copy(distanceKm = (cfg.distanceKm + delta * 20).coerceIn(40, 300))
        QuickLoopRow.CURVINESS -> {
            val profiles = RouteProfile.entries
            val next = (profiles.indexOf(cfg.profile) + delta).coerceIn(0, profiles.lastIndex)
            cfg.copy(profile = profiles[next])
        }
        QuickLoopRow.HEADING -> {
            val headings = listOf("North", "East", "South", "West", "Any")
            val next = (headings.indexOf(cfg.headingLabel).coerceAtLeast(0) + delta + headings.size) % headings.size
            cfg.copy(headingLabel = headings[next])
        }
        QuickLoopRow.AVOID -> cfg.copy(avoidMotorways = !cfg.avoidMotorways)
        QuickLoopRow.START -> cfg
    }
}
