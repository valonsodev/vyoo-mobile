package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PlayerEpisode
import dev.valonso.vyoo.player.PlayerEpisodes
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.TvRowSurface
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString

/** Plays another episode of the series, on TV. */
@Composable
internal fun TvEpisodesPanel(player: VyooPlayerController, firstFocus: FocusRequester, onClose: () -> Unit) {
    val state by player.episodes.collectAsStateWithLifecycle()
    LaunchedEffect(player) { player.loadEpisodes() }
    TvEpisodeList(
        state = state,
        firstFocus = firstFocus,
        onSelectSeason = player::selectSeason,
        onRetry = player::loadEpisodes,
        onPlay = { episode ->
            player.playEpisode(episode)
            onClose()
        },
    )
}

/** The seasons, over the episodes of one. It opens on what is playing, which gets [firstFocus]. */
@Composable
internal fun TvEpisodeList(
    state: PlayerEpisodes,
    firstFocus: FocusRequester,
    onSelectSeason: (Int) -> Unit,
    onRetry: () -> Unit,
    onPlay: (PlayerEpisode) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = state.episodes.indexOfFirst { it.isCurrent }.coerceAtLeast(0)
    // Only on opening: the focus stays on the season when that is what brought other episodes.
    var hasOpened by remember { mutableStateOf(false) }
    val hasContent = state.episodes.isNotEmpty() || !state.isLoading
    LaunchedEffect(state.seasonNumber, hasContent) {
        if (!hasContent) return@LaunchedEffect
        if (state.episodes.isNotEmpty()) listState.scrollToItem((currentIndex - 1).coerceAtLeast(0))
        if (!hasOpened) {
            hasOpened = true
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
    }
    if (state.seasons.size > 1) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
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
        state.episodes.isNotEmpty() -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(state.episodes, key = { _, episode -> episode.downloadId ?: episode.videoSlug }) { index, episode ->
                EpisodeRow(
                    episode = episode,
                    onClick = { onPlay(episode) },
                    modifier = if (index == currentIndex) Modifier.focusRequester(firstFocus) else Modifier,
                )
            }
        }
        state.isLoading -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
            CircularProgressIndicator(Modifier.size(28.dp))
        }
        else -> Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = state.error?.asString() ?: stringResource(R.string.no_episodes_to_play_here),
                style = MaterialTheme.typography.bodyMedium,
                color = VyooColors.TextMuted,
            )
            // Also without an error: something has to take the focus.
            AdaptiveActionButton(
                text = stringResource(R.string.retry),
                onClick = {
                    // It goes away meanwhile, with the focus.
                    hasOpened = false
                    onRetry()
                },
                modifier = Modifier.focusRequester(firstFocus),
                primary = false,
            )
        }
    }
}

@Composable
private fun EpisodeRow(episode: PlayerEpisode, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    TvRowSurface(
        onClick = onClick,
        modifier = modifier
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .background(if (episode.isCurrent) VyooColors.AccentContainer else Color.Transparent, shape),
    ) {
        PlayerEpisodeContent(episode, Modifier.fillMaxWidth().padding(10.dp))
    }
}
