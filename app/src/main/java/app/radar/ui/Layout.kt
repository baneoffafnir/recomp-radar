package app.radar.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How the screen is used, from the window size rather than the device type, so it adapts to landscape handhelds,
 * the small second screen of dual-screen devices, split screen and tablets alike.
 */
@Immutable
data class Layout(
    /** Navigation rail on the side instead of a bar at the bottom: wide windows. */
    val rail: Boolean = false,
    /** Feed and article side by side: landscape or large windows. */
    val twoPane: Boolean = false,
    /** Little height (landscape handhelds, small second screens): slimmer bars, no hero picture. */
    val short: Boolean = false,
) {
    companion object {
        fun of(width: Dp, height: Dp) = Layout(
            rail = width >= 600.dp,
            twoPane = (width >= 640.dp && width >= height * 1.25f) || width >= 900.dp,
            short = height < 560.dp,
        )
    }
}

val LocalLayout = staticCompositionLocalOf { Layout() }
