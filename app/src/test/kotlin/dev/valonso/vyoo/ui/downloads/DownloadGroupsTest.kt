package dev.valonso.vyoo.ui.downloads

import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DownloadGroupsTest {
    private var nextId = 0L

    /** Each one newer than the last. */
    private fun download(
        show: String,
        season: Int? = null,
        episode: Int? = null,
        status: DownloadState = DownloadState.COMPLETED,
        percent: Int = 0,
        serverId: Long = 1L,
    ) = DownloadEntity(
        id = ++nextId, serverId = serverId, videoSlug = "v$nextId", videoId = "v$nextId", entryId = "e$nextId",
        showSlug = show, showName = show, title = if (episode == null) show else "Episode $episode",
        seasonNumber = season, episodeNumber = episode, durationSec = 2_400.0, totalBytes = 1024L * 1024, status = status,
        lastPercent = percent, createdAt = nextId,
    )

    @Test
    fun episodesGoTogetherInTheOrderTheyAreWatched() {
        val special = download("lain", season = 0, episode = 1)
        val third = download("lain", season = 1, episode = 3)
        val first = download("lain", season = 1, episode = 1)
        val movie = download("akira")
        val nextSeason = download("lain", season = 2, episode = 1)

        val groups = groupDownloads(listOf(nextSeason, movie, first, third, special))

        assertEquals(listOf("lain", "akira"), groups.finished.map { it.name })
        val (lain, akira) = groups.finished
        assertEquals(listOf(first, third, nextSeason, special), lain.downloads)
        assertTrue(lain.isSeries)
        assertTrue(lain.hasSeveralSeasons)
        assertFalse(akira.isSeries)
        assertEquals(4L * 1024 * 1024, lain.totalBytes)
    }

    @Test
    fun aSeriesWithOneEpisodeIsStillASeries() {
        val title = groupDownloads(listOf(download("lain", season = 1, episode = 1))).finished.single()
        assertTrue(title.isSeries)
        assertFalse(title.hasSeveralSeasons)
    }

    @Test
    fun whatIsNotFinishedIsApartOldestFirst() {
        val failed = download("lain", season = 1, episode = 1, status = DownloadState.FAILED)
        val running = download("lain", season = 1, episode = 2, status = DownloadState.DOWNLOADING)
        val groups = groupDownloads(listOf(running, failed))
        assertEquals(listOf(failed, running), groups.pending)
        assertTrue(groups.finished.isEmpty())
    }

    @Test
    fun theSameShowOnTwoServersIsTwoTitles() {
        val groups = groupDownloads(listOf(download("lain", 1, 1), download("lain", 1, 1, serverId = 2L)))
        assertEquals(2, groups.finished.map { it.key }.distinct().size)
    }

    @Test
    fun detailsTellWhatIsLeft() {
        assertEquals("40m, 1.0 MB", download("a").finishedDetail().english)
        assertEquals("10m left, 1.0 MB", download("a", percent = 75).finishedDetail().english)
        assertEquals("Watched, 1.0 MB", download("a", percent = 97).finishedDetail().english)
        assertEquals("3. Episode 3", download("a", 1, 3).episodeTitle(withSeason = false).english)
        assertEquals("S1 E3, Episode 3", download("a", 1, 3).episodeTitle(withSeason = true).english)
    }
}
