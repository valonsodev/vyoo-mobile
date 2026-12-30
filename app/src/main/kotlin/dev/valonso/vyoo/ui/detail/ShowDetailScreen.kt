package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.ui.components.SnackbarMessages
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.rememberTvFocusRegistry
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.navigation.PlayVideo
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.textOf

@Composable
fun ShowDetailScreen(
    viewModel: ShowDetailViewModel,
    askDownloadQuality: Boolean,
    onBack: () -> Unit,
    onRemoved: () -> Unit,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onOpenPerson: (slug: String) -> Unit,
    onOpenStudio: (slug: String) -> Unit,
    onPlayVideo: PlayVideo,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val page = rememberDetailPageState(viewModel, askDownloadQuality, onPlayVideo)
    val snackbarHostState = remember { SnackbarHostState() }

    ProgressRefresh(viewModel)
    SnackbarMessages(viewModel.messages, snackbarHostState)
    LaunchedEffect(state.isRemoved) {
        if (state.isRemoved) onRemoved()
    }
    // An open dialog shows the error itself.
    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(state.managementError, page.panel) {
        val error = state.managementError
        if (error != null && page.panel == null) {
            snackbarHostState.showSnackbar(error.resolve(resources))
            viewModel.clearManagementError()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val show = state.show
        val error = state.errorMessage
        when {
            show != null -> {
                ShowDetailContent(show, state, page, viewModel, onBack, onOpenShow, onOpenPerson, onOpenStudio)
                DetailDialogs(show, state, page, viewModel)
            }
            state.isLoading -> CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center),
            )
            error != null -> StateMessagePanel(
                title = stringResource(R.string.could_not_load_details),
                body = error.asString(),
                actionLabel = stringResource(R.string.retry),
                onAction = viewModel::load,
                modifier = Modifier.align(Alignment.Center),
                requestActionFocus = true,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }
}

/**
 * Keeps progress current: on coming back to the page, as after playing something, and when the server
 * takes the last report of what was played. Not while the player is over it: it reports all along.
 */
@Composable
private fun ProgressRefresh(viewModel: ShowDetailViewModel) {
    // Saved, so that coming back to a page the system recreated in the meantime counts too.
    var hasResumed by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (hasResumed) viewModel.refreshProgress() else hasResumed = true
            viewModel.refreshOnProgress()
        }
    }
}

@Composable
private fun ShowDetailContent(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
    onBack: () -> Unit,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onOpenPerson: (slug: String) -> Unit,
    onOpenStudio: (slug: String) -> Unit,
) {
    val isTv = LocalIsTv.current
    val listState = rememberLazyListState()
    val focusRegistry = rememberTvFocusRegistry()
    val episodeFocus = rememberEpisodeFocus(show, state, listState)
    var heroHasFocus by remember { mutableStateOf(false) }
    if (isTv) {
        InitialFocus(show, listState, focusRegistry)
        LaunchedEffect(heroHasFocus) {
            if (heroHasFocus && listState.canScrollBackward) listState.animateScrollToItem(0)
        }
    }

    val arrived = listOf(state.seasons, state.entries, state.extras, state.staff).map { it.isNotEmpty() }
    val layout = remember(isTv, focusRegistry, arrived) { DetailLayout(isTv, focusRegistry, arrived) }
    val studios = remember(show.studios) {
        show.studios.orEmpty().filter { it.name.isNotBlank() && it.slug.isNotBlank() }
    }
    val tags = remember(show.tags) { show.tags.filter { it.isNotBlank() }.take(MAX_TAGS) }
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (if (isTv) 64.dp else 44.dp) + navigationBarHeight),
        verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
    ) {
        // The artwork and the buttons are one item, so that focusing Play never scrolls the artwork away.
        item(key = "hero") {
            Column(
                modifier = Modifier.onFocusChanged { heroHasFocus = it.hasFocus },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DetailHero(
                    show = show,
                    actions = rememberTitleActions(show, state, page, viewModel),
                    page = page,
                    onBack = onBack,
                    backModifier = Modifier.tvFocusItem(focusRegistry, FOCUS_BACK),
                )
                DetailHeroButtons(show, state, page, viewModel, layout, episodeFocus)
            }
        }
        // Nothing here takes focus: what does goes below the episodes, to keep them one press away from Play.
        if (show.hasOverview) item(key = "overview") { Overview(show, layout) }
        if (show.isSerie) {
            episodes(show, state, page, viewModel, layout, episodeFocus)
            extras(state.extras, layout, onPlay = { page.play(it.slug) })
        }
        show.collection?.let { parentCollection(it, layout, onOpenShow) }
        if (show.isCollection) {
            posters(
                key = "collection_shows",
                title = textOf(R.string.in_this_collection, state.collectionShows.size),
                shows = state.collectionShows,
                layout = layout,
                onOpenShow = onOpenShow,
            )
        }
        cast(state.staff, layout, onOpenPerson)
        studiosAndTags(studios, tags, layout, onOpenStudio)
        posters("similar", textOf(R.string.more_like_this), state.similarShows, layout, onOpenShow)
    }
}

/** Puts focus back on what had it before leaving the page or, on opening it, on Play. */
@Composable
private fun InitialFocus(show: Show, listState: LazyListState, focusRegistry: TvFocusRegistry) {
    // Only once per page: the sections that arrive later must not take focus from what the user is on.
    LaunchedEffect(show.id) {
        withFrameNanos { }
        val fallback = if (show.playableVideoSlug() != null) FOCUS_PLAY else FOCUS_BACK
        if (!focusRegistry.restoreFocus(fallbackKey = fallback)) {
            listState.scrollToItem(0)
            withFrameNanos { }
            focusRegistry.focus(fallback)
        }
    }
}

internal const val FOCUS_BACK = "detail_back"
internal const val FOCUS_PLAY = "play"

/** Between the sections of the page. */
internal val SECTION_SPACING = 20.dp

private const val MAX_TAGS = 24
