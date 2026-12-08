package app.radar.data

import android.content.Context
import android.net.Uri
import java.io.IOException
import java.net.URI
import java.net.URLEncoder

/** A feed found for a pasted link, ready to be saved as an own source. */
data class Found(
    val feedUrl: String,
    val name: String,
    val site: String,
    val kind: String,
    val entries: List<Entry>,
)

class NotFound(message: String) : IOException(message)

/**
 * Turns whatever the user pastes (a feed, a website, a repository, a YouTube channel, a subreddit, a search term...)
 * into a feed URL. Only feeds are read: pages without a feed are reported, never scraped.
 */
class FeedFinder(private val context: Context) {

    suspend fun find(input: String): Found {
        val text = input.trim()
        if (text.isEmpty()) throw NotFound("Paste a link or type a search term.")
        val link = LINK.find(text)?.value?.trimEnd('.', ',', ')', '>')
            ?: if (' ' !in text && '.' in text && !text.endsWith('.')) "https://$text" else null
        if (link == null) return search(text)

        val url = normalize(link)
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: throw NotFound("That doesn't look like a link.")
        val parts = uri.pathSegments.orEmpty()

        return when {
            host == "github.com" && parts.size >= 2 -> repo(
                "https://github.com/${parts[0]}/${parts[1]}",
                listOf("https://github.com/${parts[0]}/${parts[1]}/releases.atom", "https://github.com/${parts[0]}/${parts[1]}/tags.atom"),
                parts[1],
            )
            host == "gitlab.com" && parts.size >= 2 -> {
                val path = parts.takeWhile { it != "-" }.joinToString("/")
                repo("https://gitlab.com/$path", listOf("https://gitlab.com/$path/-/tags?format=atom"), parts.takeWhile { it != "-" }.last())
            }
            host == "youtube.com" || host == "youtu.be" || host == "music.youtube.com" -> youtube(uri, url)
            host == "reddit.com" || host == "old.reddit.com" -> {
                val sub = parts.getOrNull(1)?.takeIf { parts.firstOrNull() == "r" } ?: throw NotFound("Paste a subreddit link, like reddit.com/r/SBCGaming.")
                load("https://www.reddit.com/r/$sub/top/.rss?t=week", site = "https://www.reddit.com/r/$sub", name = "r/$sub")
            }
            host == "bsky.app" && parts.size >= 2 && parts[0] == "profile" ->
                load("https://bsky.app/profile/${parts[1]}/rss", site = "https://bsky.app/profile/${parts[1]}")
            host == "store.steampowered.com" && parts.size >= 2 && parts[0] == "app" ->
                load("https://store.steampowered.com/feeds/news/app/${parts[1]}/", site = url, name = parts.getOrNull(2)?.replace('_', ' '))
            // Mastodon and other fediverse servers: https://server/@name has a feed at /@name.rss
            parts.size == 1 && parts[0].startsWith("@") && !parts[0].endsWith(".rss") ->
                runCatching { load("https://$host/${parts[0]}.rss", site = url) }.getOrElse { generic(url) }
            // Forgejo, Gitea and Codeberg repositories
            parts.size >= 2 && (host == "codeberg.org" || host.startsWith("git.") || host.contains("gitea") || host.contains("forgejo")) ->
                runCatching {
                    repo("https://$host/${parts[0]}/${parts[1]}", listOf("https://$host/${parts[0]}/${parts[1]}/releases.rss"), parts[1])
                }.getOrElse { generic(url) }
            else -> generic(url)
        }
    }

    // ------------------------------------------------------------------ kinds of links

    private suspend fun search(term: String): Found {
        val q = URLEncoder.encode("$term when:30d", "UTF-8")
        return load(
            "https://news.google.com/rss/search?q=$q&hl=en-US&gl=US&ceid=US:en",
            site = "https://news.google.com", name = term, allowEmpty = true,
        )
    }

    private suspend fun repo(site: String, feeds: List<String>, name: String): Found {
        var last: Exception? = null
        for (feed in feeds) {
            val found = runCatching { load(feed, site = site, name = name, kind = "release", allowEmpty = true) }
                .onFailure { last = it as? Exception }.getOrNull() ?: continue
            if (found.entries.isNotEmpty() || feed == feeds.last()) return found
        }
        throw last ?: NotFound("No releases found for this repository.")
    }

    private suspend fun youtube(uri: Uri, url: String): Found {
        uri.getQueryParameter("list")?.takeIf { it.isNotBlank() && !uri.path.orEmpty().startsWith("/watch") }?.let {
            return load("https://www.youtube.com/feeds/videos.xml?playlist_id=$it", site = url, kind = "video")
        }
        val parts = uri.pathSegments.orEmpty()
        val channel = if (parts.size >= 2 && parts[0] == "channel" && parts[1].startsWith("UC")) parts[1] else {
            // Video links: YouTube's oEmbed names the uploader's channel page. Video pages themselves only serve browsers.
            val video = uri.host == "youtu.be" || parts.firstOrNull() in setOf("watch", "shorts", "live", "embed")
            val channelPage = if (!video) url else {
                val oembed = Http.get(context, "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(url, "UTF-8"))
                AUTHOR_URL.find(oembed)?.groupValues?.get(1)?.replace("\\/", "/") ?: throw NotFound("Couldn't find the channel of this video.")
            }
            // @handles, /c/ and /user/ names: the channel page links its own feed.
            val page = Http.fetch(context, channelPage, accept = "text/html", maxBytes = 1536 * 1024).body
            (YT_FEED_LINK.find(page) ?: YT_CHANNEL.find(page))?.groupValues?.get(1) ?: throw NotFound("Couldn't find the YouTube channel for this link.")
        }
        return load("https://www.youtube.com/feeds/videos.xml?channel_id=$channel", site = "https://www.youtube.com/channel/$channel", kind = "video")
    }

    /** A feed URL, or a page that announces its feed, or a site with a feed at a common path. */
    private suspend fun generic(url: String): Found {
        val page = try {
            Http.fetch(context, url, accept = ACCEPT_ANY)
        } catch (e: IOException) {
            // Some sites put their pages behind a bot check but leave the feed open.
            val origin = siteOf(url)
            for (path in COMMON_PATHS) runCatching { return load(origin + path, site = origin) }
            throw e
        }
        if (looksLikeFeed(page)) return fromPage(page, site = siteOf(page.url), name = null, kind = null)

        val alternates = ALTERNATE.findAll(page.body).map { it.value }
            .filter { tag -> FEED_TYPE.containsMatchIn(tag) }
            .mapNotNull { tag -> HREF.find(tag)?.groupValues?.get(1)?.replace("&amp;", "&") }
            .map { resolve(page.url, it) }
            .filter { it.startsWith("https://") }
            // WordPress also announces a comments feed; the posts feed comes first, but make sure.
            .sortedBy { if ("comments" in it) 1 else 0 }
            .distinct().toList()
        for (feed in alternates) {
            runCatching { return load(feed, site = siteOf(page.url)) }
        }

        val origin = siteOf(page.url)
        for (path in COMMON_PATHS) {
            runCatching { return load(origin + path, site = origin) }
        }
        if (ARTICLE.containsMatchIn(page.body)) throw NotFound("This looks like a single article. Try the site's home page instead.")
        throw NotFound("No feed found on this page. Emu Radar can only follow sites that offer RSS, Atom or JSON feeds.")
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun load(feed: String, site: String, name: String? = null, kind: String? = null, allowEmpty: Boolean = false): Found {
        val page = Http.fetch(context, feed, accept = ACCEPT_FEED)
        if (!looksLikeFeed(page)) throw NotFound("That address doesn't return a feed.")
        val found = fromPage(page, site, name, kind)
        if (found.entries.isEmpty() && !allowEmpty) throw NotFound("The feed is empty.")
        return found
    }

    private fun fromPage(page: Http.Page, site: String, name: String?, kind: String?): Found {
        val entries = runCatching { FeedParser.parse(page.body) }.getOrElse { throw NotFound("The feed couldn't be read: ${it.message}") }
        val url = page.url
        val k = kind ?: when {
            "youtube.com/feeds/" in url -> "video"
            "/releases." in url || "/tags." in url || "tags?format=atom" in url -> "release"
            else -> "article"
        }
        val title = name ?: FeedParser.title(page.body)?.let { cleanTitle(it) } ?: Uri.parse(site).host?.removePrefix("www.") ?: "My source"
        return Found(feedUrl = url, name = title.take(60), site = site, kind = k, entries = entries)
    }

    private fun cleanTitle(t: String) = t
        .removePrefix("Release notes from ").removePrefix("Releases for ").removePrefix("Tags from ")
        .substringBefore(" - YouTube").trim()

    private fun looksLikeFeed(page: Http.Page): Boolean {
        val head = page.body.trimStart('﻿', ' ', '\n', '\r', '\t').take(2000).lowercase()
        if (head.startsWith("{")) return "jsonfeed.org" in head || "\"items\"" in page.body
        return "<rss" in head || "<feed" in head || "<rdf:rdf" in head
    }

    private fun normalize(link: String): String {
        val l = if (link.startsWith("http://", ignoreCase = true)) "https://" + link.substring(7) else link
        return if (l.startsWith("https://", ignoreCase = true)) l else "https://$l"
    }

    private fun siteOf(url: String): String = Uri.parse(url).let { "https://${it.host}" }

    private fun resolve(base: String, href: String): String =
        runCatching { URI(base).resolve(href.trim()).toString() }.getOrDefault(href)
            .let { if (it.startsWith("http://")) "https://" + it.substring(7) else it }

    companion object {
        private val LINK = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
        private val ALTERNATE = Regex("""<link\b[^>]*\brel=["']?alternate["']?[^>]*>""", RegexOption.IGNORE_CASE)
        private val FEED_TYPE = Regex("""type=["']application/(rss|atom|feed)\+(xml|json)["']|type=["']application/json["']""", RegexOption.IGNORE_CASE)
        private val HREF = Regex("""\bhref=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        /** The page's own RSS link names the channel (on video pages: the uploader); present on desktop and mobile pages. */
        private val YT_FEED_LINK = Regex("""feeds/videos\.xml\?channel_id=(UC[\w-]{22})""")
        private val AUTHOR_URL = Regex(""""author_url"\s*:\s*"(https:[^"]+)"""")
        private val YT_CHANNEL = Regex(""""(?:channelId|externalId)":"(UC[\w-]{22})"""")
        private val ARTICLE = Regex("""<meta[^>]+property=["']og:type["'][^>]+content=["']article["']""", RegexOption.IGNORE_CASE)
        private val COMMON_PATHS = listOf("/feed", "/rss", "/feed.xml", "/rss.xml", "/atom.xml", "/index.xml", "/feed.json")
        private const val ACCEPT_FEED = "application/rss+xml, application/atom+xml, application/feed+json, application/xml;q=0.9, */*;q=0.8"
        private const val ACCEPT_ANY = "text/html, application/rss+xml, application/atom+xml, application/xml;q=0.9, */*;q=0.8"
    }
}
