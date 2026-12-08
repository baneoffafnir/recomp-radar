package app.radar.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.radar.MainActivity
import app.radar.R
import app.radar.RadarApp
import app.radar.data.Prefs
import java.util.concurrent.TimeUnit

/** Refreshes the feed in the background and notifies about new items in the followed categories. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as RadarApp
        val prefs = app.settings.prefs.value
        if (!prefs.notifications) return Result.success()
        val result = runCatching { app.repository.refresh() }.getOrElse { return Result.retry() }
        // Own sources notify only when switched on for that source; catalog sources follow their topic.
        val own = app.repository.own.value.associateBy { it.id }
        val fresh = result.fresh.filter { item ->
            own[item.sourceId]?.notify ?: (item.category in prefs.notifyCategories)
        }
        if (fresh.isNotEmpty()) notify(fresh.map { it.title })
        return Result.success()
    }

    private fun notify(titles: List<String>) {
        val ctx = applicationContext
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (titles.size == 1) "New on Emu Radar" else "${titles.size} new on Emu Radar"
        val style = NotificationCompat.InboxStyle().also { s -> titles.take(6).forEach { s.addLine(it) } }
        if (titles.size > 6) style.setSummaryText("+${titles.size - 6} more")
        val n = NotificationCompat.Builder(ctx, RadarApp.CHANNEL_NEWS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF2EE6A6.toInt())
            .setContentTitle(title)
            .setContentText(titles.first())
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(1, n)
    }

    companion object {
        private const val NAME = "feed-check"

        fun schedule(context: Context, prefs: Prefs) {
            val wm = WorkManager.getInstance(context)
            if (!prefs.notifications) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<CheckWorker>(prefs.checkHours.toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(30, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
