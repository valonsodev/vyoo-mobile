package dev.valonso.vyoo.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.repo.CatalogEvents
import dev.valonso.vyoo.data.repo.ContentSource
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.data.repo.with
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.Pager
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val sort: LibrarySort = LibrarySort.RECENTLY_ADDED,
    val filters: LibraryFilters = LibraryFilters(),
    val showCollectionItems: Boolean = false,
    val isSignedIn: Boolean = true,
    val isOffline: Boolean = false,
)

@Inject
class LibraryViewModel(
    private val catalog: CatalogApi,
    private val sources: ContentSources,
    events: CatalogEvents,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    private val pager = Pager(viewModelScope, Show::id, R.string.could_not_load_library_error) { next ->
        val query = _state.value
        catalog.shows(
            sort = query.sort,
            filters = query.filters,
            showCollectionItems = query.showCollectionItems,
            next = next,
        )
    }
    val shows: PagedList<Show> = pager

    private var loadedSource: ContentSource? = null

    init {
        viewModelScope.launch { events.changes.collect { change -> pager.edit { it.with(change) } } }
    }

    /** Loads the library whenever its source changes. Coming back to the same one keeps the pages loaded. */
    suspend fun refreshWhileShown() = sources.current.collect { source ->
        if (source == loadedSource) return@collect
        loadedSource = source
        _state.update {
            it.copy(
                filters = if (source.isSignedIn) it.filters else it.filters.copy(watchStatus = null),
                showCollectionItems = source.showCollectionItems,
                isSignedIn = source.isSignedIn,
                isOffline = source.isOffline,
            )
        }
        reload()
    }

    fun setSort(sort: LibrarySort) {
        if (_state.value.sort == sort) return
        _state.update { it.copy(sort = sort) }
        reload()
    }

    fun setFilters(filters: LibraryFilters) {
        if (_state.value.filters == filters) return
        _state.update { it.copy(filters = filters) }
        reload()
    }

    fun reload() {
        if (loadedSource?.isAvailable == true) pager.reload(clear = true) else pager.clear()
    }

    suspend fun randomShow(): Show = catalog.randomShow()
}
