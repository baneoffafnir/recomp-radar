package app.radar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.radar.ui.MainViewModel
import app.radar.ui.RadarRoot
import app.radar.ui.theme.RadarTheme
import app.radar.ui.theme.isDarkTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.updatePrefs { it.copy(notifications = granted) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Hold the splash until the cached feed is in memory (usually a few ms), never longer than 600 ms.
        val shownAt = android.os.SystemClock.uptimeMillis()
        val repository = (application as RadarApp).repository
        if (savedInstanceState == null) handleShare(intent)
        splash.setKeepOnScreenCondition { !repository.ready.value && android.os.SystemClock.uptimeMillis() - shownAt < 600 }
        setContent {
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            val dark = isDarkTheme(prefs)
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                )
            }
            RadarTheme(prefs) {
                RadarRoot(vm, requestNotifications = ::requestNotifications)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) vm.shareLink(intent.getStringExtra(Intent.EXTRA_TEXT))
    }

    private fun requestNotifications() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            vm.updatePrefs { it.copy(notifications = true) }
        } else {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Shoulder buttons switch categories on handhelds; Y (or R2) refreshes. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> { vm.step(-1); return true }
            KeyEvent.KEYCODE_BUTTON_R1 -> { vm.step(1); return true }
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_R2 -> { vm.refresh(); return true }
        }
        return super.onKeyDown(keyCode, event)
    }
}
