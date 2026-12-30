package dev.valonso.vyoo.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.LibraryKindFilter
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.AdaptiveSelectionSheet
import dev.valonso.vyoo.ui.components.SelectionOption
import dev.valonso.vyoo.util.textOf

/** Opens the filters, showing how many are set. */
@Composable
internal fun FiltersChip(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) = AdaptiveChip(
    label = if (count == 0) stringResource(R.string.filters) else stringResource(R.string.filters_with_count, count),
    selected = count > 0,
    trailingIcon = R.drawable.ic_tune,
    onClick = onClick,
    modifier = modifier,
)

@Composable
internal fun KindChip(selected: LibraryKindFilter, onSelect: (LibraryKindFilter) -> Unit, modifier: Modifier = Modifier) =
    PickerChip(
        label = if (selected == LibraryKindFilter.ALL) stringResource(R.string.type) else stringResource(selected.label),
        title = stringResource(R.string.type),
        options = LibraryKindFilter.entries,
        selected = selected,
        default = LibraryKindFilter.ALL,
        optionLabel = { it.label },
        onSelect = onSelect,
        modifier = modifier,
    )

@Composable
internal fun SortChip(selected: LibrarySort, onSelect: (LibrarySort) -> Unit, modifier: Modifier = Modifier) = PickerChip(
    label = stringResource(selected.label),
    title = stringResource(R.string.sort_by),
    options = LibrarySort.entries,
    selected = selected,
    default = LibrarySort.RECENTLY_ADDED,
    optionLabel = { it.label },
    onSelect = onSelect,
    modifier = modifier,
)

/** A chip that opens a sheet to pick one of [options], highlighted when it isn't [default]. */
@Composable
private fun <T> PickerChip(
    label: String,
    title: String,
    options: List<T>,
    selected: T,
    default: T,
    optionLabel: (T) -> Int,
    onSelect: (T) -> Unit,
    modifier: Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    AdaptiveChip(
        label = label,
        selected = selected != default,
        trailingIcon = R.drawable.ic_keyboard_arrow_down,
        onClick = { isOpen = true },
        modifier = modifier,
    )
    if (isOpen) {
        AdaptiveSelectionSheet(
            title = title,
            options = options.map { option ->
                SelectionOption(textOf(optionLabel(option)), option == selected) {
                    isOpen = false
                    onSelect(option)
                }
            },
            onDismiss = { isOpen = false },
        )
    }
}
