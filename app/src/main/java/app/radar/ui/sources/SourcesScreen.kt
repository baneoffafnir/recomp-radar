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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.radar.data.Catalog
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
    contentPadding: PaddingValues,
) {
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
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
                IconButton(onClick = onUpdateCatalog) { Icon(Icons.Rounded.Sync, "Update source list") }
            }
            Text(
                "Pick the topics and sites you want. The source list updates itself, so broken feeds get fixed without an app update.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        items(catalog.categories, key = { it.id }) { cat ->
            val color = categoryColor(cat.color)
            val shown = cat.id !in prefs.hiddenCategories
            val sources = catalog.sources.filter { it.category == cat.id }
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
                        SourceRow(src, prefs.isEnabled(src), shown, status[src.id], color) { on ->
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
private fun SourceRow(src: Source, enabled: Boolean, categoryShown: Boolean, status: SourceStatus?, color: Color, onToggle: (Boolean) -> Unit) {
    val host = runCatching { Uri.parse(src.site.ifEmpty { src.url }).host?.removePrefix("www.") }.getOrNull().orEmpty()
    Row(
        Modifier.fillMaxWidth()
            .focusRing(MaterialTheme.shapes.medium)
            .clickable(enabled = categoryShown) { onToggle(!enabled) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(src.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        Switch(
            checked = enabled,
            enabled = categoryShown,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = color, checkedThumbColor = Color.Black),
        )
    }
}
