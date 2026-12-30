package dev.valonso.vyoo.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.Paged
import dev.valonso.vyoo.ui.PagedList
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.components.CardGrid
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.CollectionBackdropCard
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.LoadMoreEffect
import dev.valonso.vyoo.ui.components.PosterGridSkeleton
import dev.valonso.vyoo.ui.components.RandomTitleButton
import dev.valonso.vyoo.ui.components.SectionHeader
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.fullWidthItem
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.pagingFooter
import dev.valonso.vyoo.ui.components.showPosters
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.library.FiltersChip
import dev.valonso.vyoo.ui.library.LibraryFiltersSheet
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.genreLabel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Finds titles on the server or, offline, downloads. [onBack] is null where there is no page to go back to. */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBack: (() -> Unit)?,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit,
    focusRegistry: TvFocusRegistry? = null,
    allowFocusRestore: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val fieldFocus = remember { FocusRequester() }
    // The field's own copy of the query: the view model's comes back too late for the cursor.
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length)))
    }
    var showFilters by remember { mutableStateOf(false) }

    // Coming back from a title finds the page as it was left: same focus, and the keyboard up if it was.
    var isReturning by rememberSaveable { mutableStateOf(false) }
    var savedImeBottom by rememberSaveable { mutableIntStateOf(0) }
    var expectedImeBottom by remember { mutableIntStateOf(savedImeBottom) }
    val openShow = { show: Show ->
        savedImeBottom = ime.getBottom(density)
        isReturning = true
        viewModel.rememberSearch()
        onOpenShow(show.kind, show.slug)
    }

    val setQuery = { text: String ->
        query = TextFieldValue(text, TextRange(text.length))
        viewModel.setQuery(text)
    }
    // What is on the page before searching for anything.
    val showsLanding = !state.isOffline && !state.isSearching
    LaunchedEffect(showsLanding, state.genres == null) { if (showsLanding) viewModel.loadGenres() }
    // Back from a genre goes to the others.
    var openGenre by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = allowFocusRestore && !state.isOffline && state.query.isBlank() && state.isSearching) {
        viewModel.setFilters(LibraryFilters())
    }
    // What was pressed on the landing page leaves with it, and the focus has to go somewhere.
    var isAwaitingResults by remember { mutableStateOf(false) }
    val awaitResults = {
        isAwaitingResults = isTv
        focusRegistry?.focus(FILTERS_KEY)
    }
    if (isTv) {
        ResultsFocusEffect(viewModel.shows, isAwaitingResults, focusRegistry, onDone = { isAwaitingResults = false })
        LaunchedEffect(showsLanding) {
            val genre = openGenre
            if (showsLanding && genre != null) {
                openGenre = null
                withFrameNanos { }
                focusRegistry?.focus(genreFocusKey(genre))
            }
        }
    }

    DefaultFocusEffect(focusRegistry, FIELD_KEY)
    LaunchedEffect(Unit) {
        if (query.text != viewModel.state.value.query) viewModel.setQuery(query.text)
        if (isTv) {
            if (allowFocusRestore) {
                withFrameNanos { }
                val restored = isReturning && focusRegistry?.restoreFocus(FIELD_KEY) == true
                if (!restored) runCatching { fieldFocus.requestFocus() }
            }
        } else if (!isReturning || savedImeBottom > 0) {
            runCatching { fieldFocus.requestFocus() }
        }
        if (expectedImeBottom > 0) {
            keyboard?.show()
            // Until it is back up, its place is kept, so the results don't move.
            withTimeoutOrNull(700L) { snapshotFlow { ime.getBottom(density) }.first { it >= expectedImeBottom } }
            expectedImeBottom = 0
        }
        isReturning = false
        savedImeBottom = 0
    }

    val isOwnPage = onBack != null
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .then(
                if (isOwnPage) Modifier.windowInsetsPadding(ime.union(WindowInsets(bottom = expectedImeBottom))) else Modifier,
            ),
    ) {
        SearchBar(
            query = query,
            onQueryChange = {
                val changed = it.text != query.text
                query = it
                if (changed) viewModel.setQuery(it.text)
            },
            state = state,
            onSearch = {
                viewModel.rememberSearch()
                viewModel.search()
            },
            onBack = onBack,
            onOpenFilters = { showFilters = true },
            pickRandom = viewModel::randomShow,
            onOpenShow = openShow,
            fieldFocus = fieldFocus,
            focusRegistry = focusRegistry,
        )
        val bottomInset = if (isOwnPage) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
        if (showsLanding && (state.genres?.isEmpty() != true || state.recentSearches.isNotEmpty())) {
            SearchLanding(
                recentSearches = state.recentSearches,
                genres = state.genres,
                onSearch = {
                    setQuery(it)
                    awaitResults()
                },
                onForget = viewModel::forgetSearch,
                onForgetAll = viewModel::forgetAllSearches,
                onOpenGenre = { genre ->
                    keyboard?.hide()
                    viewModel.setFilters(LibraryFilters(genres = setOf(genre)))
                    openGenre = genre
                    awaitResults()
                },
                bottomInset = bottomInset,
                focusRegistry = focusRegistry,
            )
        } else {
            SearchResults(
                state = state,
                shows = viewModel.shows,
                onRetry = viewModel::search,
                onOpenShow = openShow,
                onPlayOffline = onPlayOffline,
                bottomInset = bottomInset,
                focusRegistry = focusRegistry,
            )
        }
    }

    if (showFilters && !state.isOffline) {
        LibraryFiltersSheet(state.filters, state.isSignedIn, viewModel::setFilters, onDismiss = { showFilters = false })
    }
}

/** While [isAwaiting], moves the focus on to the first result once there is one, unless the user has moved it. */
@Composable
private fun ResultsFocusEffect(
    shows: PagedList<Show>,
    isAwaiting: Boolean,
    focusRegistry: TvFocusRegistry?,
    onDone: () -> Unit,
) {
    LaunchedEffect(isAwaiting) {
        if (!isAwaiting) return@LaunchedEffect
        // From the list itself: what is composed may still be from before the search began.
        val found = shows.state.first { !it.isLoading }
        // Collections go below the rest.
        val first = found.items.firstOrNull { !it.isCollection } ?: found.items.firstOrNull()
        if (first != null) {
            val key = if (first.isCollection) "search_col:${first.id}" else "search_show:${first.id}"
            // It takes a few frames for the results to be there.
            for (attempt in 1..FOCUS_ATTEMPTS) {
                withFrameNanos { }
                if (focusRegistry?.lastFocusedKey != FILTERS_KEY || focusRegistry.focus(key)) break
            }
        }
        onDone()
    }
}

@Composable
private fun SearchBar(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    state: SearchUiState,
    onSearch: () -> Unit,
    onBack: (() -> Unit)?,
    onOpenFilters: () -> Unit,
    pickRandom: suspend () -> Show,
    onOpenShow: (Show) -> Unit,
    fieldFocus: FocusRequester,
    focusRegistry: TvFocusRegistry?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = pagePadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onBack != null) {
            AdaptiveIconCircleButton(
                icon = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
                size = 42.dp,
                shape = RoundedCornerShape(8.dp),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        }
        SearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(if (state.isOffline) R.string.search_downloads else R.string.search_library),
            onSearch = onSearch,
            focusRequester = fieldFocus,
            modifier = Modifier.weight(1f),
            fieldModifier = Modifier.tvFocusItem(focusRegistry, FIELD_KEY),
        )
        if (!state.isOffline) {
            FiltersChip(state.filters.activeCount, onOpenFilters, Modifier.tvFocusItem(focusRegistry, FILTERS_KEY))
            RandomTitleButton(pickRandom, onOpenShow, Modifier.tvFocusItem(focusRegistry, "search_random"))
        }
    }
}

@Composable
private fun SearchResults(
    state: SearchUiState,
    shows: PagedList<Show>,
    onRetry: () -> Unit,
    onOpenShow: (Show) -> Unit,
    onPlayOffline: (DownloadEntity) -> Unit,
    bottomInset: Dp,
    focusRegistry: TvFocusRegistry?,
) {
    val found by shows.state.collectAsStateWithLifecycle()
    val error = found.error
    // Without a query, one genre is what the page is about.
    val heading = state.filters.genres.singleOrNull()?.takeIf { state.query.isBlank() }?.let(::genreLabel)
    when {
        !state.isSearching -> CenteredMessage(
            title = stringResource(R.string.find_something_to_watch),
            body = stringResource(R.string.type_a_title_to_search_your_library),
        )
        state.isOffline -> when {
            state.downloads == null -> Unit
            state.downloads.isEmpty() -> CenteredMessage(
                title = stringResource(R.string.no_matching_downloads),
                body = stringResource(R.string.nothing_in_your_offline_downloads_matches, state.query),
            )
            else -> DownloadResults(state.downloads, onPlayOffline, bottomInset, focusRegistry)
        }
        found.isInitialLoading -> PosterGridSkeleton(
            topPadding = RESULTS_TOP_PADDING,
            bottomPadding = 20.dp + bottomInset,
            heading = heading?.asString(),
        )
        // Another search is another list: it starts from the top.
        found.items.isNotEmpty() -> key(state.query, state.filters) {
            ShowResults(heading?.asString(), shows, found, onOpenShow, bottomInset, focusRegistry)
        }
        error != null -> CenteredMessage(stringResource(R.string.search_failed), error.asString(), stringResource(R.string.retry), onRetry)
        state.query.isBlank() -> CenteredMessage(stringResource(R.string.no_matching_titles), stringResource(R.string.try_clearing_your_filters))
        else -> CenteredMessage(
            title = stringResource(R.string.no_results_for, state.query),
            body = stringResource(R.string.try_another_spelling_or_a_shorter_keyword),
        )
    }
}

/** Movies and series in a grid, with collections apart: they hold some of the titles above them. */
@Composable
private fun ShowResults(
    heading: String?,
    shows: PagedList<Show>,
    found: Paged<Show>,
    onOpen: (Show) -> Unit,
    bottomInset: Dp,
    focusRegistry: TvFocusRegistry?,
) {
    val isTv = LocalIsTv.current
    val artwork = LocalArtwork.current
    val (collections, titles) = remember(found.items) { found.items.partition { it.isCollection } }
    val gridState = rememberLazyGridState()
    LoadMoreEffect(gridState, shows)
    CardGrid(
        state = gridState,
        topPadding = RESULTS_TOP_PADDING,
        bottomPadding = (if (isTv) 64.dp else 20.dp) + bottomInset,
    ) {
        if (heading != null) fullWidthItem("heading") { SectionHeader(heading) }
        showPosters(titles, "search_show", focusRegistry, onOpen, titleMaxLines = 2)
        if (collections.isNotEmpty()) {
            fullWidthItem("collections") {
                Column(
                    modifier = Modifier.padding(top = if (titles.isNotEmpty()) 12.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SectionHeader(stringResource(R.string.collections))
                    LazyRow(
                        contentPadding = PaddingValues(if (isTv) 8.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(collections, key = { it.id }) { collection ->
                            CollectionBackdropCard(
                                show = collection,
                                backdropUrl = artwork.backdrop(collection),
                                width = if (isTv) 268.dp else 224.dp,
                                onClick = { onOpen(collection) },
                                modifier = Modifier.tvFocusItem(focusRegistry, "search_col:${collection.id}"),
                            )
                        }
                    }
                }
            }
        }
        pagingFooter(found, onRetry = shows::retry)
    }
}

@Composable
private fun DownloadResults(
    results: List<DownloadEntity>,
    onPlay: (DownloadEntity) -> Unit,
    bottomInset: Dp,
    focusRegistry: TvFocusRegistry?,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = pagePadding, end = pagePadding, top = 12.dp, bottom = 16.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(results, key = { it.id }) { download ->
            AdaptiveFocusCard(
                onClick = { onPlay(download) },
                modifier = Modifier.fillMaxWidth().tvFocusItem(focusRegistry, "search_dl:${download.id}"),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(download.title, style = MaterialTheme.typography.titleMedium)
                    download.subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private const val FIELD_KEY = "search_input"
internal const val FILTERS_KEY = "search_filters"
private const val FOCUS_ATTEMPTS = 10
private val RESULTS_TOP_PADDING = 10.dp
