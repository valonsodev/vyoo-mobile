package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor as TvLocalContentColor
import androidx.tv.material3.Surface as TvSurface
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv

/**
 * Bridges androidx.tv.material3.LocalContentColor into androidx.compose.material3.LocalContentColor
 * so Material 3 Text and Icon composables inside TvSurface inherit TV focus/selection colors cleanly.
 */
@Composable
fun BridgeTvContentColor(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides TvLocalContentColor.current,
        content = content,
    )
}

/**
 * Remembers the last focused item key on Android TV across both sidebar open/close AND
 * NavDisplay back-stack push/pop, so pressing Right from the sidebar or Back from a detail
 * screen returns focus directly to the exact card the user was on.
 */
@Stable
class TvFocusRegistry(
    private val savedKeyState: MutableState<String?>,
) {
    val lastFocusedKey: String? get() = savedKeyState.value
    var defaultKey: String? = null

    /** Grows with each item registered, so whoever waits for one knows to try again. */
    var registrationVersion by mutableIntStateOf(0)
        private set
    private val requesters = mutableMapOf<String, FocusRequester>()

    fun register(key: String, requester: FocusRequester) {
        requesters[key] = requester
        registrationVersion++
    }

    fun onItemFocused(key: String) {
        savedKeyState.value = key
    }

    fun focus(key: String): Boolean =
        runCatching { requesters[key]?.requestFocus() == true }.getOrDefault(false)

    fun restoreFocus(fallbackKey: String? = defaultKey): Boolean {
        val primary = savedKeyState.value?.let { requesters[it] }
        if (primary != null && runCatching { primary.requestFocus() }.getOrDefault(false)) {
            return true
        }
        val fallback = (fallbackKey ?: defaultKey)?.let { requesters[it] }
        if (fallback != null && runCatching { fallback.requestFocus() }.getOrDefault(false)) {
            return true
        }
        return false
    }

    fun release(key: String, requester: FocusRequester) {
        if (requesters[key] === requester) {
            requesters.remove(key)
        }
    }
}

@Composable
fun rememberTvFocusRegistry(vararg keys: Any?): TvFocusRegistry {
    val savedKey = rememberSaveable(*keys) { mutableStateOf<String?>(null) }
    return remember(*keys) { TvFocusRegistry(savedKey) }
}

@Composable
fun Modifier.tvFocusItem(
    registry: TvFocusRegistry?,
    key: String,
    onFocused: (() -> Unit)? = null,
): Modifier {
    if (!LocalIsTv.current || registry == null) return this
    val requester = remember(registry, key) { FocusRequester() }
    val latestOnFocused by rememberUpdatedState(onFocused)
    DisposableEffect(registry, key, requester) {
        registry.register(key, requester)
        onDispose { registry.release(key, requester) }
    }
    return this
        .focusRequester(requester)
        .onFocusChanged { state ->
            if (state.hasFocus) {
                registry.onItemFocused(key)
                latestOnFocused?.invoke()
            }
        }
}

/** Sets where focus goes when nothing in [registry] has had it yet. */
@Composable
fun DefaultFocusEffect(registry: TvFocusRegistry?, key: String) = SideEffect { registry?.defaultKey = key }

/**
 * [items] to show in a list where, on TV, the one with focus may go away. Focus on something that leaves
 * the screen ends up in the sidebar, so it is moved first, to an item that stays, and the list changes
 * after. It then goes to what took the place of the one that left. [key] is what [registry] knows items by.
 */
@Composable
internal fun <T> rememberListKeepingFocus(
    items: List<T>,
    registry: TvFocusRegistry?,
    enabled: Boolean,
    key: (T) -> String,
): List<T> {
    if (registry == null || !LocalIsTv.current) return items
    var shown by remember(registry) { mutableStateOf(items) }
    val canMoveFocus by rememberUpdatedState(enabled)
    LaunchedEffect(registry, items) {
        val index = shown.indexOfFirst { key(it) == registry.lastFocusedKey }
        val move = if (canMoveFocus) focusMove(index, shown.map(key), items.map(key)) else null
        if (move == null) {
            shown = items
            return@LaunchedEffect
        }
        if (move.refuge == null || !registry.focus(move.refuge)) registry.defaultKey?.let(registry::focus)
        shown = items
        if (move.replacement != null) {
            // For it to be there.
            repeat(2) { withFrameNanos { } }
            registry.focus(move.replacement)
        }
    }
    return shown
}

/** Where focus waits while a list changes, and where it goes then. Null when there is no such item. */
internal data class FocusMove(val refuge: String?, val replacement: String?)

/** What to do with the focus on the item at [index] of [before] as the list becomes [after]; null for nothing. */
internal fun focusMove(index: Int, before: List<String>, after: List<String>): FocusMove? {
    if (index < 0 || before[index] in after) return null
    val nearest = before.drop(index + 1) + before.take(index).asReversed()
    return FocusMove(
        refuge = nearest.firstOrNull { it in after },
        replacement = after.getOrNull(index.coerceAtMost(after.lastIndex)),
    )
}

/**
 * On TV, keeps what opened with a long press of OK from being pressed itself: buttons take any release
 * of OK for a click, so nothing gets through until a key is pressed anew.
 */
@Composable
internal fun Modifier.ignoresHeldKey(): Modifier {
    if (!LocalIsTv.current) return this
    var hasNewPress by remember { mutableStateOf(false) }
    return onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) hasNewPress = true
        !hasNewPress
    }
}

/** Highlights and focuses a row that is only there to be read, so a remote can scroll past it. */
@Composable
fun Modifier.tvReadableRow(): Modifier {
    if (!LocalIsTv.current) return this
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    return this
        .background(if (focused) VyooColors.SurfaceRaised else Color.Transparent, shape)
        .border(2.dp, if (focused) VyooColors.Accent else Color.Transparent, shape)
        .onFocusChanged { focused = it.isFocused }
        .focusable()
}
