package dev.valonso.vyoo.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import dev.valonso.vyoo.data.prefs.DownloadQuality
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ServerDao {
    @Query("SELECT * FROM servers ORDER BY isActive DESC, createdAt DESC")
    abstract fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE isActive = 1 LIMIT 1")
    abstract fun observeActive(): Flow<ServerEntity?>

    @Query("SELECT * FROM servers WHERE isActive = 1 LIMIT 1")
    abstract suspend fun getActive(): ServerEntity?

    @Query("SELECT * FROM servers WHERE id = :id")
    abstract suspend fun getById(id: Long): ServerEntity?

    @Query("SELECT * FROM servers ORDER BY createdAt DESC LIMIT 1")
    abstract suspend fun getNewest(): ServerEntity?

    /** The server at [baseUrl] the user [userId] is signed in to, or the guest one for null. */
    @Query("SELECT * FROM servers WHERE baseUrl = :baseUrl AND userId IS :userId AND isGuest = (:userId IS NULL) LIMIT 1")
    protected abstract suspend fun find(baseUrl: String, userId: String?): ServerEntity?

    @Upsert
    protected abstract suspend fun upsert(server: ServerEntity): Long

    @Query("UPDATE servers SET isActive = (id = :id)")
    abstract suspend fun setActive(id: Long)

    @Query("UPDATE servers SET username = :username WHERE id = :id")
    abstract suspend fun updateUsername(id: Long, username: String)

    @Query("DELETE FROM servers WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    /**
     * Makes [server] the active one and returns it as stored. Signing in again to an account that is
     * already here updates it, so its downloads and track choices stay with it.
     */
    @Transaction
    open suspend fun saveAndActivate(server: ServerEntity): ServerEntity {
        val known = if (server.userId != null || server.isGuest) find(server.baseUrl, server.userId) else null
        val saved = if (known == null) {
            server.copy(id = upsert(server))
        } else {
            server.copy(id = known.id, createdAt = known.createdAt).also { upsert(it) }
        }
        setActive(saved.id)
        return saved.copy(isActive = true)
    }
}

@Dao
abstract class DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    abstract fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY createdAt DESC")
    abstract fun observeCompleted(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE serverId = :serverId AND videoSlug IN (:videoSlugs)")
    abstract fun observeByVideoSlugs(serverId: Long, videoSlugs: Collection<String>): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE serverId = :serverId AND videoSlug IN (:videoSlugs)")
    abstract suspend fun getByVideoSlugs(serverId: Long, videoSlugs: Collection<String>): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE serverId = :serverId AND videoSlug = :videoSlug")
    abstract suspend fun getByVideoSlug(serverId: Long, videoSlug: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE id = :id")
    abstract suspend fun getById(id: Long): DownloadEntity?

    @Query(
        """
        SELECT * FROM downloads WHERE id = (
            SELECT nextId FROM (
                SELECT id, LEAD(id) OVER (ORDER BY seasonNumber, episodeNumber, createdAt, id) AS nextId
                FROM downloads
                WHERE serverId = :serverId AND showSlug = :showSlug AND status = 'COMPLETED'
            ) WHERE id = :currentId
        )
        """,
    )
    abstract suspend fun getNextCompleted(serverId: Long, showSlug: String, currentId: Long): DownloadEntity?

    /** The finished downloads of a show, in the order [getNextCompleted] goes through them. */
    @Query(
        """
        SELECT * FROM downloads
        WHERE serverId = :serverId AND showSlug = :showSlug AND status = 'COMPLETED'
        ORDER BY seasonNumber, episodeNumber, createdAt, id
        """,
    )
    abstract suspend fun getCompletedOf(serverId: Long, showSlug: String): List<DownloadEntity>

    @Query(
        """
        SELECT * FROM downloads
        WHERE status = 'COMPLETED' AND (title LIKE '%' || :query || '%' OR showName LIKE '%' || :query || '%')
        ORDER BY createdAt DESC
        """,
    )
    abstract suspend fun searchCompleted(query: String): List<DownloadEntity>

    @Insert
    abstract suspend fun insert(download: DownloadEntity): Long

    /** Queues a failed download again, in [quality]. The server only restarts a failed conversion for a new id. */
    @Query(
        """
        UPDATE downloads SET
            downloadedBytes = CASE WHEN quality = :quality THEN downloadedBytes ELSE 0 END,
            totalBytes = CASE WHEN quality = :quality THEN totalBytes ELSE 0 END,
            status = 'QUEUED', quality = :quality, serverDownloadId = NULL, preparePercent = 0, errorMessage = NULL
        WHERE id = :id
        """,
    )
    abstract suspend fun requeue(id: Long, quality: DownloadQuality)

    @Query("UPDATE downloads SET status = :status, errorMessage = :error WHERE id = :id")
    abstract suspend fun setStatus(id: Long, status: DownloadState, error: String? = null)

    @Query("UPDATE downloads SET status = 'DOWNLOADING', downloadedBytes = :downloaded, totalBytes = :total WHERE id = :id")
    abstract suspend fun updateDownloaded(id: Long, downloaded: Long, total: Long)

    @Query("UPDATE downloads SET status = 'PREPARING', preparePercent = :percent WHERE id = :id")
    abstract suspend fun updatePreparePercent(id: Long, percent: Int)

    @Query("UPDATE downloads SET posterPath = :posterPath, thumbnailPath = :thumbnailPath WHERE id = :id")
    abstract suspend fun setArtwork(id: Long, posterPath: String?, thumbnailPath: String?)

    @Query("UPDATE downloads SET quality = :quality, serverDownloadId = :serverDownloadId WHERE id = :id")
    abstract suspend fun setConversion(id: Long, quality: DownloadQuality, serverDownloadId: String?)

    @Query("UPDATE downloads SET lastPositionSec = :positionSec, lastPercent = :percent WHERE id = :id")
    abstract suspend fun updatePlaybackProgress(id: Long, positionSec: Long, percent: Int)

    /** Saves everything a finished download needs to play offline. */
    @Transaction
    open suspend fun complete(
        id: Long,
        filePath: String,
        totalBytes: Long,
        durationSec: Double,
        subtitles: List<DownloadSubtitleEntity>,
        fonts: List<DownloadFontEntity>,
        chapters: List<DownloadChapterEntity>,
    ) {
        insertSubtitles(subtitles)
        insertFonts(fonts)
        insertChapters(chapters)
        markCompleted(id, filePath, totalBytes, durationSec)
    }

    @Query(
        """
        UPDATE downloads SET
            status = 'COMPLETED', filePath = :filePath, totalBytes = :totalBytes, downloadedBytes = :totalBytes,
            durationSec = :durationSec, errorMessage = NULL
        WHERE id = :id
        """,
    )
    protected abstract suspend fun markCompleted(id: Long, filePath: String, totalBytes: Long, durationSec: Double)

    @Insert
    protected abstract suspend fun insertSubtitles(subtitles: List<DownloadSubtitleEntity>)

    @Insert
    protected abstract suspend fun insertFonts(fonts: List<DownloadFontEntity>)

    @Insert
    protected abstract suspend fun insertChapters(chapters: List<DownloadChapterEntity>)

    @Query("SELECT * FROM download_subtitles WHERE downloadId = :downloadId")
    abstract suspend fun getSubtitles(downloadId: Long): List<DownloadSubtitleEntity>

    @Query("SELECT * FROM download_fonts WHERE downloadId = :downloadId")
    abstract suspend fun getFonts(downloadId: Long): List<DownloadFontEntity>

    @Query("SELECT * FROM download_chapters WHERE downloadId = :downloadId ORDER BY startTimeSec")
    abstract suspend fun getChapters(downloadId: Long): List<DownloadChapterEntity>

    @Query("DELETE FROM downloads WHERE id = :id")
    abstract suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM downloads WHERE id = :id AND status IN ('QUEUED', 'PREPARING', 'DOWNLOADING')")
    abstract suspend fun deleteActiveById(id: Long): Int

    @Query("DELETE FROM downloads")
    abstract suspend fun deleteAll()
}

@Dao
interface PendingProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PendingProgressEntity)

    @Query("SELECT * FROM pending_progress ORDER BY updatedAt")
    suspend fun getAll(): List<PendingProgressEntity>

    @Query("SELECT EXISTS (SELECT 1 FROM pending_progress)")
    suspend fun hasAny(): Boolean

    @Query("DELETE FROM pending_progress WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
abstract class ShowTrackPrefDao {
    @Query("SELECT * FROM show_track_prefs WHERE serverId = :serverId AND showSlug = :showSlug")
    abstract suspend fun get(serverId: Long, showSlug: String): ShowTrackPrefEntity?

    @Upsert
    protected abstract suspend fun upsert(pref: ShowTrackPrefEntity)

    /** Edits what is remembered for a show, starting from nothing the first time. */
    @Transaction
    open suspend fun update(serverId: Long, showSlug: String, transform: (ShowTrackPrefEntity) -> ShowTrackPrefEntity) {
        val current = get(serverId, showSlug) ?: ShowTrackPrefEntity(serverId, showSlug)
        upsert(transform(current).copy(updatedAt = System.currentTimeMillis()))
    }
}
