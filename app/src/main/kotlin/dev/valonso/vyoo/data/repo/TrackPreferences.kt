package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.data.db.ShowTrackPrefDao
import dev.valonso.vyoo.data.db.ShowTrackPrefEntity
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The audio and subtitle tracks the user picked for each show. */
@SingleIn(AppScope::class)
@Inject
class TrackPreferences(private val dao: ShowTrackPrefDao) {
    // First come, first served: the next episode must read the choice just made on this one, and two
    // quick choices must be saved in the order they were made.
    private val lock = Mutex()

    suspend fun get(serverId: Long, showSlug: String): ShowTrackPrefEntity? = lock.withLock { dao.get(serverId, showSlug) }

    suspend fun update(serverId: Long, showSlug: String, transform: (ShowTrackPrefEntity) -> ShowTrackPrefEntity) =
        lock.withLock { dao.update(serverId, showSlug, transform) }
}
