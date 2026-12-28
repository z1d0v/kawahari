package io.github.z1d0v.kawahari.core.model

enum class DashScreen {
    READY,
    QUICK_LOOP,
    GUIDANCE,
    QUICK_ACTIONS,
    FUEL_STOPS,
    ARRIVAL,
}

enum class QuickActionItem(val label: String) {
    CYCLE_THEME("Map theme"),
    TOGGLE_VOICE("Voice guidance"),
    NEXT_FUEL("Next fuel"),
    DETOUR_2KM("Detour +2 km"),
    SKIP_WAYPOINT("Skip waypoint"),
    END_ROUTE("End route"),
    ROUTE_HOME("Route home"),
    QUICK_LOOP("Quick loop"),
    BACK_TO_MAP("Back to map"),
    ;

    companion object {
        /**
         * Context-aware, glove-friendly Quick Menu rows (max 6 rows so every row stays large
         * and readable on the 864x320 TFT, with Back to Map always reachable via UP/DOWN/SELECT).
         */
        fun visibleFor(state: RideState): List<QuickActionItem> {
            val active = state.nav.activeRoute
            return buildList {
                add(CYCLE_THEME)
                add(TOGGLE_VOICE)
                add(NEXT_FUEL)
                if (active != null) {
                    add(DETOUR_2KM)
                    if (active.waypoints.size > 1) {
                        add(SKIP_WAYPOINT)
                    } else {
                        add(END_ROUTE)
                    }
                } else {
                    add(ROUTE_HOME)
                    add(QUICK_LOOP)
                }
                add(BACK_TO_MAP)
            }
        }
    }
}

enum class ReadyMenuItem(val label: String) {
    RESUME("Resume"),
    HOME("Home"),
    QUICK_LOOP("Quick loop"),
    FREE_RIDE("Free ride"),
}

enum class QuickLoopRow(val label: String) {
    LENGTH("Length"),
    CURVINESS("Curviness"),
    HEADING("Heading"),
    AVOID("Avoid"),
    START("START"),
    BACK("Back to map"),
}

enum class ArrivalMenuItem(val label: String) {
    SAVE_RIDE("Save ride"),
    PARK_HERE("Park here"),
    HOME("Route home"),
    BACK_TO_MAP("Back to map"),
}

/**
 * Controls whether Kawahari draws the bottom status bar + gear/speed cluster inside 864x320,
 * or leaves them out because the H2 SX cluster MCU already draws its own chrome above/below.
 */
enum class DashChromeMode {
    FULL_864x320,
    VIEWPORT_NO_CHROME,
}

enum class DashThemeMode {
    AUTO_SOLAR,
    DAY,
    NIGHT,
    SUN_HIGH_CONTRAST,
}

enum class ResolvedTheme {
    DAY,
    NIGHT,
    SUN_HIGH_CONTRAST,
}

data class QuickLoopConfig(
    val distanceKm: Int = 80,
    val profile: RouteProfile = RouteProfile.CURVY,
    val headingLabel: String = "North",
    val avoidMotorways: Boolean = true,
)

data class MenuState(
    val screen: DashScreen = DashScreen.READY,
    val focusedIndex: Int = 0,
    val autoResumeCountdownSec: Int? = null,
    val quickLoop: QuickLoopConfig = QuickLoopConfig(),
    val editingRow: Boolean = false,
) {
    fun rowCount(): Int = when (screen) {
        DashScreen.READY -> ReadyMenuItem.entries.size
        DashScreen.QUICK_LOOP -> QuickLoopRow.entries.size
        DashScreen.QUICK_ACTIONS -> QuickActionItem.entries.size
        DashScreen.FUEL_STOPS -> 3
        DashScreen.ARRIVAL -> ArrivalMenuItem.entries.size
        DashScreen.GUIDANCE -> 0
    }
}
