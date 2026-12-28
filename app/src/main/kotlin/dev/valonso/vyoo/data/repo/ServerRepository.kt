package dev.valonso.vyoo.data.repo

import android.os.Build
import dev.valonso.vyoo.data.api.AuthApi
import dev.valonso.vyoo.data.api.DevicePollResult
import dev.valonso.vyoo.data.api.KyooUrl
import dev.valonso.vyoo.data.api.ServerSession
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.api.parseCustomHeaders
import dev.valonso.vyoo.data.db.ServerDao
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.data.model.DeviceLoginResponse
import dev.valonso.vyoo.data.model.ServerAuthInfo
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** A server being added: where it is and what the user entered for it, before there is an account. */
data class ServerCandidate(
    val baseUrl: String,
    val customHeaders: String,
    val name: String = "",
) {
    fun toSession(token: String? = null) =
        ServerSession(baseUrl = baseUrl, token = token, customHeaders = parseCustomHeaders(customHeaders))
}

/** The name this device's session gets in the account's session list. */
fun deviceName(isTv: Boolean): String {
    val platform = if (isTv) "Android TV" else "Android"
    return "Vyoo $platform (${Build.MODEL.orEmpty().ifBlank { "Device" }})"
}

/** The servers the user added, and which one is active. */
@SingleIn(AppScope::class)
@Inject
class ServerRepository(
    private val serverDao: ServerDao,
    private val auth: AuthApi,
    private val sessions: SessionHolder,
) {
    val servers: Flow<List<ServerEntity>> = serverDao.observeAll()

    // Every write that changes the active server goes through this repository and syncs the session
    // holder itself, so the session never depends on a UI collector being subscribed to this flow.
    val activeServer: Flow<ServerEntity?> = combine(serverDao.observeActive(), sessions.sessions, ::Pair)
        .filter { (server, session) -> (server?.id ?: 0L) == session.serverId && server?.token == session.token }
        .map { (server, _) -> server }
        .distinctUntilChanged()

    suspend fun initializeActiveSession() = syncSession(serverDao.getActive())

    // --- adding a server ---

    suspend fun probe(server: ServerCandidate): ServerAuthInfo = authFor(server).serverInfo()

    suspend fun signIn(server: ServerCandidate, login: String, password: String, deviceName: String) =
        save(server, authFor(server).login(login, password, deviceName), fallbackUsername = login)

    suspend fun register(server: ServerCandidate, email: String, username: String, password: String, deviceName: String) =
        save(server, authFor(server).register(email, username, password, deviceName), fallbackUsername = username)

    suspend fun startDeviceLogin(server: ServerCandidate, deviceName: String): DeviceLoginResponse =
        authFor(server).startDeviceLogin(deviceName)

    /** Asks whether the code was approved, and signs in once it was. */
    suspend fun pollDeviceLogin(server: ServerCandidate, deviceCode: String, deviceName: String): DevicePollResult {
        val result = authFor(server).pollDeviceLogin(deviceCode, deviceName)
        if (result is DevicePollResult.Approved) save(server, result.token, fallbackUsername = "Account")
        return result
    }

    suspend fun signInAsGuest(server: ServerCandidate) = save(server, token = null, fallbackUsername = null)

    private fun authFor(server: ServerCandidate) = auth.boundTo(server.toSession())

    private suspend fun save(server: ServerCandidate, token: String?, fallbackUsername: String?) {
        val account = token?.let { runSuspendCatching { auth.boundTo(server.toSession(it)).me() }.getOrNull() }
        val saved = serverDao.saveAndActivate(
            ServerEntity(
                name = server.name.ifBlank { defaultName(server.baseUrl) },
                baseUrl = server.baseUrl,
                token = token,
                userId = account?.id,
                username = account?.username ?: fallbackUsername,
                isGuest = token == null,
                customHeadersRaw = server.customHeaders.trim(),
            ),
        )
        syncSession(saved)
    }

    private fun defaultName(url: String): String = KyooUrl.host(url) ?: url

    // --- managing servers ---

    suspend fun switchServer(serverId: Long) {
        serverDao.setActive(serverId)
        syncSession(serverDao.getById(serverId))
    }

    /** Forgets a server, signing out of it first, and falls back to the newest one left. */
    suspend fun removeServer(serverId: Long) {
        val server = serverDao.getById(serverId) ?: return
        val session = server.toSession()
        // Best effort: an unreachable server must not keep the user from removing it.
        if (session.isSignedIn) runSuspendCatching { auth.boundTo(session).logout() }
        serverDao.deleteById(serverId)
        if (server.isActive) {
            val next = serverDao.getNewest()
            if (next != null) serverDao.setActive(next.id)
            syncSession(next)
        }
    }

    /** Keeps the account name shown for a server in step with the account after a rename. */
    suspend fun updateUsername(serverId: Long, username: String) = serverDao.updateUsername(serverId, username)

    private fun syncSession(server: ServerEntity?) {
        if (server == null) sessions.clear() else sessions.set(server.toSession())
    }
}
