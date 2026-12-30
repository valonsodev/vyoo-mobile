package dev.valonso.vyoo.ui.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.ArtworkPageHeader
import dev.valonso.vyoo.ui.components.CardGrid
import dev.valonso.vyoo.ui.components.LoadMoreEffect
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.fullWidthItem
import dev.valonso.vyoo.ui.components.pagingFooter
import dev.valonso.vyoo.ui.components.rememberTvFocusRegistry
import dev.valonso.vyoo.ui.components.showPosters
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.library.KindChip
import dev.valonso.vyoo.ui.library.SortChip
import dev.valonso.vyoo.util.asString

/** A studio, and the titles it made. */
@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shows by viewModel.shows.state.collectAsStateWithLifecycle()
    val artwork = LocalArtwork.current
    val focusRegistry = rememberTvFocusRegistry()

    DetailPage(
        content = state.studio,
        isLoading = state.isLoading,
        isOffline = state.isOffline,
        error = state.errorMessage?.asString(),
        errorTitle = stringResource(R.string.couldnt_load_studio),
        focusRegistry = focusRegistry,
        onRetry = viewModel::load,
        onBack = onBack,
    ) { studio ->
        val gridState = rememberLazyGridState()
        LoadMoreEffect(gridState, viewModel.shows)
        CardGrid(state = gridState, topPadding = 0.dp, bottomPadding = detailPageBottomPadding) {
            fullWidthItem("studio_header") {
                ArtworkPageHeader(
                    backdropUrl = remember(artwork, shows.items) {
                        shows.items.firstNotNullOfOrNull { artwork.backdrop(it, ImageQuality.HIGH) }
                    },
                    title = studio.name,
                    subtitle = stringResource(R.string.studio),
                    onBack = onBack,
                    backModifier = Modifier.tvFocusItem(focusRegistry, "back"),
                )
            }
            fullWidthItem("studio_controls") {
                LazyRow(contentPadding = PaddingValues(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item("kind") {
                        KindChip(state.kindFilter, viewModel::setKindFilter, Modifier.tvFocusItem(focusRegistry, "kind"))
                    }
                    item("sort") { SortChip(state.sort, viewModel::setSort, Modifier.tvFocusItem(focusRegistry, "sort")) }
                }
            }
            val error = shows.error
            when {
                shows.isInitialLoading -> fullWidthItem("loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    }
                }
                shows.items.isNotEmpty() -> {
                    showPosters(shows.items, "title", focusRegistry, onOpen = { onOpenShow(it.kind, it.slug) })
                    pagingFooter(shows, onRetry = viewModel.shows::retry)
                }
                error != null -> fullWidthItem("error") {
                    StateMessagePanel(
                        title = stringResource(R.string.could_not_load_studio_titles),
                        body = error.asString(),
                        actionLabel = stringResource(R.string.retry),
                        onAction = viewModel::reloadShows,
                    )
                }
                else -> fullWidthItem("empty") {
                    StateMessagePanel(
                        stringResource(R.string.no_matching_titles),
                        stringResource(R.string.nothing_from_matches_this_filter, studio.name),
                    )
                }
            }
        }
    }
}
