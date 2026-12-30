package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PlayerEpisode
import dev.valonso.vyoo.player.PlayerEpisodes
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.HairlineProgressBar
import dev.valonso.vyoo.ui.components.WIDE_RATIO
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString

/** Plays another episode of the series, on phones. */
@Composable
internal fun PhoneEpisodesPanel(player: VyooPlayerController, onClose: () -> Unit) {
    val state by player.episodes.collectAsStateWithLifecycle()
    LaunchedEffect(player) { player.loadEpisodes() }
    EpisodesPanel(
        state = state,
        onSelectSeason = player::selectSeason,
        onRetry = player::loadEpisodes,
        onPlay = { episode ->
            player.playEpisode(episode)
            onClose()
        },
    )
}

@Composable
internal fun EpisodesPanel(
    state: PlayerEpisodes,
    onSelectSeason: (Int) -> Unit,
    onRetry: () -> Unit,
    onPlay: (PlayerEpisode) -> Unit,
) {
    val listState = rememberLazyListState()
    // Opens on what is playing, with the one before it in sight.
    LaunchedEffect(state.seasonNumber, state.episodes.isEmpty()) {
        val current = state.episodes.indexOfFirst { it.isCurrent }
        listState.scrollToItem((current - 1).coerceAtLeast(0))
    }
    Column {
        Text(
            text = stringResource(PlayerPanel.EPISODES.title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = VyooColors.TextOnMedia,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
        if (state.seasons.size > 1) {
            val seasonsState = rememberLazyListState()
            LaunchedEffect(state.seasons) {
                seasonsState.scrollToItem(state.seasons.indexOfFirst { it.seasonNumber == state.seasonNumber }.coerceAtLeast(0))
            }
            LazyRow(
                state = seasonsState,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.seasons, key = { it.seasonNumber }) { season ->
                    AdaptiveChip(
                        label = season.displayName().asString(),
                        selected = season.seasonNumber == state.seasonNumber,
                        onClick = { onSelectSeason(season.seasonNumber) },
                    )
                }
            }
        }
        when {
            state.episodes.isNotEmpty() -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 12.dp)) {
                items(state.episodes, key = { it.downloadId ?: it.videoSlug }) { EpisodeRow(it, onClick = { onPlay(it) }) }
            }
            state.isLoading -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp))
            }
            else -> Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = state.error?.asString() ?: stringResource(R.string.no_episodes_to_play_here),
                    style = MaterialTheme.typography.bodyMedium,
                    color = VyooColors.TextMuted,
                )
                if (state.error != null) AdaptiveActionButton(stringResource(R.string.retry), onRetry, primary = false)
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: PlayerEpisode, onClick: () -> Unit) = PlayerEpisodeContent(
    episode = episode,
    modifier = Modifier
        .fillMaxWidth()
        .background(if (episode.isCurrent) VyooColors.AccentContainer else Color.Transparent)
        .clickable(onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 8.dp),
)

/** An episode to pick: its picture, title, and how much of it was watched. */
@Composable
internal fun PlayerEpisodeContent(episode: PlayerEpisode, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        VideoThumbnail(episode.thumbnail, Modifier.width(112.dp)) {
            if (episode.progress > 0.01f) HairlineProgressBar(episode.progress, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = episode.title.asString(),
                style = MaterialTheme.typography.titleSmall,
                color = VyooColors.TextOnMedia,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            (if (episode.isCurrent) stringResource(R.string.now_playing) else episode.detail?.asString())?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (episode.isCurrent) VyooColors.AccentHover else VyooColors.TextMuted,
                )
            }
        }
    }
}

/** The picture of a video, from the server or a file. */
@Composable
internal fun VideoThumbnail(
    model: Any?,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier.aspectRatio(WIDE_RATIO).clipToBounds().background(VyooColors.SurfaceRaised)) {
        if (model != null) {
            AsyncImage(model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        overlay()
    }
}
