package app.radar.ui

import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import app.radar.data.Item

/** Activity options that put the launched screen on [displayId] (the other screen of a dual-screen handheld). */
fun displayOptions(displayId: Int?): Bundle? =
    displayId?.let { ActivityOptions.makeBasic().setLaunchDisplayId(it).toBundle() }

/**
 * Starts [intent], on [displayId] if given. If the other screen refuses the launch, falls back to the current one.
 * Returns false if nothing could handle the intent.
 */
fun launch(ctx: Context, intent: Intent, displayId: Int? = null): Boolean {
    if (displayId != null) {
        try {
            ctx.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), displayOptions(displayId))
            return true
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        } catch (_: ActivityNotFoundException) {
            return false
        }
    }
    return try {
        ctx.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** In-app browser tab in the app's colors. */
fun openInBrowser(ctx: Context, url: String, toolbar: Int, displayId: Int? = null) {
    val tab = CustomTabsIntent.Builder()
        .setShowTitle(true)
        .setDefaultColorSchemeParams(CustomTabColorSchemeParams.Builder().setToolbarColor(toolbar).build())
        .build()
    val intent = tab.intent.setData(Uri.parse(url))
    if (!launch(ctx, intent, displayId)) launch(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}

/** Hands the link to whatever app owns it (YouTube, GitHub) or the default browser. */
fun openExternal(ctx: Context, url: String, toolbar: Int, displayId: Int? = null) {
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    if (!launch(ctx, view, displayId)) openInBrowser(ctx, url, toolbar)
}

fun share(ctx: Context, item: Item) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, item.title)
        putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
    }
    ctx.startActivity(Intent.createChooser(send, null))
}
