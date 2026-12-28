package dev.valonso.vyoo.data.api

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Where requests go and how they authenticate. Blank [baseUrl]: no server; null [token]: a guest. */
data class ServerSession(
    val serverId: Long = 0L,
    val baseUrl: String = "",
    val token: String? = null,
    val customHeaders: Map<String, String> = emptyMap(),
) {
    /** [baseUrl] parsed once per session, so per-request origin checks don't re-parse it. */
    val baseHttpUrl: HttpUrl? = baseUrl.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()

    val hasServer: Boolean get() = baseUrl.isNotBlank()
    val isSignedIn: Boolean get() = hasServer && !token.isNullOrBlank()
}

/** The session of the active server, shared by API calls, Coil and ExoPlayer. */
@SingleIn(AppScope::class)
@Inject
class SessionHolder {
    private val _sessions = MutableStateFlow(ServerSession())
    val sessions: StateFlow<ServerSession> = _sessions.asStateFlow()
    val current: ServerSession get() = _sessions.value

    fun set(session: ServerSession) {
        _sessions.value = session
    }

    fun clear() = set(ServerSession())
}

/** Parses the `Name: value` lines a user entered for a server. `Authorization` is the app's to set. */
fun parseCustomHeaders(raw: String): Map<String, String> =
    raw.lineSequence()
        .map { it.trim() }
        .filter { it.indexOf(':') > 0 && !it.startsWith("#") }
        .map { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
        .filterNot { (name, _) -> name.isEmpty() || name.equals("Authorization", ignoreCase = true) }
        .toMap()
