package dev.valonso.vyoo.data.db

import android.app.Application
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import dev.valonso.vyoo.data.prefs.DownloadQuality
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app's database in memory, on the SQLite that Robolectric brings. */
internal fun testDatabase(): VyooDatabase =
    Room.inMemoryDatabaseBuilder<VyooDatabase>(ApplicationProvider.getApplicationContext<Application>())
        .setDriver(AndroidSQLiteDriver())
        .build()

@RunWith(RobolectricTestRunner::class)
class DownloadDaoTest {
    private val database = testDatabase()
    private val dao = database.downloads()

    @After
    fun tearDown() = database.close()

    private suspend fun insert(
        slug: String,
        season: Int? = null,
        episode: Int? = null,
        status: DownloadState = DownloadState.COMPLETED,
        quality: DownloadQuality = DownloadQuality.ORIGINAL,
    ): Long = dao.insert(
        DownloadEntity(
            serverId = 1, videoSlug = slug, videoId = slug, entryId = slug, showSlug = "show", showName = "100% Wolf",
            title = slug, seasonNumber = season, episodeNumber = episode, status = status, quality = quality,
            downloadedBytes = 40, totalBytes = 100, serverDownloadId = "job",
        ),
    )

    @Test
    fun theNextEpisodeIsTheOneAfterAmongThoseFinished() = runTest {
        val second = insert("s1e2", season = 1, episode = 2)
        val first = insert("s1e1", season = 1, episode = 1)
        insert("s1e3", season = 1, episode = 3, status = DownloadState.DOWNLOADING)
        val nextSeason = insert("s2e1", season = 2, episode = 1)

        assertEquals(second, dao.getNextCompleted(1, "show", first)?.id)
        assertEquals(nextSeason, dao.getNextCompleted(1, "show", second)?.id)
        assertNull(dao.getNextCompleted(1, "show", nextSeason))
        // The list to pick one from goes in the same order.
        assertEquals(listOf(first, second, nextSeason), dao.getCompletedOf(1, "show").map { it.id })
        assertEquals(emptyList<Long>(), dao.getCompletedOf(2, "show").map { it.id })
    }

    @Test
    fun retryingKeepsWhatIsDownloadedUnlessTheQualityChanges() = runTest {
        val id = insert("a", status = DownloadState.FAILED, quality = DownloadQuality.Q720)
        dao.requeue(id, DownloadQuality.Q720)
        val same = dao.getById(id)
        assertEquals(DownloadState.QUEUED to 40L, same?.status to same?.downloadedBytes)
        assertNull(same?.serverDownloadId)

        dao.requeue(id, DownloadQuality.Q480)
        assertEquals(0L, dao.getById(id)?.downloadedBytes)
    }

    @Test
    fun onlyWhatIsStillRunningCanBeCancelled() = runTest {
        val finished = insert("done")
        val running = insert("running", status = DownloadState.PREPARING)
        assertEquals(0, dao.deleteActiveById(finished))
        assertEquals(1, dao.deleteActiveById(running))
    }

    @Test
    fun finishingADownloadKeepsWhatItNeedsUntilItIsDeleted() = runTest {
        val id = insert("a", status = DownloadState.DOWNLOADING)
        dao.complete(
            id = id,
            filePath = "/video.mkv",
            totalBytes = 200,
            durationSec = 60.0,
            subtitles = listOf(DownloadSubtitleEntity(downloadId = id, label = "English", filePath = "/a.ass")),
            fonts = listOf(DownloadFontEntity(downloadId = id, name = "Font", filePath = "/a.ttf")),
            chapters = emptyList(),
        )
        assertEquals(DownloadState.COMPLETED, dao.getById(id)?.status)
        assertEquals("English", dao.getSubtitles(id).single().label)

        dao.deleteById(id)
        assertEquals(0, dao.getSubtitles(id).size + dao.getFonts(id).size)
    }
}
