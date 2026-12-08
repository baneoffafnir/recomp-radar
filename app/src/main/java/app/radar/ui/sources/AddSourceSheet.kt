package app.radar.ui.sources

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.radar.data.Category
import app.radar.data.FeedRepository
import app.radar.data.Found
import app.radar.data.MY_SOURCES
import app.radar.data.Opml
import app.radar.ui.components.ago
import app.radar.ui.components.focusRing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the Sources screen may do with the user's own sources. */
class OwnSourceActions(
    val count: Int,
    val sharedLink: String?,
    val consumeSharedLink: () -> Unit,
    val find: suspend (String) -> Found,
    val add: (found: Found, name: String, category: String, include: String?, exclude: String?, notify: Boolean) -> Boolean,
    val remove: (String) -> Unit,
    val setNotify: (String, Boolean) -> Unit,
    val open: (String) -> Unit,
)

/**
 * Two steps: paste a link (or a search term) and let the app find the feed, then check the preview, pick a topic,
 * optionally filter, and save.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSourceSheet(
    initial: String,
    categories: List<Category>,
    actions: OwnSourceActions,
    onAdded: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf(initial) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Found?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val full = actions.count >= FeedRepository.MAX_OWN

    fun search() {
        if (input.isBlank() || searching) return
        error = null
        searching = true
        job = scope.launch {
            try {
                found = actions.find(input)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                searching = false
            }
        }
    }
    // A shared link goes straight to the search.
    LaunchedEffect(Unit) { if (initial.isNotBlank()) search() }

    ModalBottomSheet(onDismissRequest = { job?.cancel(); onDismiss() }, sheetState = sheet) {
        AnimatedContent(
            targetState = found,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) },
            label = "add",
        ) { f ->
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (f == null) FindStep(
                    input = input,
                    onInput = { input = it; error = null },
                    searching = searching,
                    error = error,
                    full = full,
                    onPaste = { clipboard.getText()?.text?.let { input = it.trim(); error = null } },
                    onSearch = ::search,
                )
                else PreviewStep(
                    found = f,
                    categories = categories,
                    onBack = { found = null },
                    onSave = { name, cat, include, exclude, notify ->
                        if (actions.add(f, name, cat, include, exclude, notify)) {
                            onAdded(cat)
                            onDismiss()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FindStep(
    input: String,
    onInput: (String) -> Unit,
    searching: Boolean,
    error: String?,
    full: Boolean,
    onPaste: () -> Unit,
    onSearch: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (input.isEmpty()) runCatching { focus.requestFocus() } }
    Text("Add a source", style = MaterialTheme.typography.headlineSmall)
    Text(
        "Paste a website, feed, GitHub or GitLab repository, YouTube channel, subreddit, Mastodon or Bluesky account. " +
            "Or type a search term to follow it on Google News.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = input,
        onValueChange = onInput,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        label = { Text("Link or search term") },
        placeholder = { Text("youtube.com/@RetroGameCorps") },
        singleLine = true,
        enabled = !full,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        trailingIcon = { IconButton(onClick = onPaste) { Icon(Icons.Rounded.ContentPaste, "Paste") } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onSearch() }),
    )
    if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small))
    if (full) Text(
        "You have ${FeedRepository.MAX_OWN} own sources, the most Emu Radar can follow. Remove one to add another.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(
            onClick = onSearch,
            enabled = input.isNotBlank() && !searching && !full,
            modifier = Modifier.focusRing(MaterialTheme.shapes.extraLarge),
        ) { Text(if (searching) "Looking…" else "Find feed") }
    }
    Text(
        "Your sources stay on this device. Sites without a feed, Discord, X, Instagram and TikTok can't be followed.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewStep(
    found: Found,
    categories: List<Category>,
    onBack: () -> Unit,
    onSave: (name: String, category: String, include: String?, exclude: String?, notify: Boolean) -> Unit,
) {
    val topics = remember(categories) {
        categories.filter { it.id != MY_SOURCES } + FeedRepository.MY_CATEGORY
    }
    val suggested = remember(found) {
        when (found.kind) {
            "video" -> "videos"
            "release" -> "releases"
            else -> MY_SOURCES
        }.takeIf { id -> topics.any { it.id == id } } ?: MY_SOURCES
    }
    var name by remember(found) { mutableStateOf(found.name) }
    var topic by remember(found) { mutableStateOf(suggested) }
    var include by remember(found) { mutableStateOf("") }
    var exclude by remember(found) { mutableStateOf("") }
    var notify by remember(found) { mutableStateOf(false) }
    val includeOk = include.isBlank() || Opml.validRegex(include)
    val excludeOk = exclude.isBlank() || Opml.validRegex(exclude)
    val matching = remember(found, include, exclude, includeOk, excludeOk) {
        val inc = include.takeIf { it.isNotBlank() && includeOk }?.let { Regex(it, RegexOption.IGNORE_CASE) }
        val exc = exclude.takeIf { it.isNotBlank() && excludeOk }?.let { Regex(it, RegexOption.IGNORE_CASE) }
        found.entries.filter { e -> (inc == null || inc.containsMatchIn(e.title)) && (exc == null || !exc.containsMatchIn(e.title)) }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.focusRing(MaterialTheme.shapes.medium)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
        }
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text("Found a feed", style = MaterialTheme.typography.headlineSmall)
            Text(
                listOfNotNull(
                    Uri.parse(found.feedUrl).host?.removePrefix("www."),
                    when (found.kind) { "video" -> "videos"; "release" -> "releases"; else -> "articles" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }

    OutlinedTextField(
        value = name, onValueChange = { name = it.take(60) },
        modifier = Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true,
    )

    // Preview: what this source would show right now.
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            when {
                found.entries.isEmpty() -> "Nothing posted yet. New posts will show up here."
                include.isBlank() && exclude.isBlank() -> "Latest of ${found.entries.size} posts"
                else -> "${matching.size} of ${found.entries.size} posts match your filters"
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        matching.take(3).forEach { e ->
            Row(verticalAlignment = Alignment.Top) {
                Text(e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                if (e.published > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(ago(e.published), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    Text("Topic", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        topics.forEach { c ->
            FilterChip(selected = topic == c.id, onClick = { topic = c.id }, label = { Text(c.title) })
        }
    }

    OutlinedTextField(
        value = include, onValueChange = { include = it },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("Only show (optional)") },
        placeholder = { Text("retroid|odin|thor") },
        isError = !includeOk,
        supportingText = { Text(if (includeOk) "Keeps posts whose title contains one of these words. Separate them with |" else "Check the | separators and brackets") },
    )
    OutlinedTextField(
        value = exclude, onValueChange = { exclude = it },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("Hide (optional)") },
        placeholder = { Text("deal|sale") },
        isError = !excludeOk,
        supportingText = { Text(if (excludeOk) "Hides posts whose title contains one of these words" else "Check the | separators and brackets") },
    )

    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).focusRing(MaterialTheme.shapes.medium)
            .clickable { notify = !notify }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Notify me about new posts", style = MaterialTheme.typography.bodyLarge)
            Text("Uses the check interval from Settings", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = notify, onCheckedChange = { notify = it })
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack, modifier = Modifier.focusRing(MaterialTheme.shapes.extraLarge)) { Text("Change link") }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = { onSave(name, topic, include.takeIf { includeOk }, exclude.takeIf { excludeOk }, notify) },
            enabled = includeOk && excludeOk,
            modifier = Modifier.focusRing(MaterialTheme.shapes.extraLarge),
        ) { Text("Add source") }
    }
    Spacer(Modifier.height(8.dp))
}

private fun friendly(e: Exception): String {
    val m = e.message.orEmpty()
    return when {
        e is app.radar.data.NotFound -> m
        m.startsWith("HTTP 404") -> "Nothing found at that address (404)."
        m.startsWith("HTTP 403") || m.startsWith("HTTP 401") -> "The site refuses automated requests ($m)."
        m.startsWith("HTTP 429") -> "The site is limiting requests right now. Try again later."
        m.startsWith("HTTP") -> "The site answered with an error ($m)."
        e is java.net.UnknownHostException -> "Couldn't reach that site. Check the address and your connection."
        e is java.net.SocketTimeoutException -> "The site took too long to answer."
        e is javax.net.ssl.SSLException -> "The site's secure connection failed."
        else -> "Couldn't read that: ${m.ifEmpty { e.javaClass.simpleName }}"
    }
}
