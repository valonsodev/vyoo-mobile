package dev.valonso.vyoo.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import dev.valonso.vyoo.data.model.Page
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A list loaded page by page. */
@Immutable
data class Paged<T>(
    val items: List<T> = emptyList(),
    /** Link to the page after the last one loaded. */
    val next: String? = null,
    /** The first page is loading. [items] may still hold what was there before. */
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    /** Whether the first page has ever been answered, with items or an error. */
    val hasLoaded: Boolean = false,
    val error: UiText? = null,
) {
    /** Nothing to show yet: the time for a skeleton or a spinner. */
    val isInitialLoading: Boolean get() = isLoading && items.isEmpty()
    val canLoadMore: Boolean get() = next != null && !isLoading && !isLoadingMore
}

/** What a page needs of a [Pager]: the list, and a way to ask for more of it. */
interface PagedList<T> {
    val state: StateFlow<Paged<T>>

    fun loadMore()

    /** Tries again what failed below the items already loaded. */
    fun retry()
}

/**
 * Loads a paged list into [state]. [fetch] gets the page a link points to, or the first one for null.
 * A reload supersedes any request still running, so a slow stale answer can't overwrite a newer one.
 */
class Pager<T>(
    private val scope: CoroutineScope,
    private val key: (T) -> Any,
    @param:StringRes private val errorMessage: Int,
    private val fetch: suspend (next: String?) -> Page<T>,
) : PagedList<T> {
    private val _state = MutableStateFlow(Paged<T>())
    override val state: StateFlow<Paged<T>> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * Loads the list again, over the current items unless [clear] drops them right away. As many pages
     * are loaded as there were, so the user's place in the list isn't lost.
     */
    fun reload(clear: Boolean = false) {
        _state.update { if (clear) Paged() else it.copy(isLoading = true, isLoadingMore = false, error = null) }
        load(minItems = _state.value.items.size)
    }

    /**
     * Loads another list, such as for a new query, [debounceMs] from now. The current items stay until
     * then, unless [clear] drops them right away.
     */
    fun restart(debounceMs: Long, clear: Boolean = false) {
        _state.update { Paged(items = if (clear) emptyList() else it.items, hasLoaded = it.hasLoaded) }
        load(minItems = 0, debounceMs)
    }

    private fun load(minItems: Int, debounceMs: Long = 0L) {
        job?.cancel()
        job = scope.launch {
            delay(debounceMs)
            runSuspendCatching {
                var page = fetch(null)
                val items = page.items.toMutableList()
                while (items.size < minItems && page.next != null && page.items.isNotEmpty()) {
                    page = fetch(page.next)
                    items += page.items
                }
                Paged(
                    items = items.distinctBy(key),
                    next = page.next.takeIf { page.items.isNotEmpty() },
                    isLoading = false,
                    hasLoaded = true,
                )
            }
                .onSuccess { _state.value = it }
                .onFailure { e ->
                    _state.update { it.copy(isLoading = false, hasLoaded = true, error = e.userMessage(errorMessage)) }
                }
        }
    }

    /** Loads the next page or, when what failed was a reload of a complete list, that again. */
    override fun retry() = if (_state.value.next != null) loadMore() else reload()

    override fun loadMore() {
        val current = _state.value
        if (!current.canLoadMore) return
        _state.update { it.copy(isLoadingMore = true, error = null) }
        job = scope.launch {
            runSuspendCatching { fetch(current.next) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            items = (it.items + page.items).distinctBy(key),
                            next = page.next.takeIf { page.items.isNotEmpty() },
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(isLoadingMore = false, error = e.userMessage(errorMessage)) } }
        }
    }

    /** Stops loading and empties the list. */
    fun clear() {
        job?.cancel()
        _state.value = Paged(isLoading = false)
    }

    /** Shows [items] as the whole list, when they were loaded some other way. */
    fun replace(items: List<T>) {
        job?.cancel()
        _state.value = Paged(items, isLoading = false, hasLoaded = true)
    }

    /** Edits the loaded items in place, after a change made elsewhere. */
    fun edit(transform: (List<T>) -> List<T>) = _state.update { it.copy(items = transform(it.items)) }
}
