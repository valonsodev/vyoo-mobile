package dev.valonso.vyoo.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.WatchStatusValue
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

data class WatchlistUiState(
    val selectedStatus: WatchStatusValue? = null,
    val isOffline: Boolean = false,
    val isSignedIn: Boolean = true,
)

@Inject
class WatchlistViewModel(
    private val catalog: CatalogApi,
    private val sources: ContentSources,
    events: CatalogEvents,
) : ViewModel() {
    private val _state = MutableStateFlow(WatchlistUiState())
    val state: StateFlow<WatchlistUiState> = _state.asStateFlow()

    private val pager = Pager(viewModelScope, Show::id, R.string.could_not_load_your_watchlist) { next ->
        catalog.watchlist(_state.value.selectedStatus, next)
    }
    val shows: PagedList<Show> = pager

    private var loadedSource: ContentSource? = null

    init {
        viewModelScope.launch { events.changes.collect { change -> pager.edit { it.with(change) } } }
    }

    /** Reloads every time the screen is shown, over the titles already there unless they are from another source. */
    suspend fun refreshWhileShown() = sources.current.collect { source ->
        val sourceChanged = source != loadedSource
        loadedSource = source
        _state.update {
            WatchlistUiState(it.selectedStatus.takeIf { !sourceChanged }, source.isOffline, source.isSignedIn)
        }
        if (source.isAvailable && source.isSignedIn) pager.reload(clear = sourceChanged) else pager.clear()
    }

    fun selectStatus(status: WatchStatusValue?) {
        if (_state.value.selectedStatus == status) return
        _state.update { it.copy(selectedStatus = status) }
        pager.reload(clear = true)
    }

    fun reload() = pager.reload()
}
