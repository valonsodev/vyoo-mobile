package dev.valonso.vyoo.data.downloads

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.valonso.vyoo.VyooApp
import dev.valonso.vyoo.data.api.KyooHttp
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.api.VideoApi
import dev.valonso.vyoo.data.db.DownloadDao
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.PendingProgressDao
import dev.valonso.vyoo.data.db.PendingProgressEntity
import dev.valonso.vyoo.data.db.ServerDao
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.HistoryItem
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import timber.log.Timber

/** Reports what was watched to the server, keeping it on the device until the server takes it. */
@SingleIn(AppScope::class)
@Inject
class ProgressRepository(
    private val context: Context,
    private val http: KyooHttp,
    private val sessions: SessionHolder,
    private val settings: SettingsStore,
    private val downloads: DownloadDao,
    private val servers: ServerDao,
    private val pending: PendingProgressDao,
) {
    private val _accepted = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * Emits when the server took a report, other than those sent every few seconds of playback. The
     * last one arrives after the player closed, so a page showing progress must wait for this to be
     * up to date.
     */
    val accepted: SharedFlow<Unit> = _accepted.asSharedFlow()

    /**
     * Reports [item], and returns whether the server has it now. [download] is what was playing, if it
     * was a download: it remembers the position itself, and may belong to a server that isn't active.
     * [isOngoing] marks a report that others of the same playback will follow.
     */
    suspend fun report(item: HistoryItem, download: DownloadEntity? = null, isOngoing: Boolean = false): Boolean {
        if (download != null) downloads.updatePlaybackProgress(download.id, item.time, item.percent)

        val session = sessions.current
        val serverId = download?.serverId ?: session.serverId
        val isActiveServer = serverId == session.serverId
        if (isActiveServer && !session.isSignedIn) return false

        if (isActiveServer && !settings.current().offlineMode) {
            runSuspendCatching { VideoApi(http.boundTo(session)).reportHistory(listOf(item)) }
                .onSuccess {
                    if (!isOngoing) _accepted.tryEmit(Unit)
                    return true
                }
                .onFailure { Timber.w(it, "Could not report progress of entry %s", item.entry) }
        }
        pending.upsert(
            PendingProgressEntity(
                serverId = serverId,
                entryId = item.entry,
                videoId = item.videoId,
                percent = item.percent,
                timeSec = item.time,
            ),
        )
        scheduleSync()
        return false
    }

    /** Marks [entry] as watched, or as not started, without having played it. Returns the same as [report]. */
    suspend fun mark(entry: Entry, watched: Boolean): Boolean = report(
        HistoryItem(
            entry = entry.id,
            videoId = if (watched) null else entry.videos.firstOrNull()?.id,
            percent = if (watched) 100 else 0,
            time = 0L,
            external = true,
        ),
    )

    /** Picks up what the last run of the app left pending, if anything. */
    suspend fun resumeSync() {
        if (pending.hasAny()) scheduleSync()
    }

    /** Syncs what is pending as soon as there is a connection. */
    private fun scheduleSync() {
        val request = OneTimeWorkRequestBuilder<ProgressSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("vyoo_progress_sync", ExistingWorkPolicy.REPLACE, request)
    }

    /** Sends everything pending to its server, and returns whether all of it was taken. */
    suspend fun syncPending(): Boolean =
        pending.getAll().groupBy { it.serverId }.map { (serverId, items) ->
            val session = servers.getById(serverId)?.toSession()
            runSuspendCatching {
                // Without an account there, nobody will ever take these.
                if (session?.isSignedIn == true) {
                    VideoApi(http.boundTo(session)).reportHistory(items.map(PendingProgressEntity::toHistoryItem))
                }
                pending.deleteByIds(items.map { it.id })
            }.onFailure { Timber.w(it, "Could not sync progress for server %d", serverId) }.isSuccess
        }.all { it }
}

class ProgressSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val synced = (applicationContext as VyooApp).graph.progressRepository.syncPending()
        return if (synced) Result.success() else Result.retry()
    }
}
