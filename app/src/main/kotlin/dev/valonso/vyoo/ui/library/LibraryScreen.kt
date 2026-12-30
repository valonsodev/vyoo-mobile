package dev.valonso.vyoo.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.RefreshWhileShown
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.FocusableMessage
import dev.valonso.vyoo.ui.components.RandomTitleButton
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.theme.LocalIsTv

@Composable
fun LibraryScreen(
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    viewModel: LibraryViewModel = graphViewModel { libraryViewModel() },
    focusRegistry: TvFocusRegistry? = null,
    allowFocusRestore: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshWhileShown(viewModel, viewModel::refreshWhileShown)

    if (state.isOffline) {
        DefaultFocusEffect(focusRegistry, "offline")
        FocusableMessage(
            stringResource(R.string.library_is_offline),
            stringResource(R.string.turn_off_offline_mode_to_browse_your),
            focusRegistry,
            "offline",
        )
        return
    }

    var showFilters by remember { mutableStateOf(false) }
    ShowGridPage(
        shows = viewModel.shows,
        // Another query is another list: it starts from the top.
        gridState = key(state.showCollectionItems, state.sort, state.filters) { rememberLazyGridState() },
        focusPrefix = "lib_show",
        firstChipKey = "lib_kind",
        errorTitle = stringResource(R.string.could_not_load_library),
        onReload = viewModel::reload,
        onOpen = { onOpenShow(it.kind, it.slug) },
        focusRegistry = focusRegistry,
        allowFocusRestore = allowFocusRestore,
        empty = {
            if (state.filters.activeCount > 0) {
                CenteredMessage(
                    title = stringResource(R.string.no_matching_titles),
                    body = stringResource(R.string.try_clearing_your_filters),
                    actionLabel = stringResource(R.string.reset_filters),
                    onAction = { viewModel.setFilters(LibraryFilters()) },
                )
            } else {
                CenteredMessage(stringResource(R.string.no_matching_titles), stringResource(R.string.this_library_has_no_titles))
            }
        },
    ) { chipRegistry, firstChipFocus ->
        LibraryToolbar(
            state = state,
            onSort = viewModel::setSort,
            onFilter = viewModel::setFilters,
            onOpenFilters = { showFilters = true },
            pickRandom = viewModel::randomShow,
            onOpenShow = { onOpenShow(it.kind, it.slug) },
            firstChipFocus = firstChipFocus,
            focusRegistry = chipRegistry,
        )
    }

    if (showFilters) {
        LibraryFiltersSheet(
            filters = state.filters,
            isSignedIn = state.isSignedIn,
            onChange = viewModel::setFilters,
            onDismiss = { showFilters = false },
        )
    }
}

@Composable
private fun LibraryToolbar(
    state: LibraryUiState,
    onSort: (LibrarySort) -> Unit,
    onFilter: (LibraryFilters) -> Unit,
    onOpenFilters: () -> Unit,
    pickRandom: suspend () -> Show,
    onOpenShow: (Show) -> Unit,
    firstChipFocus: FocusRequester,
    focusRegistry: TvFocusRegistry?,
) {
    val filters = state.filters
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = pagePadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isNarrow()) {
            FiltersChip(filters.activeCount, onOpenFilters)
            SortChip(state.sort, onSort)
            Spacer(Modifier.weight(1f))
        } else {
            LazyRow(
                modifier = Modifier.weight(1f),
                // Room for the focus highlight, which the row would clip.
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item("kind") {
                    KindChip(
                        selected = filters.kindFilter,
                        onSelect = { onFilter(filters.copy(kindFilter = it)) },
                        modifier = Modifier.focusRequester(firstChipFocus).tvFocusItem(focusRegistry, "lib_kind"),
                    )
                }
                item("sort") { SortChip(state.sort, onSort, Modifier.tvFocusItem(focusRegistry, "lib_sort")) }
                item("filters") {
                    FiltersChip(filters.extraFilterCount, onOpenFilters, Modifier.tvFocusItem(focusRegistry, "lib_filters"))
                }
                item("available") {
                    AdaptiveChip(
                        label = stringResource(R.string.available),
                        selected = filters.availableOnly,
                        onClick = { onFilter(filters.copy(availableOnly = !filters.availableOnly)) },
                        modifier = Modifier.tvFocusItem(focusRegistry, "lib_available"),
                    )
                }
            }
        }
        RandomTitleButton(pickRandom, onOpenShow, Modifier.tvFocusItem(focusRegistry, "lib_random"), size = 38.dp)
    }
}

/** Whether only the most used chips fit in the toolbar. */
@Composable
private fun isNarrow(): Boolean = !LocalIsTv.current && LocalWindowInfo.current.containerDpSize.width < 600.dp
