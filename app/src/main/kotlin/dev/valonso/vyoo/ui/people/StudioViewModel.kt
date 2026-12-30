package dev.valonso.vyoo.ui.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.LibraryKindFilter
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.Studio
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.Pager
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudioUiState(
    val isLoading: Boolean = true,
    val isOffline: Boolean = false,
    val errorMessage: UiText? = null,
    val studio: Studio? = null,
    val sort: LibrarySort = LibrarySort.RECENTLY_ADDED,
    val kindFilter: LibraryKindFilter = LibraryKindFilter.ALL,
)

@AssistedInject
class StudioViewModel(
    @Assisted private val slug: String,
    private val catalog: CatalogApi,
    private val sources: ContentSources,
) : ViewModel() {
    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    private val pager = Pager(viewModelScope, Show::id, R.string.could_not_load_titles) { next ->
        catalog.studioShows(slug, _state.value.sort, _state.value.kindFilter, next)
    }
    val shows: PagedList<Show> = pager

    private var loadJob: Job? = null

    init {
        load()
    }

    /** Loads the studio, with its titles following on their own. */
    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val source = sources.get()
            _state.update {
                it.copy(isLoading = source.isAvailable, isOffline = source.isOffline, errorMessage = null)
            }
            if (!source.isAvailable) return@launch
            pager.reload(clear = true)
            runSuspendCatching { catalog.studio(slug) }
                .onSuccess { studio -> _state.update { it.copy(isLoading = false, studio = studio) } }
                .onFailure { e ->
                    _state.update { it.copy(isLoading = false, errorMessage = e.userMessage(R.string.could_not_load_studio)) }
                }
        }
    }

    fun setSort(sort: LibrarySort) {
        if (_state.value.sort == sort) return
        _state.update { it.copy(sort = sort) }
        pager.reload(clear = true)
    }

    fun setKindFilter(kind: LibraryKindFilter) {
        if (_state.value.kindFilter == kind) return
        _state.update { it.copy(kindFilter = kind) }
        pager.reload(clear = true)
    }

    fun reloadShows() = pager.reload(clear = true)

    @AssistedFactory
    fun interface Factory {
        fun create(slug: String): StudioViewModel
    }
}
