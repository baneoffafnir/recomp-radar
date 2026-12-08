package app.radar.ui.sources

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.radar.data.Catalog
import app.radar.data.Found
import app.radar.data.isOwn
import app.radar.ui.settings.REPO_URL
import java.net.URLEncoder
import app.radar.data.Prefs
import app.radar.data.Source
import app.radar.data.SourceStatus
import app.radar.ui.components.Dot
import app.radar.ui.components.ago
import app.radar.ui.components.categoryIcon
import app.radar.ui.components.focusRing
import app.radar.ui.theme.categoryColor

@Composable
fun SourcesScreen(
    catalog: Catalog,
    prefs: Prefs,
    status: Map<String, SourceStatus>,
    onPrefs: ((Prefs) -> Prefs) -> Unit,
    onUpdateCatalog: () -> Unit,
    own: OwnSourceActions,
    contentPadding: PaddingValues,
) {
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var addInput by rememberSaveable { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(own.sharedLink) {
        own.sharedLink?.let { addInput = it; adding = true; own.consumeSharedLink() }
    }
    // Keyed on the link, so a link shared while the sheet is open starts over with it.
    if (adding) androidx.compose.runtime.key(addInput) {
        AddSourceSheet(
            initial = addInput,
            categories = catalog.categories,
            actions = own,
            onAdded = { cat -> expanded = expanded + cat },
            onDismiss = { adding = false; addInput = "" },
        )
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sources", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onUpdateCatalog, modifier = Modifier.focusRing(MaterialTheme.shapes.medium)) {
                    Icon(Icons.Rounded.Sync, "Update source list")
                }
                Spacer(Modifier.width(4.dp))
                FilledTonalButton(onClick = { adding = true }, modifier = Modifier.focusRing(MaterialTheme.shapes.extraLarge)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add source")
                }
            }
            Text(
                "Pick the topics and sites you want. The source list updates itself, so broken feeds get fixed without an app update. " +
                    "Add your own feeds, channels or repositories with Add source.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        items(catalog.categories, key = { it.id }) { cat ->
            val color = categoryColor(cat.color)
            val shown = cat.id !in prefs.hiddenCategories
            // Own sources first: they're the ones people come back to edit.
            val sources = catalog.sources.filter { it.category == cat.id }.sortedByDescending { it.isOwn }
            val open = cat.id in expanded
            val active = sources.count { prefs.isEnabled(it) }
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .focusRing(MaterialTheme.shapes.large)
                        .clickable { expanded = if (open) expanded - cat.id else expanded + cat.id }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(color.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(categoryIcon(cat.icon), null, tint = color) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cat.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (shown) "$active of ${sources.size} sources" else "Hidden",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = shown,
                        onCheckedChange = { on ->
                            onPrefs { p -> p.copy(hiddenCategories = if (on) p.hiddenCategories - cat.id else p.hiddenCategories + cat.id) }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = color, checkedThumbColor = Color.Black),
                    )
                }
                if (open) {
                    Text(
                        cat.about,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    )
                    // A feed used twice (e.g. with different filters) is listed once per entry; that's fine.
                    sources.forEach { src ->
                        SourceRow(src, prefs.isEnabled(src), shown, status[src.id], color, if (src.isOwn) own else null, cat.title) { on ->
                            onPrefs { p -> p.copy(sourceOverrides = p.sourceOverrides + (src.id to on)) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun SourceRow(
    src: Source,
    enabled: Boolean,
    categoryShown: Boolean,
    status: SourceStatus?,
    color: Color,
    own: OwnSourceActions?,
    topicTitle: String,
    onToggle: (Boolean) -> Unit,
) {
    val host = runCatching { Uri.parse(src.site.ifEmpty { src.url }).host?.removePrefix("www.") }.getOrNull().orEmpty()
    Row(
        Modifier.fillMaxWidth()
            .focusRing(MaterialTheme.shapes.medium)
            .clickable(enabled = categoryShown) { onToggle(!enabled) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(src.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (own != null) {
                    Spacer(Modifier.width(8.dp))
                    Text("YOURS", style = MaterialTheme.typography.labelSmall, color = color,
                        modifier = Modifier.clip(MaterialTheme.shapes.small).background(color.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 1.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    status == null || !enabled -> Dot(MaterialTheme.colorScheme.outline, 6.dp)
                    status.ok -> Dot(Color(0xFF34D399), 6.dp)
                    else -> Dot(MaterialTheme.colorScheme.error, 6.dp)
                }
                val detail = when {
                    !enabled -> host
                    status == null -> "$host · not checked yet"
                    status.ok -> "$host · ${status.count} items · ${ago(status.checkedAt)}"
                    else -> "$host · ${status.error ?: "failed"}"
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (own != null) {
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.focusRing(MaterialTheme.shapes.medium)) {
                    Icon(Icons.Rounded.MoreVert, "Options for ${src.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (src.notify) "Turn off notifications" else "Notify me about new posts") },
                        onClick = { own.setNotify(src.id, !src.notify); menu = false },
                    )
                    if (src.site.isNotEmpty()) DropdownMenuItem(text = { Text("Open website") }, onClick = { own.open(src.site); menu = false })
                    DropdownMenuItem(
                        text = { Text("Suggest for the catalog") },
                        onClick = { own.open(suggestUrl(src, topicTitle)); menu = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                        onClick = { own.remove(src.id); menu = false },
                    )
                }
            }
        }
        Switch(
            checked = enabled,
            enabled = categoryShown,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = color, checkedThumbColor = Color.Black),
        )
    }
}

/** A prefilled "Suggest a source" issue on GitHub (fields of .github/ISSUE_TEMPLATE/source.yml). */
private fun suggestUrl(src: Source, topicTitle: String): String {
    fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    val link = src.site.ifEmpty { src.url }
    val topic = if (src.category == app.radar.data.MY_SOURCES) "" else "&topic=${enc(topicTitle)}"
    return "$REPO_URL/issues/new?template=source.yml&title=${enc("Source: ${src.name}")}&link=${enc(link)}$topic" +
        "&why=${enc("Feed: ${src.url}")}"
}
