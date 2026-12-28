package dev.valonso.vyoo.ui.detail

import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.model.EmbeddedVideo
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonDownloadProgressTest {
    @Test
    fun aSpecialCountsInTheSeasonOnScreen() {
        // It belongs to season 1, but was downloaded from the list of specials.
        val specials = seasonState().copy(selectedSeasonNumber = 0)
        val tracked = specials.trackingDownloads(setOf("video-1"))
        assertEquals(mapOf(0 to setOf("video-1")), tracked.seasonDownloadBatches)

        val running = tracked.copy(downloadsBySlug = mapOf("video-1" to download(1, DownloadState.DOWNLOADING, 10)))
        assertEquals(setOf("video-1", "video-2"), running.trackingDownloads(setOf("video-2")).seasonDownloadBatches[0])
        // Once those are done, another starts a batch of its own.
        assertEquals(setOf("video-2"), tracked.trackingDownloads(setOf("video-2")).seasonDownloadBatches[0])
    }

    @Test
    fun downloadScopeFollowsCurrentVideosAndKeepsTrackedBatches() {
        val movie = Show(
            id = "movie",
            slug = "movie",
            kind = ShowKind.MOVIE,
            name = "Movie",
            videos = listOf(EmbeddedVideo("primary", "primary"), EmbeddedVideo("alternate", "alternate")),
        )
        assertEquals(setOf("primary", "alternate"), ShowDetailUiState(show = movie).downloadVideoSlugs())

        val season = seasonState().copy(seasonDownloadBatches = mapOf(1 to setOf("video-1")))
        val remappedEntry = season.entries.first().copy(videos = listOf(EmbeddedVideo("new", "new")))
        val remappedSeason = season.copy(entries = listOf(remappedEntry))
        assertEquals(setOf("new", "video-1"), remappedSeason.downloadVideoSlugs())
    }

    @Test
    fun individualDownloadUsesItsOwnProgressAndCanFinishWithoutCompletingTheSeason() {
        val active = download(1, DownloadState.DOWNLOADING, 60)
        val state = seasonState().copy(
            downloadsBySlug = mapOf(active.videoSlug to active),
            seasonDownloadBatches = mapOf(1 to setOf(active.videoSlug)),
        )
        val progress = checkNotNull(state.seasonProgress())
        assertEquals(1, progress.batchSize)
        assertEquals(.6f, progress.fraction, .001f)

        val finished = active.copy(status = DownloadState.COMPLETED, downloadedBytes = 100)
        val complete = checkNotNull(state.copy(downloadsBySlug = mapOf(finished.videoSlug to finished)).seasonProgress())
        assertEquals(1f, complete.fraction, .001f)
        assertTrue(complete.batchFinished)
        assertFalse(complete.allDownloaded)
    }

    @Test
    fun batchIncludesCompletedMembersAndEpisodesStillBeingQueued() {
        val finished = download(1, DownloadState.COMPLETED, 100)
        val active = download(2, DownloadState.DOWNLOADING, 50)
        val state = seasonState().copy(
            downloadsBySlug = listOf(finished, active).associateBy { it.videoSlug },
            seasonDownloadBatches = mapOf(1 to setOf("video-1", "video-2", "video-3")),
            queueingSeason = 1,
        )
        val progress = checkNotNull(state.seasonProgress())
        assertEquals(3, progress.batchSize)
        assertEquals(.5f, progress.fraction, .001f)
        assertTrue(progress.active)
    }

    @Test
    fun queueingCountsEachVideoOnceAndIncludesUntrackedActiveDownloads() {
        val active = download(1, DownloadState.DOWNLOADING, 50)
        val failed = download(2, DownloadState.FAILED, 30)
        val previouslyDownloaded = download(3, DownloadState.COMPLETED, 100)
        val season = seasonState()
        val state = season.copy(
            entries = season.entries + season.entries.first(),
            downloadsBySlug = listOf(active, failed, previouslyDownloaded).associateBy { it.videoSlug },
            seasonDownloadBatches = mapOf(1 to setOf(failed.videoSlug, "video-4")),
            queueingSeason = 1,
        )

        val progress = checkNotNull(state.seasonProgress())
        assertEquals(3, progress.batchSize)
        assertEquals(0, progress.completed)
        assertEquals(.5f / 3, progress.fraction, .001f)
        assertTrue(progress.active)
        assertFalse(progress.allDownloaded)
    }

    private fun seasonState() = ShowDetailUiState(
        selectedSeasonNumber = 1,
        entries = (1..10).map {
            Entry(id = "entry-$it", slug = "episode-$it", videos = listOf(EmbeddedVideo("video-$it", "video-$it")))
        },
    )

    private fun download(episode: Int, status: DownloadState, downloaded: Long) = DownloadEntity(
        serverId = 1,
        videoSlug = "video-$episode",
        videoId = "video-$episode",
        entryId = "entry-$episode",
        showSlug = "series",
        showName = "Series",
        title = "Episode $episode",
        totalBytes = 100,
        downloadedBytes = downloaded,
        status = status,
    )
}
