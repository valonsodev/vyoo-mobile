package dev.valonso.vyoo.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString

/** One choice of an [AdaptiveSelectionSheet]. */
data class SelectionOption(val label: UiText, val selected: Boolean, val onSelect: () -> Unit)

/**
 * A list of choices, focused on the selected one on TV. Picking one only runs its
 * [SelectionOption.onSelect]: closing the sheet is up to the caller.
 */
@Composable
fun AdaptiveSelectionSheet(title: String, options: List<SelectionOption>, onDismiss: () -> Unit) {
    AdaptiveSheet(onDismiss) { SelectionList(title, options) }
}

/** A side sheet on TV, a bottom sheet on phones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptiveSheet(onDismiss: () -> Unit, tvWidth: Dp = 380.dp, content: @Composable () -> Unit) {
    if (LocalIsTv.current) {
        TvSideSheet(onDismiss = onDismiss, width = tvWidth, content = content)
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            content()
        }
    }
}

@Composable
private fun SelectionList(title: String, options: List<SelectionOption>) {
    val isTv = LocalIsTv.current
    val haptic = rememberHapticAction()
    val selectedFocus = remember { FocusRequester() }
    val selectedIndex = options.indexOfFirst { it.selected }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = if (isTv) selectedIndex else 0)
    LaunchedEffect(isTv, selectedIndex, options.size) {
        if (isTv && options.isNotEmpty()) {
            listState.scrollToItem(selectedIndex)
            withFrameNanos { }
            runCatching { selectedFocus.requestFocus() }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isTv) Modifier else Modifier.navigationBarsPadding())
            .padding(bottom = 12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = if (isTv) 10.dp else 0.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 2.dp else 0.dp),
        ) {
            itemsIndexed(options) { index, option ->
                SheetOptionRow(
                    label = option.label.asString(),
                    selected = option.selected,
                    modifier = if (index == selectedIndex) Modifier.focusRequester(selectedFocus) else Modifier,
                    onClick = {
                        haptic(HapticFeedbackConstants.CLOCK_TICK)
                        option.onSelect()
                    },
                )
            }
        }
    }
}

/** A choice with its radio mark, in a sheet. */
@Composable
internal fun SheetOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    if (LocalIsTv.current) {
        TvRowSurface(onClick, modifier.semantics { this.selected = selected }) {
            SheetOptionContent(label, selected, horizontalPadding = 12.dp, trailing)
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent)
                .selectable(selected, role = Role.RadioButton, onClick = onClick),
        ) {
            SheetOptionContent(label, selected, horizontalPadding = 20.dp, trailing)
        }
    }
}

@Composable
private fun SheetOptionContent(
    label: String,
    selected: Boolean,
    horizontalPadding: Dp,
    trailing: (@Composable () -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .border(
                    width = if (selected) 5.dp else 1.5.dp,
                    color = if (selected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.6f),
                    shape = CircleShape,
                ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.onSurface else colors.onSurface.copy(alpha = 0.85f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        trailing?.invoke()
    }
}
