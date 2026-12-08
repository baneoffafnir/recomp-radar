package app.radar.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.radar.RadarApp
import app.radar.data.Category
import app.radar.data.Item
import app.radar.data.FeedFinder
import app.radar.data.Found
import app.radar.data.FeedRepository
import app.radar.data.OWN_PREFIX
import app.radar.data.Prefs
import app.radar.data.Source
import app.radar.data.isOwn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.radar.work.CheckWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val ALL = "all"
/** Virtual tab: unread items from every topic that are new in the last two days. */
const val NEW = "new"
private const val NEW_WINDOW = 48 * 3_600_000L

/**
 * New = unread, and published or first seen in the last 48 hours. Items first seen now but published long ago
 * (a source that was just switched on) don't count, or one new source would flood the tab.
 */
fun Item.isFresh(read: Set<String>, now: Long): Boolean =
    id !in read && published >= now - 14 * 86_400_000L &&
        (published >= now - NEW_WINDOW || (firstSeen > 0 && firstSeen >= now - NEW_WINDOW))

data class FeedState(
    val categories: List<Category> = emptyList(),
    val selected: String = ALL,
    val items: List<Item> = emptyList(),
    val query: String = "",
    val newCount: Int = 0,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val radar = app as RadarApp
    val settings = radar.settings
    val repository = radar.repository

    val prefs: StateFlow<Prefs> = settings.prefs
    val read: StateFlow<Set<String>> = settings.read
    val saved = repository.saved
    val status = repository.status
    val catalog = repository.catalog
    val own = repository.own
    private val finder = FeedFinder(app)

    /** A link shared to the app ("Share → Emu Radar"), waiting to be added as a source. */
    private val _sharedLink = MutableStateFlow<String?>(null)
    val sharedLink: StateFlow<String?> = _sharedLink.asStateFlow()
    fun shareLink(text: String?) { if (!text.isNullOrBlank()) _sharedLink.value = text }
    fun consumeSharedLink() { _sharedLink.value = null }

    private val selected = MutableStateFlow(ALL)
    private val query = MutableStateFlow("")

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    /** Items that arrived after the app was last opened count as new until they are read. */
    val newSince: Long = radarLastVisit()

    private val view = combine(selected, query, settings.read) { sel, q, r -> Triple(sel, q, r) }

    val feed: StateFlow<FeedState> = combine(repository.items, repository.catalog, prefs, view) { items, cat, p, (sel, q, read) ->
        val cats = cat.categories.filter { it.id !in p.hiddenCategories }
        val catIds = cats.map { it.id }.toSet()
        val sel2 = if (sel == ALL || sel == NEW || sel in catIds) sel else ALL
        val needle = q.trim()
        val now = System.currentTimeMillis()
        val visible = items.filter { it.category in catIds }
        FeedState(
            categories = cats,
            selected = sel2,
            query = q,
            items = visible
                .filter {
                    when (sel2) {
                        ALL -> true
                        NEW -> it.isFresh(read, now)
                        else -> it.category == sel2
                    }
                }
                .filter {
                    needle.isEmpty() || it.title.contains(needle, true) || it.sourceName.contains(needle, true) ||
                        (it.summary?.contains(needle, true) == true)
                },
            newCount = visible.count { it.isFresh(read, now) },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FeedState())

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            repository.awaitLoaded()
            val stale = repository.items.value.isEmpty() ||
                System.currentTimeMillis() - (repository.status.value.values.maxOfOrNull { it.checkedAt } ?: 0) > 20 * 60_000
            if (stale) refresh(quiet = true)
        }
    }

    private fun radarLastVisit(): Long {
        val sp = getApplication<Application>().getSharedPreferences("visit", 0)
        val last = sp.getLong("lastVisit", 0)
        sp.edit().putLong("lastVisit", System.currentTimeMillis()).apply()
        return last
    }

    fun select(category: String) { selected.value = category }

    /** Steps through the category tabs, for the L1/R1 shoulder buttons. */
    fun step(delta: Int) {
        val ids = listOf(ALL, NEW) + feed.value.categories.map { it.id }
        val i = ids.indexOf(feed.value.selected).coerceAtLeast(0)
        selected.value = ids[(i + delta).mod(ids.size)]
    }

    fun search(q: String) { query.value = q }

    fun refresh(quiet: Boolean = false) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _refreshing.value = true
            try {
                val r = repository.refresh()
                if (r.failed > 0 && !quiet) _messages.tryEmit("${r.failed} of ${r.total} sources couldn't be reached")
                else if (!quiet && r.fresh.isNotEmpty()) _messages.tryEmit("${r.fresh.size} new")
            } catch (e: Exception) {
                _messages.tryEmit("Refresh failed: ${e.message ?: "no connection"}")
            } finally {
                _refreshing.value = false
            }
            repository.resolvePages()
        }
    }

    fun markRead(item: Item) = settings.markRead(item.id)
    fun markAllRead() = settings.markAllRead(feed.value.items.map { it.id })
    fun toggleSaved(item: Item) = repository.toggleSaved(item)

    fun updatePrefs(change: (Prefs) -> Prefs) {
        val before = prefs.value
        settings.update(change)
        val after = prefs.value
        if (before.notifications != after.notifications || before.checkHours != after.checkHours) {
            CheckWorker.schedule(getApplication(), after)
        }
        if (before.sourceOverrides != after.sourceOverrides || before.hiddenCategories != after.hiddenCategories) refresh(quiet = true)
    }

    // ---------------------------------------------------------------- own sources

    suspend fun find(input: String): Found = finder.find(input)

    fun addSource(found: Found, name: String, category: String, include: String?, exclude: String?, notify: Boolean): Boolean {
        // Already in the catalog: switch that one on instead of keeping a copy.
        val known = catalog.value.sources.firstOrNull { !it.isOwn && it.url.trimEnd('/') == found.feedUrl.trimEnd('/') }
        if (known != null) {
            settings.update {
                it.copy(
                    sourceOverrides = it.sourceOverrides + (known.id to true),
                    hiddenCategories = it.hiddenCategories - known.category,
                )
            }
            val topic = catalog.value.categories.firstOrNull { it.id == known.category }?.title ?: known.category
            _messages.tryEmit("Already included: ${known.name} in $topic")
            refresh(quiet = true)
            return true
        }
        val src = Source(
            id = OWN_PREFIX + FeedRepository.idOf(found.feedUrl + "#" + category),
            category = category,
            name = name.trim().ifEmpty { found.name },
            url = found.feedUrl,
            site = found.site,
            kind = found.kind,
            include = include?.trim()?.ifEmpty { null },
            exclude = exclude?.trim()?.ifEmpty { null },
            limit = 15,
            // Picked on purpose, so slow feeds still show their latest posts.
            maxAgeDays = 365,
            noShorts = found.kind == "video",
            notify = notify,
        )
        val ok = repository.addOwn(src)
        if (!ok) {
            _messages.tryEmit(
                if (own.value.size >= FeedRepository.MAX_OWN) "You can add up to ${FeedRepository.MAX_OWN} sources"
                else "This source is already in that topic"
            )
            return false
        }
        if (notify && !prefs.value.notifications) _messages.tryEmit("Turn on notifications in Settings to get them")
        // Hidden topics don't refresh; showing the new source right away is what people expect.
        if (category in prefs.value.hiddenCategories) settings.update { it.copy(hiddenCategories = it.hiddenCategories - category) }
        _messages.tryEmit("Added ${src.name}")
        refresh(quiet = true)
        return true
    }

    fun removeSource(id: String) = repository.removeOwn(id)

    fun setSourceNotify(id: String, on: Boolean) {
        repository.updateOwn(id) { it.copy(notify = on) }
        if (on && !prefs.value.notifications) _messages.tryEmit("Turn on notifications in Settings to get them")
    }

    fun exportSources(uri: android.net.Uri) = viewModelScope.launch {
        val ok = runCatching {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                    it.write(repository.exportOpml().toByteArray())
                }
            }
        }.isSuccess
        _messages.tryEmit(if (ok) "Exported ${own.value.size} sources" else "Couldn't write the file")
    }

    fun importSources(uri: android.net.Uri) = viewModelScope.launch {
        val added = runCatching {
            val text = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            }
            repository.importOpml(text)
        }.getOrElse {
            _messages.tryEmit("That file isn't an OPML file")
            return@launch
        }
        _messages.tryEmit(if (added == 0) "No new sources in that file" else "Added $added sources")
        if (added > 0) refresh(quiet = true)
    }

    fun refreshCatalog() = viewModelScope.launch {
        repository.refreshCatalog(force = true)
        _messages.tryEmit("Source list is up to date")
        refresh(quiet = true)
    }
}
