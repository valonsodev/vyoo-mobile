package dev.valonso.vyoo.ui.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.data.api.Artwork
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.AccountSession
import dev.valonso.vyoo.data.model.OidcProvider
import dev.valonso.vyoo.data.repo.AccountRepository
import dev.valonso.vyoo.data.repo.ContentSource
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.data.repo.ServerRepository
import dev.valonso.vyoo.ui.EditRunner
import dev.valonso.vyoo.ui.EditState
import dev.valonso.vyoo.ui.UserMessages
import dev.valonso.vyoo.ui.admin.AdminTab
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source

data class AccountUiState(
    /** The signed-in account of the active server; null for guests, offline, and until it loads. */
    val account: Account? = null,
    val server: ServerEntity? = null,
    val sessions: List<AccountSession> = emptyList(),
    val sessionsLoading: Boolean = false,
    val sessionsError: String? = null,
    /** SSO providers the server offers, by id, for their display names. */
    val oidcProviders: Map<String, OidcProvider> = emptyMap(),
    /** The code typed to sign in a TV: up to 8 letters and digits. */
    val tvCode: String = "",
    val edit: EditState = EditState(),
    /** When the profile picture was last loaded or changed: images are cached by URL, for good. */
    private val avatarRevision: Long = System.currentTimeMillis(),
) {
    val hasAdminAccess: Boolean get() = AdminTab.entries.any { account?.can(it.permission) == true }

    val avatarUrl: String?
        get() = Artwork(server?.baseUrl.orEmpty(), preferOriginal = false).avatar(account?.id)?.let { "$it?v=$avatarRevision" }

    fun providerName(provider: String): String =
        oidcProviders[provider]?.name?.takeIf { it.isNotBlank() } ?: provider.replaceFirstChar { it.uppercase() }

    fun withNewAvatar() = copy(avatarRevision = System.currentTimeMillis())
}

/** The signed-in account and its sessions, as the Settings show and edit them. */
@Inject
class AccountViewModel(
    private val application: Application,
    private val accounts: AccountRepository,
    private val servers: ServerRepository,
    private val sources: ContentSources,
    ssoRedirects: SsoRedirects,
) : ViewModel() {
    private val _state = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    private val notices = UserMessages()
    val messages: Flow<String> = notices.flow

    private val _ssoPages = Channel<String>(Channel.BUFFERED)

    /** Pages of SSO providers to open, to link them to the account. */
    val ssoPages: Flow<String> = _ssoPages.receiveAsFlow()

    private val edits = EditRunner(viewModelScope, notices) { transform -> _state.update { it.copy(edit = transform(it.edit)) } }

    private var refreshJob: Job? = null
    private var sessionsJob: Job? = null

    init {
        viewModelScope.launch { servers.activeServer.collect { server -> _state.update { it.copy(server = server) } } }
        viewModelScope.launch { accounts.account.collect { account -> _state.update { it.copy(account = account) } } }
        viewModelScope.launch { ssoRedirects.uris.collect(::finishOidcLink) }
        viewModelScope.launch {
            sources.current.distinctUntilChangedBy { it.session to it.isOffline }.collect(::refresh)
        }
    }

    private fun refresh(source: ContentSource) {
        refreshJob?.cancel()
        sessionsJob?.cancel()
        _state.update {
            it.copy(
                sessions = emptyList(),
                sessionsLoading = false,
                sessionsError = null,
                oidcProviders = emptyMap(),
                edit = it.edit.copy(error = null),
            )
        }
        if (source.isOffline || !source.isSignedIn) return
        refreshJob = viewModelScope.launch {
            runSuspendCatching { accounts.refresh() }
                .onSuccess { account ->
                    loadSessions()
                    if (account != null) {
                        runSuspendCatching { accounts.serverInfo() }
                            .onSuccess { info -> _state.update { it.copy(oidcProviders = info.oidc) } }
                    }
                }
                .onFailure { e ->
                    val message = e.userMessage("Could not refresh the account.")
                    _state.update { it.copy(sessionsError = message) }
                    notices.show(message)
                }
        }
    }

    fun loadSessions() {
        sessionsJob?.cancel()
        _state.update { it.copy(sessionsLoading = true, sessionsError = null) }
        sessionsJob = viewModelScope.launch {
            runSuspendCatching { accounts.sessions() }
                .onSuccess { list -> _state.update { it.copy(sessions = list, sessionsLoading = false) } }
                .onFailure { e ->
                    _state.update { it.copy(sessionsLoading = false, sessionsError = e.userMessage("Could not load sessions.")) }
                }
        }
    }

    fun revokeSession(session: AccountSession) = edits.run("Signed out ${session.device ?: "the device"}") {
        accounts.revokeSession(session.id)
        _state.update { state -> state.copy(sessions = state.sessions.filterNot { it.id == session.id }) }
    }

    fun revokeOtherSessions() = edits.run("Signed out all other devices") {
        accounts.revokeOtherSessions()
        _state.update { state -> state.copy(sessions = state.sessions.filter { it.current }) }
    }

    fun changeUsername(username: String) = edits.run("Username changed") {
        val updated = accounts.changeUsername(username)
        servers.updateUsername(activeServerId(), updated.username)
    }

    fun changeEmail(email: String) = edits.run("Email changed") { accounts.changeEmail(email) }

    fun changePassword(old: String?, new: String) = edits.run("Password changed") { accounts.changePassword(old, new) }

    fun uploadAvatar(uri: Uri) = edits.run("Profile picture changed", noDialog = true) {
        val bytes = withContext(Dispatchers.IO) { readPicture(uri) }
        accounts.uploadLogo(bytes, application.contentResolver.getType(uri) ?: "image/jpeg")
        _state.update { it.withNewAvatar() }
    }

    fun removeAvatar() = edits.run("Profile picture removed") {
        accounts.deleteLogo()
        _state.update { it.withNewAvatar() }
    }

    /** Asks for the page of [provider] that links it to the account: it comes in [ssoPages]. */
    fun linkOidc(provider: String) = edits.run(success = null, noDialog = true) {
        _ssoPages.send(accounts.startOidcLink(provider, SsoRedirects.URL))
    }

    /** Takes the address an SSO provider's page led back to. Only a link started by this account is accepted. */
    fun finishOidcLink(redirect: Uri) {
        val provider = redirect.getQueryParameter("provider").orEmpty()
        val token = redirect.getQueryParameter("token").orEmpty()
        val error = redirect.getQueryParameter("error").orEmpty()
        val name = _state.value.providerName(provider)
        when {
            error.isNotEmpty() -> notices.show("$name wasn't linked ($error).")
            provider.isEmpty() || token.isEmpty() -> Unit
            else -> edits.run("Linked $name", noDialog = true) { accounts.finishOidcLink(provider, token) }
        }
    }

    fun onNoBrowser() = notices.show("There is no browser to sign in with.")

    fun unlinkOidc(provider: String) = edits.run("Unlinked ${_state.value.providerName(provider)}") {
        accounts.unlinkOidc(provider)
    }

    /** Deletes the account on the server, then forgets the server on this device. */
    fun deleteAccount() = edits.run("Account deleted") {
        val serverId = activeServerId()
        accounts.deleteAccount()
        servers.removeServer(serverId)
    }

    fun setTvCode(value: String) = _state.update {
        it.copy(tvCode = value.uppercase().filter(Char::isLetterOrDigit).take(TV_CODE_LENGTH), edit = it.edit.copy(error = null))
    }

    /** Signs in the TV showing the code typed. */
    fun approveTvCode() {
        val code = _state.value.tvCode
        if (code.length != TV_CODE_LENGTH) return
        edits.run(success = null) {
            val device = accounts.approveDeviceCode("${code.take(4)}-${code.drop(4)}")
            _state.update { it.copy(tvCode = "") }
            notices.show("Signed in ${device?.takeIf { it.isNotBlank() } ?: "TV"}")
            loadSessions()
        }
    }

    fun clearEditError() = edits.clearError()

    private suspend fun activeServerId(): Long =
        requireNotNull(servers.activeServer.first()?.id) { "No active server." }

    /** Reads a picture, refusing one over the size the server takes without loading all of it. */
    private fun readPicture(uri: Uri): ByteArray {
        val input = application.contentResolver.openInputStream(uri) ?: error("Could not read the picture.")
        return input.source().buffer().use { source ->
            require(!source.request(MAX_PICTURE_BYTES + 1)) { "Pick a picture under 5 MB." }
            source.readByteArray()
        }
    }

    private companion object {
        const val TV_CODE_LENGTH = 8
        const val MAX_PICTURE_BYTES = 5L * 1024 * 1024
    }
}
