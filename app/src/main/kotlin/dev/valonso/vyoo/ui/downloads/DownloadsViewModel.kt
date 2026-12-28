package dev.valonso.vyoo.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.downloads.DownloadRepository
import dev.valonso.vyoo.data.downloads.StorageSpace
import dev.valonso.vyoo.util.launchLogged
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Inject
class DownloadsViewModel(private val repository: DownloadRepository) : ViewModel() {
    /** Null until they are read. */
    val downloads: StateFlow<List<DownloadEntity>?> =
        repository.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The storage downloads are on, read again whenever one comes, goes or finishes. Null when it can't be read. */
    val storage: StateFlow<StorageSpace?> = repository.all
        .map { list -> list.map { it.id to it.status } }
        .distinctUntilChanged()
        .map { repository.storageSpace() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun retry(downloadId: Long) = viewModelScope.launchLogged { repository.retry(downloadId) }

    fun delete(downloadId: Long) = viewModelScope.launchLogged { repository.delete(downloadId) }

    /** Removes downloads whatever their state, cancelling those that are running. */
    fun deleteAll(downloadIds: Set<Long>) = viewModelScope.launchLogged { downloadIds.forEach { repository.delete(it) } }

    fun cancel(downloadId: Long) = viewModelScope.launchLogged { repository.cancel(downloadId) }
}
