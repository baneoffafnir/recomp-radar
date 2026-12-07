package app.radar.data

import android.content.Context
import app.radar.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One shared HTTP client for feeds, images and the reader. */
object Http {
    const val USER_AGENT = "EmuRadar/${BuildConfig.VERSION_NAME} (Android; +https://github.com/baneoffafnir/recomp-radar)"

    @Volatile private var instance: OkHttpClient? = null

    fun client(context: Context): OkHttpClient = instance ?: synchronized(this) {
        instance ?: OkHttpClient.Builder()
            .cache(Cache(File(context.cacheDir, "http"), 32L * 1024 * 1024))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()
            .also { instance = it }
    }

    suspend fun get(context: Context, url: String, accept: String? = null, maxBytes: Long = 4L * 1024 * 1024): String =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).apply { if (accept != null) header("Accept", accept) }.build()
            client(context).newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                val source = res.body.source()
                source.request(maxBytes)
                val bytes = source.buffer.size.coerceAtMost(maxBytes)
                source.buffer.readString(bytes, Charsets.UTF_8)
            }
        }
}
