package app.radar

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.radar.data.FeedRepository
import app.radar.data.Http
import app.radar.data.Settings
import app.radar.work.CheckWorker
import coil3.ImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade

class RadarApp : Application(), SingletonImageLoader.Factory {
    /** Lives as long as the process; for work that must not die with a screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settings: Settings
        private set
    lateinit var repository: FeedRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        repository = FeedRepository(this, settings)
        repository.load(scope)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_NEWS, "New items", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "New releases and articles from the categories you follow"
            }
        )
        // WorkManager setup costs a few milliseconds: keep it off the startup path.
        scope.launch { CheckWorker.schedule(this@RadarApp, settings.prefs.value) }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Http.client(this@RadarApp) })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(96L * 1024 * 1024).build() }
            .crossfade(180)
            .build()

    companion object {
        const val CHANNEL_NEWS = "news"
    }
}
