package io.github.z1d0v.kawahari.core.model

enum class DashScreen {
    READY,
    QUICK_LOOP,
    GUIDANCE,
    QUICK_ACTIONS,
    FAVORITES,
    FUEL_STOPS,
    ARRIVAL,
}

enum class QuickActionItem(val label: String) {
    FAVORITES("Favorites"),
    NEXT_FUEL("Next fuel"),
    DETOUR_2KM("Detour +2 km"),
    QUICK_LOOP("Quick loop"),
    SKIP_WAYPOINT("Skip waypoint"),
    CYCLE_THEME("Map theme"),
    TOGGLE_VOICE("Voice guidance"),
    END_ROUTE("End route"),
    BACK_TO_MAP("Back to map"),
    ;

    companion object {
        /**
         * Glove-first Quick Menu order designed around wrap-around handlebar rotation and
         * double-tap safety: Destinations & Route at the top (Favorites -> Next fuel ->
         * Detour/Quick loop), Cockpit controls below (Map theme -> Voice guidance), destructive
         * End route safely tucked near the bottom, and Back to map always 1 tap UP via wrap.
         */
        fun visibleFor(state: RideState): List<QuickActionItem> {
            val active = state.nav.activeRoute
            return buildList {
                add(FAVORITES)
                add(NEXT_FUEL)
                if (active != null) {
                    add(DETOUR_2KM)
                    if (active.waypoints.size > 1) {
                        add(SKIP_WAYPOINT)
                    }
                } else {
                    add(QUICK_LOOP)
                }
                add(CYCLE_THEME)
                add(TOGGLE_VOICE)
                if (active != null) {
                    add(END_ROUTE)
                }
                add(BACK_TO_MAP)
            }
        }
    }
}

enum class ReadyMenuItem(val label: String) {
    RESUME("Resume"),
    FAVORITES("Favorites"),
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
    FAVORITES("Favorites"),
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
        DashScreen.FAVORITES -> 4
        DashScreen.FUEL_STOPS -> 3
        DashScreen.ARRIVAL -> ArrivalMenuItem.entries.size
        DashScreen.GUIDANCE -> 0
    }
}
