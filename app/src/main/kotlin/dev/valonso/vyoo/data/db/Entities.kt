package dev.valonso.vyoo.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ServerSession
import dev.valonso.vyoo.data.api.parseCustomHeaders
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.ChapterKind
import dev.valonso.vyoo.data.model.HistoryItem
import dev.valonso.vyoo.data.model.isWatched
import dev.valonso.vyoo.data.model.minutesLeft
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.formatTimeLeft
import dev.valonso.vyoo.util.textOf
import java.time.Instant

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val baseUrl: String,
    val token: String? = null,
    val userId: String? = null,
    val username: String? = null,
    val isGuest: Boolean = false,
    val customHeadersRaw: String = "",
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toSession() = ServerSession(
        serverId = id,
        baseUrl = baseUrl,
        token = token,
        customHeaders = parseCustomHeaders(customHeadersRaw),
    )
}

enum class DownloadState {
    QUEUED,
    PREPARING,
    DOWNLOADING,
    COMPLETED,
    FAILED;

    val isActive: Boolean get() = this == QUEUED || this == PREPARING || this == DOWNLOADING
}

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["serverId", "videoSlug"], unique = true),
        Index(value = ["showSlug"]),
    ],
)
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val serverId: Long,
    val videoSlug: String,
    val videoId: String,
    val entryId: String,
    val showSlug: String,
    val showName: String,
    val title: String,
    val subtitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val filePath: String = "",
    val posterPath: String? = null,
    val thumbnailPath: String? = null,
    val durationSec: Double = 0.0,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val status: DownloadState = DownloadState.QUEUED,
    val errorMessage: String? = null,
    val lastPositionSec: Long = 0L,
    val lastPercent: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /** `original`, or a quality the server converts the file to first (`720p`...). */
    @ColumnInfo(defaultValue = "original")
    val quality: DownloadQuality = DownloadQuality.ORIGINAL,
    /** The id this download uses with the server's converter, kept so a restart resumes the same job. */
    val serverDownloadId: String? = null,
    /** How far the server got converting the file, 0–100, while [status] is PREPARING. */
    @ColumnInfo(defaultValue = "0")
    val preparePercent: Int = 0,
) {
    val isCompleted: Boolean get() = status == DownloadState.COMPLETED

    val isConverting: Boolean
        get() = status == DownloadState.PREPARING && quality != DownloadQuality.ORIGINAL && serverDownloadId != null

    /** Where to resume playback, or 0 when it was barely started or nearly finished. */
    val resumePositionMs: Long
        get() = if (lastPercent >= 95 || lastPositionSec <= 5L) 0L else lastPositionSec * 1000L

    /** The title of an episode among the others of its series. */
    fun episodeTitle(withSeason: Boolean): UiText = when {
        episodeNumber == null -> title.asText()
        withSeason && seasonNumber != null -> textOf(R.string.season_episode_title, seasonNumber, episodeNumber, title)
        else -> "$episodeNumber. $title".asText()
    }

    /** Whether it was watched or how much is left of it or, before that, how long it is. */
    fun watchedLabel(): UiText? {
        val percent = lastPercent.toDouble()
        val minutes = durationSec / 60
        return if (isWatched(percent)) textOf(R.string.watched) else formatTimeLeft(minutesLeft(minutes, percent)) ?: formatRuntimeMinutes(minutes)
    }

    val progressFraction: Float
        get() = when {
            isConverting -> (preparePercent / 100f).coerceIn(0f, 1f)
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

@Entity(
    tableName = "download_subtitles",
    foreignKeys = [
        ForeignKey(
            entity = DownloadEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["downloadId"])],
)
data class DownloadSubtitleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val downloadId: Long,
    val label: String,
    val language: String? = null,
    val codec: String? = null,
    val extension: String? = null,
    val filePath: String,
    val isDefault: Boolean = false,
    val isForced: Boolean = false,
)

@Entity(
    tableName = "download_fonts",
    foreignKeys = [
        ForeignKey(
            entity = DownloadEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["downloadId"])],
)
data class DownloadFontEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val downloadId: Long,
    val name: String,
    val filePath: String,
)

@Entity(
    tableName = "download_chapters",
    foreignKeys = [
        ForeignKey(
            entity = DownloadEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["downloadId"])],
)
data class DownloadChapterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val downloadId: Long,
    val name: String,
    val kind: ChapterKind,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val firstAppearance: Boolean? = null,
) {
    fun toChapterInfo() = ChapterInfo(startTimeSec, endTimeSec, name, kind, firstAppearance)
}

@Entity(
    tableName = "pending_progress",
    indices = [Index(value = ["serverId", "entryId"], unique = true)],
)
data class PendingProgressEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val serverId: Long,
    val entryId: String,
    val videoId: String? = null,
    val percent: Int,
    val timeSec: Long,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    /** Dated, so that the server keeps what was watched on another device since. */
    fun toHistoryItem() = HistoryItem(
        entry = entryId,
        videoId = videoId,
        percent = percent,
        time = timeSec,
        playedDate = Instant.ofEpochMilli(updatedAt).toString(),
    )
}

@Entity(
    tableName = "show_track_prefs",
    primaryKeys = ["serverId", "showSlug"],
)
data class ShowTrackPrefEntity(
    val serverId: Long,
    val showSlug: String,
    val preferredAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
    val subtitlesDisabled: Boolean? = null,
    val preferredAudioLabel: String? = null,
    val preferredAudioVideoSlug: String? = null,
    val preferredAudioTrackId: String? = null,
    val preferredSubtitleLabel: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)
