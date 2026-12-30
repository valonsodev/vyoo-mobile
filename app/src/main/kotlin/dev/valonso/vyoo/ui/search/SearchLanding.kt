package dev.valonso.vyoo.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.ArtworkImage
import dev.valonso.vyoo.ui.components.CardGrid
import dev.valonso.vyoo.ui.components.SectionHeader
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.fullWidthItem
import dev.valonso.vyoo.ui.components.rememberShimmer
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.genreLabel

/** What there is before anything is searched for: the last searches, and genres to browse, null while they load. */
@Composable
internal fun SearchLanding(
    recentSearches: List<String>,
    genres: List<GenreTile>?,
    onSearch: (String) -> Unit,
    onForget: (String) -> Unit,
    onForgetAll: () -> Unit,
    onOpenGenre: (String) -> Unit,
    bottomInset: Dp,
    focusRegistry: TvFocusRegistry?,
) {
    val isTv = LocalIsTv.current
    val gridState = rememberLazyGridState()
    val keyboard = LocalSoftwareKeyboardController.current
    // Looking further down is browsing, not typing.
    LaunchedEffect(gridState.isScrollInProgress) { if (gridState.isScrollInProgress) keyboard?.hide() }
    val shimmer = if (genres == null) rememberShimmer() else null
    CardGrid(
        state = gridState,
        minCell = if (isTv) 158.dp else 150.dp,
        bottomPadding = (if (isTv) 64.dp else 20.dp) + bottomInset,
    ) {
        if (isTv && recentSearches.isNotEmpty()) {
            fullWidthItem("recent") { RecentSearchChips(recentSearches, onSearch, onForgetAll, focusRegistry) }
        } else if (recentSearches.isNotEmpty()) {
            fullWidthItem("recent_header") { SectionHeader(stringResource(R.string.recent), actionLabel = stringResource(R.string.clear), onAction = onForgetAll) }
            // One item, for the rows not to be as far apart as the tiles.
            fullWidthItem("recent") {
                Column {
                    recentSearches.forEach { RecentSearch(it, onClick = { onSearch(it) }, onForget = { onForget(it) }) }
                }
            }
        }
        if (shimmer != null) {
            fullWidthItem("genres_header") { SectionHeader(stringResource(R.string.browse_by_genre)) }
            items(GENRE_PLACEHOLDERS) {
                Box(Modifier.fillMaxWidth().height(GENRE_CARD_HEIGHT).clip(RoundedCornerShape(3.dp)).drawBehind(shimmer))
            }
        } else if (!genres.isNullOrEmpty()) {
            fullWidthItem("genres_header") { SectionHeader(stringResource(R.string.browse_by_genre)) }
            items(genres, key = { it.genre }) { tile ->
                GenreCard(
                    tile = tile,
                    onClick = { onOpenGenre(tile.genre) },
                    modifier = Modifier.tvFocusItem(focusRegistry, genreFocusKey(tile.genre)),
                )
            }
        }
    }
}

private val GENRE_CARD_HEIGHT = 92.dp
private const val GENRE_PLACEHOLDERS = 12

internal fun genreFocusKey(genre: String): String = "search_genre:$genre"

/** On TV, side by side: a list of them would put the genres too many presses away. */
@Composable
private fun RecentSearchChips(
    searches: List<String>,
    onSearch: (String) -> Unit,
    onForgetAll: () -> Unit,
    focusRegistry: TvFocusRegistry?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(stringResource(R.string.recent))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(searches, key = { it }) { search ->
                AdaptiveChip(
                    label = search,
                    selected = false,
                    onClick = { onSearch(search) },
                    modifier = Modifier.tvFocusItem(focusRegistry, "search_recent:$search"),
                )
            }
            item("clear") {
                AdaptiveChip(stringResource(R.string.clear), selected = false, trailingIcon = R.drawable.ic_close, onClick = {
                    // The chips are about to go: leave the focus next to where they were.
                    focusRegistry?.focus(FILTERS_KEY)
                    onForgetAll()
                })
            }
        }
    }
}

@Composable
private fun RecentSearch(query: String, onClick: () -> Unit, onForget: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(R.drawable.ic_history), contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
        Text(
            text = query,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onForget) {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.forget_search, query),
                tint = muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun GenreCard(tile: GenreTile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = genreLabel(tile.genre)
    AdaptiveFocusCard(onClick = onClick, focusedScale = 1.04f, modifier = modifier.fillMaxWidth().height(GENRE_CARD_HEIGHT)) {
        Box(Modifier.fillMaxSize()) {
            // Without artwork, the name below is enough.
            LocalArtwork.current.backdrop(tile.show, ImageQuality.LOW)?.let {
                ArtworkImage(it, contentDescription = null, fallbackTitle = "")
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, VyooColors.Background.copy(alpha = 0.9f)))),
            )
            Text(
                text = label.asString(),
                style = MaterialTheme.typography.titleMedium,
                color = VyooColors.TextOnMedia,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}
