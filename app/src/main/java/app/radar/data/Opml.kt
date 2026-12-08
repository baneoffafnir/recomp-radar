package app.radar.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** OPML import and export for own sources. Feeds are grouped in one folder per topic. */
object Opml {

    /** [titles] names the topic folders (by category id), so other feed readers show readable folder names. */
    fun write(sources: List<Source>, titles: Map<String, String> = emptyMap()): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<opml version="2.0">""").append('\n')
        append("  <head>\n    <title>Emu Radar sources</title>\n")
        append("    <dateCreated>").append(DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now())).append("</dateCreated>\n")
        append("  </head>\n  <body>\n")
        for ((topic, list) in sources.groupBy { it.category }) {
            append("""    <outline text="""").append(esc(titles[topic] ?: topic)).append("\">\n")
            for (s in list) {
                append("""      <outline type="rss" text="""").append(esc(s.name))
                append("""" title="""").append(esc(s.name))
                append("""" xmlUrl="""").append(esc(s.url))
                if (s.site.isNotEmpty()) append("""" htmlUrl="""").append(esc(s.site))
                append("""" category="""").append(esc(s.category))
                append("""" kind="""").append(esc(s.kind))
                s.include?.let { append("""" include="""").append(esc(it)) }
                s.exclude?.let { append("""" exclude="""").append(esc(it)) }
                if (s.notify) append("""" notify="true""")
                append("\"/>\n")
            }
            append("    </outline>\n")
        }
        append("  </body>\n</opml>\n")
    }

    /**
     * Reads every outline with an xmlUrl. The topic is the outline's `category`, or else the folder it sits in;
     * the caller maps unknown topics to "My sources".
     */
    fun read(text: String): List<Source> {
        val p = Xml.newPullParser()
        p.setInput(StringReader(text.trimStart('﻿', ' ', '\n', '\r', '\t')))
        val folders = ArrayDeque<String?>()
        val out = ArrayList<Source>()
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && p.name.equals("outline", ignoreCase = true)) {
                val url = p.getAttributeValue(null, "xmlUrl")?.trim()
                    ?.let { if (it.startsWith("http://")) "https://" + it.substring(7) else it }
                if (url.isNullOrEmpty()) {
                    folders.addLast(p.getAttributeValue(null, "text") ?: p.getAttributeValue(null, "title"))
                } else {
                    folders.addLast(null)
                    val name = p.getAttributeValue(null, "title") ?: p.getAttributeValue(null, "text") ?: url
                    val category = p.getAttributeValue(null, "category")?.substringAfterLast('/')?.trim()?.ifEmpty { null }
                        ?: folders.lastOrNull { it != null }.orEmpty()
                    val kind = p.getAttributeValue(null, "kind") ?: when {
                        "youtube.com/feeds/" in url -> "video"
                        "/releases." in url || "/tags." in url -> "release"
                        else -> "article"
                    }
                    out += Source(
                        id = OWN_PREFIX + FeedRepository.idOf(url),
                        category = category,
                        name = RssParser.clean(name).take(60),
                        url = url,
                        site = p.getAttributeValue(null, "htmlUrl").orEmpty(),
                        kind = kind,
                        include = p.getAttributeValue(null, "include")?.takeIf { validRegex(it) },
                        exclude = p.getAttributeValue(null, "exclude")?.takeIf { validRegex(it) },
                        noShorts = kind == "video",
                        limit = 15,
                        maxAgeDays = 365,
                        notify = p.getAttributeValue(null, "notify") == "true",
                    )
                }
            } else if (event == XmlPullParser.END_TAG && p.name.equals("outline", ignoreCase = true)) {
                folders.removeLastOrNull()
            }
            event = p.next()
        }
        return out
    }

    fun validRegex(s: String) = s.isNotBlank() && runCatching { Regex(s) }.isSuccess

    private fun esc(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
}
