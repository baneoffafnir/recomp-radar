package app.radar.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.radar.data.Item
import app.radar.data.Kind
import app.radar.ui.feed.ArticleRow
import app.radar.ui.feed.CardInfo
import app.radar.ui.feed.Empty
import app.radar.ui.feed.FeedActions
import app.radar.ui.feed.FeedScreen
import app.radar.ui.reader.ReaderScreen
import app.radar.ui.settings.SettingsScreen
import app.radar.ui.sources.SourcesScreen
import app.radar.ui.theme.categoryColor
import coil3.SingletonImageLoader

enum class Tab(val label: String) { Feed("Radar"), Saved("Saved"), Sources("Sources"), Settings("Settings") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarRoot(vm: MainViewModel, requestNotifications: () -> Unit) {
    val ctx = LocalContext.current
    val feed by vm.feed.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val read by vm.read.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val savedIds = remember(saved) { saved.map { it.id }.toSet() }

    var tab by rememberSaveable { mutableStateOf(Tab.Feed) }
    var reading by remember { mutableStateOf<Item?>(null) }
    var menuFor by remember { mutableStateOf<Item?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val surface = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    fun browse(url: String) = openInBrowser(ctx, url, surface)
    fun open(item: Item) {
        vm.markRead(item)
        when {
            item.kind == Kind.Video -> openExternal(ctx, item.url, surface)
            item.kind != Kind.Article || !prefs.readerMode || "news.google.com" in item.url -> browse(item.url)
            else -> reading = item
        }
    }

    androidx.activity.compose.BackHandler(enabled = reading != null) { reading = null }
    androidx.activity.compose.BackHandler(enabled = reading == null && tab != Tab.Feed) { tab = Tab.Feed }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = {
                                Icon(
                                    when (t) {
                                        Tab.Feed -> Icons.Rounded.Radar
                                        Tab.Saved -> Icons.Rounded.Bookmarks
                                        Tab.Sources -> Icons.Rounded.Tune
                                        Tab.Settings -> Icons.Rounded.Settings
                                    },
                                    null,
                                )
                            },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            },
        ) { pad ->
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(80)) },
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.Feed -> FeedScreen(
                        state = feed,
                        read = read,
                        savedIds = savedIds,
                        newSince = vm.newSince,
                        refreshing = refreshing,
                        compact = prefs.compactCards,
                        actions = FeedActions(
                            open = ::open,
                            menu = { menuFor = it },
                            select = vm::select,
                            refresh = { vm.refresh() },
                            search = vm::search,
                            markAllRead = vm::markAllRead,
                        ),
                        contentPadding = pad,
                    )
                    Tab.Saved -> SavedScreen(saved, read, feed, prefs.compactCards, ::open, { menuFor = it }, pad)
                    Tab.Sources -> SourcesScreen(catalog, prefs, status, vm::updatePrefs, { vm.refreshCatalog() }, pad)
                    Tab.Settings -> SettingsScreen(
                        prefs = prefs,
                        categories = catalog.categories,
                        onPrefs = vm::updatePrefs,
                        onEnableNotifications = requestNotifications,
                        onOpen = ::browse,
                        onClearCache = {
                            SingletonImageLoader.get(ctx).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                        },
                        contentPadding = pad,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = reading != null,
            enter = slideInVertically(tween(260)) { it / 6 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(200)) { it / 6 } + fadeOut(tween(160)),
        ) {
            val item = reading ?: return@AnimatedVisibility
            val cat = catalog.categories.firstOrNull { it.id == item.category }
            ReaderScreen(
                item = item,
                saved = item.id in savedIds,
                accent = categoryColor(cat?.color ?: "#2EE6A6"),
                onBack = { reading = null },
                onToggleSave = { vm.toggleSaved(item) },
                onShare = { share(ctx, item) },
                onOpenExternal = ::browse,
            )
        }
    }

    menuFor?.let { item ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { menuFor = null }, sheetState = sheet) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            val isSaved = item.id in savedIds
            SheetAction(if (isSaved) "Remove from saved" else "Save for later", if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder) {
                vm.toggleSaved(item); menuFor = null
            }
            SheetAction("Share", Icons.Rounded.Share) { share(ctx, item); menuFor = null }
            SheetAction("Open in browser", Icons.AutoMirrored.Rounded.OpenInNew) { vm.markRead(item); browse(item.url); menuFor = null }
            SheetAction("Mark as read", Icons.Rounded.DoneAll) { vm.markRead(item); menuFor = null }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SheetAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null) },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp),
    )
}

@Composable
private fun SavedScreen(
    saved: List<Item>,
    read: Set<String>,
    feed: FeedState,
    compact: Boolean,
    open: (Item) -> Unit,
    menu: (Item) -> Unit,
    pad: PaddingValues,
) {
    val cats = remember(feed.categories) { feed.categories.associateBy { it.id } }
    Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
        Text("Saved", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp))
        if (saved.isEmpty()) Empty("No saved items", "Long-press anything in your feed to keep it here.")
        else LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        ) {
            items(saved, key = { it.id }) { item ->
                ArticleRow(
                    item, CardInfo(cats[item.category], item.id in read, false, true), compact,
                    { open(item) }, { menu(item) }, Modifier.animateItem(),
                )
            }
        }
    }
}

private fun share(ctx: Context, item: Item) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, item.title)
        putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
    }
    ctx.startActivity(Intent.createChooser(send, null))
}

/** In-app browser tab in the app's colours. */
fun openInBrowser(ctx: Context, url: String, toolbar: Int) {
    runCatching {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setDefaultColorSchemeParams(CustomTabColorSchemeParams.Builder().setToolbarColor(toolbar).build())
            .build()
            .launchUrl(ctx, android.net.Uri.parse(url))
    }.onFailure {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Hands the link to whatever app owns it (YouTube, GitHub) or the default browser. */
fun openExternal(ctx: Context, url: String, toolbar: Int) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openInBrowser(ctx, url, toolbar)
    }
}
