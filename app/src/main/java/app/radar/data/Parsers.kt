package app.radar.data

import android.text.Html
import android.util.Xml
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One raw entry of a feed, before a source's filters are applied. */
data class Entry(
    val title: String,
    val url: String,
    val published: Long,
    val image: String?,
    val summary: String?,
    val stars: Int? = null,
)

object RssParser {
    private val IMG = Regex("""<img[^>]+src=["'](https://[^"']+)["']""", RegexOption.IGNORE_CASE)

    fun parse(xml: String): List<Entry> {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(StringReader(xml.trimStart('﻿', ' ', '\n', '\r', '\t')))
        val out = ArrayList<Entry>()
        var inEntry = false
        var title = ""; var link = ""; var date = ""; var image: String? = null; var body = ""; var media = ""
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = p.name.lowercase(Locale.ROOT)
                    if (name == "item" || name == "entry") {
                        inEntry = true
                        title = ""; link = ""; date = ""; image = null; body = ""; media = ""
                    } else if (inEntry) when (name) {
                        "title" -> title = text(p)
                        "link" -> {
                            val href = p.getAttributeValue(null, "href")
                            val rel = p.getAttributeValue(null, "rel")
                            if (href != null) { if (rel == null || rel == "alternate") if (link.isEmpty() || rel == "alternate") link = href }
                            else link = text(p).ifEmpty { link }
                        }
                        "pubdate", "published", "dc:date" -> date = text(p)
                        "updated" -> if (date.isEmpty()) date = text(p)
                        "media:thumbnail" -> image = image ?: p.getAttributeValue(null, "url")
                        "media:content" -> {
                            val medium = p.getAttributeValue(null, "medium") ?: p.getAttributeValue(null, "type") ?: "image"
                            if (medium.startsWith("image")) image = image ?: p.getAttributeValue(null, "url")
                        }
                        "enclosure" -> {
                            val type = p.getAttributeValue(null, "type") ?: ""
                            if (type.startsWith("image")) image = image ?: p.getAttributeValue(null, "url")
                        }
                        "content:encoded", "content" -> body = text(p).ifEmpty { body }
                        "description", "summary" -> if (body.isEmpty()) body = text(p)
                        "media:description" -> media = text(p)
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = p.name.lowercase(Locale.ROOT)
                    if ((name == "item" || name == "entry") && inEntry) {
                        inEntry = false
                        val raw = body.ifEmpty { media }
                        val img = image ?: IMG.find(raw)?.groupValues?.get(1)
                        if (title.isNotBlank() && link.startsWith("http")) {
                            out += Entry(
                                title = clean(title),
                                url = link.trim(),
                                published = parseDate(date),
                                image = img?.takeIf { it.startsWith("https://") }?.replace("&amp;", "&"),
                                summary = summarize(raw),
                            )
                        }
                    }
                }
            }
            event = p.next()
        }
        return out
    }

    private fun text(p: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> sb.append(p.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
        return sb.toString().trim()
    }

    fun clean(s: String): String {
        val t = if ('&' in s || '<' in s) Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString() else s
        return t.replace(Regex("\\s+"), " ").trim()
    }

    private fun summarize(html: String): String? {
        if (html.isBlank()) return null
        val noImg = html.take(6000).replace(Regex("<(img|figure|script|style)[^>]*>.*?(</\\1>)?", RegexOption.IGNORE_CASE), " ")
        val text = Html.fromHtml(noImg, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace('￼', ' ').replace(Regex("\\s+"), " ").trim()
            .replace(Regex("^(The post .* appeared first on .*)$"), "")
        return text.take(280).ifBlank { null }
    }

    private val RFC = listOf(
        DateTimeFormatter.RFC_1123_DATE_TIME,
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss zzz", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm zzz", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
    )

    fun parseDate(s: String): Long {
        val t = s.trim()
        if (t.isEmpty()) return 0
        runCatching { return OffsetDateTime.parse(t).toInstant().toEpochMilli() }
        runCatching { return Instant.parse(t).toEpochMilli() }
        for (f in RFC) runCatching { return ZonedDateTime.parse(t, f).toInstant().toEpochMilli() }
        return 0
    }
}

object GitHubSearchParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): List<Entry> {
        val root = json.parseToJsonElement(body).jsonObject
        val items = root["items"]?.jsonArray ?: return emptyList()
        return items.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val full = o["full_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val url = o["html_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            Entry(
                title = full,
                url = url,
                published = RssParser.parseDate(o["created_at"]?.jsonPrimitive?.contentOrNull ?: ""),
                image = "https://opengraph.githubassets.com/1/$full",
                summary = o["description"]?.jsonPrimitive?.contentOrNull?.take(280),
                stars = o["stargazers_count"]?.jsonPrimitive?.int,
            )
        }
    }
}
