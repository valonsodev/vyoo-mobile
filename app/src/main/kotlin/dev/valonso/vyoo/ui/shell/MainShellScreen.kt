package dev.valonso.vyoo.ui.shell

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.ui.components.rememberTvFocusRegistry
import dev.valonso.vyoo.ui.downloads.DownloadsScreen
import dev.valonso.vyoo.ui.history.HistoryScreen
import dev.valonso.vyoo.ui.home.HomeScreen
import dev.valonso.vyoo.ui.library.LibraryScreen
import dev.valonso.vyoo.ui.library.WatchlistScreen
import dev.valonso.vyoo.ui.navigation.PlayVideo
import dev.valonso.vyoo.ui.search.SearchScreen
import dev.valonso.vyoo.ui.search.SearchViewModel
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** The app's main pages. History and Search are only tabs on TV: phones open them as pages of their own. */
enum class MainTab(@param:StringRes val label: Int) {
    HOME(R.string.home),
    LIBRARY(R.string.library),
    WATCHLIST(R.string.watchlist),
    HISTORY(R.string.history),
    DOWNLOADS(R.string.downloads),
    SEARCH(R.string.search),
}

@get:DrawableRes
internal val MainTab.icon: Int
    get() = when (this) {
        MainTab.HOME -> R.drawable.ic_home
        MainTab.LIBRARY -> R.drawable.ic_video_library
        MainTab.WATCHLIST -> R.drawable.ic_bookmark
        MainTab.HISTORY -> R.drawable.ic_history
        MainTab.DOWNLOADS -> R.drawable.ic_download
        MainTab.SEARCH -> R.drawable.ic_search
    }

/** The main pages, behind a sidebar on TV and a navigation bar or rail on phones. */
@Composable
fun MainShellScreen(
    activeServer: ServerEntity?,
    servers: List<ServerEntity>,
    isOffline: Boolean,
    askDownloadQuality: Boolean,
    searchViewModel: SearchViewModel,
    onSwitchServer: (Long) -> Unit,
    onSetOfflineMode: (Boolean) -> Unit,
    onAddServer: () -> Unit,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayVideo: PlayVideo,
) {
    var activeTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    // Another server's pages start fresh: scroll positions and focus are kept for each.
    val serverId = activeServer?.id ?: 0L
    val tabStates = rememberSaveableStateHolder()
    val focusRegistries = MainTab.entries.associateWith { rememberTvFocusRegistry(serverId, it.name) }
    val playOffline = { download: DownloadEntity -> onPlayVideo(download.videoSlug, false, download.id) }

    val tabContent: @Composable (Boolean) -> Unit = { allowFocusRestore ->
        val focusRegistry = focusRegistries.getValue(activeTab)
        tabStates.SaveableStateProvider("${serverId}_${activeTab.name}") {
            when (activeTab) {
                MainTab.HOME -> HomeScreen(
                    onOpenShow = onOpenShow,
                    onPlayVideo = onPlayVideo,
                    onOpenDownloads = { activeTab = MainTab.DOWNLOADS },
                    onGoOnline = { onSetOfflineMode(false) },
                    askDownloadQuality = askDownloadQuality,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
                MainTab.LIBRARY -> LibraryScreen(
                    onOpenShow = onOpenShow,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
                MainTab.WATCHLIST -> WatchlistScreen(
                    onOpenShow = onOpenShow,
                    onOpenHistory = onOpenHistory,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
                MainTab.HISTORY -> HistoryScreen(
                    onBack = null,
                    onOpenShow = onOpenShow,
                    onPlayVideo = onPlayVideo,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
                MainTab.DOWNLOADS -> DownloadsScreen(
                    onPlay = playOffline,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
                MainTab.SEARCH -> SearchScreen(
                    viewModel = searchViewModel,
                    onBack = null,
                    onOpenShow = onOpenShow,
                    onPlayOffline = playOffline,
                    focusRegistry = focusRegistry,
                    allowFocusRestore = allowFocusRestore,
                )
            }
        }
    }

    if (LocalIsTv.current) {
        TvMainShell(
            serverName = activeServer?.name,
            activeTab = activeTab,
            focusRegistry = focusRegistries.getValue(activeTab),
            onSelectTab = { activeTab = it },
            onOpenSettings = onOpenSettings,
            content = tabContent,
        )
    } else {
        PhoneMainShell(
            serverName = activeServer?.name,
            servers = servers,
            isOffline = isOffline,
            activeTab = activeTab,
            onSelectTab = { activeTab = it },
            onSwitchServer = onSwitchServer,
            onSetOfflineMode = onSetOfflineMode,
            onAddServer = onAddServer,
            onOpenSearch = onOpenSearch,
            onOpenSettings = onOpenSettings,
        ) { tabContent(true) }
    }
}
