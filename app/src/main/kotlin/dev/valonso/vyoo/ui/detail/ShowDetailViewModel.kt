package dev.valonso.vyoo.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.AdminApi
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.api.VideoApi
import dev.valonso.vyoo.data.downloads.DownloadRepository
import dev.valonso.vyoo.data.downloads.ProgressRepository
import dev.valonso.vyoo.data.model.EmbeddedVideo
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.MetadataMatch
import dev.valonso.vyoo.data.model.Progress
import dev.valonso.vyoo.data.model.Season
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.model.VideoMapping
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.data.repo.AccountRepository
import dev.valonso.vyoo.data.repo.CatalogChange
import dev.valonso.vyoo.data.repo.CatalogEvents
import dev.valonso.vyoo.data.repo.RemapPlan
import dev.valonso.vyoo.data.repo.TitleRemapper
import dev.valonso.vyoo.ui.PROGRESS_QUEUED_NOTICE
import dev.valonso.vyoo.ui.UserMessages
import dev.valonso.vyoo.ui.launchReporting
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.pluralOf
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

/** A title's page: what it is, its episodes, and everything the user can do with it. */
@AssistedInject
class ShowDetailViewModel(
    @Assisted private val kind: ShowKind,
    @Assisted private val slug: String,
    private val catalog: CatalogApi,
    private val videos: VideoApi,
    private val admin: AdminApi,
    private val remapper: TitleRemapper,
    private val downloads: DownloadRepository,
    private val progress: ProgressRepository,
    private val accounts: AccountRepository,
    private val events: CatalogEvents,
    sessions: SessionHolder,
) : ViewModel() {
    // A page belongs to the server it was opened from.
    private val session = sessions.current

    private val _state = MutableStateFlow(ShowDetailUiState(isGuest = !session.isSignedIn))
    val state: StateFlow<ShowDetailUiState> = _state.asStateFlow()

    private val notices = UserMessages()
    val messages: Flow<UiText> = notices.flow

    private var loadJob: Job? = null
    private var seasonJob: Job? = null
    private var showJob: Job? = null
    private var remapJob: Job? = null

    init {
        viewModelScope.launch { observeDownloads() }
        viewModelScope.launch {
            accounts.account.collect { account -> _state.update { it.copy(permissions = account?.permissions.orEmpty()) } }
        }
        viewModelScope.launch {
            _state.mapNotNull { it.show }.distinctUntilChanged { a, b -> a.id == b.id && a.watchStatus == b.watchStatus }
                .collect { events.publish(CatalogChange.WatchStatusChanged(it.id, it.watchStatus)) }
        }
        load()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun observeDownloads() {
        _state
            .distinctUntilChanged { a, b ->
                a.show?.videos === b.show?.videos && a.entries === b.entries &&
                    a.seasonDownloadBatches === b.seasonDownloadBatches
            }
            .map { it.downloadVideoSlugs() }
            .distinctUntilChanged()
            .flatMapLatest { slugs ->
                if (slugs.isEmpty()) flowOf(emptyList()) else downloads.observeByVideoSlugs(session.serverId, slugs)
            }
            .collect { list -> _state.update { it.copy(downloadsBySlug = list.associateBy { item -> item.videoSlug }) } }
    }

    // --- loading ---

    /**
     * Loads the page, or refreshes it over what it shows. The title comes up as soon as it is known,
     * and the sections below it fill in as they arrive.
     */
    fun load() {
        loadJob?.cancel()
        showJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = it.show == null, errorMessage = null) }
            runSuspendCatching { catalog.show(kind, slug) }.onSuccess { show ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        show = show,
                        isLoadingEntries = show.isSerie && it.entries.isEmpty(),
                        entriesError = null,
                        movieVideoInfo = it.movieVideoInfo.takeUnless { show.videos.isNullOrEmpty() },
                    )
                }
                if (show.isCollection) loadCollection(show) else loadSections(show)
            }.onFailure { e ->
                _state.update { it.copy(isLoading = false, errorMessage = e.userMessage(R.string.could_not_load_details_error)) }
            }
        }
    }

    private suspend fun loadCollection(show: Show) {
        runSuspendCatching { catalog.collectionShows(show.slug) }
            .onSuccess { shows -> _state.update { it.copy(collectionShows = shows) } }
            .onFailure { e -> notices.show(e.userMessage(R.string.could_not_load_the_titles_of_this)) }
    }

    private fun CoroutineScope.loadSections(show: Show) {
        if (show.isSerie) {
            launch { loadSeasons(show) }
            loadSection({ catalog.extras(show.slug) }) { copy(extras = it) }
        } else {
            show.videos?.firstOrNull()?.let { video ->
                loadSection({ videos.info(video.slug) }) { copy(movieVideoInfo = it) }
            }
        }
        loadSection({ catalog.staff(show.kind, show.slug) }) { copy(staff = it) }
        show.genres.firstOrNull()?.let { genre ->
            loadSection({ similarShows(show, genre) }) { copy(similarShows = it) }
        }
    }

    /** Loads an optional part of the page. When it fails, the page does without. */
    private fun <T> CoroutineScope.loadSection(
        fetch: suspend () -> T,
        apply: ShowDetailUiState.(T) -> ShowDetailUiState,
    ) = launch {
        runSuspendCatching { fetch() }
            .onSuccess { result -> _state.update { it.apply(result) } }
            .onFailure { Timber.w(it, "Could not load a section of %s", slug) }
    }

    private suspend fun similarShows(show: Show, genre: String): List<Show> =
        catalog.shows(sort = LibrarySort.TOP_RATED, filters = LibraryFilters(genres = setOf(genre)), limit = 14)
            .items.filterNot { it.id == show.id }.take(12)

    private suspend fun loadSeasons(show: Show) {
        runSuspendCatching {
            coroutineScope {
                val lastWatched = async { runSuspendCatching { catalog.lastWatchedEntry(show.slug) }.getOrNull() }
                val seasons = catalog.seasons(show.slug)
                    // Specials go last.
                    .sortedBy { if (it.seasonNumber == 0) Int.MAX_VALUE else it.seasonNumber }
                seasons to lastWatched.await()
            }
        }.onSuccess { (seasons, lastWatched) ->
            _state.update { it.copy(seasons = seasons) }
            val current = _state.value.selectedSeasonNumber
            val selected = current?.takeIf { number -> seasons.any { it.seasonNumber == number } }
                ?: defaultSeason(seasons, lastWatched, show.nextEntry)
            if (selected != null) {
                loadSeason(selected)
            } else {
                _state.update { it.copy(selectedSeasonNumber = null, entries = emptyList(), isLoadingEntries = false) }
            }
        }.onFailure(::onEntriesFailed)
    }

    /** Reports a failure to load episodes, unless there are some on screen already: a refresh fails quietly. */
    private fun onEntriesFailed(error: Throwable) {
        Timber.w(error, "Could not load the episodes of %s", slug)
        _state.update {
            it.copy(
                isLoadingEntries = false,
                entriesError = if (it.entries.isEmpty()) error.userMessage(R.string.could_not_load_episodes_error) else null,
            )
        }
    }

    fun selectSeason(seasonNumber: Int) {
        if (_state.value.selectedSeasonNumber != seasonNumber) loadSeason(seasonNumber)
    }

    fun retrySeason() {
        val selected = _state.value.selectedSeasonNumber
        if (selected == null) load() else loadSeason(selected)
    }

    /** Loads a season's episodes, over the ones shown if they are of the same season. */
    private fun loadSeason(seasonNumber: Int) {
        val show = _state.value.show ?: return
        seasonJob?.cancel()
        _state.update {
            it.copy(
                selectedSeasonNumber = seasonNumber,
                entries = if (it.selectedSeasonNumber == seasonNumber) it.entries else emptyList(),
                isLoadingEntries = true,
                entriesError = null,
            )
        }
        seasonJob = viewModelScope.launch {
            runSuspendCatching { catalog.seasonEntries(show.slug, seasonNumber) }
                .onSuccess { entries ->
                    _state.update { it.copy(entries = entries, isLoadingEntries = false, entriesError = null) }
                }
                .onFailure(::onEntriesFailed)
        }
    }

    /** Refreshes what playing something changes, over what is shown. */
    fun refreshProgress() {
        if (_state.value.show == null) return load()
        refreshShow()
        _state.value.selectedSeasonNumber?.let(::loadSeason)
    }

    /** Refreshes the progress shown each time the server takes a report, until cancelled. */
    suspend fun refreshOnProgress() {
        progress.accepted.collect { refreshProgress() }
    }

    /** Replaces any refresh still running, whose older answer could otherwise come in last. */
    private fun refreshShow() {
        showJob?.cancel()
        showJob = viewModelScope.launch {
            runSuspendCatching { catalog.show(kind, slug) }.onSuccess { show -> _state.update { it.copy(show = show) } }
        }
    }

    // --- watch state ---

    /** Puts the title on the watchlist with [status], or takes it off for null. */
    fun setWatchStatus(status: WatchStatusValue?) {
        val show = _state.value.show?.takeUnless { it.isCollection } ?: return
        launchReporting {
            val updated = if (status == null) {
                catalog.deleteWatchStatus(show.kind, show.slug)
                null
            } else {
                catalog.setWatchStatus(show.kind, show.slug, status)
            }
            _state.update { it.copy(show = it.show?.copy(watchStatus = updated)) }
            notices.show(if (status == null) textOf(R.string.removed_from_watchlist) else textOf(R.string.marked_as, textOf(status.label)))
        }
    }

    fun markEntryWatched(entry: Entry, watched: Boolean) {
        // Shown right away, without reloading, so the list doesn't jump; put back if it fails.
        setEntryProgress(entry.id, entry.progress.markedAs(watched))
        launchReporting(onError = { setEntryProgress(entry.id, entry.progress) }) {
            val accepted = progress.mark(entry, watched)
            // Once accepted, the page refreshes by itself (refreshOnProgress).
            if (!accepted) notices.show(PROGRESS_QUEUED_NOTICE)
        }
    }

    fun markCurrentSeasonWatched() {
        val current = _state.value
        val show = current.show ?: return
        val season = current.selectedSeasonNumber ?: return
        val previous = current.entries
        _state.update { state -> state.copy(entries = state.entries.map { it.copy(progress = it.progress.markedAs(true)) }) }
        launchReporting(onError = { _state.update { if (it.selectedSeasonNumber == season) it.copy(entries = previous) else it } }) {
            catalog.markSeasonWatched(show.slug, season)
            notices.show(textOf(R.string.marked_season_watched))
            refreshShow()
        }
    }

    private fun Progress?.markedAs(watched: Boolean) = (this ?: Progress()).copy(
        percent = if (watched) 100.0 else 0.0,
        time = 0.0,
        playedDate = if (watched) "now" else null,
    )

    private fun setEntryProgress(entryId: String, progress: Progress?) = _state.update { state ->
        state.copy(entries = state.entries.map { if (it.id == entryId) it.copy(progress = progress) else it })
    }

    // --- downloads ---

    /** Downloads [video] of a movie, or its first file. */
    fun downloadMovie(video: EmbeddedVideo? = null, quality: DownloadQuality? = null) {
        val show = _state.value.show ?: return
        val file = video ?: show.videos?.firstOrNull()
        launchReporting {
            if (file != null) downloads.enqueueMovie(show, file, quality)
            notices.show(if (file != null) textOf(R.string.download_queued_for, show.name) else textOf(R.string.no_playable_video_available))
        }
    }

    fun downloadEntry(entry: Entry, quality: DownloadQuality? = null) {
        val show = _state.value.show ?: return
        val slug = entry.playableVideoSlug() ?: return
        _state.update { it.trackingDownloads(setOf(slug)) }
        launchReporting {
            val queued = downloads.enqueueEntry(show, entry, quality)
            notices.show(if (queued) textOf(R.string.queued_title, entry.displayCode() ?: entry.displayTitle()) else textOf(R.string.no_video_available))
        }
    }

    fun downloadCurrentSeason(quality: DownloadQuality? = null) {
        val current = _state.value
        val show = current.show ?: return
        val season = current.selectedSeasonNumber ?: return
        if (current.queueingSeason != null) return
        val remaining = current.entries.mapNotNullTo(HashSet()) { it.playableVideoSlug() }
            .filterNotTo(HashSet()) { current.downloadsBySlug[it]?.isCompleted == true }
        if (remaining.isEmpty()) return
        _state.update { it.trackingDownloads(remaining).copy(queueingSeason = season) }
        launchReporting {
            try {
                val count = downloads.enqueueSeason(show, current.entries, quality)
                notices.show(if (count > 0) pluralOf(R.plurals.queued_episode_count, count) else textOf(R.string.season_already_downloaded_or_queued))
            } finally {
                _state.update { it.copy(queueingSeason = null) }
            }
        }
    }

    fun retryDownload(downloadId: Long) {
        _state.value.downloadsBySlug.values.find { it.id == downloadId }
            ?.let { download -> _state.update { it.trackingDownloads(setOf(download.videoSlug)) } }
        launchReporting { downloads.retry(downloadId) }
    }

    fun deleteDownload(downloadId: Long) = launchReporting {
        downloads.delete(downloadId)
        notices.show(textOf(R.string.download_removed))
    }

    /** Cancels a queued or running download; a no-op if it finished in the meantime. */
    fun cancelDownload(downloadId: Long) = launchReporting { downloads.cancel(downloadId) }

    // --- managing the title ---

    suspend fun fileInfo(videoSlug: String): VideoInfo = videos.info(videoSlug)

    suspend fun searchProviders(query: String): List<MetadataMatch> = admin.searchProviders(kind, query)

    /** The files linked to this title or, given a [query], any file on the server matching it. */
    suspend fun findVideos(query: String): List<VideoMapping> {
        val show = _state.value.show ?: return emptyList()
        return if (query.isEmpty()) admin.mappedVideos(show) else admin.searchVideos(query)
    }

    suspend fun allEntries(): List<Entry> = if (kind == ShowKind.SERIE) catalog.allEntries(slug) else emptyList()

    /** The slugs of the entries a file is linked to, of any title. */
    suspend fun linkedEntries(videoId: String): Set<String> = videos.video(videoId).entries.mapTo(HashSet()) { it.slug }

    fun deleteShow() {
        if (_state.value.canWriteCatalog) manage({ admin.deleteShow(it) }, ::onRemoved)
    }

    /** Replaces this title with [match], first asking about the files that don't fit it, if any. */
    fun remapShow(match: MetadataMatch) {
        if (!_state.value.canRemap) return
        remapJob = manage({ show ->
            _state.update { it.copy(remap = RemapStep.Adding) }
            try {
                val plan = remapper.plan(show, match)
                if (plan.misfits.isEmpty()) applyRemap(plan) else _state.update { it.copy(remap = RemapStep.Review(plan)) }
            } catch (e: Exception) {
                // Another remap may have been started since this one was called off.
                if (e !is CancellationException) _state.update { it.copy(remap = null) }
                throw e
            }
        })
    }

    /** Goes on with a remap that was waiting for the user. */
    fun confirmRemap(plan: RemapPlan) {
        manage({ applyRemap(plan) })
    }

    private suspend fun applyRemap(plan: RemapPlan) {
        _state.update { it.copy(remap = null) }
        remapper.apply(plan)
        if (plan.isInPlace) {
            notices.show(textOf(R.string.remapped_to, plan.to.name))
            _state.update { it.copy(mappingRevision = it.mappingRevision + 1) }
            load()
        } else {
            onRemoved(plan.from)
        }
    }

    /** Calls off a remap that hasn't moved anything yet. The server may still add the new title. */
    fun cancelRemap() {
        if (_state.value.remap == null) return
        remapJob?.cancel()
        _state.update { it.copy(remap = null, isManaging = false) }
    }

    fun refreshMetadata() {
        if (_state.value.canRefreshMetadata) {
            manage({ admin.refreshMetadata(it) }) { notices.show(textOf(R.string.metadata_refresh_queued)) }
        }
    }

    fun saveVideoMapping(videoId: String, showEntrySlugs: Set<String>, selectedSlugs: Set<String>) {
        if (!_state.value.canWriteCatalog) return
        manage({ admin.saveVideoMapping(videoId, it, showEntrySlugs, selectedSlugs) }) {
            _state.update { it.copy(mappingRevision = it.mappingRevision + 1) }
            notices.show(textOf(R.string.video_mapping_saved))
            load()
        }
    }

    private fun onRemoved(show: Show) {
        events.publish(CatalogChange.Removed(show.id))
        _state.update { it.copy(isRemoved = true) }
    }

    /** Runs one change to the title at a time, keeping its error for the dialog that asked for it. */
    private fun manage(operation: suspend (Show) -> Unit, onSuccess: (Show) -> Unit = {}): Job? {
        val current = _state.value
        val show = current.show ?: return null
        if (current.isManaging || current.isRemoved) return null
        _state.update { it.copy(isManaging = true, managementError = null) }
        return viewModelScope.launch {
            val result = runSuspendCatching { operation(show) }
            _state.update {
                it.copy(
                    isManaging = false,
                    managementError = result.exceptionOrNull()?.userMessage(R.string.could_not_update_this_title),
                )
            }
            result.onSuccess { onSuccess(show) }
        }
    }

    fun clearManagementError() = _state.update { it.copy(managementError = null) }

    private fun launchReporting(onError: () -> Unit = {}, block: suspend CoroutineScope.() -> Unit) {
        viewModelScope.launchReporting(notices, onError, block)
    }

    @AssistedFactory
    fun interface Factory {
        fun create(kind: ShowKind, slug: String): ShowDetailViewModel
    }
}

/** The season to open on: the one last watched, else the one in progress, else the first with episodes. */
internal fun defaultSeason(seasons: List<Season>, lastWatched: Entry?, nextEntry: Entry?): Int? {
    val numbers = seasons.map { it.seasonNumber }
    val inProgress = nextEntry?.takeIf { (it.progress?.percent ?: 0.0) > 0.0 }
    return lastWatched?.seasonNumber?.takeIf { it in numbers }
        ?: inProgress?.seasonNumber?.takeIf { it in numbers }
        ?: seasons.firstOrNull { it.seasonNumber > 0 && (it.availableCount ?: 1) > 0 }?.seasonNumber
        ?: numbers.firstOrNull { it > 0 }
        ?: numbers.firstOrNull()
}
