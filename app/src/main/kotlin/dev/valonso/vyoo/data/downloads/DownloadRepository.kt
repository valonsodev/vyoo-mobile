package dev.valonso.vyoo.data.downloads

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import dev.valonso.vyoo.data.api.Artwork
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.api.VideoApi
import dev.valonso.vyoo.data.db.DownloadDao
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.db.DownloadSubtitleEntity
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.EmbeddedVideo
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.followedBy
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/** What a downloaded video plays with besides its file. */
class OfflineExtras(
    val chapters: List<ChapterInfo>,
    val subtitles: List<DownloadSubtitleEntity>,
    /** Font files by name. */
    val fonts: List<Pair<String, ByteArray>>,
)

/** The videos kept on this device: queueing, finding and removing them. */
@SingleIn(AppScope::class)
@Inject
class DownloadRepository(
    private val context: Context,
    private val downloads: DownloadDao,
    private val files: DownloadFiles,
    private val videos: VideoApi,
    private val sessions: SessionHolder,
    private val settings: SettingsStore,
) {
    // Looked up lazily: WorkManager may not be initialized while the graph is built.
    private val workManager: WorkManager get() = WorkManager.getInstance(context)
    private val enqueueLock = Mutex()

    val all: Flow<List<DownloadEntity>> = downloads.observeAll()
    val completed: Flow<List<DownloadEntity>> = downloads.observeCompleted()

    fun observeByVideoSlugs(serverId: Long, videoSlugs: Set<String>): Flow<List<DownloadEntity>> =
        downloads.observeByVideoSlugs(serverId, videoSlugs).distinctUntilChanged()

    suspend fun searchCompleted(query: String): List<DownloadEntity> = downloads.searchCompleted(query)

    // --- playing ---

    /** The download [downloadId], if it finished and its file is still there. */
    suspend fun findPlayable(downloadId: Long): DownloadEntity? = downloads.getById(downloadId)?.takeIfPlayable()

    /** The finished download of a video of the active server, if there is one. */
    suspend fun findPlayable(videoSlug: String): DownloadEntity? =
        downloads.getByVideoSlug(sessions.current.serverId, videoSlug)?.takeIfPlayable()

    private suspend fun DownloadEntity.takeIfPlayable(): DownloadEntity? =
        takeIf { isCompleted && withContext(Dispatchers.IO) { File(filePath).isFile } }

    suspend fun nextEpisode(current: DownloadEntity): DownloadEntity? =
        downloads.getNextCompleted(current.serverId, current.showSlug, current.id)

    /** The episodes there are to play of the show [current] is of, itself included. */
    suspend fun episodesWith(current: DownloadEntity): List<DownloadEntity> =
        downloads.getCompletedOf(current.serverId, current.showSlug)

    suspend fun offlineExtras(downloadId: Long): OfflineExtras = coroutineScope {
        val chapters = async { downloads.getChapters(downloadId).map { it.toChapterInfo() } }
        val subtitles = async { downloads.getSubtitles(downloadId) }
        val fonts = async(Dispatchers.IO) {
            downloads.getFonts(downloadId).mapNotNull { font ->
                runSuspendCatching { font.name to File(font.filePath).readBytes() }
                    .onFailure { Timber.w(it, "Failed to read offline font %s", font.filePath) }
                    .getOrNull()
            }
        }
        OfflineExtras(chapters.await(), subtitles.await(), fonts.await())
    }

    // --- downloading ---

    /** Queues [video], one of the files of [movie]. A null [quality] means the one in the settings. */
    suspend fun enqueueMovie(movie: Show, video: EmbeddedVideo, quality: DownloadQuality? = null) {
        // Progress is reported on the movie's entry, whose id only the video knows.
        val entry = runSuspendCatching { videos.video(video.slug) }.getOrNull()?.entries?.firstOrNull()
        enqueue(quality) { artwork ->
            Request(
                DownloadEntity(
                    serverId = sessions.current.serverId,
                    videoSlug = video.slug,
                    videoId = video.id,
                    entryId = entry?.id ?: movie.id,
                    showSlug = movie.slug,
                    showName = movie.name,
                    title = movie.name,
                    subtitle = movie.yearLabel(),
                    durationSec = (movie.runtime ?: 0.0) * 60.0,
                ),
                posterUrl = artwork.poster(movie),
                thumbnailUrl = artwork.backdrop(movie),
            )
        }
    }

    /** Queues an episode and returns whether it has a video to download. */
    suspend fun enqueueEntry(show: Show, entry: Entry, quality: DownloadQuality? = null): Boolean {
        val video = entry.videos.firstOrNull() ?: return false
        enqueue(quality) { artwork ->
            Request(
                DownloadEntity(
                    serverId = sessions.current.serverId,
                    videoSlug = video.slug,
                    videoId = video.id,
                    entryId = entry.id,
                    showSlug = show.slug,
                    showName = show.name,
                    title = entry.displayTitle().resolve(context.resources),
                    subtitle = show.name.asText().followedBy(entry.displayCode(), "  ").resolve(context.resources),
                    seasonNumber = entry.seasonNumber,
                    episodeNumber = entry.episodeNumber,
                    durationSec = (entry.runtime ?: 0.0) * 60.0,
                ),
                posterUrl = artwork.poster(show),
                thumbnailUrl = artwork.thumbnail(entry),
            )
        }
        return true
    }

    /** Queues the episodes not downloaded or queued yet and returns how many. */
    suspend fun enqueueSeason(show: Show, entries: List<Entry>, quality: DownloadQuality? = null): Int {
        val playable = entries.filter { it.playableVideoSlug() != null }.distinctBy { it.playableVideoSlug() }
        val queued = downloads.getByVideoSlugs(sessions.current.serverId, playable.mapNotNull { it.playableVideoSlug() })
            .filter { it.status != DownloadState.FAILED }
            .mapTo(HashSet()) { it.videoSlug }
        val missing = playable.filterNot { it.playableVideoSlug() in queued }
        missing.forEach { enqueueEntry(show, it, quality) }
        return missing.size
    }

    suspend fun retry(downloadId: Long) = enqueueLock.withLock {
        val download = downloads.getById(downloadId) ?: return@withLock
        downloads.requeue(downloadId, download.quality)
        schedule(downloadId, posterUrl = null, thumbnailUrl = null)
    }

    private class Request(val download: DownloadEntity, val posterUrl: String?, val thumbnailUrl: String?)

    private suspend fun enqueue(quality: DownloadQuality?, build: (Artwork) -> Request) = enqueueLock.withLock {
        val settings = settings.current()
        val request = build(Artwork(sessions.current.baseUrl, settings.preferOriginalArtwork))
        val resolvedQuality = (quality ?: settings.downloadQuality).takeIf { it != DownloadQuality.ASK } ?: DownloadQuality.ORIGINAL
        val existing = downloads.getByVideoSlug(request.download.serverId, request.download.videoSlug)
        val id = when (existing?.status) {
            null -> downloads.insert(request.download.copy(quality = resolvedQuality))
            DownloadState.FAILED -> {
                if (existing.quality != resolvedQuality) files.delete(existing.id)
                downloads.requeue(existing.id, resolvedQuality)
                existing.id
            }
            else -> return@withLock
        }
        schedule(id, request.posterUrl, request.thumbnailUrl)
    }

    private suspend fun schedule(downloadId: Long, posterUrl: String?, thumbnailUrl: String?) {
        workManager.enqueueUniqueWork(
            DownloadWorker.uniqueName(downloadId),
            ExistingWorkPolicy.REPLACE,
            DownloadWorker.request(downloadId, posterUrl, thumbnailUrl, settings.current().wifiOnlyDownloads),
        )
    }

    // --- removing ---

    suspend fun delete(downloadId: Long) = remove(downloadId, downloads.deleteById(downloadId))

    /** Removes a queued or running download. Does nothing if it finished in the meantime. */
    suspend fun cancel(downloadId: Long) = remove(downloadId, downloads.deleteActiveById(downloadId))

    // The row goes first: the worker, on being cancelled, looks for it to know the user removed the download.
    private suspend fun remove(downloadId: Long, deletedRows: Int) {
        if (deletedRows == 0) return
        workManager.cancelUniqueWork(DownloadWorker.uniqueName(downloadId))
        files.delete(downloadId)
    }

    suspend fun deleteAll() {
        downloads.deleteAll()
        workManager.cancelAllWorkByTag(DownloadWorker.TAG)
        files.deleteAll()
    }

    suspend fun storageSpace(): StorageSpace? = files.space()

    suspend fun storageBytes(): Long = files.totalBytes()
}
