package dev.valonso.vyoo.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.AiringStatus
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibraryKindFilter
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.AdaptiveSheet
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.genreLabel
import kotlinx.coroutines.launch

/** Every filter of the library, applied as they are picked. Watch status only means something when signed in. */
@Composable
internal fun LibraryFiltersSheet(
    filters: LibraryFilters,
    isSignedIn: Boolean,
    onChange: (LibraryFilters) -> Unit,
    onDismiss: () -> Unit,
) = AdaptiveSheet(onDismiss, tvWidth = 440.dp) {
    val isTv = LocalIsTv.current
    val listState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(isTv) {
        if (isTv) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
    }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.filters),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (filters.activeCount > 0) {
                AdaptiveChip(
                    label = stringResource(R.string.clear),
                    selected = false,
                    onClick = {
                        scope.launch {
                            // This chip goes away once cleared: move focus off it first.
                            if (isTv) {
                                listState.scrollToItem(0)
                                withFrameNanos { }
                                runCatching { firstFocus.requestFocus() }
                            }
                            onChange(LibraryFilters())
                        }
                    },
                )
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("kind") {
                ChipGroup(stringResource(R.string.type)) {
                    LibraryKindFilter.entries.forEachIndexed { index, kind ->
                        AdaptiveChip(
                            label = stringResource(kind.label),
                            selected = filters.kindFilter == kind,
                            onClick = { onChange(filters.copy(kindFilter = kind)) },
                            modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        )
                    }
                }
            }
            if (isSignedIn) {
                item("watch_status") {
                    ChipGroup(stringResource(R.string.watch_status)) {
                        AnyChip(filters.watchStatus) { onChange(filters.copy(watchStatus = null)) }
                        WatchStatusValue.entries.forEach { status ->
                            AdaptiveChip(
                                label = stringResource(status.label),
                                selected = filters.watchStatus == status,
                                onClick = { onChange(filters.toggleWatchStatus(status)) },
                            )
                        }
                    }
                }
            }
            item("airing_status") {
                ChipGroup(stringResource(R.string.status)) {
                    AnyChip(filters.airingStatus) { onChange(filters.copy(airingStatus = null)) }
                    AiringStatus.entries.forEach { status ->
                        AdaptiveChip(
                            label = stringResource(status.label),
                            selected = filters.airingStatus == status,
                            onClick = { onChange(filters.toggleAiringStatus(status)) },
                        )
                    }
                }
            }
            item("rating") {
                ChipGroup(stringResource(R.string.minimum_tmdb_score)) {
                    AnyChip(filters.minRating) { onChange(filters.copy(minRating = null)) }
                    LibraryFilters.MIN_RATING_OPTIONS.forEach { (score, label) ->
                        AdaptiveChip(
                            label = label,
                            selected = filters.minRating == score,
                            onClick = { onChange(filters.toggleMinRating(score)) },
                        )
                    }
                }
            }
            item("availability") {
                ChipGroup(stringResource(R.string.availability)) {
                    AdaptiveChip(
                        label = stringResource(R.string.available_only),
                        selected = filters.availableOnly,
                        onClick = { onChange(filters.copy(availableOnly = !filters.availableOnly)) },
                    )
                }
            }
            item("genres") {
                val count = filters.genres.size
                ChipGroup(if (count > 1) stringResource(R.string.genres_must_match_all, count) else stringResource(R.string.genres)) {
                    LibraryFilters.ALL_GENRES.forEach { genre ->
                        AdaptiveChip(
                            label = genreLabel(genre).asString(),
                            selected = genre in filters.genres,
                            onClick = { onChange(filters.toggleGenre(genre)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnyChip(current: Any?, onClick: () -> Unit) =
    AdaptiveChip(label = stringResource(R.string.filter_any), selected = current == null, onClick = onClick)

@Composable
private fun ChipGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}
