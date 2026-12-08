package app.radar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.radar.data.Item
import app.radar.data.Kind
import app.radar.ui.components.focusRing
import app.radar.ui.feed.ArticleRow
import app.radar.ui.feed.CardInfo
import app.radar.ui.feed.Empty
import app.radar.ui.feed.FeedActions
import app.radar.ui.feed.FeedScreen
import app.radar.ui.reader.ReaderActivity
import app.radar.ui.reader.ReaderScreen
import app.radar.ui.settings.SettingsScreen
import app.radar.ui.sources.SourcesScreen
import app.radar.ui.sources.OwnSourceActions
import app.radar.data.MY_SOURCES
import app.radar.ui.theme.categoryColor
import coil3.SingletonImageLoader

enum class Tab(val label: String, val icon: ImageVector) {
    Feed("Radar", Icons.Rounded.Radar),
    Saved("Saved", Icons.Rounded.Bookmarks),
    Sources("Sources", Icons.Rounded.Tune),
    Settings("Settings", Icons.Rounded.Settings),
}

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
    val own by vm.own.collectAsStateWithLifecycle()
    val sharedLink by vm.sharedLink.collectAsStateWithLifecycle()
    val savedIds = remember(saved) { saved.map { it.id }.toSet() }

    var tab by rememberSaveable { mutableStateOf(Tab.Feed) }
    LaunchedEffect(sharedLink) { if (sharedLink != null) tab = Tab.Sources }
    var reading by remember { mutableStateOf<Item?>(null) }
    var menuFor by remember { mutableStateOf<Item?>(null) }
    /** The article currently shown on the other screen, highlighted in the list. */
    var onOtherScreen by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val otherDisplay = rememberOtherDisplay()
    val target = if (prefs.secondScreen) otherDisplay else null
    val surface = MaterialTheme.colorScheme.surfaceContainer.toArgb()
    fun browse(url: String) = openInBrowser(ctx, url, surface, target)
    fun open(item: Item) {
        vm.markRead(item)
        when {
            item.kind == Kind.Video -> openExternal(ctx, item.url, surface, target)
            item.kind != Kind.Article || !prefs.readerMode || "news.google.com" in item.url -> browse(item.url)
            target != null && ReaderActivity.open(ctx, item, target) -> onOtherScreen = item.id
            else -> reading = item
        }
    }

    BackHandler(enabled = reading != null) { reading = null }
    BackHandler(enabled = reading == null && tab != Tab.Feed) { tab = Tab.Feed }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val layout = Layout.of(maxWidth, maxHeight)
        CompositionLocalProvider(LocalLayout provides layout) {
            val actions = FeedActions(
                open = ::open,
                menu = { menuFor = it },
                select = vm::select,
                refresh = { vm.refresh() },
                search = vm::search,
                markAllRead = vm::markAllRead,
            )
            // With a second screen the article lives there, so this screen keeps the whole width for the list.
            val listDetailOn = layout.twoPane && target == null
            val selectedId = when {
                target != null -> onOtherScreen
                listDetailOn -> reading?.id
                else -> null
            }

            @Composable
            fun Page(t: Tab, pad: PaddingValues) = when (t) {
                Tab.Feed -> FeedScreen(
                    state = feed,
                    read = read,
                    savedIds = savedIds,
                    selectedId = selectedId,
                    newSince = vm.newSince,
                    refreshing = refreshing,
                    compact = prefs.compactCards,
                    actions = actions,
                    contentPadding = pad,
                )
                Tab.Saved -> SavedScreen(saved, read, feed, prefs.compactCards, selectedId, ::open, { menuFor = it }, pad)
                Tab.Sources -> Centered {
                    SourcesScreen(
                        catalog = catalog,
                        prefs = prefs,
                        status = status,
                        onPrefs = vm::updatePrefs,
                        onUpdateCatalog = { vm.refreshCatalog() },
                        own = OwnSourceActions(
                            count = own.size,
                            sharedLink = sharedLink,
                            consumeSharedLink = vm::consumeSharedLink,
                            find = vm::find,
                            add = vm::addSource,
                            remove = vm::removeSource,
                            setNotify = vm::setSourceNotify,
                            open = ::browse,
                        ),
                        contentPadding = pad,
                    )
                }
                Tab.Settings -> Centered {
                    SettingsScreen(
                        prefs = prefs,
                        categories = catalog.categories.filter { it.id != MY_SOURCES },
                        secondScreenAvailable = otherDisplay != null,
                        onPrefs = vm::updatePrefs,
                        onEnableNotifications = requestNotifications,
                        onOpen = ::browse,
                        onClearCache = { SingletonImageLoader.get(ctx).let { it.memoryCache?.clear(); it.diskCache?.clear() } },
                        ownCount = own.size,
                        onExport = { vm.exportSources(it) },
                        onImport = { vm.importSources(it) },
                        contentPadding = pad,
                    )
                }
            }

            @Composable
            fun Reader(item: Item, embedded: Boolean) {
                val cat = catalog.categories.firstOrNull { it.id == item.category }
                key(item.id) {
                    ReaderScreen(
                        item = item,
                        saved = item.id in savedIds,
                        accent = categoryColor(cat?.color ?: "#2EE6A6"),
                        onBack = { reading = null },
                        onToggleSave = { vm.toggleSaved(item) },
                        onShare = { share(ctx, item) },
                        onOpenExternal = ::browse,
                        embedded = embedded,
                    )
                }
            }

            @Composable
            fun Pages(pad: PaddingValues) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(80)) },
                    label = "tab",
                ) { t ->
                    val listDetail = listDetailOn && (t == Tab.Feed || t == Tab.Saved)
                    if (!listDetail) {
                        if (layout.rail && (t == Tab.Feed || t == Tab.Saved)) Centered { Page(t, pad) } else Page(t, pad)
                    }
                    else Row(Modifier.fillMaxSize()) {
                        val end = pad.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                        Box(Modifier.weight(0.44f).widthIn(min = 300.dp).fillMaxHeight()) {
                            Page(t, PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding()))
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Box(Modifier.weight(0.56f).fillMaxHeight().padding(end = end)) {
                            val item = reading
                            AnimatedContent(item, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) }, label = "pane") { it2 ->
                                if (it2 != null) Reader(it2, embedded = true)
                                else Empty("Pick a story", "Articles open here. Videos and releases open in their apps.")
                            }
                        }
                    }
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbar) },
                contentWindowInsets = if (layout.rail) WindowInsets(0) else WindowInsets.safeDrawing,
                bottomBar = {
                    if (!layout.rail) {
                        if (layout.short) CompactBar(tab) { tab = it } else BottomBar(tab) { tab = it }
                    }
                },
            ) { pad ->
                if (!layout.rail) Pages(pad)
                else Row(Modifier.fillMaxSize()) {
                    Rail(tab) { tab = it }
                    Box(Modifier.weight(1f)) {
                        Pages(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End).asPaddingValues())
                    }
                }
            }

            // Single-pane: the reader slides over everything.
            AnimatedVisibility(
                visible = reading != null && !(listDetailOn && (tab == Tab.Feed || tab == Tab.Saved)),
                enter = slideInVertically(tween(260)) { it / 6 } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(200)) { it / 6 } + fadeOut(tween(160)),
            ) {
                reading?.let { Reader(it, embedded = false) }
            }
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

/** Keeps settings-style pages at a readable width on wide screens. */
@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { content() }
    }
}

@Composable
private fun BottomBar(tab: Tab, onTab: (Tab) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
        Tab.entries.forEach { t ->
            NavigationBarItem(
                selected = tab == t,
                onClick = { onTab(t) },
                icon = { Icon(t.icon, null) },
                label = { Text(t.label) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        }
    }
}

/** Slim icon-only bar for screens with little height, like the second screen of a dual-screen handheld. */
@Composable
private fun CompactBar(tab: Tab, onTab: (Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(52.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val on = t == tab
            val shape = RoundedCornerShape(50)
            Box(
                Modifier.focusRing(shape).clip(shape)
                    .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onTab(t) }
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            ) {
                Icon(t.icon, t.label, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Rail(tab: Tab, onTab: (Tab) -> Unit) {
    val short = LocalLayout.current.short
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Tab.entries.forEach { t ->
                NavigationRailItem(
                    selected = tab == t,
                    onClick = { onTab(t) },
                    icon = { Icon(t.icon, t.label) },
                    label = if (short) null else ({ Text(t.label) }),
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp),
    )
}

@Composable
private fun SavedScreen(
    saved: List<Item>,
    read: Set<String>,
    feed: FeedState,
    compact: Boolean,
    selectedId: String?,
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
                    item, CardInfo(cats[item.category], item.id in read, false, true, selected = item.id == selectedId), compact,
                    { open(item) }, { menu(item) }, Modifier.animateItem(),
                )
            }
        }
    }
}
