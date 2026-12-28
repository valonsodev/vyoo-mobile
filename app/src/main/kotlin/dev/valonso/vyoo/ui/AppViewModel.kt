package dev.valonso.vyoo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.prefs.ThemeMode
import dev.valonso.vyoo.data.repo.AccountRepository
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.data.repo.ServerRepository
import dev.valonso.vyoo.util.launchLogged
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import timber.log.Timber

data class AppRootState(
    val isInitialized: Boolean = false,
    val activeServer: ServerEntity? = null,
    val servers: List<ServerEntity> = emptyList(),
    // Only the settings every page depends on: the whole app recomposes with this.
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val preferOriginalArtwork: Boolean = true,
    val isOffline: Boolean = false,
    val asksDownloadQuality: Boolean = false,
)

@Inject
class AppViewModel(
    private val servers: ServerRepository,
    private val settings: SettingsStore,
    private val accounts: AccountRepository,
    private val sources: ContentSources,
) : ViewModel() {
    private val initialized = MutableStateFlow(false)

    val state: StateFlow<AppRootState> =
        combine(initialized, servers.activeServer, servers.servers, settings.settings) { initialized, active, all, prefs ->
            AppRootState(
                isInitialized = initialized,
                activeServer = active,
                servers = all,
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                preferOriginalArtwork = prefs.preferOriginalArtwork,
                isOffline = prefs.offlineMode,
                asksDownloadQuality = prefs.asksDownloadQuality,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppRootState())

    init {
        viewModelScope.launchLogged {
            // Even if reading the active server fails, leave the splash so the app stays usable.
            try {
                servers.initializeActiveSession()
            } finally {
                initialized.value = true
            }
            // Load the account of each server made active, which applies its shared settings here.
            sources.current.distinctUntilChangedBy { it.session.serverId to it.isOffline }.collectLatest { source ->
                if (source.isOffline) return@collectLatest
                runSuspendCatching { accounts.refresh() }.onFailure { Timber.w(it, "Could not load the account") }
            }
        }
    }

    fun switchServer(serverId: Long) {
        viewModelScope.launchLogged { servers.switchServer(serverId) }
    }

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launchLogged { settings.update { it.copy(offlineMode = enabled) } }
    }
}
