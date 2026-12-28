package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.data.api.ServerSession
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Where the catalog is read from right now. Anything loaded from another source is stale. */
data class ContentSource(
    val session: ServerSession,
    val isOffline: Boolean,
    val showCollectionItems: Boolean,
) {
    val isSignedIn: Boolean get() = session.isSignedIn
    val isAvailable: Boolean get() = !isOffline && session.hasServer
}

@Inject
class ContentSources(sessions: SessionHolder, settings: SettingsStore) {
    val current: Flow<ContentSource> = combine(sessions.sessions, settings.settings) { session, prefs ->
        ContentSource(session, prefs.offlineMode, prefs.showCollectionItems)
    }.distinctUntilChanged()

    suspend fun get(): ContentSource = current.first()
}
