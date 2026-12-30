package dev.valonso.vyoo.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.Pager
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HistoryUiState(val isOffline: Boolean = false, val isSignedIn: Boolean = true)

@Inject
class HistoryViewModel(
    private val catalog: CatalogApi,
    private val sources: ContentSources,
) : ViewModel() {
    // The same episode is listed once for each time it was watched.
    private val pager = Pager<Entry>(
        scope = viewModelScope,
        key = { it.id to it.progress?.playedDate },
        errorMessage = R.string.could_not_load_watch_history,
        fetch = catalog::history,
    )
    val entries: PagedList<Entry> = pager

    private val _state = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = _state.asStateFlow()

    private var loadedServerId: Long? = null

    /** Reloads every time the screen is shown, over the entries already there unless they are another server's. */
    suspend fun refreshWhileShown() = sources.current.collect { source ->
        val serverId = source.session.serverId
        _state.value = HistoryUiState(source.isOffline, source.isSignedIn)
        if (source.isAvailable && source.isSignedIn) pager.reload(clear = serverId != loadedServerId) else pager.clear()
        loadedServerId = serverId
    }

    fun reload() = pager.reload()
}
