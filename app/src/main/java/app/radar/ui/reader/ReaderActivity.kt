package app.radar.ui.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.radar.RadarApp
import app.radar.data.Item
import app.radar.ui.displayOptions
import app.radar.ui.openInBrowser
import app.radar.ui.share
import app.radar.ui.theme.RadarTheme
import app.radar.ui.theme.categoryColor
import app.radar.ui.theme.isDarkTheme
import kotlinx.serialization.json.Json

/**
 * The reader as its own window, so it can run on the second screen of a dual-screen handheld while the feed stays
 * on the first. One instance: opening another article replaces the one shown.
 */
class ReaderActivity : ComponentActivity() {
    private var item by mutableStateOf<Item?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        item = parse(intent) ?: run { finish(); return }
        val app = application as RadarApp
        setContent {
            val prefs by app.settings.prefs.collectAsStateWithLifecycle()
            val saved by app.repository.saved.collectAsStateWithLifecycle()
            val catalog by app.repository.catalog.collectAsStateWithLifecycle()
            val dark = isDarkTheme(prefs)
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            RadarTheme(prefs) {
                val current = item ?: return@RadarTheme
                val cat = catalog.categories.firstOrNull { it.id == current.category }
                val toolbar = MaterialTheme.colorScheme.surfaceContainer.toArgb()
                key(current.id) {
                    ReaderScreen(
                        item = current,
                        saved = saved.any { it.id == current.id },
                        accent = categoryColor(cat?.color ?: "#2EE6A6"),
                        onBack = { finish() },
                        onToggleSave = { app.repository.toggleSaved(current) },
                        onShare = { share(this, current) },
                        onOpenExternal = { url -> openInBrowser(this, url, toolbar) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parse(intent)?.let { item = it }
    }

    companion object {
        private const val EXTRA_ITEM = "item"
        private val json = Json { ignoreUnknownKeys = true }

        private fun parse(intent: Intent?): Item? =
            intent?.getStringExtra(EXTRA_ITEM)?.let { runCatching { json.decodeFromString(Item.serializer(), it) }.getOrNull() }

        /** Opens [item] on [displayId]. Returns false if that screen refused, so the caller can show it in place. */
        fun open(ctx: Context, item: Item, displayId: Int): Boolean = try {
            val intent = Intent(ctx, ReaderActivity::class.java)
                .putExtra(EXTRA_ITEM, json.encodeToString(Item.serializer(), item))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent, displayOptions(displayId))
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
