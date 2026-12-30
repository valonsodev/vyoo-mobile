package dev.valonso.vyoo.player

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.Artwork
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The episodes that can be picked while one plays: those of its season or, for a download, those downloaded. */
internal class EpisodeList(
    private val scope: CoroutineScope,
    private val catalog: CatalogApi,
    /** The finished downloads of the show one is of. */
    private val downloadedWith: suspend (DownloadEntity) -> List<DownloadEntity>,
    private val artwork: () -> Artwork,
) {
    private val _state = MutableStateFlow(PlayerEpisodes())
    val state: StateFlow<PlayerEpisodes> = _state.asStateFlow()
    private var job: Job? = null

    /** Loads the episodes around [item], over the ones shown if they are of the same season. */
    fun load(item: PlaybackItem) = when (item) {
        is PlaybackItem.Online -> loadSeason(item, item.entry?.seasonNumber)
        is PlaybackItem.Offline -> loading(item.download.showSlug, seasonNumber = null) {
            val episodes = downloadedWith(item.download)
            val hasSeveralSeasons = episodes.distinctBy { it.seasonNumber }.size > 1
            _state.update { state ->
                state.copy(episodes = episodes.map { it.toPlayerEpisode(isCurrent = it.id == item.download.id, hasSeveralSeasons) })
            }
        }
    }

    /** Shows another season of the series [item] is of. */
    fun selectSeason(item: PlaybackItem, seasonNumber: Int) {
        if (item is PlaybackItem.Online && _state.value.seasonNumber != seasonNumber) loadSeason(item, seasonNumber)
    }

    private fun loadSeason(item: PlaybackItem.Online, seasonNumber: Int?) {
        val show = item.video.show ?: return
        loading(show.slug, seasonNumber) {
            val seasons = _state.value.seasons.ifEmpty {
                // Specials go last.
                catalog.seasons(show.slug).sortedBy { if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber }
            }
            // A series numbered from its first episode on has none of its own to say.
            val season = seasonNumber ?: seasons.firstOrNull()?.seasonNumber ?: return@loading
            val entries = catalog.seasonEntries(show.slug, season)
            _state.update { state ->
                state.copy(
                    seasons = seasons,
                    seasonNumber = season,
                    episodes = entries.mapNotNull { it.toPlayerEpisode(item, artwork()) },
                )
            }
        }
    }

    private fun loading(showSlug: String, seasonNumber: Int?, block: suspend () -> Unit) {
        job?.cancel()
        _state.update {
            val isSameShow = it.showSlug == showSlug
            PlayerEpisodes(
                showSlug = showSlug,
                seasons = if (isSameShow) it.seasons else emptyList(),
                seasonNumber = seasonNumber,
                episodes = if (isSameShow && it.seasonNumber == seasonNumber) it.episodes else emptyList(),
            )
        }
        job = scope.launch {
            val failure = runSuspendCatching { block() }.exceptionOrNull()
            _state.update {
                it.copy(
                    isLoading = false,
                    // Those there are can still be played.
                    error = failure?.userMessage(R.string.could_not_load_episodes_error).takeIf { _ -> it.episodes.isEmpty() },
                )
            }
        }
    }
}

/** Null for an episode there is no video of. */
private fun Entry.toPlayerEpisode(playing: PlaybackItem.Online, artwork: Artwork): PlayerEpisode? {
    val isCurrent = id == playing.entryId
    // Of several files of the one playing, it is the one playing that matters.
    val slug = if (isCurrent) playing.videoSlug else playableVideoSlug() ?: return null
    return PlayerEpisode(
        videoSlug = slug,
        downloadId = null,
        title = numberedTitle(),
        detail = if (isWatched) textOf(R.string.watched) else timeLeftLabel() ?: formatRuntimeMinutes(runtime),
        thumbnail = artwork.thumbnail(this, ImageQuality.LOW),
        progress = progress?.progressFraction ?: 0f,
        isCurrent = isCurrent,
    )
}

private fun DownloadEntity.toPlayerEpisode(isCurrent: Boolean, withSeason: Boolean) = PlayerEpisode(
    videoSlug = videoSlug,
    downloadId = id,
    title = episodeTitle(withSeason),
    detail = watchedLabel(),
    thumbnail = artworkFile,
    progress = lastPercent / 100f,
    isCurrent = isCurrent,
)

internal val DownloadEntity.artworkFile: File? get() = (thumbnailPath ?: posterPath)?.let(::File)
