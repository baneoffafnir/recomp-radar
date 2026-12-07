package app.radar.ui

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/**
 * Dual-screen handhelds (AYN Thor, Retroid Pocket Duo and similar) expose their second screen as another public
 * display. Returns the id of a display other than the one this app is on, or null.
 */
fun otherDisplayId(ctx: Context): Int? {
    val dm = ctx.getSystemService(DisplayManager::class.java) ?: return null
    val current = runCatching { ctx.display?.displayId }.getOrNull() ?: Display.DEFAULT_DISPLAY
    return dm.displays.firstOrNull { d ->
        d.displayId != current &&
            d.state == Display.STATE_ON &&
            d.flags and Display.FLAG_PRIVATE == 0 &&
            d.isValid
    }?.displayId
}

/** The other screen's id, kept up to date when screens are switched on or off or the app moves between them. */
@Composable
fun rememberOtherDisplay(): Int? {
    val ctx = LocalContext.current
    var id by remember { mutableStateOf(otherDisplayId(ctx)) }
    // Moving the app to the other screen is a configuration change, not a display event.
    val config = LocalConfiguration.current
    LaunchedEffect(config) { id = otherDisplayId(ctx) }
    DisposableEffect(ctx) {
        val dm = ctx.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) { id = otherDisplayId(ctx) }
            override fun onDisplayRemoved(displayId: Int) { id = otherDisplayId(ctx) }
            override fun onDisplayChanged(displayId: Int) { id = otherDisplayId(ctx) }
        }
        dm?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { dm?.unregisterDisplayListener(listener) }
    }
    return id
}
