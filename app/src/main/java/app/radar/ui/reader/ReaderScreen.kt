package app.radar.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.radar.data.Item
import app.radar.ui.components.ago
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private sealed interface Page {
    data object Loading : Page
    data class Article(val html: String) : Page
    data object Failed : Page
}

/**
 * Distraction-free reader: the page is loaded off-screen, extract.js pulls out the article as plain HTML,
 * and the result is shown with JavaScript off and a strict content policy. Falls back to the browser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    item: Item,
    saved: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onToggleSave: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (String) -> Unit,
    /** Shown as a pane next to the feed: a close button instead of back. */
    embedded: Boolean = false,
) {
    val ctx = LocalContext.current
    var page by remember(item.id) { mutableStateOf<Page>(Page.Loading) }
    val scheme = MaterialTheme.colorScheme
    val colors = ReaderColors(
        bg = scheme.background.hex(), fg = scheme.onSurface.hex(), fg2 = scheme.onSurface.copy(alpha = 0.8f).hex(),
        muted = scheme.onSurfaceVariant.hex(), card = scheme.surfaceContainerHigh.hex(), line = scheme.outlineVariant.hex(),
        accent = accent.hex(),
    )

    if (page == Page.Loading) Extractor(item.url) { result ->
        page = if (result == null) Page.Failed else Page.Article(render(ctx, item, result, colors))
    }

    val insets = if (embedded) WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
    else WindowInsets.safeDrawing
    Scaffold(
        containerColor = scheme.background,
        contentWindowInsets = insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(item.sourceName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(ago(item.published), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        if (embedded) Icon(Icons.Rounded.Close, "Close") else Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleSave) {
                        Icon(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (saved) "Remove from saved" else "Save",
                            tint = if (saved) scheme.primary else scheme.onSurface)
                    }
                    IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, "Share") }
                    IconButton(onClick = { onOpenExternal(item.url) }) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open in browser") }
                },
                windowInsets = insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background, scrolledContainerColor = scheme.surfaceContainer),
            )
        },
    ) { pad ->
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
            modifier = Modifier.padding(pad).fillMaxSize(),
            label = "reader",
        ) { p ->
            when (p) {
                Page.Loading -> Column(Modifier.fillMaxSize()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = accent, trackColor = Color.Transparent)
                    Column(Modifier.padding(24.dp)) {
                        Text(item.title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        Text("Loading article…", color = scheme.onSurfaceVariant)
                    }
                }
                is Page.Article -> ArticleView(p.html, onOpenExternal)
                Page.Failed -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(item.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "This page can't be shown in reader view.",
                        color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = { onOpenExternal(item.url) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Open in browser")
                    }
                }
            }
        }
    }
}

private data class ReaderColors(val bg: String, val fg: String, val fg2: String, val muted: String, val card: String, val line: String, val accent: String)

private fun Color.hex() = String.format("#%06X", toArgb() and 0xFFFFFF)

private data class Extracted(val title: String, val site: String, val hero: String, val html: String)

/** Loads the page invisibly with JavaScript on, runs extract.js and reports the article (or null). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Extractor(url: String, onResult: (Extracted?) -> Unit) {
    val ctx = LocalContext.current
    val script = remember { ctx.assets.open("reader/extract.js").bufferedReader().readText() }
    var done by remember(url) { mutableStateOf(false) }
    fun finish(r: Extracted?) { if (!done) { done = true; onResult(r) } }

    val web = remember(url) {
        WebView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(1080, 1920)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.blockNetworkImage = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mediaPlaybackRequiresUserGesture = true
            webViewClient = object : WebViewClient() {
                private var tries = 0
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { tries = 0 }
                override fun onPageFinished(view: WebView, u: String?) { attempt(view) }
                fun attempt(view: WebView) {
                    view.evaluateJavascript(script) { raw ->
                        val r = parse(raw)
                        if (r != null) finish(r)
                        else if (++tries < 3) view.postDelayed({ if (!done) attempt(view) }, 1200)
                    }
                }
            }
            loadUrl(url)
        }
    }
    LaunchedEffect(url) {
        delay(16_000)
        finish(null)
    }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.destroy() } }
    // Kept in the tree (invisible, behind the loader) so the page lays out like a real visit.
    AndroidView({ web }, Modifier.size(1.dp))
}

private val json = Json { ignoreUnknownKeys = true }

private fun parse(raw: String?): Extracted? {
    if (raw == null || raw == "null") return null
    return runCatching {
        val inner = json.parseToJsonElement(raw).jsonPrimitive.content
        val o = json.parseToJsonElement(inner).jsonObject
        if ((o["chars"]?.jsonPrimitive?.int ?: 0) < 500) return null
        val html = o["html"]?.jsonPrimitive?.contentOrNull ?: return null
        Extracted(
            title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            site = o["site"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            hero = o["hero"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            html = html,
        )
    }.getOrNull()
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun render(ctx: Context, item: Item, r: Extracted, c: ReaderColors): String {
    val css = ctx.assets.open("reader/reader.css").bufferedReader().readText()
    val title = r.title.ifBlank { item.title }
    val hero = r.hero.takeIf { it.isNotEmpty() && !r.html.contains(it) }?.let { "<img class=\"hero\" src=\"${esc(it)}\">" } ?: ""
    return """<!DOCTYPE html><html><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https: data:; style-src 'unsafe-inline'">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>:root{--bg:${c.bg};--fg:${c.fg};--fg2:${c.fg2};--muted:${c.muted};--card:${c.card};--line:${c.line};--accent:${c.accent}}$css</style>
</head><body><main>$hero<div class="meta"><i></i>${esc(r.site.ifBlank { item.sourceName })}</div><h1>${esc(title)}</h1>${r.html}
<a class="orig" href="${esc(item.url)}">Read on ${esc(r.site.ifBlank { item.sourceName })} ↗</a></main></body></html>"""
}

/** Shows the cleaned article with JavaScript off; every link leaves the app. */
@Composable
private fun ArticleView(html: String, onLink: (String) -> Unit) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        onLink(request.url.toString()); return true
                    }
                }
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}
