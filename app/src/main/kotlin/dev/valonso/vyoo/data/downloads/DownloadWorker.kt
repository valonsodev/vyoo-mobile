package dev.valonso.vyoo.data.downloads

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.valonso.vyoo.R
import dev.valonso.vyoo.VyooApp
import dev.valonso.vyoo.data.api.KyooApiException
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import java.io.IOException
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/** Runs one queued download in the foreground, retrying when the connection drops. */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val graph = (context.applicationContext as VyooApp).graph
    private val downloads = graph.downloadDao

    override suspend fun doWork(): Result {
        val download = downloads.getById(inputData.getLong(KEY_DOWNLOAD_ID, -1L)) ?: return Result.success()
        return try {
            graph.downloader.run(
                download = download,
                posterUrl = inputData.getString(KEY_POSTER_URL),
                thumbnailUrl = inputData.getString(KEY_THUMBNAIL_URL),
                onStage = { stage -> showProgress(download, stage) },
            )
            Result.success()
        } catch (e: CancellationException) {
            // Cancelled by the user, or constraints were lost and WorkManager will run us again.
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Download %d failed", download.id)
            val connectionLost = e is IOException && e !is KyooApiException
            if (connectionLost && runAttemptCount < MAX_RETRIES) {
                downloads.setStatus(download.id, DownloadState.QUEUED)
                Result.retry()
            } else {
                downloads.setStatus(
                    download.id,
                    DownloadState.FAILED,
                    e.userMessage(R.string.download_failed_error).resolve(applicationContext.resources),
                )
                Result.failure()
            }
        }
    }

    /** Best effort: the system may refuse a foreground service started from the background. */
    private suspend fun showProgress(download: DownloadEntity, stage: DownloadStage) {
        runSuspendCatching { setForeground(foregroundInfo(download, stage)) }
    }

    private fun foregroundInfo(download: DownloadEntity, stage: DownloadStage): ForegroundInfo {
        val resources = applicationContext.resources
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(download.title)
            .setSubText(download.subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        when (stage) {
            DownloadStage.Preparing -> builder.setContentText(resources.getString(R.string.preparing)).setProgress(100, 0, true)
            is DownloadStage.Converting -> builder
                .setContentText(resources.getString(R.string.server_converting_to, resources.getString(stage.quality.label), stage.percent))
                .setProgress(100, stage.percent, false)
            is DownloadStage.Transferring -> {
                val downloaded = formatBytes(stage.downloadedBytes)
                if (stage.totalBytes > 0L) {
                    val percent = (stage.downloadedBytes * 100 / stage.totalBytes).toInt().coerceIn(0, 100)
                    builder.setContentText(resources.getString(R.string.transferred, downloaded, formatBytes(stage.totalBytes))).setProgress(100, percent, false)
                } else {
                    builder.setContentText(downloaded).setProgress(100, 0, true)
                }
            }
        }
        val notificationId = NOTIFICATION_ID_BASE + (download.id % 10_000).toInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, builder.build())
        }
    }

    companion object {
        const val CHANNEL_ID = "vyoo_downloads"
        const val TAG = "vyoo_download"
        private const val KEY_DOWNLOAD_ID = "download_id"
        private const val KEY_POSTER_URL = "poster_url"
        private const val KEY_THUMBNAIL_URL = "thumbnail_url"
        private const val NOTIFICATION_ID_BASE = 4100
        private const val MAX_RETRIES = 5

        fun uniqueName(downloadId: Long) = "vyoo_download_$downloadId"

        fun request(downloadId: Long, posterUrl: String?, thumbnailUrl: String?, wifiOnly: Boolean): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .addTag(TAG)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .setRequiresStorageNotLow(true)
                        .build(),
                )
                .setInputData(
                    workDataOf(
                        KEY_DOWNLOAD_ID to downloadId,
                        KEY_POSTER_URL to posterUrl,
                        KEY_THUMBNAIL_URL to thumbnailUrl,
                    ),
                )
                .build()
    }
}
