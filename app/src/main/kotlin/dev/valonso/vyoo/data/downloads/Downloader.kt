package dev.valonso.vyoo.data.downloads

import android.content.Context
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.HttpMethod
import dev.valonso.vyoo.data.api.KyooHttp
import dev.valonso.vyoo.data.api.VideoApi
import dev.valonso.vyoo.data.db.DownloadChapterEntity
import dev.valonso.vyoo.data.db.DownloadDao
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadFontEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.db.DownloadSubtitleEntity
import dev.valonso.vyoo.data.db.ServerDao
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.SubtitleTrackInfo
import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.model.isAssOrSsa
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.util.UserException
import dev.valonso.vyoo.util.mapConcurrently
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.zacsweers.metro.Inject
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber

/** What a running download is doing, for its notification. */
sealed interface DownloadStage {
    data object Preparing : DownloadStage
    data class Converting(val quality: DownloadQuality, val percent: Int) : DownloadStage
    data class Transferring(val downloadedBytes: Long, val totalBytes: Long) : DownloadStage
}

/**
 * Downloads one queued video with everything it needs to play offline: artwork, chapters, external
 * subtitles and their fonts. Its state goes to the database as it changes.
 */
@Inject
class Downloader(
    private val context: Context,
    private val downloads: DownloadDao,
    private val servers: ServerDao,
    private val http: KyooHttp,
    private val files: DownloadFiles,
) {
    suspend fun run(
        download: DownloadEntity,
        posterUrl: String?,
        thumbnailUrl: String?,
        onStage: suspend (DownloadStage) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val server = servers.getById(download.serverId) ?: throw UserException(textOf(R.string.server_no_longer_exists))
        val http = http.boundTo(server.toSession())
        val videos = VideoApi(http)
        val directory = files.directory(download.id).apply { mkdirs() }

        onStage(DownloadStage.Preparing)
        downloads.setStatus(download.id, DownloadState.PREPARING)
        downloads.setArtwork(
            download.id,
            posterPath = download.posterPath.ifFile() ?: posterUrl?.let { videos.save(it, File(directory, "poster.img")) },
            thumbnailPath = download.thumbnailPath.ifFile() ?: thumbnailUrl?.let { videos.save(it, File(directory, "thumb.img")) },
        )

        // A conversion can't do without this: going on would settle for the original file, and keep to it.
        val info = runSuspendCatching { videos.info(download.videoSlug) }
            .onFailure { if (download.quality != DownloadQuality.ORIGINAL) throw it }
            .getOrNull()
        val conversion = prepareConversion(download, info)
        val video = File(directory, "video.${if (conversion != null) "mkv" else info.originalExtension()}")
        try {
            val url = if (conversion != null) {
                http.url(conversion.path, "id" to conversion.jobId)
            } else {
                http.url(videos.directPlayUrl(download.videoSlug))
            }
            val totalBytes = ResumableDownload(http, video).run(
                url = url,
                onConverting = { status ->
                    val percent = status.progress.toInt().coerceIn(0, 100)
                    downloads.updatePreparePercent(download.id, percent)
                    if (conversion != null) onStage(DownloadStage.Converting(conversion.quality, percent))
                },
                onProgress = { downloaded, total ->
                    downloads.updateDownloaded(download.id, downloaded, total)
                    onStage(DownloadStage.Transferring(downloaded, total))
                },
            )

            val subtitles = videos.saveSubtitles(download.id, info?.subtitles.orEmpty(), directory)
            val fonts = if (subtitles.any { isAssOrSsa(it.extension) }) {
                videos.saveFonts(download.id, info?.fonts.orEmpty(), directory)
            } else {
                emptyList()
            }
            downloads.complete(
                id = download.id,
                filePath = video.absolutePath,
                totalBytes = totalBytes,
                durationSec = info?.duration ?: download.durationSec,
                subtitles = subtitles,
                fonts = fonts,
                chapters = info?.chapters.orEmpty().map { it.toEntity(download.id) },
            )
            // The server keeps a converted file until told it's no longer needed.
            conversion?.let { http.discard(it) }
        } catch (e: CancellationException) {
            // When the user removed the download, also stop the server converting it.
            if (conversion != null) {
                withContext(NonCancellable) {
                    if (downloads.getById(download.id) == null) http.discard(conversion)
                }
            }
            throw e
        }
    }

    /** A job of the server's converter. */
    private class Conversion(val quality: DownloadQuality, val path: String, val jobId: String)

    /** The conversion [download] needs, or null to take the original file. Its id is saved, so a restart resumes the same job. */
    private suspend fun prepareConversion(download: DownloadEntity, info: VideoInfo?): Conversion? {
        val quality = effectiveQuality(download.quality, info)
        val sourcePath = info?.path?.takeIf { quality != DownloadQuality.ORIGINAL }
        val jobId = sourcePath?.let { download.serverDownloadId ?: UUID.randomUUID().toString() }
        downloads.setConversion(download.id, quality, jobId)
        return if (sourcePath != null && jobId != null) {
            Conversion(quality, transcodeDownloadPath(sourcePath, quality), jobId)
        } else {
            null
        }
    }

    private suspend fun KyooHttp.discard(conversion: Conversion) {
        runSuspendCatching { send<Unit>(HttpMethod.DELETE, conversion.path, null, "id" to conversion.jobId) }
            .onFailure { Timber.w(it, "Could not discard the converted file") }
    }

    private suspend fun VideoApi.saveSubtitles(
        downloadId: Long,
        tracks: List<SubtitleTrackInfo>,
        directory: File,
    ): List<DownloadSubtitleEntity> =
        tracks.filter { it.isExternal && !it.link.isNullOrBlank() }.withIndex()
            .mapConcurrently(PARALLEL_SMALL_FILES) { (index, track) ->
                val extension = track.extension?.takeIf { it.isNotBlank() } ?: "ass"
                save(track.link.orEmpty(), File(directory, "sub_$index.$extension"))?.let { path ->
                    DownloadSubtitleEntity(
                        downloadId = downloadId,
                        label = track.displayLabel().resolve(context.resources),
                        language = track.language,
                        codec = track.codec,
                        extension = extension,
                        filePath = path,
                        isDefault = track.isDefault,
                        isForced = track.isForced,
                    )
                }
            }.filterNotNull()

    private suspend fun VideoApi.saveFonts(downloadId: Long, links: List<String>, directory: File): List<DownloadFontEntity> =
        links.withIndex().mapConcurrently(PARALLEL_SMALL_FILES) { (index, link) ->
            val name = link.substringAfterLast('/').ifBlank { "font_$index.ttf" }
            val safeName = name.replace(UNSAFE_FILE_CHARS, "_").take(64)
            save(link, File(directory, "font_${index}_$safeName"))?.let { path ->
                DownloadFontEntity(downloadId = downloadId, name = name, filePath = path)
            }
        }.filterNotNull()

    /** Saves a small file next to the video and returns its path, or null if it can't be had: the video plays without it. */
    private suspend fun VideoApi.save(url: String, file: File): String? =
        runSuspendCatching {
            file.writeBytes(bytes(url))
            file.absolutePath
        }.onFailure { Timber.w(it, "Failed to download %s", url) }.getOrNull()

    private fun String?.ifFile(): String? = this?.takeIf { File(it).isFile }

    private fun VideoInfo?.originalExtension(): String =
        this?.extension?.takeIf { it.isNotBlank() }
            ?: this?.container?.substringBefore(',')?.takeIf { it.isNotBlank() }
            ?: "mkv"

    private fun ChapterInfo.toEntity(downloadId: Long) = DownloadChapterEntity(
        downloadId = downloadId,
        name = name,
        kind = kind,
        startTimeSec = startTime,
        endTimeSec = endTime,
        firstAppearance = firstAppearance,
    )

    private companion object {
        const val PARALLEL_SMALL_FILES = 4
        val UNSAFE_FILE_CHARS = Regex("""[^A-Za-z0-9._-]""")
    }
}
