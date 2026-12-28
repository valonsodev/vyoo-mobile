package dev.valonso.vyoo.di

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.api.createHttpClient
import dev.valonso.vyoo.data.db.DownloadDao
import dev.valonso.vyoo.data.db.VyooDatabase
import dev.valonso.vyoo.data.db.PendingProgressDao
import dev.valonso.vyoo.data.db.ServerDao
import dev.valonso.vyoo.data.db.ShowTrackPrefDao
import dev.valonso.vyoo.data.downloads.Downloader
import dev.valonso.vyoo.data.downloads.ProgressRepository
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.prefs.settingsDataStore
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.subtitles.CustomFontStore
import dev.valonso.vyoo.ui.AppViewModel
import dev.valonso.vyoo.ui.admin.AdminViewModel
import dev.valonso.vyoo.ui.detail.ShowDetailViewModel
import dev.valonso.vyoo.ui.downloads.DownloadsViewModel
import dev.valonso.vyoo.ui.history.HistoryViewModel
import dev.valonso.vyoo.ui.home.HomeViewModel
import dev.valonso.vyoo.ui.library.LibraryViewModel
import dev.valonso.vyoo.ui.library.WatchlistViewModel
import dev.valonso.vyoo.ui.people.PersonViewModel
import dev.valonso.vyoo.ui.people.StudioViewModel
import dev.valonso.vyoo.ui.search.SearchViewModel
import dev.valonso.vyoo.ui.settings.AccountViewModel
import dev.valonso.vyoo.ui.settings.SettingsViewModel
import dev.valonso.vyoo.ui.settings.SsoRedirects
import dev.valonso.vyoo.ui.settings.SubtitleStyleViewModel
import dev.valonso.vyoo.ui.setup.SetupViewModel
import dev.valonso.vyoo.util.ApplicationScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient

@DependencyGraph(AppScope::class)
interface AppGraph {
    val applicationScope: ApplicationScope
    val okHttpClient: OkHttpClient
    val settings: SettingsStore
    val customFonts: CustomFontStore
    val ssoRedirects: SsoRedirects
    val playerControllerFactory: VyooPlayerController.Factory

    // What the workers run on.
    val downloadDao: DownloadDao
    val downloader: Downloader
    val progressRepository: ProgressRepository

    fun appViewModel(): AppViewModel
    fun setupViewModel(): SetupViewModel
    fun homeViewModel(): HomeViewModel
    fun libraryViewModel(): LibraryViewModel
    fun watchlistViewModel(): WatchlistViewModel
    fun historyViewModel(): HistoryViewModel
    fun downloadsViewModel(): DownloadsViewModel
    fun searchViewModel(): SearchViewModel
    fun settingsViewModel(): SettingsViewModel
    fun accountViewModel(): AccountViewModel
    fun subtitleStyleViewModel(): SubtitleStyleViewModel
    fun adminViewModel(): AdminViewModel
    val showDetailViewModelFactory: ShowDetailViewModel.Factory
    val personViewModelFactory: PersonViewModel.Factory
    val studioViewModelFactory: StudioViewModel.Factory

    @Provides
    fun provideContext(application: Application): Context = application

    @Provides
    @SingleIn(AppScope::class)
    fun provideOkHttpClient(sessions: SessionHolder): OkHttpClient = createHttpClient(sessions)

    @Provides
    fun provideSettingsDataStore(context: Context): DataStore<AppSettings> = context.settingsDataStore

    @Provides
    @SingleIn(AppScope::class)
    fun provideDatabase(context: Context): VyooDatabase =
        Room.databaseBuilder<VyooDatabase>(context, "vyoo.db")
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            // Nothing is released yet, so there are no older versions to migrate from.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideServerDao(database: VyooDatabase): ServerDao = database.servers()

    @Provides
    fun provideDownloadDao(database: VyooDatabase): DownloadDao = database.downloads()

    @Provides
    fun providePendingProgressDao(database: VyooDatabase): PendingProgressDao = database.pendingProgress()

    @Provides
    fun provideShowTrackPrefDao(database: VyooDatabase): ShowTrackPrefDao = database.showTrackPrefs()

    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides application: Application): AppGraph
    }
}

/** The app's dependency graph, for composables that create view models. */
val LocalAppGraph = staticCompositionLocalOf<AppGraph> { error("No AppGraph provided") }

/** The view model [create] makes, kept as long as the navigation entry (or activity) it is asked from. */
@Composable
inline fun <reified VM : ViewModel> graphViewModel(crossinline create: AppGraph.() -> VM): VM {
    val graph = LocalAppGraph.current
    return viewModel { graph.create() }
}
