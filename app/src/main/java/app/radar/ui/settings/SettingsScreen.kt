package app.radar.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.radar.BuildConfig
import app.radar.R
import app.radar.data.Category
import app.radar.data.Prefs
import app.radar.data.ThemeMode
import app.radar.ui.components.focusRing

const val REPO_URL = "https://github.com/baneoffafnir/recomp-radar"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: Prefs,
    categories: List<Category>,
    secondScreenAvailable: Boolean,
    onPrefs: ((Prefs) -> Prefs) -> Unit,
    onEnableNotifications: () -> Unit,
    onOpen: (String) -> Unit,
    onClearCache: () -> Unit,
    ownCount: Int,
    onExport: (android.net.Uri) -> Unit,
    onImport: (android.net.Uri) -> Unit,
    contentPadding: PaddingValues,
) {
    var licenses by rememberSaveable { mutableStateOf(false) }
    val export = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/x-opml")
    ) { uri -> if (uri != null) onExport(uri) }
    val import = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImport(uri) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + 24.dp)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }

        Group("Appearance") {
            Label("Theme")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = prefs.theme == mode,
                        onClick = { onPrefs { it.copy(theme = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(mode.name) }
                }
            }
            Toggle("Pure black", "True black background for OLED screens", prefs.amoled) { v -> onPrefs { it.copy(amoled = v) } }
            Toggle("Wallpaper colors", "Use Material You colors instead of the Emu Radar palette", prefs.dynamicColor) { v ->
                onPrefs { it.copy(dynamicColor = v) }
            }
            Toggle("Compact list", "Headlines only, without pictures and descriptions", prefs.compactCards) { v -> onPrefs { it.copy(compactCards = v) } }
        }

        Group("Reading") {
            Toggle("Reader view", "Open articles as clean, ad-free text. Off opens them in your browser.", prefs.readerMode) { v ->
                onPrefs { it.copy(readerMode = v) }
            }
            if (secondScreenAvailable) Toggle(
                "Use the second screen",
                "Open articles and videos on the other screen of your dual-screen device, keep the feed on this one.",
                prefs.secondScreen,
            ) { v -> onPrefs { it.copy(secondScreen = v) } }
        }

        Group("Notifications") {
            Toggle("Notify me about new items", "Checks your sources in the background", prefs.notifications) { v ->
                if (v) onEnableNotifications() else onPrefs { it.copy(notifications = false) }
            }
            if (prefs.notifications) {
                Label("Check every")
                val hours = listOf(3, 6, 12, 24)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    hours.forEachIndexed { i, h ->
                        SegmentedButton(
                            selected = prefs.checkHours == h,
                            onClick = { onPrefs { it.copy(checkHours = h) } },
                            shape = SegmentedButtonDefaults.itemShape(i, hours.size),
                        ) { Text("${h}h") }
                    }
                }
                Label("For these topics (your own sources have their own switch under Sources)")
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categories.forEach { c ->
                        val on = c.id in prefs.notifyCategories
                        FilterChip(
                            selected = on,
                            onClick = {
                                onPrefs { p -> p.copy(notifyCategories = if (on) p.notifyCategories - c.id else p.notifyCategories + c.id) }
                            },
                            label = { Text(c.title) },
                        )
                    }
                }
            }
        }

        Group("Data") {
            Action(
                "Export sources",
                if (ownCount == 0) "You haven't added any sources yet" else "Save your $ownCount own sources as an OPML file",
            ) { if (ownCount > 0) export.launch("emu-radar-sources.opml") }
            Action("Import sources", "Add feeds from an OPML file, from Emu Radar or another feed reader") {
                import.launch(arrayOf("text/x-opml", "text/xml", "application/xml", "application/octet-stream", "*/*"))
            }
            Action("Clear image cache", "Frees space; pictures load again when needed", onClearCache)
        }

        Group("About") {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_logo), null, Modifier.size(44.dp))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Emu Radar", style = MaterialTheme.typography.titleLarge)
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Link("Source code", REPO_URL) { onOpen(REPO_URL) }
            Link("Release notes", "$REPO_URL/releases") { onOpen("$REPO_URL/releases") }
            Link("Report a problem or suggest a source", "$REPO_URL/issues") { onOpen("$REPO_URL/issues") }
            Action("Open source licenses", "Libraries and fonts used by this app") { licenses = true }
            Text(
                "Emu Radar shows headlines and links from public feeds. All articles, videos, names and trademarks belong to " +
                    "their owners. Emu Radar is not affiliated with any of the sites, projects or companies it lists.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
    if (licenses) AlertDialog(
        onDismissRequest = { licenses = false },
        confirmButton = { TextButton(onClick = { licenses = false }) { Text("Close") } },
        title = { Text("Open source licenses") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LICENSES.forEach { (name, license) ->
                    Column {
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
    )
}

private val LICENSES = listOf(
    "Jetpack Compose, AndroidX (Google)" to "Apache License 2.0",
    "Kotlin, kotlinx.serialization, kotlinx.coroutines (JetBrains)" to "Apache License 2.0",
    "OkHttp (Square)" to "Apache License 2.0",
    "Coil (Coil Contributors)" to "Apache License 2.0",
    "Material Symbols (Google)" to "Apache License 2.0",
    "Space Grotesk (Florian Karsten)" to "SIL Open Font License 1.1",
)

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
    )
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 6.dp)
    ) { content() }
}

@Composable
private fun Label(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
)

@Composable
private fun Toggle(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().focusRing(MaterialTheme.shapes.medium).clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Action(title: String, body: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().focusRing(MaterialTheme.shapes.medium).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Link(title: String, url: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().focusRing(MaterialTheme.shapes.medium).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(url.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
