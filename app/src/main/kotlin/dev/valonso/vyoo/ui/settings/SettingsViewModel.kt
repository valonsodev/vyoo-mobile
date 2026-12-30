package dev.valonso.vyoo.ui.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.data.downloads.DownloadRepository
import dev.valonso.vyoo.data.prefs.AccountSettings
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.repo.AccountRepository
import dev.valonso.vyoo.data.repo.ServerRepository
import dev.valonso.vyoo.subtitles.SubtitleFontCache
import dev.valonso.vyoo.ui.UserMessages
import dev.valonso.vyoo.ui.launchReporting
import dev.valonso.vyoo.util.ApplicationScope
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.launchLogged
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val servers: List<ServerEntity> = emptyList(),
    val storage: StorageUse = StorageUse(),
)

data class StorageUse(val downloadsBytes: Long = 0L, val cacheBytes: Long = 0L)

/** This device's settings, servers and storage. The account is [AccountViewModel]'s. */
@Inject
class SettingsViewModel(
    private val application: Application,
    private val settings: SettingsStore,
    private val servers: ServerRepository,
    private val downloads: DownloadRepository,
    private val accounts: AccountRepository,
    private val subtitleFonts: SubtitleFontCache,
    private val appScope: ApplicationScope,
) : ViewModel() {
    private val storage = MutableStateFlow(StorageUse())

    val state: StateFlow<SettingsUiState> =
        combine(settings.settings, servers.servers, storage, ::SettingsUiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private val notices = UserMessages()
    val messages: Flow<UiText> = notices.flow

    init {
        launchReporting { measureStorage() }
    }

    /**
     * Changes the settings on this device, then saves on the account those it shares with other
     * clients. That runs in the app scope, so leaving Settings doesn't drop it.
     */
    fun update(transform: (AppSettings) -> AppSettings) = launchReporting {
        val before = settings.current()
        val after = settings.update(transform)
        val shared = AccountSettings.changedKeys(before, after)
        if (shared.isNotEmpty()) {
            appScope.launchLogged {
                runSuspendCatching { accounts.pushSettings(shared) }.onFailure { e ->
                    notices.show(textOf(R.string.saved_only_on_device, e.userMessage(R.string.request_failed_inline)))
                }
            }
        }
    }

    fun switchServer(serverId: Long) = launchReporting {
        servers.switchServer(serverId)
        notices.show(textOf(R.string.switched_active_server))
    }

    fun removeServer(serverId: Long) = launchReporting {
        servers.removeServer(serverId)
        notices.show(textOf(R.string.server_removed))
    }

    fun clearCache() = launchReporting {
        val images = SingletonImageLoader.get(application)
        images.memoryCache?.clear()
        withContext(Dispatchers.IO) { images.diskCache?.clear() }
        subtitleFonts.clear()
        measureStorage()
        notices.show(textOf(R.string.cache_cleared))
    }

    fun deleteAllDownloads() = launchReporting {
        downloads.deleteAll()
        measureStorage()
        notices.show(textOf(R.string.all_downloads_deleted))
    }

    private suspend fun measureStorage() {
        storage.value = StorageUse(
            downloadsBytes = downloads.storageBytes(),
            cacheBytes = subtitleFonts.sizeBytes() +
                withContext(Dispatchers.IO) { SingletonImageLoader.get(application).diskCache?.size ?: 0L },
        )
    }

    private fun launchReporting(block: suspend () -> Unit) {
        viewModelScope.launchReporting(notices) { block() }
    }
}
