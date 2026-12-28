package dev.valonso.vyoo

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dev.valonso.vyoo.data.downloads.DownloadWorker
import dev.valonso.vyoo.di.AppGraph
import dev.zacsweers.metro.createGraphFactory
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import timber.log.Timber

class VyooApp : Application(), SingletonImageLoader.Factory {
    val graph: AppGraph by lazy { createGraphFactory<AppGraph.Factory>().create(this) }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        createDownloadNotificationChannel()
        // Off the main thread: opening the database and WorkManager would hold up the first frame.
        graph.applicationScope.launch { graph.progressRepository.resumeSync() }
    }

    /** Images come from the user's server, so they load through its authenticated client. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { imageClient() })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("vyoo_image_cache").toOkioPath())
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()

    /** OkHttp runs 5 requests per host at once, which is few for a grid of posters all on one. */
    private fun imageClient(): OkHttpClient =
        graph.okHttpClient.newBuilder().dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 }).build()

    private fun createDownloadNotificationChannel() {
        val channel = NotificationChannel(
            DownloadWorker.CHANNEL_ID,
            getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.download_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
