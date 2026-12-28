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
    data class SelectFavorite(val index: Int) : InputSideEffect
    data object StartQuickLoop : InputSideEffect
    data object SaveRide : InputSideEffect
    data object SaveParkingLocation : InputSideEffect
    data object Detour2Km : InputSideEffect
    data object OpenFuelStops : InputSideEffect
    data class AddFuelStop(val index: Int) : InputSideEffect
    data object SkipNextWaypoint : InputSideEffect
    data object EndRoute : InputSideEffect
    data object ToggleVoiceMuted : InputSideEffect
    data object CycleDashTheme : InputSideEffect
}

data class InputTransition(
    val newState: RideState,
    val dirtyFlags: Int,
    val sideEffect: InputSideEffect? = null,
)

/**
 * Pure handlebar input state machine for the Kawasaki Ninja H2 SX SE.
 *
 * Glove-first layout (works 100% with UP / DOWN / SELECT, plus BACK as instant escape):
 *  - On the map ([DashScreen.GUIDANCE]):
 *      UP     -> Zoom in (+0.75 level, temporary 20 s auto-zoom override)
 *      DOWN   -> Zoom out (-0.75 level, temporary 20 s auto-zoom override)
 *      SELECT -> Dismiss active hazard alert, otherwise open Quick Menu
 *      BACK   -> Reset to Auto-Zoom if manually zoomed, else repeat last voice cue
 *  - Inside menus:
 *      UP / DOWN rotate continuously (first <-> last); SELECT activates; BACK (or final
 *      "Back to map" row) returns cleanly to the map.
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
            DashScreen.GUIDANCE -> handleGuidance(state, action, nowMs)
            DashScreen.QUICK_ACTIONS -> handleQuickActions(state, action)
            DashScreen.FAVORITES -> handleFavorites(state, action)
            DashScreen.FUEL_STOPS -> handleFuelStops(state, action)
            DashScreen.ARRIVAL -> handleArrival(state, action)
        }
    }

    private fun handleReady(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu.copy(autoResumeCountdownSec = null)
        val count = ReadyMenuItem.entries.size
        return when (action) {
            DashAction.UP -> {
                val next = wrapIndex(menu.focusedIndex, -1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.DOWN -> {
                val next = wrapIndex(menu.focusedIndex, +1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.OK -> when (ReadyMenuItem.entries[menu.focusedIndex.coerceIn(0, count - 1)]) {
                ReadyMenuItem.RESUME, ReadyMenuItem.FREE_RIDE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                )
                ReadyMenuItem.FAVORITES -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.FAVORITES, focusedIndex = 0)),
                    DirtyFlags.MENU,
                )
                ReadyMenuItem.QUICK_LOOP -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.QUICK_LOOP, focusedIndex = 0, editingRow = false)),
                    DirtyFlags.MENU,
                )
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                DirtyFlags.ALL,
            )
        }
    }

    private fun handleQuickLoop(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val count = QuickLoopRow.entries.size
        val row = QuickLoopRow.entries[menu.focusedIndex.coerceIn(0, count - 1)]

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
                val next = wrapIndex(menu.focusedIndex, -1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.DOWN -> {
                val next = wrapIndex(menu.focusedIndex, +1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.OK -> when (row) {
                QuickLoopRow.START -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0, editingRow = false)),
                    DirtyFlags.ALL,
                    InputSideEffect.StartQuickLoop,
                )
                QuickLoopRow.BACK -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0, editingRow = false)),
                    DirtyFlags.ALL,
                )
                else -> InputTransition(state.copy(menu = menu.copy(editingRow = true)), DirtyFlags.MENU)
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0, editingRow = false)),
                DirtyFlags.MENU,
            )
        }
    }

    private fun handleGuidance(state: RideState, action: DashAction, nowMs: Long): InputTransition {
        val currentOffset = if (nowMs < state.mapZoomOverrideUntilMs) state.mapZoomOffset else 0f
        return when (action) {
            DashAction.UP -> {
                val nextOffset = (currentOffset + ZOOM_STEP).coerceIn(MIN_ZOOM_OFFSET, MAX_ZOOM_OFFSET)
                InputTransition(
                    state.copy(
                        mapZoomOffset = nextOffset,
                        mapZoomOverrideUntilMs = nowMs + ZOOM_OVERRIDE_HOLD_MS,
                        clockEpochMs = nowMs,
                    ),
                    DirtyFlags.MAP or DirtyFlags.HUD,
                )
            }
            DashAction.DOWN -> {
                val nextOffset = (currentOffset - ZOOM_STEP).coerceIn(MIN_ZOOM_OFFSET, MAX_ZOOM_OFFSET)
                InputTransition(
                    state.copy(
                        mapZoomOffset = nextOffset,
                        mapZoomOverrideUntilMs = nowMs + ZOOM_OVERRIDE_HOLD_MS,
                        clockEpochMs = nowMs,
                    ),
                    DirtyFlags.MAP or DirtyFlags.HUD,
                )
            }
            DashAction.OK -> {
                val alert = state.nav.activeAlert
                if (alert != null && !alert.dismissed) {
                    InputTransition(
                        state.copy(nav = state.nav.copy(activeAlert = alert.copy(dismissed = true))),
                        DirtyFlags.HUD,
                    )
                } else {
                    InputTransition(
                        state.copy(menu = state.menu.copy(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0)),
                        DirtyFlags.MENU,
                    )
                }
            }
            DashAction.BACK -> {
                if (currentOffset != 0f) {
                    InputTransition(
                        state.copy(mapZoomOffset = 0f, mapZoomOverrideUntilMs = 0L, clockEpochMs = nowMs),
                        DirtyFlags.MAP or DirtyFlags.HUD,
                    )
                } else {
                    InputTransition(state, DirtyFlags.NONE, InputSideEffect.RepeatLastVoiceCue)
                }
            }
        }
    }

    private fun handleQuickActions(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val visibleItems = QuickActionItem.visibleFor(state)
        val count = visibleItems.size.coerceAtLeast(1)
        return when (action) {
            DashAction.UP -> {
                val next = wrapIndex(menu.focusedIndex, -1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.DOWN -> {
                val next = wrapIndex(menu.focusedIndex, +1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.OK -> when (visibleItems[menu.focusedIndex.coerceIn(0, count - 1)]) {
                QuickActionItem.FAVORITES -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.FAVORITES, focusedIndex = 0)),
                    DirtyFlags.MENU,
                )
                QuickActionItem.CYCLE_THEME -> InputTransition(
                    state,
                    DirtyFlags.MENU or DirtyFlags.THEME,
                    InputSideEffect.CycleDashTheme,
                )
                QuickActionItem.TOGGLE_VOICE -> InputTransition(
                    state,
                    DirtyFlags.MENU,
                    InputSideEffect.ToggleVoiceMuted,
                )
                QuickActionItem.NEXT_FUEL -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.FUEL_STOPS, focusedIndex = 0)),
                    DirtyFlags.MENU,
                    InputSideEffect.OpenFuelStops,
                )
                QuickActionItem.DETOUR_2KM -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.Detour2Km,
                )
                QuickActionItem.SKIP_WAYPOINT -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.SkipNextWaypoint,
                )
                QuickActionItem.END_ROUTE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.EndRoute,
                )
                QuickActionItem.QUICK_LOOP -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.QUICK_LOOP, focusedIndex = 0, editingRow = false)),
                    DirtyFlags.MENU,
                )
                QuickActionItem.BACK_TO_MAP -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                )
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                DirtyFlags.ALL,
            )
        }
    }

    private fun handleFavorites(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val favCount = state.nav.favoriteDestinations.size
        // When empty: single "No favorites saved / Back to map" row; otherwise favCount + "Back to map"
        val totalRows = if (favCount == 0) 1 else favCount + 1
        return when (action) {
            DashAction.UP -> {
                val next = wrapIndex(menu.focusedIndex, -1, totalRows)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (totalRows > 1) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.DOWN -> {
                val next = wrapIndex(menu.focusedIndex, +1, totalRows)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (totalRows > 1) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.OK -> {
                val idx = menu.focusedIndex.coerceIn(0, totalRows - 1)
                if (favCount == 0 || idx >= favCount) {
                    InputTransition(
                        state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                        DirtyFlags.ALL,
                    )
                } else {
                    InputTransition(
                        state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                        DirtyFlags.ALL,
                        InputSideEffect.SelectFavorite(idx),
                    )
                }
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0)),
                DirtyFlags.MENU,
            )
        }
    }

    private fun handleFuelStops(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val stopsCount = state.nav.nearbyFuelStops.size
        val totalRows = if (stopsCount == 0) 1 else stopsCount + 1
        return when (action) {
            DashAction.UP -> {
                val next = wrapIndex(menu.focusedIndex, -1, totalRows)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (totalRows > 1) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.DOWN -> {
                val next = wrapIndex(menu.focusedIndex, +1, totalRows)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), if (totalRows > 1) DirtyFlags.MENU else DirtyFlags.NONE)
            }
            DashAction.OK -> {
                val idx = menu.focusedIndex.coerceIn(0, totalRows - 1)
                if (stopsCount == 0 || idx >= stopsCount) {
                    InputTransition(
                        state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                        DirtyFlags.ALL,
                    )
                } else {
                    InputTransition(
                        state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                        DirtyFlags.ALL,
                        InputSideEffect.AddFuelStop(idx),
                    )
                }
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.QUICK_ACTIONS, focusedIndex = 0)),
                DirtyFlags.MENU,
            )
        }
    }

    private fun handleArrival(state: RideState, action: DashAction): InputTransition {
        val menu = state.menu
        val count = ArrivalMenuItem.entries.size
        return when (action) {
            DashAction.UP -> {
                val next = wrapIndex(menu.focusedIndex, -1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.DOWN -> {
                val next = wrapIndex(menu.focusedIndex, +1, count)
                InputTransition(state.copy(menu = menu.copy(focusedIndex = next)), DirtyFlags.MENU)
            }
            DashAction.OK -> when (ArrivalMenuItem.entries[menu.focusedIndex.coerceIn(0, count - 1)]) {
                ArrivalMenuItem.SAVE_RIDE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.SaveRide,
                )
                ArrivalMenuItem.PARK_HERE -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                    InputSideEffect.SaveParkingLocation,
                )
                ArrivalMenuItem.FAVORITES -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.FAVORITES, focusedIndex = 0)),
                    DirtyFlags.MENU,
                )
                ArrivalMenuItem.BACK_TO_MAP -> InputTransition(
                    state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                    DirtyFlags.ALL,
                )
            }
            DashAction.BACK -> InputTransition(
                state.copy(menu = menu.copy(screen = DashScreen.GUIDANCE, focusedIndex = 0)),
                DirtyFlags.ALL,
            )
        }
    }

    private fun wrapIndex(current: Int, delta: Int, count: Int): Int {
        if (count <= 1) return 0
        val clamped = current.coerceIn(0, count - 1)
        return ((clamped + delta) % count + count) % count
    }

    private fun stepQuickLoop(
        cfg: io.github.z1d0v.kawahari.core.model.QuickLoopConfig,
        row: QuickLoopRow,
        delta: Int,
    ) = when (row) {
        QuickLoopRow.LENGTH -> cfg.copy(distanceKm = (cfg.distanceKm + delta * 20).coerceIn(40, 300))
        QuickLoopRow.CURVINESS -> {
            val profiles = RouteProfile.entries.filter { !it.isWalking }
            val idx = profiles.indexOf(cfg.profile).coerceAtLeast(0)
            val next = (idx + delta).coerceIn(0, profiles.lastIndex)
            cfg.copy(profile = profiles[next])
        }
        QuickLoopRow.HEADING -> {
            val headings = listOf("North", "East", "South", "West", "Any")
            val next = (headings.indexOf(cfg.headingLabel).coerceAtLeast(0) + delta + headings.size) % headings.size
            cfg.copy(headingLabel = headings[next])
        }
        QuickLoopRow.AVOID -> cfg.copy(avoidMotorways = !cfg.avoidMotorways)
        QuickLoopRow.START, QuickLoopRow.BACK -> cfg
    }

    companion object {
        const val ZOOM_STEP = 0.75f
        const val MIN_ZOOM_OFFSET = -3.75f
        const val MAX_ZOOM_OFFSET = 2.25f
        const val ZOOM_OVERRIDE_HOLD_MS = 20_000L
    }
}
