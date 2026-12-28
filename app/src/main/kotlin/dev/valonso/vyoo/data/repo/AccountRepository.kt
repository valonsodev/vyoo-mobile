package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.data.api.AuthApi
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.AccountSession
import dev.valonso.vyoo.data.model.ServerAuthInfo
import dev.valonso.vyoo.data.prefs.AccountSettings
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import timber.log.Timber

/**
 * The signed-in account of the active server, as `/auth/users/me` last answered it, and the
 * settings shared between it and this device ([AccountSettings]).
 */
@SingleIn(AppScope::class)
@Inject
class AccountRepository(
    private val auth: AuthApi,
    private val sessions: SessionHolder,
    private val settings: SettingsStore,
) {
    private data class Cached(val serverId: Long, val account: Account)

    private val cached = MutableStateFlow<Cached?>(null)

    /** Serializes edits of the account, so each one starts from the answer to the last. */
    private val editLock = Mutex()

    /** The account, or null for guests, before the first load, and right after a server switch. */
    val account: Flow<Account?> = combine(cached, sessions.sessions) { value, session ->
        value?.takeIf { it.serverId == session.serverId && session.isSignedIn }?.account
    }.distinctUntilChanged()

    private fun current(): Account? = cached.value?.takeIf { it.serverId == sessions.current.serverId }?.account

    /**
     * Reloads the account of the active server (null for a guest session) and applies its shared
     * settings to this device. An account that has never saved settings gets this device's instead.
     */
    suspend fun refresh(): Account? {
        val session = sessions.current
        if (cached.value?.serverId != session.serverId || !session.isSignedIn) cached.value = null
        if (!session.isSignedIn) return null

        editLock.withLock {
            val before = settings.current()
            val account = auth.me()
            if (sessions.current != session) return null
            store(session.serverId, account)
            val shared = account.settings
            if (shared == null) {
                saveSettings(AccountSettings.KEYS)
            } else {
                // What the user changed while waiting is newer than the answer, and about to be saved.
                settings.update { AccountSettings.applyToLocal(shared, it, except = AccountSettings.changedKeys(before, it)) }
            }
        }
        return current()
    }

    /**
     * Saves this device's values for [keys] to the account. Does nothing for guests. The local
     * setting is already written, so a failure here only means other clients don't see it yet.
     */
    suspend fun pushSettings(keys: Set<String>) = editLock.withLock { saveSettings(keys) }

    private suspend fun saveSettings(keys: Set<String>) {
        val account = current() ?: return
        val merged = AccountSettings.mergeIntoAccount(settings.current(), account.settings, keys)
        if (merged != account.settings) edit(buildJsonObject { putJsonObject("claims") { put("settings", merged) } })
    }

    suspend fun changeUsername(username: String): Account = editMe("username", username)

    suspend fun changeEmail(email: String): Account = editMe("email", email)

    private suspend fun editMe(field: String, value: String): Account =
        editLock.withLock { edit(buildJsonObject { put(field, value.trim()) }) }

    /** Edits the account and keeps the answer. Hold [editLock]. */
    private suspend fun edit(changes: JsonObject): Account {
        val serverId = sessions.current.serverId
        return auth.editMe(changes).also { store(serverId, it) }
    }

    /** Changes the password. [old] is required when the account already has one. */
    suspend fun changePassword(old: String?, new: String) {
        auth.changePassword(old, new)
        refreshAfterEdit()
    }

    suspend fun uploadLogo(bytes: ByteArray, mimeType: String) = auth.uploadLogo(bytes, mimeType)

    suspend fun deleteLogo() = auth.deleteLogo()

    suspend fun unlinkOidc(provider: String) {
        auth.unlinkOidc(provider)
        refreshAfterEdit()
    }

    /** Starts linking an SSO provider and returns the page to sign in on, which leads back to [redirectUrl]. */
    suspend fun startOidcLink(provider: String, redirectUrl: String): String = auth.startOidcLink(provider, redirectUrl)

    suspend fun finishOidcLink(provider: String, token: String) {
        auth.finishOidcLink(provider, token)
        refreshAfterEdit()
    }

    /** The edit is done by now, so failing to load the account again must not look like it failed. */
    private suspend fun refreshAfterEdit() {
        runSuspendCatching { refresh() }.onFailure { Timber.w(it, "Could not reload the account") }
    }

    /** The account's sessions: this device's first, then the last used. */
    suspend fun sessions(): List<AccountSession> =
        auth.sessions().sortedWith(compareByDescending<AccountSession> { it.current }.thenByDescending { it.lastUsed.orEmpty() })

    suspend fun revokeSession(id: String) = auth.revokeSession(id)

    suspend fun revokeOtherSessions() = auth.revokeOtherSessions()

    /** Signs in the TV showing [code] and returns its name, if it gave one. */
    suspend fun approveDeviceCode(code: String): String? = auth.approveDeviceCode(code).device

    suspend fun serverInfo(): ServerAuthInfo = auth.serverInfo()

    /** Deletes the account on the server. The caller removes the server from this device after. */
    suspend fun deleteAccount() {
        auth.deleteMe()
        cached.value = null
    }

    /** Stores an account the server answered, if the session hasn't changed since. */
    private fun store(serverId: Long, account: Account) {
        if (sessions.current.serverId == serverId) cached.value = Cached(serverId, account)
    }
}
