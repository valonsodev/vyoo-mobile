package dev.valonso.vyoo.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.RefreshWhileShown
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.CenteredSpinner
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.Shelf
import dev.valonso.vyoo.ui.components.ShowPosterCard
import dev.valonso.vyoo.ui.components.SnackbarMessages
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.rememberListKeepingFocus
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.navigation.PlayVideo
import dev.valonso.vyoo.ui.navigation.playOrOpen
import dev.valonso.vyoo.ui.shell.LocalTopBarInset
import dev.valonso.vyoo.ui.shell.TopBarOverArtworkEffect
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onPlayVideo: PlayVideo,
    onOpenDownloads: () -> Unit,
    onGoOnline: () -> Unit,
    askDownloadQuality: Boolean,
    viewModel: HomeViewModel = graphViewModel { homeViewModel() },
    focusRegistry: TvFocusRegistry? = null,
    allowFocusRestore: Boolean = true,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The title the hero follows on TV: the one focused below it, or null for the featured one.
    var heroPreview by remember { mutableStateOf<HeroContent?>(null) }

    RefreshWhileShown(viewModel) {
        heroPreview = null
        viewModel.refreshWhileShown()
    }

    val menu = remember { EntryMenuState() }

    val playOffline = { download: DownloadEntity -> onPlayVideo(download.videoSlug, false, download.id) }
    val error = state.errorMessage
    // Only the shelves go behind the top bar of phones.
    val belowTopBar = Modifier.padding(top = LocalTopBarInset.current)
    when {
        state.isLoading -> Box(belowTopBar) { CenteredSpinner() }
        state.isOffline -> Box(belowTopBar) {
            OfflineHome(state.offlineDownloads, playOffline, onGoOnline, focusRegistry, allowFocusRestore)
        }
        error != null && state.isEmpty -> Box(belowTopBar) {
            DefaultFocusEffect(focusRegistry, RETRY_KEY)
            CenteredMessage(
                title = stringResource(R.string.could_not_load_your_library),
                body = error.asString(),
                actionLabel = stringResource(R.string.try_again),
                onAction = viewModel::refresh,
                actionModifier = Modifier.tvFocusItem(focusRegistry, RETRY_KEY),
                requestActionFocus = allowFocusRestore,
            )
        }
        else -> {
            val shelves = @Composable {
                HomeShelves(
                    state = state,
                    heroPreview = { heroPreview },
                    onPreview = { heroPreview = it },
                    onOpenShow = onOpenShow,
                    onPlayVideo = onPlayVideo,
                    onPlayOffline = playOffline,
                    onOpenDownloads = onOpenDownloads,
                    onRefresh = viewModel::refresh,
                    onOpenMenu = menu::open,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
            }
            val snackbar = remember { SnackbarHostState() }
            SnackbarMessages(viewModel.messages, snackbar)
            if (LocalIsTv.current) {
                Box(Modifier.fillMaxSize()) {
                    shelves()
                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(24.dp))
                }
            } else {
                val pullState = rememberPullToRefreshState()
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    state = pullState,
                    modifier = Modifier.fillMaxSize(),
                    indicator = {
                        PullToRefreshDefaults.Indicator(
                            state = pullState,
                            isRefreshing = state.isRefreshing,
                            modifier = belowTopBar.align(Alignment.TopCenter),
                        )
                    },
                ) {
                    shelves()
                    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                }
            }
            EntryMenu(
                menu = menu,
                viewModel = viewModel,
                state = state,
                askDownloadQuality = askDownloadQuality,
                onOpenShow = onOpenShow,
                onPlayVideo = onPlayVideo,
            )
        }
    }
}

@Composable
private fun HomeShelves(
    state: HomeUiState,
    heroPreview: () -> HeroContent?,
    onPreview: (HeroContent) -> Unit,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onPlayVideo: PlayVideo,
    onPlayOffline: (DownloadEntity) -> Unit,
    onOpenDownloads: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMenu: (Entry, isNextUp: Boolean) -> Unit,
    focusRegistry: TvFocusRegistry?,
    allowFocusRestore: Boolean,
) {
    val isTv = LocalIsTv.current
    val listState = rememberLazyListState()
    val listFocus = remember { FocusRequester() }
    var isHeroFocused by remember { mutableStateOf(false) }
    val downloadedSlugs = state.downloadedSlugs

    val firstFocusKey = state.firstFocusKey()
    DefaultFocusEffect(focusRegistry, firstFocusKey)
    LaunchedEffect(isTv, firstFocusKey) {
        if (isTv && allowFocusRestore) {
            withFrameNanos { }
            if (focusRegistry?.restoreFocus(firstFocusKey) != true) runCatching { listFocus.requestFocus() }
        }
    }
    // Going up to the hero's buttons brings all of it into view, not just them.
    LaunchedEffect(isTv, isHeroFocused) {
        if (isTv && isHeroFocused && listState.canScrollBackward) listState.animateScrollToItem(0)
    }

    // What is watched or removed from its menu leaves this shelf with the focus on it.
    val nextUp = rememberListKeepingFocus(
        // On TV the hero follows the focus along the shelf, so nothing is left out of it.
        items = if (isTv) state.nextUp else state.nextUpBelowHero,
        registry = focusRegistry,
        enabled = allowFocusRestore,
        key = { "$CONTINUE:${it.id}" },
    )

    var backToShelfStart by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    ShelfBackHandler(enabled = isTv && allowFocusRestore, backToShelfStart)
    val onCardFocused = { content: HeroContent?, backToStart: (suspend () -> Unit)? ->
        backToShelfStart = backToStart
        // Off screen, the hero has nobody to follow the focus for.
        if (content != null && listState.firstVisibleItemIndex == 0) onPreview(content)
    }

    val playHero = { content: HeroContent ->
        // Shows come without their episodes in these lists, but one of them may be the next to watch.
        val entry = content.entry ?: state.nextUp.find { it.show?.id == content.show.id }
        if (entry != null) entry.playOrOpen(onPlayVideo, onOpenShow) else content.show.playOrOpen(onPlayVideo, onOpenShow)
    }
    val topBarInset = LocalTopBarInset.current
    if (!isTv && state.featured != null) {
        val heroHeight = with(LocalDensity.current) { phoneHeroHeight(LocalWindowInfo.current.containerDpSize.height).toPx() }
        // Until the artwork, which fades out before its text, is about to leave the bar.
        val isOverArtwork by remember(listState, heroHeight) {
            derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < heroHeight * 0.4f }
        }
        TopBarOverArtworkEffect(isOverArtwork)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().focusRequester(listFocus),
        contentPadding = PaddingValues(
            top = if (state.featured == null) topBarInset else 0.dp,
            bottom = if (isTv) 64.dp else 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        state.featured?.let { featured ->
            item("hero") {
                val content = HeroContent(featured, state.featuredEntry)
                if (isTv) {
                    TvHero(
                        featured = content,
                        preview = heroPreview,
                        focusRegistry = focusRegistry,
                        onPlay = playHero,
                        onDetails = { onOpenShow(it.kind, it.slug) },
                        modifier = Modifier.onFocusChanged {
                            isHeroFocused = it.hasFocus
                            if (it.hasFocus) backToShelfStart = null
                        },
                    )
                } else {
                    PhoneHero(
                        content = content,
                        onPlay = { playHero(content) },
                        onDetails = { onOpenShow(featured.kind, featured.slug) },
                    )
                }
            }
        }
        if (nextUp.isNotEmpty()) {
            item("next_up") {
                Shelf(
                    title = stringResource(R.string.continue_watching),
                    items = nextUp,
                    itemKey = { _, item -> "$CONTINUE:${item.id}" },
                    focusRegistry = focusRegistry,
                    spacing = if (isTv) 18.dp else 14.dp,
                    onFocused = { entry, backToStart -> onCardFocused(entry.show?.let { HeroContent(it, entry) }, backToStart) },
                ) { entry, modifier ->
                    ShelfEntryCard(
                        entry = entry,
                        isDownloaded = entry.playableVideoSlug() in downloadedSlugs,
                        onClick = { entry.playOrOpen(onPlayVideo, onOpenShow) },
                        onMore = { onOpenMenu(entry, true) },
                        modifier = modifier,
                    )
                }
            }
        }
        if (state.latestItems.isNotEmpty()) {
            item("latest_entries") {
                Shelf(
                    title = stringResource(R.string.latest_episodes),
                    items = state.latestItems,
                    itemKey = { _, item -> "$LATEST:${item.id}" },
                    focusRegistry = focusRegistry,
                    spacing = if (isTv) 18.dp else 14.dp,
                    onFocused = { item, backToStart ->
                        val entry = item.primaryEntry.takeUnless { item.isGrouped }
                        onCardFocused(item.show?.let { HeroContent(it, entry) }, backToStart)
                    },
                ) { item, modifier ->
                    val show = item.show
                    if (item.isGrouped && show != null) {
                        NewEpisodesCard(show, item.episodeCount, onClick = { onOpenShow(show.kind, show.slug) }, modifier)
                    } else {
                        ShelfEntryCard(
                            entry = item.primaryEntry,
                            isDownloaded = item.primaryEntry.playableVideoSlug() in downloadedSlugs,
                            onClick = { item.primaryEntry.playOrOpen(onPlayVideo, onOpenShow) },
                            onMore = { onOpenMenu(item.primaryEntry, false) },
                            modifier = modifier,
                        )
                    }
                }
            }
        }
        listOf(
            Triple(RECENT, R.string.recently_added, state.recentlyAdded),
            Triple(TOP_RATED, R.string.top_rated, state.topRated),
        ).forEach { (key, title, shows) ->
            if (shows.isEmpty()) return@forEach
            item(key) {
                Shelf(
                    title = stringResource(title),
                    items = shows,
                    itemKey = { _, item -> "$key:${item.id}" },
                    focusRegistry = focusRegistry,
                    onFocused = { show, backToStart -> onCardFocused(HeroContent(show), backToStart) },
                    spacing = if (isTv) 18.dp else 12.dp,
                ) { show, modifier ->
                    ShowPosterCard(
                        show = show,
                        posterUrl = LocalArtwork.current.poster(show),
                        width = if (isTv) 154.dp else 128.dp,
                        onClick = { onOpenShow(show.kind, show.slug) },
                        modifier = modifier,
                    )
                }
            }
        }
        if (state.offlineDownloads.isNotEmpty()) {
            item("downloads") {
                Shelf(
                    title = stringResource(R.string.downloaded),
                    items = state.offlineDownloads.take(MAX_SHELF_DOWNLOADS),
                    itemKey = { _, item -> "$DOWNLOADS:${item.id}" },
                    focusRegistry = focusRegistry,
                    onFocused = { _, backToStart -> onCardFocused(null, backToStart) },
                    spacing = 14.dp,
                    actionLabel = stringResource(R.string.view_all).takeUnless { isTv },
                    onAction = onOpenDownloads,
                ) { download, modifier -> OfflineCard(download, onClick = { onPlayOffline(download) }, modifier) }
            }
        }
        if (state.isEmpty && state.latestItems.isEmpty()) {
            item("empty") {
                StateMessagePanel(
                    title = stringResource(R.string.your_library_is_empty),
                    body = stringResource(R.string.scan_media_on_your_kyoo_server_then),
                    actionLabel = stringResource(R.string.refresh),
                    onAction = onRefresh,
                    actionModifier = Modifier.tvFocusItem(focusRegistry, RETRY_KEY),
                )
            }
        }
    }
}

/**
 * Back, from further along a shelf, returns to its first card instead of leaving the page.
 * [backToStart] does that, and is null when there is nothing to go back to.
 */
@Composable
private fun ShelfBackHandler(enabled: Boolean, backToStart: (suspend () -> Unit)?) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(enabled) { if (!enabled) running?.cancel() }
    // Presses while it is on its way are taken too, so they don't leave the page either.
    BackHandler(enabled = enabled && (running != null || backToStart != null)) {
        if (running == null && backToStart != null) {
            running = scope.launch {
                try {
                    backToStart()
                } finally {
                    running = null
                }
            }
        }
    }
}

/** The first thing on the page that can have focus. */
private fun HomeUiState.firstFocusKey(): String =
    if (featured != null) "hero_play"
    else nextUp.firstOrNull()?.let { "$CONTINUE:${it.id}" }
        ?: latestItems.firstOrNull()?.let { "$LATEST:${it.id}" }
        ?: recentlyAdded.firstOrNull()?.let { "$RECENT:${it.id}" }
        ?: topRated.firstOrNull()?.let { "$TOP_RATED:${it.id}" }
        ?: offlineDownloads.firstOrNull()?.let { "$DOWNLOADS:${it.id}" }
        ?: RETRY_KEY

// Focus keys, or what they start with.
private const val RETRY_KEY = "home_retry"
private const val CONTINUE = "continue"
private const val LATEST = "latest"
private const val RECENT = "recent"
private const val TOP_RATED = "top_rated"
private const val DOWNLOADS = "home_dl"

private const val MAX_SHELF_DOWNLOADS = 10
