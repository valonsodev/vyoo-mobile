package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.WatchStatus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** A change made to a title on its own page, for the lists already showing it. */
sealed interface CatalogChange {
    val showId: String

    data class Removed(override val showId: String) : CatalogChange
    data class WatchStatusChanged(override val showId: String, val status: WatchStatus?) : CatalogChange
}

@SingleIn(AppScope::class)
@Inject
class CatalogEvents {
    private val _changes = MutableSharedFlow<CatalogChange>(extraBufferCapacity = 16)
    val changes: SharedFlow<CatalogChange> = _changes.asSharedFlow()

    fun publish(change: CatalogChange) {
        _changes.tryEmit(change)
    }
}

fun List<Show>.with(change: CatalogChange): List<Show> = when (change) {
    is CatalogChange.Removed -> filterNot { it.id == change.showId }
    is CatalogChange.WatchStatusChanged -> map { if (it.id == change.showId) it.copy(watchStatus = change.status) else it }
}
