package dev.valonso.vyoo.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.RefreshWhileShown
import dev.valonso.vyoo.ui.components.ArtworkPageHeader
import dev.valonso.vyoo.ui.components.CardGrid
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.CenteredSpinner
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.EntryLandscapeCard
import dev.valonso.vyoo.ui.components.FocusableMessage
import dev.valonso.vyoo.ui.components.LoadMoreEffect
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.fullWidthItem
import dev.valonso.vyoo.ui.components.pagingFooter
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.navigation.PlayVideo
import dev.valonso.vyoo.ui.navigation.playOrOpen
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString

private const val FIRST_FOCUS_KEY = "hist_first"

/** What the user watched, last first. [onBack] is null where there is no page to go back to. */
@Composable
fun HistoryScreen(
    onBack: (() -> Unit)?,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onPlayVideo: PlayVideo,
    viewModel: HistoryViewModel = graphViewModel { historyViewModel() },
    focusRegistry: TvFocusRegistry? = null,
    allowFocusRestore: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val entries by viewModel.entries.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    val artwork = LocalArtwork.current
    val gridState = rememberLazyGridState()
    RefreshWhileShown(viewModel, viewModel::refreshWhileShown)

    DefaultFocusEffect(focusRegistry, FIRST_FOCUS_KEY)
    LaunchedEffect(isTv, entries.isInitialLoading) {
        if (isTv && !entries.isInitialLoading && allowFocusRestore) {
            withFrameNanos { }
            focusRegistry?.restoreFocus(FIRST_FOCUS_KEY)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val error = entries.error
        when {
            state.isOffline ->
                FocusableMessage(
                    stringResource(R.string.history_is_offline),
                    stringResource(R.string.turn_off_offline_mode_to_browse_your),
                    focusRegistry,
                    FIRST_FOCUS_KEY,
                )
            !state.isSignedIn ->
                FocusableMessage(
                    stringResource(R.string.no_history_for_guests),
                    stringResource(R.string.sign_in_to_an_account_to_keep),
                    focusRegistry,
                    FIRST_FOCUS_KEY,
                )
            entries.isInitialLoading -> CenteredSpinner()
            entries.items.isEmpty() && error != null -> CenteredMessage(
                title = stringResource(R.string.couldnt_load_watch_history),
                body = error.asString(),
                actionLabel = stringResource(R.string.try_again),
                onAction = viewModel::reload,
                actionModifier = Modifier.tvFocusItem(focusRegistry, FIRST_FOCUS_KEY),
                requestActionFocus = allowFocusRestore,
            )
            else -> {
                // As a page of its own, nothing else keeps the grid off the navigation bar.
                val navigationBar = if (onBack == null) 0.dp else {
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                }
                val cardWidth = if (isTv) 268.dp else 200.dp
                LoadMoreEffect(gridState, viewModel.entries)
                CardGrid(
                    state = gridState,
                    minCell = cardWidth,
                    topPadding = 0.dp,
                    bottomPadding = (if (isTv) 64.dp else 40.dp) + navigationBar,
                ) {
                    fullWidthItem("history_header") {
                        ArtworkPageHeader(
                            backdropUrl = entries.items.firstOrNull()?.let { artwork.thumbnail(it, ImageQuality.HIGH) },
                            title = stringResource(R.string.watch_history),
                            subtitle = stringResource(if (entries.items.isEmpty()) R.string.nothing_watched_yet else R.string.recently_watched),
                            onBack = onBack,
                        )
                    }
                    if (entries.items.isEmpty()) {
                        fullWidthItem("history_empty") {
                            StateMessagePanel(
                                title = stringResource(R.string.no_watch_history_yet),
                                body = stringResource(R.string.titles_you_watch_will_appear_here),
                                modifier = Modifier
                                    .tvFocusItem(focusRegistry, FIRST_FOCUS_KEY)
                                    .then(if (isTv) Modifier.focusable() else Modifier),
                            )
                        }
                    }
                    itemsIndexed(
                        entries.items,
                        key = { _, entry -> "${entry.id}_${entry.progress?.playedDate}" },
                        contentType = { _, _ -> "entry" },
                    ) { index, entry ->
                        EntryLandscapeCard(
                            entry = entry,
                            thumbnailUrl = artwork.thumbnail(entry, if (isTv) ImageQuality.MEDIUM else ImageQuality.LOW),
                            width = cardWidth,
                            onClick = { entry.playOrOpen(onPlayVideo, onOpenShow) },
                            modifier = Modifier.tvFocusItem(
                                focusRegistry,
                                if (index == 0) FIRST_FOCUS_KEY else "hist:${entry.id}_$index",
                            ),
                        )
                    }
                    pagingFooter(entries, onRetry = viewModel.entries::retry)
                }
            }
        }
    }
}
