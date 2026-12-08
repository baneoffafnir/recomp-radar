package app.radar.ui.feed

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.radar.R
import app.radar.data.Category
import app.radar.data.Item
import app.radar.data.Kind
import app.radar.ui.ALL
import app.radar.ui.NEW
import app.radar.ui.FeedState
import app.radar.ui.LocalLayout
import app.radar.ui.components.Dot
import app.radar.ui.components.categoryIcon
import app.radar.ui.theme.Brand
import app.radar.ui.theme.categoryColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FeedActions(
    val open: (Item) -> Unit,
    val menu: (Item) -> Unit,
    val select: (String) -> Unit,
    val refresh: () -> Unit,
    val search: (String) -> Unit,
    val markAllRead: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FeedScreen(
    state: FeedState,
    read: Set<String>,
    savedIds: Set<String>,
    selectedId: String?,
    newSince: Long,
    refreshing: Boolean,
    compact: Boolean,
    actions: FeedActions,
    contentPadding: PaddingValues,
) {
    val cats = remember(state.categories) { state.categories.associateBy { it.id } }
    fun info(item: Item) = CardInfo(
        category = cats[item.category],
        read = item.id in read,
        isNew = item.firstSeen > newSince && newSince > 0 && item.id !in read,
        saved = item.id in savedIds,
        selected = item.id == selectedId,
    )
    var searching by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(state.selected) { listState.scrollToItem(0) }

    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Header(
            searching = searching,
            query = state.query,
            refreshing = refreshing,
            onSearch = actions.search,
            onToggleSearch = { searching = !searching; if (!searching) actions.search("") },
            onRefresh = actions.refresh,
            onMarkAllRead = actions.markAllRead,
        )
        CategoryBar(state.categories, state.selected, state.newCount, actions.select)

        PullToRefreshBox(isRefreshing = refreshing, onRefresh = actions.refresh, modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.selected,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) },
                label = "category",
            ) { selected ->
                val items = if (selected == state.selected) state.items else emptyList()
                when {
                    items.isEmpty() && refreshing -> Skeleton(contentPadding)
                    items.isEmpty() && selected == NEW && state.query.isBlank() -> Empty(
                        "You're all caught up",
                        "Unread stories from the last two days show up here, from every topic.",
                    )
                    items.isEmpty() -> Empty(
                        if (state.query.isNotBlank()) "Nothing matches “${state.query}”" else "Nothing here yet",
                        if (state.query.isNotBlank()) "Try another word or clear the search." else "Pull down to check your sources.",
                    )
                    else -> FeedList(
                        items = items,
                        selected = selected,
                        searching = state.query.isNotBlank(),
                        compact = compact,
                        info = ::info,
                        actions = actions,
                        listState = listState,
                        bottom = contentPadding.calculateBottomPadding(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedList(
    items: List<Item>,
    selected: String,
    searching: Boolean,
    compact: Boolean,
    info: (Item) -> CardInfo,
    actions: FeedActions,
    listState: androidx.compose.foundation.lazy.LazyListState,
    bottom: androidx.compose.ui.unit.Dp,
) {
    val now = System.currentTimeMillis()
    // Top story: the newest item with a picture from the last two days (not for releases or search).
    val short = LocalLayout.current.short
    val hero = remember(items, selected, searching, compact, short) {
        if (searching || compact || short || selected == "releases") null
        else items.firstOrNull { it.image != null && it.kind != Kind.Release && now - it.published < 2 * 86_400_000L }
    }
    val shelf = remember(items, selected, searching) {
        if (selected == ALL && !searching) items.filter { it.kind == Kind.Release }.take(12) else emptyList()
    }
    val rest = remember(items, hero, shelf) {
        val shelfIds = shelf.map { it.id }.toSet()
        items.filter { it.id != hero?.id && it.id !in shelfIds }
    }
    val sections = remember(rest) { rest.groupBy { section(it.published) } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottom + 24.dp),
    ) {
        if (hero != null) item(key = "hero") {
            HeroCard(hero, info(hero), { actions.open(hero) }, { actions.menu(hero) }, Modifier.padding(vertical = 8.dp).animateItem())
        }
        if (shelf.isNotEmpty()) {
            item(key = "shelf-title") { SectionTitle("Latest releases", Modifier.animateItem()) }
            item(key = "shelf") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier.animateItem(),
                ) {
                    items(shelf, key = { it.id }) { r -> ReleaseTile(r, info(r), { actions.open(r) }, { actions.menu(r) }) }
                }
            }
        }
        for ((title, list) in sections) {
            stickyHeader(key = "h-$title") { SectionTitle(title, sticky = true) }
            items(list, key = { it.id }) { item ->
                val i = info(item)
                if (selected == "videos" && item.kind == Kind.Video && !compact)
                    VideoCard(item, i, { actions.open(item) }, { actions.menu(item) }, Modifier.padding(vertical = 8.dp).animateItem())
                else
                    ArticleRow(item, i, compact, { actions.open(item) }, { actions.menu(item) }, Modifier.animateItem())
            }
        }
    }
}

private fun section(time: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when {
        !day.isBefore(today) -> "Today"
        day == today.minusDays(1) -> "Yesterday"
        day.isAfter(today.minusDays(7)) -> "This week"
        day.isAfter(today.minusDays(31)) -> "This month"
        else -> "Earlier"
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier, sticky: Boolean = false) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .then(if (sticky) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)
            .padding(start = 12.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun Header(
    searching: Boolean,
    query: String,
    refreshing: Boolean,
    onSearch: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAllRead: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(if (LocalLayout.current.short) 52.dp else 64.dp).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            IconButton(onClick = onToggleSearch) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search") }
            TextField(
                value = query,
                onValueChange = onSearch,
                placeholder = { Text("Search headlines and sources") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            if (query.isNotEmpty()) IconButton(onClick = { onSearch("") }) { Icon(Icons.Rounded.Close, "Clear") }
        } else {
            val short = LocalLayout.current.short
            Image(painterResource(R.drawable.ic_logo), null, Modifier.size(if (short) 26.dp else 30.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Emu Radar",
                style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleSearch) { Icon(Icons.Rounded.Search, "Search") }
            IconButton(onClick = onMarkAllRead) { Icon(Icons.Rounded.DoneAll, "Mark all as read") }
            val spin = rememberInfiniteTransition(label = "spin")
            val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900), RepeatMode.Restart), label = "angle")
            IconButton(onClick = onRefresh, enabled = !refreshing) {
                Icon(
                    Icons.Rounded.Refresh, "Refresh",
                    modifier = if (refreshing) Modifier.graphicsLayer { rotationZ = angle } else Modifier,
                )
            }
        }
    }
}

@Composable
private fun CategoryBar(categories: List<Category>, selected: String, newCount: Int, onSelect: (String) -> Unit) {
    val rowState = rememberLazyListState()
    val index = when (selected) {
        ALL -> 0
        NEW -> 1
        else -> categories.indexOfFirst { it.id == selected }.let { if (it < 0) -1 else it + 2 }
    }
    LaunchedEffect(index) { if (index >= 0) rowState.animateScrollToItem((index - 1).coerceAtLeast(0)) }
    LazyRow(
        state = rowState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (LocalLayout.current.short) 2.dp else 6.dp),
    ) {
        item(key = ALL) {
            FilterChip(
                selected = selected == ALL,
                onClick = { onSelect(ALL) },
                label = { Text("All") },
                shape = MaterialTheme.shapes.extraLarge,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
        item(key = NEW) {
            FilterChip(
                selected = selected == NEW,
                onClick = { onSelect(NEW) },
                label = { Text(if (newCount > 0) "New · $newCount" else "New") },
                leadingIcon = { if (selected != NEW) Dot(Brand, 8.dp) },
                shape = MaterialTheme.shapes.extraLarge,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
        items(categories, key = { it.id }) { c ->
            val color = categoryColor(c.color)
            val on = selected == c.id
            FilterChip(
                selected = on,
                onClick = { onSelect(c.id) },
                label = { Text(c.title) },
                leadingIcon = {
                    if (on) Icon(categoryIcon(c.icon), null, Modifier.size(16.dp), tint = Color.Black)
                    else Dot(color, 8.dp)
                },
                shape = MaterialTheme.shapes.extraLarge,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = color,
                    selectedLabelColor = Color.Black,
                ),
            )
        }
    }
}

@Composable
private fun Skeleton(padding: PaddingValues) {
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(0.45f, 1f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "alpha")
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(
            Modifier.fillMaxWidth().height(200.dp).padding(vertical = 8.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = a), MaterialTheme.shapes.large)
        )
        repeat(6) { SkeletonRow(a) }
    }
}

@Composable
fun Empty(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.ic_logo), null, Modifier.size(72.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
