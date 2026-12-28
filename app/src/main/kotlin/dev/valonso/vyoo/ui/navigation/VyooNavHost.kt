package dev.valonso.vyoo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.AppRootState
import dev.valonso.vyoo.ui.AppViewModel
import dev.valonso.vyoo.ui.admin.AdminScreen
import dev.valonso.vyoo.ui.detail.ShowDetailScreen
import dev.valonso.vyoo.ui.history.HistoryScreen
import dev.valonso.vyoo.ui.people.PersonScreen
import dev.valonso.vyoo.ui.people.StudioScreen
import dev.valonso.vyoo.ui.search.SearchScreen
import dev.valonso.vyoo.ui.settings.AboutScreen
import dev.valonso.vyoo.ui.settings.SettingsScreen
import dev.valonso.vyoo.ui.settings.SubtitleStyleScreen
import dev.valonso.vyoo.ui.setup.SetupScreen
import dev.valonso.vyoo.ui.shell.MainShellScreen

@Composable
fun VyooNavHost(root: AppRootState, appViewModel: AppViewModel, onPlayVideo: PlayVideo) {
    val navigator = rememberNavigator(if (root.activeServer == null) SetupRoute(allowCancel = false) else MainRoute)

    // Removing the last server leaves nothing to browse: start over by adding one.
    LaunchedEffect(root.activeServer == null) {
        if (root.activeServer == null && navigator.current !is SetupRoute) navigator.reset(SetupRoute(allowCancel = false))
    }

    // Kept here rather than in its page, so a search is still there after closing and reopening it.
    val searchViewModel = graphViewModel { searchViewModel() }

    NavDisplay(
        backStack = navigator.backStack,
        onBack = navigator::back,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<SetupRoute> { route ->
                SetupScreen(
                    allowCancel = route.allowCancel,
                    onCompleted = { if (route.allowCancel) navigator.back() else navigator.reset(MainRoute) },
                    onCancel = navigator::back,
                )
            }
            entry<MainRoute> {
                MainShellScreen(
                    activeServer = root.activeServer,
                    servers = root.servers,
                    isOffline = root.isOffline,
                    askDownloadQuality = root.asksDownloadQuality,
                    searchViewModel = searchViewModel,
                    onSwitchServer = appViewModel::switchServer,
                    onSetOfflineMode = appViewModel::setOfflineMode,
                    onAddServer = { navigator.open(SetupRoute(allowCancel = true)) },
                    onOpenShow = navigator::openShow,
                    onOpenSearch = { navigator.open(SearchRoute) },
                    onOpenSettings = { navigator.open(SettingsRoute) },
                    onOpenHistory = { navigator.open(HistoryRoute) },
                    onPlayVideo = onPlayVideo,
                )
            }
            entry<ShowDetailRoute> { route ->
                ShowDetailScreen(
                    viewModel = graphViewModel { showDetailViewModelFactory.create(route.kind, route.slug) },
                    askDownloadQuality = root.asksDownloadQuality,
                    onBack = navigator::back,
                    onRemoved = { navigator.close(route) },
                    onOpenShow = navigator::openShow,
                    onOpenPerson = { navigator.open(PersonRoute(it)) },
                    onOpenStudio = { navigator.open(StudioRoute(it)) },
                    onPlayVideo = onPlayVideo,
                )
            }
            entry<PersonRoute> { route ->
                PersonScreen(
                    viewModel = graphViewModel { personViewModelFactory.create(route.slug) },
                    onBack = navigator::back,
                    onOpenShow = navigator::openShow,
                )
            }
            entry<StudioRoute> { route ->
                StudioScreen(
                    viewModel = graphViewModel { studioViewModelFactory.create(route.slug) },
                    onBack = navigator::back,
                    onOpenShow = navigator::openShow,
                )
            }
            entry<HistoryRoute> {
                HistoryScreen(onBack = navigator::back, onOpenShow = navigator::openShow, onPlayVideo = onPlayVideo)
            }
            entry<SearchRoute> {
                SearchScreen(
                    viewModel = searchViewModel,
                    onBack = navigator::back,
                    onOpenShow = navigator::openShow,
                    onPlayOffline = { onPlayVideo(it.videoSlug, false, it.id) },
                )
            }
            entry<SettingsRoute> {
                SettingsScreen(
                    onBack = navigator::back,
                    onAddServer = { navigator.open(SetupRoute(allowCancel = true)) },
                    onOpenSubtitleStyle = { navigator.open(SubtitleStyleRoute) },
                    onOpenAbout = { navigator.open(AboutRoute) },
                    onOpenAdmin = { navigator.open(AdminRoute) },
                )
            }
            entry<SubtitleStyleRoute> { SubtitleStyleScreen(onBack = navigator::back) }
            entry<AboutRoute> { AboutScreen(onBack = navigator::back) }
            entry<AdminRoute> { AdminScreen(onBack = navigator::back) }
        },
    )
}
