package app.radar.data

import android.content.Context
import android.util.Log
import app.radar.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneOffset

data class RefreshResult(val fresh: List<Item>, val failed: Int, val total: Int)

/**
 * Fetches every enabled source, filters and merges the results and keeps them on disk, so the app opens
 * instantly with the last known feed. Shared by the UI and the background check.
 */
class FeedRepository(private val context: Context, private val settings: Settings) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
    private val dir = context.filesDir
    private val feedFile = File(dir, "feed.json")
    private val savedFile = File(dir, "saved.json")
    private val statusFile = File(dir, "status.json")
    private val catalogFile = File(dir, "catalog.json")
    private val ogFile = File(dir, "og.json")
    private val ogDescFile = File(dir, "og-desc.json")
    private val ownFile = File(dir, "user_sources.json")
    private val refreshLock = Mutex()

    /** The catalog as downloaded or bundled. */
    private var baseCatalog = Catalog()

    private val _own = MutableStateFlow<List<Source>>(emptyList())
    /** Sources the user added. Stored on the device only. */
    val own: StateFlow<List<Source>> = _own.asStateFlow()

    private val _catalog = MutableStateFlow(Catalog())
    /** The catalog with the user's own sources mixed in (and the "My sources" topic, when it is used). */
    val catalog: StateFlow<Catalog> = _catalog.asStateFlow()

    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    private val _saved = MutableStateFlow<List<Item>>(emptyList())
    val saved: StateFlow<List<Item>> = _saved.asStateFlow()

    private val _status = MutableStateFlow<Map<String, SourceStatus>>(emptyMap())
    val status: StateFlow<Map<String, SourceStatus>> = _status.asStateFlow()

    /** Page images looked up from og:image, by item id. "" means "looked, found nothing". */
    private val ogImages = HashMap<String, String>()
    /** Page descriptions (og:description) for items whose feed carried no summary. */
    private val ogDescriptions = HashMap<String, String>()

    private val _ready = MutableStateFlow(false)
    /** True once the cached feed has been read from disk. The splash screen waits for it. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val loaded = CompletableDeferred<Unit>()

    /** Reads the cached state off the main thread, so the first frame isn't blocked by JSON parsing. */
    fun load(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            try {
                baseCatalog = loadCatalog()
                _own.value = load(ownFile, ListSerializer(Source.serializer())) ?: emptyList()
                publishCatalog()
                _items.value = load(feedFile, ListSerializer(Item.serializer())) ?: emptyList()
                _saved.value = load(savedFile, ListSerializer(Item.serializer())) ?: emptyList()
                _status.value = load(statusFile, MapSerializer(String.serializer(), SourceStatus.serializer())) ?: emptyMap()
                synchronized(ogImages) { ogImages.putAll(load(ogFile, MapSerializer(String.serializer(), String.serializer())) ?: emptyMap()) }
                synchronized(ogDescriptions) { ogDescriptions.putAll(load(ogDescFile, MapSerializer(String.serializer(), String.serializer())) ?: emptyMap()) }
            } finally {
                _ready.value = true
                loaded.complete(Unit)
            }
        }
    }

    suspend fun awaitLoaded() = loaded.await()

    // ---------------------------------------------------------------- catalog

    private fun bundledCatalog(): Catalog =
        json.decodeFromString(Catalog.serializer(), context.assets.open("sources.json").bufferedReader().readText())

    private fun loadCatalog(): Catalog {
        val bundled = bundledCatalog()
        // A catalog downloaded by an older build can be older than the one this build ships: drop it and fetch anew.
        if (settings.catalogAppVersion != BuildConfig.VERSION_CODE.toLong()) {
            catalogFile.delete()
            settings.catalogCheckedAt = 0
            settings.catalogAppVersion = BuildConfig.VERSION_CODE.toLong()
        }
        val remote = load(catalogFile, Catalog.serializer())
        // A downloaded catalog wins only if this app version understands it.
        return if (remote != null && remote.schema == bundled.schema && remote.sources.isNotEmpty()) remote else bundled
    }

    /** Pulls the latest source list from the repo, at most twice a day, so dead feeds can be fixed without a release. */
    suspend fun refreshCatalog(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - settings.catalogCheckedAt < 12 * 3600_000L) return
        runCatching {
            val body = Http.get(context, CATALOG_URL)
            val remote = json.decodeFromString(Catalog.serializer(), body)
            if (remote.schema == bundledCatalog().schema && remote.categories.isNotEmpty() && remote.sources.isNotEmpty()) {
                withContext(Dispatchers.IO) { catalogFile.writeText(body) }
                baseCatalog = remote
                publishCatalog()
            }
            settings.catalogCheckedAt = now
        }.onFailure { Log.i(TAG, "catalog update skipped: ${it.message}") }
    }

    private fun publishCatalog() {
        val own = _own.value
        val base = baseCatalog
        val topics = base.categories.map { it.id }.toSet()
        // An own source whose topic vanished from the catalog moves to "My sources".
        val mine = own.map { if (it.category in topics || it.category == MY_SOURCES) it else it.copy(category = MY_SOURCES) }
        val categories = if (mine.any { it.category == MY_SOURCES }) base.categories + MY_CATEGORY else base.categories
        _catalog.value = base.copy(categories = categories, sources = base.sources + mine)
    }

    // ---------------------------------------------------------------- own sources

    fun addOwn(source: Source): Boolean {
        if (_own.value.size >= MAX_OWN || _own.value.any { it.url == source.url && it.category == source.category }) return false
        saveOwn(_own.value + source)
        return true
    }

    fun updateOwn(id: String, change: (Source) -> Source) = saveOwn(_own.value.map { if (it.id == id) change(it) else it })

    fun removeOwn(id: String) {
        saveOwn(_own.value.filter { it.id != id })
        _items.update { list -> list.filter { it.sourceId != id } }
        _status.update { it - id }
    }

    private fun saveOwn(list: List<Source>) {
        _own.value = list
        publishCatalog()
        save(ownFile, ListSerializer(Source.serializer()), list)
    }

    /** OPML with the user's own sources, readable by most feed readers. */
    fun exportOpml(): String = Opml.write(_own.value, (baseCatalog.categories + MY_CATEGORY).associate { it.id to it.title })

    /** Adds the feeds of an OPML file as own sources. Returns how many were added. */
    fun importOpml(text: String): Int {
        // A topic may be given by id (our own export) or by folder name (other feed readers).
        val topics = (baseCatalog.categories + MY_CATEGORY).flatMap { listOf(it.id.lowercase() to it.id, it.title.lowercase() to it.id) }.toMap()
        val known = (_own.value.map { it.url } + baseCatalog.sources.map { it.url }).toSet()
        val added = Opml.read(text)
            .filter { it.url.startsWith("https://") && it.url !in known }
            .distinctBy { it.url }
            .take((MAX_OWN - _own.value.size).coerceAtLeast(0))
            .map { it.copy(category = topics[it.category.lowercase()] ?: MY_SOURCES) }
        if (added.isNotEmpty()) saveOwn(_own.value + added)
        return added.size
    }

    // ---------------------------------------------------------------- refresh

    suspend fun refresh(): RefreshResult = refreshLock.withLock {
        awaitLoaded()
        refreshCatalog()
        val prefs = settings.prefs.value
        val cat = _catalog.value
        val sources = cat.sources.filter { prefs.isEnabled(it) && it.category !in prefs.hiddenCategories }
        val now = System.currentTimeMillis()
        val started = android.os.SystemClock.elapsedRealtime()

        // Several sources may share one feed URL with different filters: fetch it once.
        val gate = Semaphore(PARALLEL)
        val bodies = HashMap<String, kotlinx.coroutines.Deferred<Result<List<Entry>>>>()
        val results = coroutineScope {
            sources.map { src ->
                val key = requestUrl(src)
                val deferred = synchronized(bodies) {
                    bodies.getOrPut(key) {
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val t = android.os.SystemClock.elapsedRealtime()
                                runCatching { fetch(src, key) }.also {
                                    val ms = android.os.SystemClock.elapsedRealtime() - t
                                    if (ms > 3000) Log.i(TAG, "${src.id} took $ms ms")
                                }
                            }
                        }
                    }
                }
                async { src to deferred.await().map { entries -> filter(src, entries, now) } }
            }.awaitAll()
        }

        val previous = _items.value.associateBy { it.id }
        val firstRun = previous.isEmpty()
        val statuses = _status.value.toMutableMap()
        val merged = LinkedHashMap<String, Item>()
        val okSources = HashSet<String>()
        var failed = 0
        for ((src, res) in results) {
            res.onSuccess { list ->
                okSources += src.id
                statuses[src.id] = SourceStatus(true, list.size, now)
                for (item in list) if (item.id !in merged) {
                    val seen = previous[item.id]?.firstSeen ?: if (firstRun) 0 else now
                    merged[item.id] = item.copy(
                        firstSeen = seen,
                        image = item.image ?: ogImages[item.id]?.ifEmpty { null },
                        summary = item.summary ?: ogDescriptions[item.id]?.ifEmpty { null },
                    )
                }
            }.onFailure { e ->
                failed++
                statuses[src.id] = SourceStatus(false, 0, now, e.message ?: e.javaClass.simpleName)
                Log.w(TAG, "${src.id}: ${e.message}")
            }
        }
        // Keep what failed sources showed last time, so one flaky feed doesn't empty a category.
        val enabledIds = sources.map { it.id }.toSet()
        for (old in previous.values) if (old.sourceId in enabledIds && old.sourceId !in okSources && old.id !in merged) merged[old.id] = old

        // Google News often lists a story we already have straight from its site: keep the direct one.
        val viaNews = sources.filter { "news.google.com" in it.url }.map { it.id }.toSet()
        val direct = merged.values.filter { it.sourceId !in viaNews }.map { titleKey(it.title) }.toSet()
        merged.values.removeAll { it.sourceId in viaNews && titleKey(it.title) in direct }

        val list = merged.values.sortedByDescending { it.published }
        val fresh = if (firstRun) emptyList() else list.filter { it.id !in previous }
        _items.value = list
        _status.value = statuses
        withContext(Dispatchers.IO) {
            save(feedFile, ListSerializer(Item.serializer()), list)
            save(statusFile, MapSerializer(String.serializer(), SourceStatus.serializer()), statuses)
        }
        Log.i(TAG, "refreshed ${sources.size} sources in ${android.os.SystemClock.elapsedRealtime() - started} ms, ${fresh.size} new")
        RefreshResult(fresh, failed, sources.size)
    }

    private fun requestUrl(src: Source): String = when (src.type) {
        "github_search" -> {
            val since = LocalDate.now(ZoneOffset.UTC).minusDays(src.createdDays.toLong())
            val q = "${src.query} created:>$since stars:>=${src.minStars}".trim()
            "https://api.github.com/search/repositories?q=${URLEncoder.encode(q, "UTF-8")}&sort=stars&order=desc&per_page=30"
        }
        else -> src.url
    }

    private suspend fun fetch(src: Source, url: String): List<Entry> = when (src.type) {
        "github_search" -> GitHubSearchParser.parse(Http.get(context, url, accept = "application/vnd.github+json", timeoutSeconds = FEED_TIMEOUT))
        else -> FeedParser.parse(
            Http.get(context, url, accept = "application/rss+xml, application/atom+xml, application/xml;q=0.9, */*;q=0.8", timeoutSeconds = FEED_TIMEOUT)
        )
    }

    private fun filter(src: Source, entries: List<Entry>, now: Long): List<Item> {
        val include = src.include?.let { Regex(it, RegexOption.IGNORE_CASE) }
        val exclude = src.exclude?.let { Regex(it, RegexOption.IGNORE_CASE) }
        val oldest = now - src.maxAgeDays * 86_400_000L
        val kind = if (src.type == "github_search") Kind.Repo else Kind.of(src.kind)
        return entries.asSequence()
            .filter { include == null || include.containsMatchIn(it.title) }
            .filter { exclude == null || !exclude.containsMatchIn(it.title) }
            .filter { it.published == 0L || it.published >= oldest }
            .filter { !(src.noShorts && "/shorts/" in it.url) }
            .take(src.limit)
            .map { e ->
                // Google News appends " - Publisher" to every headline: show the publisher as the source.
                val via = if ("news.google.com" in src.url) GNEWS_SUFFIX.find(e.title) else null
                val headline = via?.let { e.title.substring(0, it.range.first).trim() } ?: e.title
                val sourceName = via?.groupValues?.get(1)?.trim() ?: src.name
                val title = if (kind == Kind.Release && !headline.contains(src.name, ignoreCase = true)) "${src.name} $headline" else headline
                Item(
                    id = idOf(e.url),
                    title = title,
                    url = e.url,
                    sourceId = src.id,
                    sourceName = sourceName,
                    category = src.category,
                    kind = kind,
                    published = if (e.published > 0) e.published else now,
                    // YouTube's hqdefault has letterbox bars; hq720 is the clean 16:9 frame.
                    image = e.image?.replace(YT_HQ, "/hq720.jpg") ?: githubImage(e.url),
                    summary = e.summary?.let { sum ->
                        sum.removePrefix(e.title).trim().trimStart(':', '-', '–', '—', ' ').takeIf { it.length >= 30 }
                    },
                    stars = e.stars,
                )
            }.toList()
    }

    // ---------------------------------------------------------------- images

    /**
     * Fills in picture and short description from the article page (og:image / og:description) for items whose feed
     * had none. Runs after a refresh, a few pages at a time; results are cached so every page is fetched once.
     */
    suspend fun resolvePages(limit: Int = 60) = coroutineScope {
        val gate = Semaphore(4)
        val todo = _items.value.asSequence()
            .filter { it.kind == Kind.Article && "news.google.com" !in it.url }
            .filter { (it.image == null && it.id !in ogImages) || (it.summary == null && it.id !in ogDescriptions) }
            .take(limit).toList()
        if (todo.isEmpty()) return@coroutineScope
        todo.map { item ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val html = runCatching { Http.get(context, item.url, accept = "text/html", maxBytes = 192 * 1024) }.getOrNull()
                    val img = html?.let { OG.image(it) }
                    val desc = html?.let { OG.description(it) }
                    synchronized(ogImages) { ogImages[item.id] = img ?: "" }
                    synchronized(ogDescriptions) { ogDescriptions[item.id] = desc ?: "" }
                    if (img != null || desc != null) _items.update { list ->
                        list.map { if (it.id == item.id) it.copy(image = it.image ?: img, summary = it.summary ?: desc) else it }
                    }
                }
            }
        }.awaitAll()
        withContext(Dispatchers.IO) {
            val images = synchronized(ogImages) { ogImages.entries.toList().takeLast(1500).associate { it.key to it.value } }
            val descs = synchronized(ogDescriptions) { ogDescriptions.entries.toList().takeLast(1500).associate { it.key to it.value } }
            save(ogFile, MapSerializer(String.serializer(), String.serializer()), images)
            save(ogDescFile, MapSerializer(String.serializer(), String.serializer()), descs)
            save(feedFile, ListSerializer(Item.serializer()), _items.value)
        }
    }

    // ---------------------------------------------------------------- saved

    fun toggleSaved(item: Item) {
        if (!_ready.value) return
        _saved.update { list -> if (list.any { it.id == item.id }) list.filter { it.id != item.id } else listOf(item) + list }
        save(savedFile, ListSerializer(Item.serializer()), _saved.value)
    }

    // ---------------------------------------------------------------- io

    private fun <T> load(file: File, serializer: kotlinx.serialization.KSerializer<T>): T? =
        if (!file.exists()) null else runCatching { json.decodeFromString(serializer, file.readText()) }
            .onFailure { Log.w(TAG, "could not read ${file.name}", it) }.getOrNull()

    private fun <T> save(file: File, serializer: kotlinx.serialization.KSerializer<T>, value: T) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(serializer, value))
        tmp.renameTo(file)
    }

    companion object {
        private const val TAG = "FeedRepository"
        const val MAX_OWN = 50
        /** Feeds fetched at once. Requests are small; most of the time is spent waiting on the server. */
        private const val PARALLEL = 12
        /** A slow feed must not hold up the whole refresh; it keeps what it showed last time. */
        private const val FEED_TIMEOUT = 12L
        val MY_CATEGORY = Category(MY_SOURCES, "My sources", "#FF5C8A", "rss", "Feeds you added yourself. They stay on this device.")
        const val CATALOG_URL = "https://raw.githubusercontent.com/baneoffafnir/recomp-radar/main/catalog/sources.json"
        private val OG = object {
            val imageTag = Regex("""<meta[^>]+(?:property|name)=["'](?:og:image|twitter:image)(?::src)?["'][^>]*>""", RegexOption.IGNORE_CASE)
            val descTag = Regex("""<meta[^>]+(?:property|name)=["'](?:og:description|twitter:description|description)["'][^>]*>""", RegexOption.IGNORE_CASE)
            val content = Regex("""content=["]([^"]+)["]|content=[']([^']+)[']""", RegexOption.IGNORE_CASE)
            fun value(tag: String) = content.find(tag)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
            fun image(html: String): String? = imageTag.findAll(html).firstNotNullOfOrNull { m ->
                value(m.value)?.replace("&amp;", "&")?.takeIf { it.startsWith("https://") }
            }
            fun description(html: String): String? = descTag.findAll(html).firstNotNullOfOrNull { m ->
                value(m.value)?.let { RssParser.clean(it) }?.takeIf { it.length >= 40 }?.take(280)
            }
        }

        private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
        private fun titleKey(title: String) = title.lowercase().replace(NON_WORD, "").take(60)

        fun idOf(url: String): String {
            var h = -0x340d631b7bdddcdbL // FNV-1a 64
            for (c in url.trim().removeSuffix("/")) { h = h xor c.code.toLong(); h *= 0x100000001b3L }
            return java.lang.Long.toHexString(h)
        }

        private val YT_HQ = Regex("""/hqdefault\.jpg$""")
        private val GNEWS_SUFFIX = Regex("""\s+-\s+([^-]{2,60})$""")
        private val GH = Regex("""^https://github\.com/([^/]+/[^/]+)""")
        fun githubImage(url: String): String? = GH.find(url)?.let { "https://opengraph.githubassets.com/1/${it.groupValues[1]}" }
    }
}
