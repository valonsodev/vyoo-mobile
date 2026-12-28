package dev.valonso.vyoo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv

/**
 * A titled row of cards. On TV, its title lights up while focus is in it.
 *
 * [itemKey] tells the items apart, and is what [focusRegistry] remembers them by. [onFocused] gets the
 * item focused and, unless that is the first one, how to go back to the start of the shelf.
 */
@Composable
internal fun <T> Shelf(
    title: String,
    items: List<T>,
    itemKey: (index: Int, item: T) -> String,
    focusRegistry: TvFocusRegistry?,
    spacing: Dp,
    sidePadding: Dp = pagePadding,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onFocused: (item: T, backToStart: (suspend () -> Unit)?) -> Unit = { _, _ -> },
    card: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    val rowState = rememberLazyListState()
    StayAtStartEffect(rowState, items)
    var isFocused by remember { mutableStateOf(false) }
    val backToStart: suspend () -> Unit = {
        rowState.scrollToItem(0)
        withFrameNanos { }
        items.firstOrNull()?.let { focusRegistry?.focus(itemKey(0, it)) }
    }
    Column(
        modifier = Modifier.onFocusChanged { isFocused = it.hasFocus },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShelfHeader(title, isFocused, actionLabel, onAction, Modifier.padding(horizontal = sidePadding))
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = sidePadding, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            itemsIndexed(items, key = itemKey) { index, item ->
                card(
                    item,
                    Modifier.tvFocusItem(focusRegistry, itemKey(index, item)) {
                        onFocused(item, backToStart.takeIf { index > 0 })
                    },
                )
            }
        }
    }
}

/** On its own, so that the color changing recomposes nothing else. */
@Composable
private fun ShelfHeader(
    title: String,
    isFocused: Boolean,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val color by animateColorAsState(
        targetValue = when {
            !LocalIsTv.current -> MaterialTheme.colorScheme.onBackground
            isFocused -> VyooColors.TextOnMedia
            else -> VyooColors.TextMuted
        },
        animationSpec = tween(140),
        label = "shelfTitle",
    )
    SectionHeader(title, modifier, actionLabel, onAction, titleColor = color)
}
