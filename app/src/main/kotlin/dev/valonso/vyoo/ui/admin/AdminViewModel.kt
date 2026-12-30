package dev.valonso.vyoo.ui.admin

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.AdminApi
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.ApiKey
import dev.valonso.vyoo.data.model.ApiKeyKind
import dev.valonso.vyoo.data.model.GuessedEpisode
import dev.valonso.vyoo.data.model.KyooPermission
import dev.valonso.vyoo.data.model.MatchCandidate
import dev.valonso.vyoo.data.model.Page
import dev.valonso.vyoo.data.model.ScanRequest
import dev.valonso.vyoo.data.model.ScanStatus
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.TranscodeStream
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.data.repo.AccountRepository
import dev.valonso.vyoo.ui.EditRunner
import dev.valonso.vyoo.ui.EditState
import dev.valonso.vyoo.ui.Paged
import dev.valonso.vyoo.ui.Pager
import dev.valonso.vyoo.ui.UserMessages
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminTab(@param:StringRes val label: Int, val permission: String) {
    UNMATCHED(R.string.unmatched, KyooPermission.SCANNER_TRIGGER),
    STREAMS(R.string.streams, KyooPermission.USERS_READ),
    USERS(R.string.users, KyooPermission.USERS_READ),
    API_KEYS(R.string.api_keys, KyooPermission.APIKEYS_READ),
}

data class AdminUiState(
    val account: Account? = null,
    val accountLoaded: Boolean = false,
    val accountError: UiText? = null,
    val tab: AdminTab = AdminTab.UNMATCHED,
    val unmatchedQuery: String = "",
    val scans: List<ScanRequest> = emptyList(),
    val rescanning: Boolean = false,
    /** A key just created, with its token: the server never shows it again. */
    val createdKey: ApiKey? = null,
    val edit: EditState = EditState(),
) {
    /** The pages this account may see. */
    val tabs: List<AdminTab> = AdminTab.entries.filter { can(it.permission) }

    val scanByVideo: Map<String, ScanRequest> =
        scans.flatMap { scan -> scan.videos.map { it to scan } }.toMap()

    /** How many scan requests are running, pending and failed. */
    val scanSummary: UiText?
        get() = listOf(
            ScanStatus.RUNNING to R.string.scans_running,
            ScanStatus.PENDING to R.string.scans_pending,
            ScanStatus.FAILED to R.string.scans_failed,
        )
            .map { (status, label) -> scans.count { it.status == status } to label }
            .filter { (count, _) -> count > 0 }
            .map { (count, label) -> textOf(label, count) }
            .joinText(", ")

    fun can(permission: String): Boolean = account?.can(permission) == true
}

@Inject
class AdminViewModel(
    private val admin: AdminApi,
    private val catalog: CatalogApi,
    private val accounts: AccountRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(AdminUiState())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    private val notices = UserMessages()
    val messages: Flow<UiText> = notices.flow

    private val edits = EditRunner(viewModelScope, notices) { transform -> _state.update { it.copy(edit = transform(it.edit)) } }

    private val unmatchedPager = Pager(viewModelScope, UnmatchedVideo::id, R.string.could_not_load_videos) { next ->
        admin.unmatched(_state.value.unmatchedQuery, next)
    }
    private val streamsPager = Pager(viewModelScope, TranscodeStream::id, R.string.could_not_load_streams) { Page(admin.streams()) }
    private val usersPager = Pager(viewModelScope, Account::id, R.string.could_not_load_users, admin::users)
    // Keys the server doesn't store may share an id, so the name tells them apart.
    private val keysPager = Pager<ApiKey>(viewModelScope, { it.id to it.name }, R.string.could_not_load_api_keys) {
        Page(admin.apiKeys())
    }

    val unmatched: StateFlow<Paged<UnmatchedVideo>> = unmatchedPager.state
    val streams: StateFlow<Paged<TranscodeStream>> = streamsPager.state
    val users: StateFlow<Paged<Account>> = usersPager.state
    val keys: StateFlow<Paged<ApiKey>> = keysPager.state

    private val AdminTab.pager: Pager<*>
        get() = when (this) {
            AdminTab.UNMATCHED -> unmatchedPager
            AdminTab.STREAMS -> streamsPager
            AdminTab.USERS -> usersPager
            AdminTab.API_KEYS -> keysPager
        }

    init {
        loadAccount()
    }

    fun loadAccount() {
        _state.update { it.copy(accountLoaded = false, accountError = null) }
        viewModelScope.launch {
            runSuspendCatching { accounts.refresh() }
                .onSuccess { account ->
                    _state.update { state ->
                        val loaded = state.copy(account = account, accountLoaded = true)
                        loaded.copy(tab = state.tab.takeIf { it in loaded.tabs } ?: loaded.tabs.firstOrNull() ?: state.tab)
                    }
                    reload()
                }
                .onFailure { e ->
                    _state.update { it.copy(accountLoaded = true, accountError = e.userMessage(R.string.could_not_load_your_account)) }
                }
        }
    }

    fun selectTab(tab: AdminTab) {
        if (_state.value.tab == tab) return
        _state.update { it.copy(tab = tab) }
        if (!tab.pager.state.value.hasLoaded) reload()
    }

    /** Reloads the page shown. */
    fun reload() {
        val tab = _state.value.tab
        if (!_state.value.can(tab.permission)) return
        tab.pager.reload()
        if (tab == AdminTab.UNMATCHED) viewModelScope.launch { refreshScans() }
    }

    fun loadMore() = _state.value.tab.pager.loadMore()

    /**
     * Keeps [tab] current while the caller (the screen showing it) is active, as the web app does:
     * streams every 5 s, scans every 5 s while any are pending or running.
     */
    suspend fun pollWhileShown(tab: AdminTab) {
        while (true) {
            delay(POLL_INTERVAL_MS)
            when (tab) {
                AdminTab.STREAMS -> runSuspendCatching { admin.streams() }.onSuccess(streamsPager::replace)
                AdminTab.UNMATCHED -> if (_state.value.scans.any { it.status != ScanStatus.FAILED }) refreshScans()
                AdminTab.USERS, AdminTab.API_KEYS -> return
            }
        }
    }

    // --- unmatched ---

    fun setUnmatchedQuery(query: String) {
        _state.update { it.copy(unmatchedQuery = query) }
        unmatchedPager.restart(debounceMs = 300L)
    }

    private suspend fun refreshScans() {
        runSuspendCatching { admin.scanStatus() }.onSuccess { scans -> _state.update { it.copy(scans = scans) } }
    }

    fun rescan() {
        if (_state.value.rescanning) return
        _state.update { it.copy(rescanning = true) }
        viewModelScope.launch {
            runSuspendCatching { admin.rescan() }
                .onSuccess {
                    notices.show(textOf(R.string.scan_started))
                    refreshScans()
                }
                .onFailure(notices::show)
            _state.update { it.copy(rescanning = false) }
        }
    }

    /** Titles in the library matching [query]. */
    suspend fun searchLibrary(query: String): List<MatchCandidate> =
        catalog.shows(query = query, limit = 30).items.filterNot { it.isCollection }.map(MatchCandidate::InLibrary)

    /** Titles the scanner can add. Those no provider has an id for are left out. */
    suspend fun searchProviders(kind: ShowKind, query: String): List<MatchCandidate> =
        admin.searchProviders(kind, query).filter { it.providerIds.isNotEmpty() }
            .map { MatchCandidate.FromProvider(kind, it) }

    /** Links [video] to a title already in the library: a movie, or [episodes] of a series. */
    fun link(
        video: UnmatchedVideo,
        target: MatchCandidate.InLibrary,
        episodes: List<GuessedEpisode> = video.guess.episodes,
    ) = edits.run(textOf(R.string.file_matched, video.path.substringAfterLast('/'))) {
        admin.linkVideo(video, target.show, episodes)
        onMatched(video)
    }

    /** Has the scanner add a title, and link [video] to it if there is one. */
    fun add(video: UnmatchedVideo?, target: MatchCandidate.FromProvider) =
        edits.run(if (video == null) textOf(R.string.added_to_the_scan_queue) else textOf(R.string.file_matched, video.path.substringAfterLast('/'))) {
            admin.addFromProvider(target.kind, target.match, listOfNotNull(video))
            if (video != null) onMatched(video) else refreshScans()
        }

    private suspend fun onMatched(video: UnmatchedVideo) {
        unmatchedPager.edit { list -> list.filterNot { it.id == video.id } }
        refreshScans()
    }

    // --- users ---

    fun verifyUser(user: Account) = edits.run(textOf(R.string.user_verified, user.username)) { replaceUser(admin.verifyUser(user.id)) }

    fun makeAdmin(user: Account) = edits.run(textOf(R.string.is_now_an_administrator, user.username)) { replaceUser(admin.makeAdmin(user.id)) }

    fun setPermissions(user: Account, permissions: List<String>) =
        edits.run(textOf(R.string.saved_permissions_for, user.username)) { replaceUser(admin.setPermissions(user.id, permissions)) }

    fun deleteUser(user: Account) = edits.run(textOf(R.string.deleted_name, user.username)) {
        admin.deleteUser(user.id)
        usersPager.edit { list -> list.filterNot { it.id == user.id } }
    }

    private fun replaceUser(updated: Account) =
        usersPager.edit { list -> list.map { if (it.id == updated.id) updated else it } }

    // --- API keys ---

    fun createKey(name: String, permissions: List<String>) = edits.run(null) {
        val key = admin.createKey(name, permissions)
        _state.update { it.copy(createdKey = key) }
        keysPager.edit { it + key.copy(token = null) }
    }

    fun editKey(key: ApiKey, name: String, permissions: List<String>) = edits.run(textOf(R.string.saved_name, key.name)) {
        val updated = admin.editKey(key, name, permissions)
        keysPager.edit { list -> list.map { if (it.id == key.id) updated else it } }
    }

    fun deleteKey(key: ApiKey) = edits.run(if (key.kind == ApiKeyKind.LAZY) textOf(R.string.revoked_name, key.name) else textOf(R.string.deleted_name, key.name)) {
        admin.deleteKey(key.id)
        keysPager.reload()
    }

    fun dismissCreatedKey() = _state.update { it.copy(createdKey = null) }

    // --- shared ---

    fun clearEditError() = edits.clearError()

    private companion object {
        const val POLL_INTERVAL_MS = 5_000L
    }
}
