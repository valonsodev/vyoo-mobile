package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.Paged
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString

/** Space between a page's content and the sides of the screen. */
val pagePadding: Dp
    @Composable get() = if (LocalIsTv.current) 36.dp else 16.dp

/** The narrowest a poster gets in a grid. */
val posterWidth: Dp
    @Composable get() = if (LocalIsTv.current) 154.dp else 114.dp

/** A grid of cards at least [minCell] wide, spaced as every page does. */
@Composable
fun CardGrid(
    state: LazyGridState = rememberLazyGridState(),
    minCell: Dp = posterWidth,
    topPadding: Dp = 8.dp,
    bottomPadding: Dp = if (LocalIsTv.current) 64.dp else 16.dp,
    userScrollEnabled: Boolean = true,
    content: LazyGridScope.() -> Unit,
) {
    val isTv = LocalIsTv.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minCell),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = pagePadding, end = pagePadding, top = topPadding, bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isTv) 22.dp else 16.dp),
        userScrollEnabled = userScrollEnabled,
        content = content,
    )
}

/** An item as wide as the grid. */
fun LazyGridScope.fullWidthItem(key: Any? = null, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** The posters of [shows], remembered by [focusRegistry] as `<focusPrefix>:<show id>`. */
fun LazyGridScope.showPosters(
    shows: List<Show>,
    focusPrefix: String,
    focusRegistry: TvFocusRegistry?,
    onOpen: (Show) -> Unit,
    titleMaxLines: Int = 1,
    cardModifier: (index: Int) -> Modifier = { Modifier },
) = itemsIndexed(shows, key = { _, show -> show.id }, contentType = { _, _ -> "poster" }) { index, show ->
    ShowPosterCard(
        show = show,
        posterUrl = LocalArtwork.current.poster(show),
        onClick = { onOpen(show) },
        width = posterWidth,
        titleMaxLines = titleMaxLines,
        modifier = Modifier.tvFocusItem(focusRegistry, "$focusPrefix:${show.id}"),
        cardModifier = cardModifier(index),
    )
}

/** What follows the items of [paged]: a spinner while more load, or a way to try again if that failed. */
fun LazyGridScope.pagingFooter(paged: Paged<*>, onRetry: () -> Unit) {
    if (paged.items.isEmpty()) return
    if (paged.isLoadingMore) {
        fullWidthItem("loading_more") {
            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp))
            }
        }
    } else if (paged.error != null) {
        fullWidthItem("load_error") {
            StateMessagePanel(
                title = stringResource(R.string.could_not_load_more_titles),
                body = paged.error.asString(),
                actionLabel = stringResource(R.string.retry),
                onAction = onRetry,
            )
        }
    }
}

/** Loads the next page as the end of what is loaded comes near. After a failure, only the user does. */
@Composable
fun LoadMoreEffect(gridState: LazyGridState, list: PagedList<*>) {
    val paged by list.state.collectAsStateWithLifecycle()
    val isNearEnd by remember(gridState) {
        derivedStateOf {
            val layout = gridState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layout.totalItemsCount - LOAD_MORE_DISTANCE
        }
    }
    if (isNearEnd && paged.canLoadMore && paged.error == null) {
        LaunchedEffect(paged.next) { list.loadMore() }
    }
}

/**
 * Keeps a list that is at its start there when [items] change. By itself it follows the item that was
 * first, leaving the ones that come in before it out of sight.
 */
@Composable
fun StayAtStartEffect(state: LazyListState, items: List<*>) = DisposableEffect(state, items) {
    if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) state.requestScrollToItem(0)
    onDispose { }
}

@Composable
fun StayAtStartEffect(state: LazyGridState, items: List<*>) = DisposableEffect(state, items) {
    if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) state.requestScrollToItem(0)
    onDispose { }
}

/**
 * On TV, puts focus back on the card it was on, or on [fallbackKey] the first time and when that card
 * is gone. Cards are the items registered as `<focusPrefix>:<id>`, for one of [ids].
 */
@Composable
fun RestoreGridFocus(
    focusRegistry: TvFocusRegistry?,
    gridState: LazyGridState,
    focusPrefix: String,
    ids: List<String>,
    fallbackKey: String,
    enabled: Boolean,
) {
    if (focusRegistry == null || !LocalIsTv.current) return
    LaunchedEffect(focusRegistry, ids, fallbackKey, enabled) {
        if (!enabled) return@LaunchedEffect
        withFrameNanos { }
        val previous = focusRegistry.lastFocusedKey
        val isGone = previous != null && previous.startsWith("$focusPrefix:") && previous.substringAfter(':') !in ids
        if (isGone) {
            gridState.scrollToItem(0)
            withFrameNanos { }
        }
        if (isGone || previous == null) focusRegistry.focus(fallbackKey) else focusRegistry.restoreFocus(fallbackKey)
    }
}

private const val LOAD_MORE_DISTANCE = 9
