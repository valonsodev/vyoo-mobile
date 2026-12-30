package dev.valonso.vyoo.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.components.CardGrid
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.LoadMoreEffect
import dev.valonso.vyoo.ui.components.PosterGridSkeleton
import dev.valonso.vyoo.ui.components.RestoreGridFocus
import dev.valonso.vyoo.ui.components.StayAtStartEffect
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.pagingFooter
import dev.valonso.vyoo.ui.components.showPosters
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString

/**
 * The posters of [shows] below a [toolbar], or [empty] when there are none. The toolbar gets where to
 * register its focus, and a requester for its first chip, whose key in the registry is [firstChipKey].
 */
@Composable
internal fun ShowGridPage(
    shows: PagedList<Show>,
    gridState: LazyGridState,
    focusPrefix: String,
    firstChipKey: String,
    errorTitle: String,
    onReload: () -> Unit,
    onOpen: (Show) -> Unit,
    focusRegistry: TvFocusRegistry?,
    allowFocusRestore: Boolean,
    empty: @Composable () -> Unit,
    toolbar: @Composable (focusRegistry: TvFocusRegistry?, firstChipFocus: FocusRequester) -> Unit,
) {
    val paged by shows.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    val firstChipFocus = remember { FocusRequester() }
    val firstKey = paged.items.firstOrNull()?.let { "$focusPrefix:${it.id}" } ?: firstChipKey
    DefaultFocusEffect(focusRegistry, firstKey)
    RestoreGridFocus(
        focusRegistry = focusRegistry,
        gridState = gridState,
        focusPrefix = focusPrefix,
        ids = remember(paged.items) { paged.items.map { it.id } },
        fallbackKey = firstKey,
        enabled = allowFocusRestore && !paged.isInitialLoading,
    )

    Column(Modifier.fillMaxSize()) {
        // Not a place to go back to while the cards that had focus are still loading.
        toolbar(focusRegistry.takeUnless { paged.isInitialLoading }, firstChipFocus)
        val error = paged.error
        when {
            paged.isInitialLoading -> PosterGridSkeleton()
            paged.items.isNotEmpty() -> {
                StayAtStartEffect(gridState, paged.items)
                LoadMoreEffect(gridState, shows)
                CardGrid(state = gridState) {
                    showPosters(
                        shows = paged.items,
                        focusPrefix = focusPrefix,
                        focusRegistry = focusRegistry,
                        onOpen = onOpen,
                        // Up from the first card goes to the first chip, not to the one that happens to be above.
                        cardModifier = { if (isTv && it == 0) Modifier.focusProperties { up = firstChipFocus } else Modifier },
                    )
                    pagingFooter(paged, onRetry = shows::retry)
                }
            }
            error != null -> CenteredMessage(errorTitle, error.asString(), stringResource(R.string.retry), onReload)
            else -> empty()
        }
    }
}
