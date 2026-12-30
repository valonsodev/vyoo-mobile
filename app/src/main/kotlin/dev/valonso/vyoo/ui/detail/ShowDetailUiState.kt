package dev.valonso.vyoo.ui.detail

import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Extra
import dev.valonso.vyoo.data.model.KyooPermission
import dev.valonso.vyoo.data.model.Season
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.StaffRole
import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.repo.RemapPlan
import dev.valonso.vyoo.util.UiText

data class ShowDetailUiState(
    val isLoading: Boolean = true,
    val errorMessage: UiText? = null,
    val show: Show? = null,
    val seasons: List<Season> = emptyList(),
    val selectedSeasonNumber: Int? = null,
    val entries: List<Entry> = emptyList(),
    val entriesError: UiText? = null,
    val isLoadingEntries: Boolean = false,
    val extras: List<Extra> = emptyList(),
    val collectionShows: List<Show> = emptyList(),
    val staff: List<StaffRole> = emptyList(),
    val similarShows: List<Show> = emptyList(),
    val movieVideoInfo: VideoInfo? = null,
    val downloadsBySlug: Map<String, DownloadEntity> = emptyMap(),
    val isGuest: Boolean = false,
    val permissions: Set<String> = emptySet(),
    val isManaging: Boolean = false,
    val managementError: UiText? = null,
    val remap: RemapStep? = null,
    /** The title was deleted or remapped to another: this page has nothing left to show. */
    val isRemoved: Boolean = false,
    val mappingRevision: Int = 0,
    val queueingSeason: Int? = null,
    val seasonDownloadBatches: Map<Int, Set<String>> = emptyMap(),
) {
    val canWriteCatalog: Boolean get() = KyooPermission.CORE_WRITE in permissions
    val canRefreshMetadata: Boolean get() = KyooPermission.SCANNER_ADD in permissions

    /** Remapping searches the providers, has the scanner add a title and waits for it, then deletes the old one. */
    val canRemap: Boolean get() = permissions.containsAll(REMAP_PERMISSIONS)

    /** Counts [slugs] in the progress shown for the season on screen, along with those still running. */
    internal fun trackingDownloads(slugs: Set<String>): ShowDetailUiState {
        // Not the season of the episodes: a special belongs to the one it is watched in, but is also listed on its own.
        val season = selectedSeasonNumber ?: return this
        val previous = seasonDownloadBatches[season].orEmpty()
        val inProgress = queueingSeason == season || previous.any { downloadsBySlug[it]?.status?.isActive == true }
        return copy(seasonDownloadBatches = seasonDownloadBatches + (season to if (inProgress) previous + slugs else slugs))
    }

    internal fun downloadVideoSlugs(): Set<String> = buildSet {
        show?.videos.orEmpty().forEach { add(it.slug) }
        entries.mapNotNullTo(this) { it.playableVideoSlug() }
        // A batch can still be active after changing seasons or updating video mappings.
        seasonDownloadBatches.values.forEach { addAll(it) }
    }

    fun seasonProgress(): SeasonDownloadProgress? {
        val queueing = selectedSeasonNumber != null && queueingSeason == selectedSeasonNumber
        val tracked = seasonDownloadBatches[selectedSeasonNumber].orEmpty()
        val playable = HashSet<String>()
        var batchSize = if (queueing) tracked.size else 0
        var completed = 0
        var totalCompleted = 0
        var active = queueing
        var progress = 0.0
        for (entry in entries) {
            val slug = entry.playableVideoSlug() ?: continue
            if (!playable.add(slug)) continue
            val download = downloadsBySlug[slug] ?: continue
            val state = download.status
            if (state == DownloadState.COMPLETED) totalCompleted++

            val isTracked = download.videoSlug in tracked
            if (!isTracked && !state.isActive) continue
            if (!queueing || !isTracked) batchSize++
            when {
                state == DownloadState.COMPLETED -> {
                    completed++
                    progress += 1.0
                }
                state.isActive -> {
                    active = true
                    progress += download.progressFraction.coerceAtMost(.99f).toDouble()
                }
            }
        }
        if (playable.isEmpty()) return null
        return SeasonDownloadProgress(
            batchSize = batchSize,
            completed = completed,
            active = active,
            allDownloaded = totalCompleted == playable.size,
            fraction = if (batchSize == 0) 0f else progress.toFloat() / batchSize,
        )
    }

    private companion object {
        val REMAP_PERMISSIONS = setOf(
            KyooPermission.SCANNER_SEARCH,
            KyooPermission.SCANNER_ADD,
            KyooPermission.SCANNER_TRIGGER,
            KyooPermission.CORE_WRITE,
        )
    }
}

/** A remap that isn't moving files yet, and so can still be called off. */
sealed interface RemapStep {
    /** Waiting for the server to have the new title. */
    data object Adding : RemapStep

    /** Some files don't fit the new title: the user decides. */
    data class Review(val plan: RemapPlan) : RemapStep
}

data class SeasonDownloadProgress(
    val batchSize: Int,
    val completed: Int,
    val active: Boolean,
    val allDownloaded: Boolean,
    val fraction: Float,
) {
    val batchFinished: Boolean get() = !active && batchSize > 0 && completed == batchSize
}
