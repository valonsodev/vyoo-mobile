package dev.valonso.vyoo.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.downloads.DownloadRepository
import dev.valonso.vyoo.data.downloads.ProgressRepository
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.EntryKind
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.data.repo.CatalogChange
import dev.valonso.vyoo.data.repo.CatalogEvents
import dev.valonso.vyoo.data.repo.ContentSource
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.ui.PROGRESS_QUEUED_NOTICE
import dev.valonso.vyoo.ui.UserMessages
import dev.valonso.vyoo.ui.launchReporting
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * One item on the Home "Latest episodes" shelf. Multiple newly added episodes of the same series
 * collapse into a single card (`episodeCount > 1`) instead of flooding the shelf.
 */
data class LatestHomeItem(
    val id: String,
    val primaryEntry: Entry,
    val episodeCount: Int,
) {
    val show: Show? get() = primaryEntry.show
    val isGrouped: Boolean get() = episodeCount > 1
}

/**
 * Groups new episodes of the same show into one card, where the first of them was, and skips shows
 * already featured in [nextUp] (Continue watching).
 */
internal fun groupLatestEntries(news: List<Entry>, nextUp: List<Entry>): List<LatestHomeItem> {
    val inNextUp = nextUp.mapNotNullTo(HashSet()) { it.show?.id }
    // groupBy keeps the server's recency order: each group sits at its first appearance.
    return news
        .filterNot { it.show?.id in inNextUp }
        .groupBy { entry -> entry.show?.id?.takeIf { entry.kind != EntryKind.MOVIE }?.let { "show_$it" } ?: entry.id }
        .map { (groupId, entries) ->
            LatestHomeItem(
                id = if (entries.size > 1) groupId else entries.first().id,
                primaryEntry = entries.first(),
                episodeCount = entries.size,
            )
        }
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: UiText? = null,
    val isOffline: Boolean = false,
    val featured: Show? = null,
    /** What there is to watch next of [featured], when that is why it is featured. */
    val featuredEntry: Entry? = null,
    val nextUp: List<Entry> = emptyList(),
    val latestItems: List<LatestHomeItem> = emptyList(),
    val recentlyAdded: List<Show> = emptyList(),
    val topRated: List<Show> = emptyList(),
    val offlineDownloads: List<DownloadEntity> = emptyList(),
    val serverId: Long = 0L,
    val isSignedIn: Boolean = false,
) {
    /** The videos of this server that are on the device. */
    val downloadedSlugs: Set<String> =
        offlineDownloads.filter { it.serverId == serverId }.mapTo(HashSet()) { it.videoSlug }

    /** [nextUp] without what the hero of the phone already offers to play. */
    val nextUpBelowHero: List<Entry> get() = nextUp.filterNot { it.id == featuredEntry?.id }

    val isEmpty: Boolean get() = recentlyAdded.isEmpty() && nextUp.isEmpty()
}

@Inject
class HomeViewModel(
    private val catalog: CatalogApi,
    private val sources: ContentSources,
    private val downloads: DownloadRepository,
    private val progress: ProgressRepository,
    private val events: CatalogEvents,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val notices = UserMessages()
    val messages: Flow<UiText> = notices.flow

    private var loadJob: Job? = null
    private var loadedSource: ContentSource? = null

    init {
        viewModelScope.launch {
            downloads.completed.collect { list -> _state.update { it.copy(offlineDownloads = list) } }
        }
    }

    /**
     * Reloads every time the screen is shown and after watching something, over the shelves already
     * there unless they are from another source.
     */
    suspend fun refreshWhileShown() =
        merge(sources.current, progress.accepted.map { sources.get() }).collect(::load)

    /** Reloads on the user's request: with a pull indicator over the shelves, if there are any. */
    fun refresh() {
        val source = loadedSource ?: return
        _state.update { it.copy(isRefreshing = !it.isEmpty) }
        load(source)
    }

    private fun load(source: ContentSource) {
        loadJob?.cancel()
        if (source != loadedSource) {
            loadedSource = source
            _state.update {
                HomeUiState(
                    offlineDownloads = it.offlineDownloads,
                    serverId = source.session.serverId,
                    isSignedIn = source.isSignedIn,
                )
            }
        }
        _state.update {
            it.copy(
                isLoading = source.isAvailable && it.isEmpty,
                isRefreshing = source.isAvailable && it.isRefreshing,
                errorMessage = null,
                isOffline = !source.isAvailable,
            )
        }
        if (!source.isAvailable) return
        loadJob = viewModelScope.launch {
            runSuspendCatching { fetch(source) }
                .onSuccess { fetched ->
                    _state.update { it.with(fetched).copy(isLoading = false, isRefreshing = false) }
                }
                .onFailure { e ->
                    val message = e.userMessage(R.string.could_not_load_your_kyoo_library)
                    // The error is only on the page when there are no shelves on it.
                    if (_state.value.isRefreshing) notices.show(message)
                    _state.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = message) }
                }
        }
    }

    // --- the menu of an entry ---

    fun markWatched(entry: Entry) {
        viewModelScope.launchReporting(notices) {
            // Once accepted, the page refreshes by itself.
            notices.show(if (progress.mark(entry, watched = true)) textOf(R.string.marked_as_watched) else PROGRESS_QUEUED_NOTICE)
        }
    }

    fun download(entry: Entry, quality: DownloadQuality?) {
        val show = entry.show ?: return
        viewModelScope.launchReporting(notices) {
            val video = entry.videos.firstOrNull()
            if (show.isMovie && video != null) {
                downloads.enqueueMovie(show, video, quality)
            } else {
                downloads.enqueueEntry(show, entry, quality)
            }
            notices.show(textOf(R.string.download_queued))
        }
    }

    /**
     * Changes the watch status of the title [entry] is of, or forgets it for null. What is on the
     * server's "next up" list is what has a status other than dropped, so either takes it off the
     * shelf without touching what was watched.
     */
    fun setWatchStatus(entry: Entry, status: WatchStatusValue?) {
        val show = entry.show ?: return
        viewModelScope.launchReporting(notices) {
            val updated = if (status == null) {
                catalog.deleteWatchStatus(show.kind, show.slug)
                null
            } else {
                catalog.setWatchStatus(show.kind, show.slug, status)
            }
            events.publish(CatalogChange.WatchStatusChanged(show.id, updated))
            notices.show(if (status == null) textOf(R.string.removed_from_continue_watching) else textOf(R.string.marked_as, textOf(status.label)))
            loadedSource?.let(::load)
        }
    }

    /** What the server answered for each shelf, or null for one that couldn't be loaded. */
    private class Fetched(
        val nextUp: List<Entry>?,
        val news: List<Entry>?,
        val recentlyAdded: List<Show>,
        val topRated: List<Show>?,
    )

    /** Fetches every shelf at once. Only "recently added" is required. */
    private suspend fun fetch(source: ContentSource): Fetched = coroutineScope {
        fun <T> optional(block: suspend () -> List<T>) = async {
            runSuspendCatching { block() }.onFailure { Timber.w(it, "Could not load a shelf") }.getOrNull()
        }

        val nextUp = optional { if (source.isSignedIn) catalog.nextUp().items else emptyList() }
        val news = optional { catalog.news().items }
        val topRated = optional {
            catalog.shows(sort = LibrarySort.TOP_RATED, showCollectionItems = source.showCollectionItems, limit = 20).items
        }
        val recentlyAdded = catalog.shows(showCollectionItems = source.showCollectionItems, limit = 24).items
        Fetched(nextUp.await(), news.await(), recentlyAdded, topRated.await())
    }

    /** These shelves with the [fetched] ones in their place. Those that failed stay as they were. */
    private fun HomeUiState.with(fetched: Fetched): HomeUiState {
        val nextUp = fetched.nextUp ?: this.nextUp
        val topRated = fetched.topRated ?: this.topRated
        val featuredEntry = nextUp.firstOrNull()?.takeIf { it.show != null }
        return copy(
            featuredEntry = featuredEntry,
            featured = featuredEntry?.show ?: fetched.recentlyAdded.firstOrNull() ?: topRated.firstOrNull(),
            nextUp = nextUp,
            latestItems = fetched.news?.let { groupLatestEntries(it, nextUp) } ?: latestItems,
            recentlyAdded = fetched.recentlyAdded,
            topRated = topRated,
        )
    }
}
