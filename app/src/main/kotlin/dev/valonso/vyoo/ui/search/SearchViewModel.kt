package dev.valonso.vyoo.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.downloads.DownloadRepository
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.repo.CatalogEvents
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.data.repo.with
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.Pager
import dev.valonso.vyoo.util.launchLogged
import dev.zacsweers.metro.Inject
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val filters: LibraryFilters = LibraryFilters(),
    val isSignedIn: Boolean = true,
    /** Searches the downloads instead of the server. */
    val isOffline: Boolean = false,
    /** The downloads found, or null while looking for them. */
    val downloads: List<DownloadEntity>? = null,
    val recentSearches: List<String> = emptyList(),
    /** The genres of the library to browse, before anything is searched for. Null until they are known. */
    val genres: List<GenreTile>? = null,
) {
    /** Whether there is something to look for on the server: a title, or anything the filters let through. */
    val isSearching: Boolean get() = query.isNotBlank() || !isOffline && filters.activeCount > 0
}

/** A genre, with the artwork of a title of it. */
data class GenreTile(val genre: String, val show: Show)

/** The genres of [shows], most common first, each with the artwork of a title no other one uses if possible. */
internal fun genreTiles(shows: List<Show>): List<GenreTile> {
    val known = LibraryFilters.ALL_GENRES.toSet()
    val used = HashSet<String>()
    return shows
        .flatMap { show -> show.genres.map { it.lowercase(Locale.ROOT) to show } }
        .filter { (genre, _) -> genre in known }
        .groupBy({ it.first }, { it.second })
        .entries
        .sortedByDescending { it.value.size }
        .map { (genre, titles) ->
            val show = titles.firstOrNull { it.id !in used && it.bestBackdrop(preferOriginal = false) != null } ?: titles.first()
            used += show.id
            GenreTile(genre, show)
        }
}

@Inject
class SearchViewModel(
    private val catalog: CatalogApi,
    private val downloads: DownloadRepository,
    private val sources: ContentSources,
    private val events: CatalogEvents,
    private val settings: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val pager = Pager(viewModelScope, Show::id, R.string.search_failed_error) { next ->
        val request = _state.value
        catalog.shows(query = request.query, filters = request.filters, next = next)
    }

    /** The titles found on the server. */
    val shows: PagedList<Show> = pager

    /** What [shows] are the results of. */
    private var searched: Pair<String, LibraryFilters>? = null
    private var downloadsJob: Job? = null
    private var genresJob: Job? = null

    init {
        viewModelScope.launch {
            settings.settings.map { it.recentSearches }.distinctUntilChanged()
                .collect { recent -> _state.update { it.copy(recentSearches = recent) } }
        }
        viewModelScope.launch { events.changes.collect { change -> pager.edit { it.with(change) } } }
        viewModelScope.launch {
            sources.current.collect { source ->
                _state.update {
                    it.copy(
                        filters = if (source.isSignedIn) it.filters else it.filters.copy(watchStatus = null),
                        isSignedIn = source.isSignedIn,
                        isOffline = source.isOffline,
                        // Another server has others.
                        genres = null,
                    )
                }
                val wasLoadingGenres = genresJob?.isActive == true
                genresJob?.cancel()
                genresJob = null
                if (wasLoadingGenres) loadGenres()
                pager.clear()
                search()
            }
        }
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        search(debounceMs = 240L)
    }

    fun setFilters(filters: LibraryFilters) {
        _state.update { it.copy(filters = filters) }
        search()
    }

    /** Searches again for what is typed, superseding any search still running. */
    fun search(debounceMs: Long = 0L) {
        downloadsJob?.cancel()
        val request = _state.value
        val query = request.query.trim()
        if (request.isSearching && !request.isOffline) {
            // The results of another search would only jump around when the new ones replace them.
            val isAnother = searched != query to request.filters
            searched = query to request.filters
            return pager.restart(debounceMs, clear = isAnother)
        }
        searched = null
        pager.clear()
        _state.update { it.copy(downloads = null) }
        if (query.isNotEmpty()) {
            downloadsJob = viewModelScope.launch {
                val found = downloads.searchCompleted(query)
                _state.update { it.copy(downloads = found) }
            }
        }
    }

    /** Keeps what is typed among the recent searches: it led somewhere, or the user asked for it. */
    fun rememberSearch() {
        val query = _state.value.query
        if (query.isNotBlank()) viewModelScope.launchLogged { settings.update { it.withRecentSearch(query) } }
    }

    fun forgetSearch(query: String) {
        viewModelScope.launchLogged { settings.update { it.copy(recentSearches = it.recentSearches - query) } }
    }

    fun forgetAllSearches() {
        viewModelScope.launchLogged { settings.update { it.copy(recentSearches = emptyList()) } }
    }

    /**
     * Finds the genres to browse, once per server. They come from its best titles, so a big library may
     * have others: those are in the filters.
     */
    fun loadGenres() {
        if (genresJob?.isActive == true || _state.value.isOffline || !_state.value.genres.isNullOrEmpty()) return
        val onError = { _: Throwable -> _state.update { it.copy(genres = it.genres.orEmpty()) } }
        genresJob = viewModelScope.launchLogged(onError) {
            val shows = catalog.shows(sort = LibrarySort.TOP_RATED, limit = GENRE_SAMPLE).items
            _state.update { it.copy(genres = genreTiles(shows)) }
        }
    }

    suspend fun randomShow(): Show = catalog.randomShow()

    private companion object {
        const val GENRE_SAMPLE = 200
    }
}
