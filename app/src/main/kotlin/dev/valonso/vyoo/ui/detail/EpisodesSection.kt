package dev.valonso.vyoo.ui.detail

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.util.asString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The season picker and its episodes or, until they have loaded, what is happening with them. */
internal fun LazyListScope.episodes(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
    layout: DetailLayout,
    focus: EpisodeFocus,
) {
    val error = state.entriesError
    if (state.seasons.isEmpty() && !state.isLoadingEntries && error == null) return

    item(key = "seasons_header") {
        SeasonHeader(show, state, layout, focus, onOpenSeasons = { page.isSeasonSheetOpen = true })
    }
    when {
        state.isLoadingEntries && state.entries.isEmpty() -> item(key = "entries_loading") {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        }
        error != null -> item(key = "entries_error") {
            StateMessagePanel(
                title = stringResource(R.string.could_not_load_episodes),
                body = error.asString(),
                actionLabel = stringResource(R.string.retry),
                onAction = {
                    // The button is about to go: leave TV focus next to where the episodes will be.
                    layout.focusRegistry.focus(if (state.seasons.isEmpty()) FOCUS_PLAY else FOCUS_SEASON)
                    viewModel.retrySeason()
                },
            )
        }
        else -> itemsIndexed(
            state.entries,
            key = { index, entry -> "${entry.id}_$index" },
            contentType = { _, _ -> "episode" },
        ) { index, entry ->
            val download = entry.playableVideoSlug()?.let { state.downloadsBySlug[it] }
            val haptic = rememberHapticAction()
            if (!layout.isTv) {
                PhoneEpisodeRow(
                    entry = entry,
                    download = download,
                    isGuest = state.isGuest,
                    onPlay = { videoSlug, fromStart ->
                        haptic(HapticFeedbackConstants.CONTEXT_CLICK)
                        page.play(videoSlug, fromStart)
                    },
                    onSetWatched = { watched -> viewModel.markEntryWatched(entry, watched) },
                    onDownloadClick = { page.onDownloadClick(download) { viewModel.downloadEntry(entry, it) } },
                    onCancelDownload = { download?.let { viewModel.cancelDownload(it.id) } },
                    onFileInfo = page::openFileInfo,
                    // Rows bring their own space, so they touch each other instead of being apart like sections.
                    modifier = if (index == state.entries.lastIndex) Modifier else Modifier.overlapNext(SECTION_SPACING),
                )
                return@itemsIndexed
            }
            TvEpisodeRow(
                entry = entry,
                download = download,
                isGuest = state.isGuest,
                onPlay = page::play,
                onSetWatched = { watched -> viewModel.markEntryWatched(entry, watched) },
                onDownloadClick = { page.onDownloadClick(download) { viewModel.downloadEntry(entry, it) } },
                onCancelDownload = { download?.let { viewModel.cancelDownload(it.id) } },
                onFileInfo = page::openFileInfo,
                cardModifier = Modifier
                    .tvFocusItem(layout.focusRegistry, "ep:${entry.id}")
                    .then(if (index == 0) Modifier.focusRequester(focus.firstEpisode) else Modifier),
                modifier = Modifier.padding(horizontal = layout.padding),
            )
        }
    }
}

@Composable
private fun SeasonHeader(
    show: Show,
    state: ShowDetailUiState,
    layout: DetailLayout,
    focus: EpisodeFocus,
    onOpenSeasons: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The rows of phones have space of their own above them.
            .then(if (layout.isTv) Modifier else Modifier.overlapNext(12.dp))
            .padding(horizontal = layout.padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.episodes),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        val season = state.seasons.find { it.seasonNumber == state.selectedSeasonNumber } ?: state.seasons.firstOrNull()
        if (season != null) {
            val hasOthers = state.seasons.size > 1
            AdaptiveChip(
                label = season.displayName(show.name).asString(),
                selected = false,
                trailingIcon = if (hasOthers) R.drawable.ic_keyboard_arrow_down else null,
                onClick = { if (hasOthers) onOpenSeasons() },
                modifier = Modifier
                    .focusRequester(focus.season)
                    .tvFocusItem(layout.focusRegistry, FOCUS_SEASON),
            )
        }
    }
}

/** Takes up [distance] less than its height, for what comes next to start that much earlier. */
private fun Modifier.overlapNext(distance: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height - distance.roundToPx()).coerceAtLeast(0)) { placeable.place(0, 0) }
}

/** Takes TV focus from the hero's buttons down to the episodes, wherever those are on the page. */
@Stable
internal class EpisodeFocus(private val listState: LazyListState, private val scope: CoroutineScope) {
    val season = FocusRequester()
    val firstEpisode = FocusRequester()

    /** Down was pressed on Play before there were episodes to go to. */
    var isAwaitingEpisodes = false

    fun toFirstEpisode(listIndex: Int) {
        if (focusFirstEpisode()) return
        // Too far down to have been laid out yet.
        scope.launch {
            listState.scrollToItem(listIndex)
            withFrameNanos { }
            focusFirstEpisode()
        }
    }

    private fun focusFirstEpisode() = runCatching { firstEpisode.requestFocus() }.getOrDefault(false)
}

@Composable
internal fun rememberEpisodeFocus(show: Show, state: ShowDetailUiState, listState: LazyListState): EpisodeFocus {
    val scope = rememberCoroutineScope()
    val focus = remember(listState, scope) { EpisodeFocus(listState, scope) }
    LaunchedEffect(state.isLoadingEntries) {
        if (state.isLoadingEntries || !focus.isAwaitingEpisodes) return@LaunchedEffect
        focus.isAwaitingEpisodes = false
        if (state.entries.isNotEmpty()) {
            withFrameNanos { }
            focus.toFirstEpisode(show.firstEpisodeIndex)
        }
    }
    return focus
}

/** Makes Down jump from Play to the first episode, past the season between them, or do so once it loads. */
internal fun Modifier.downToFirstEpisode(show: Show, state: ShowDetailUiState, focus: EpisodeFocus): Modifier =
    onFocusChanged { if (!it.hasFocus) focus.isAwaitingEpisodes = false }
        .onPreviewKeyEvent { event ->
            val hasEpisodes = state.entries.isNotEmpty()
            val isDown = event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown
            if (!isDown || !hasEpisodes && !state.isLoadingEntries) return@onPreviewKeyEvent false
            if (event.nativeKeyEvent.repeatCount == 0) {
                if (hasEpisodes) focus.toFirstEpisode(show.firstEpisodeIndex) else focus.isAwaitingEpisodes = true
            }
            true
        }

/** Where the episodes start in the page: after the hero, the overview if any, and the season. */
private val Show.firstEpisodeIndex: Int get() = if (hasOverview) 3 else 2

private const val FOCUS_SEASON = "season"
