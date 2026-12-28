package dev.valonso.vyoo.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.RefreshWhileShown
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.FocusableMessage
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.theme.LocalIsTv

@Composable
fun WatchlistScreen(
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onOpenHistory: () -> Unit,
    viewModel: WatchlistViewModel = graphViewModel { watchlistViewModel() },
    focusRegistry: TvFocusRegistry? = null,
    allowFocusRestore: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshWhileShown(viewModel, viewModel::refreshWhileShown)

    if (state.isOffline || !state.isSignedIn) {
        DefaultFocusEffect(focusRegistry, UNAVAILABLE_KEY)
        if (state.isOffline) {
            FocusableMessage("Watchlist is offline", "Turn off offline mode to browse your server.", focusRegistry, UNAVAILABLE_KEY)
        } else {
            FocusableMessage("No watchlist for guests", "Sign in to an account to keep one.", focusRegistry, UNAVAILABLE_KEY)
        }
        return
    }

    ShowGridPage(
        shows = viewModel.shows,
        // Another status is another list: it starts from the top.
        gridState = key(state.selectedStatus) { rememberLazyGridState() },
        focusPrefix = "wl_show",
        firstChipKey = "wl_all",
        errorTitle = "Watchlist unavailable",
        onReload = viewModel::reload,
        onOpen = { onOpenShow(it.kind, it.slug) },
        focusRegistry = focusRegistry,
        allowFocusRestore = allowFocusRestore,
        empty = {
            CenteredMessage(
                title = "Nothing in your watchlist",
                body = "Mark movies or shows as Watching, Plan to watch, or Completed on any detail page.",
            )
        },
    ) { chipRegistry, firstChipFocus ->
        StatusChips(state.selectedStatus, viewModel::selectStatus, onOpenHistory, firstChipFocus, chipRegistry)
    }
}

@Composable
private fun StatusChips(
    selected: WatchStatusValue?,
    onSelect: (WatchStatusValue?) -> Unit,
    onOpenHistory: () -> Unit,
    firstChipFocus: FocusRequester,
    focusRegistry: TvFocusRegistry?,
) {
    val isTv = LocalIsTv.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = pagePadding, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("all") {
            AdaptiveChip(
                label = "All",
                selected = selected == null,
                onClick = { onSelect(null) },
                modifier = Modifier.focusRequester(firstChipFocus).tvFocusItem(focusRegistry, "wl_all"),
            )
        }
        items(WatchStatusValue.entries, key = { it.name }) { status ->
            AdaptiveChip(
                label = status.label,
                selected = selected == status,
                onClick = { onSelect(status) },
                modifier = Modifier.tvFocusItem(focusRegistry, "wl_${status.name}"),
            )
        }
        // On TV, history has its own place in the sidebar.
        if (!isTv) item("history") { AdaptiveChip(label = "History", selected = false, onClick = onOpenHistory) }
    }
}

private const val UNAVAILABLE_KEY = "unavailable"
