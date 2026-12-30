package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.model.minutesLeft
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.downloads.DownloadProgressButton
import dev.valonso.vyoo.ui.downloads.ItemDownloadButton
import dev.valonso.vyoo.ui.navigation.playLabel
import dev.valonso.vyoo.ui.navigation.resumeFraction
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.formatTimeLeft
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.textOf

/** Play, the watchlist and downloads, over the technical details of a movie's file. */
@Composable
internal fun DetailHeroButtons(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
    layout: DetailLayout,
    episodeFocus: EpisodeFocus,
) {
    val playSlug = show.playableVideoSlug()
    val movieDownload = show.videos?.firstOrNull()?.let { state.downloadsBySlug[it.slug] }
    Column(
        modifier = Modifier.padding(horizontal = layout.padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (playSlug != null) {
                AdaptiveActionButton(
                    text = show.playLabel().asString(),
                    icon = R.drawable.ic_play_arrow,
                    primary = true,
                    progress = show.resumeFraction(),
                    onClick = { page.play(playSlug) },
                    modifier = Modifier
                        .then(if (layout.isTv) Modifier else Modifier.weight(1f))
                        .height(layout.buttonSize)
                        .tvFocusItem(layout.focusRegistry, FOCUS_PLAY)
                        .then(if (layout.isTv) Modifier.downToFirstEpisode(show, state, episodeFocus) else Modifier),
                )
            }
            if (!show.isCollection && !state.isGuest) {
                val hasSeasonPicker = show.isSerie && state.seasons.size > 1
                WatchlistButton(
                    status = show.watchStatus?.status,
                    size = layout.buttonSize,
                    onClick = { page.isWatchStatusSheetOpen = true },
                    modifier = Modifier
                        .tvFocusItem(layout.focusRegistry, "watchlist")
                        .then(
                            if (layout.isTv && hasSeasonPicker) {
                                Modifier.focusProperties { down = episodeFocus.season }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
            if (show.isMovie && playSlug != null) {
                ItemDownloadButton(
                    download = movieDownload,
                    action = stringResource(R.string.download_movie),
                    onClick = { page.onDownloadClick(movieDownload) { viewModel.downloadMovie(quality = it) } },
                    onCancel = { movieDownload?.let { viewModel.cancelDownload(it.id) } },
                    size = layout.buttonSize,
                )
            } else if (show.isSerie) {
                SeasonDownloadButton(
                    progress = rememberSeasonProgress(state),
                    size = layout.buttonSize,
                    onDownload = { page.startDownload(viewModel::downloadCurrentSeason) },
                )
            }
        }
        val caption = remember(show) { show.playCaption() }
        if (playSlug != null && caption != null) {
            Text(
                text = caption.asString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        state.movieVideoInfo?.let { MediaTechBadgeRow(it) }
    }
}

/** What the button that plays a title goes on with: which episode, and how much of it is left. */
internal fun Show.playCaption(): UiText? = when {
    isMovie -> formatTimeLeft(minutesLeft(runtime, watchStatus?.percent))
    isSerie -> nextEntry?.let { entry ->
        listOfNotNull(
            entry.name?.takeIf { it.isNotBlank() }?.asText(),
            entry.timeLeftLabel() ?: formatRuntimeMinutes(entry.runtime),
        ).joinText(", ")
    }
    else -> null
}

@Composable
private fun WatchlistButton(status: WatchStatusValue?, size: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isTinted = status != null && !LocalIsTv.current
    AdaptiveIconCircleButton(
        icon = if (status != null) R.drawable.ic_bookmark else R.drawable.ic_bookmark_outline,
        contentDescription = stringResource(status?.label ?: R.string.add_to_watchlist),
        onClick = onClick,
        size = size,
        shape = RoundedCornerShape(6.dp),
        containerColor = if (isTinted) VyooColors.AccentContainer else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (isTinted) VyooColors.AccentHover else MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

@Composable
private fun rememberSeasonProgress(state: ShowDetailUiState): SeasonDownloadProgress? = remember(
    state.entries,
    state.downloadsBySlug,
    state.selectedSeasonNumber,
    state.queueingSeason,
    state.seasonDownloadBatches,
) { state.seasonProgress() }

@Composable
private fun SeasonDownloadButton(progress: SeasonDownloadProgress?, size: Dp, onDownload: () -> Unit) {
    if (progress == null) return
    DownloadProgressButton(
        description = when {
            progress.allDownloaded -> stringResource(R.string.season_downloaded)
            progress.active ->
                stringResource(R.string.download_progress_of_queued_episodes_ready, progress.completed, progress.batchSize)
            progress.batchFinished -> stringResource(R.string.download_remaining_episodes)
            else -> stringResource(R.string.download_season)
        },
        onClick = { if (!progress.active && !progress.allDownloaded) onDownload() },
        size = size,
        active = progress.active,
        completed = progress.allDownloaded,
        progress = progress.fraction,
        batchFinished = progress.batchFinished,
    )
}

@Composable
private fun MediaTechBadgeRow(info: VideoInfo) {
    val badges = remember(info) { info.techBadges() }
    if (badges.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        badges.forEach { StaticLabel(it.asString(), cornerRadius = 3.dp, horizontalPadding = 7.dp, verticalPadding = 3.dp) }
    }
}

private fun VideoInfo.techBadges(): List<UiText> = buildList {
    val video = videos.firstOrNull()
    video?.height?.let { height ->
        // Below the nominal heights, for films cropped to a wider picture.
        add(
            when {
                height >= 2100 -> "4K"
                height >= 1000 -> "1080p"
                height >= 700 -> "720p"
                else -> "${height}p"
            }.asText(),
        )
    }
    video?.codec?.takeIf { it.isNotBlank() }?.let { add(it.uppercase().asText()) }
    val audio = audios.firstOrNull()
    audio?.codec?.takeIf { it.isNotBlank() }?.let { add(it.uppercase().asText()) }
    when (audio?.channels) {
        2 -> add(textOf(R.string.stereo))
        6 -> add("5.1".asText())
        8 -> add("7.1".asText())
    }
    when {
        subtitles.any { it.isAssOrSsa } -> add("ASS".asText())
        subtitles.isNotEmpty() -> add(textOf(R.string.subs))
    }
    this@techBadges.size?.takeIf { it > 0L }?.let { add(formatBytes(it).asText()) }
}
