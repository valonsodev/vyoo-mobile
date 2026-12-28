package dev.valonso.vyoo.ui.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.FocusableMessage
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.formatBytes

/** Everything downloaded or on its way. */
@Composable
fun DownloadsScreen(
    onPlay: (DownloadEntity) -> Unit,
    viewModel: DownloadsViewModel = graphViewModel { downloadsViewModel() },
    focusRegistry: TvFocusRegistry? = null,
    allowFocusRestore: Boolean = true,
) {
    val loadedDownloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloads = loadedDownloads ?: return
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    var pendingRemoval by remember { mutableStateOf<Long?>(null) }
    val requestNotifications = rememberDownloadNotificationRequest()

    if (downloads.isEmpty()) {
        DefaultFocusEffect(focusRegistry, EMPTY_KEY)
        LaunchedEffect(allowFocusRestore) {
            if (allowFocusRestore) {
                withFrameNanos { }
                focusRegistry?.restoreFocus(EMPTY_KEY)
            }
        }
        FocusableMessage("No downloads", "Downloaded titles appear here for offline playback.", focusRegistry, EMPTY_KEY)
        return
    }
    val actions = DownloadRowActions(
        onPlay = onPlay,
        onRetry = {
            viewModel.retry(it.id)
            requestNotifications()
        },
        onRemove = { pendingRemoval = it.id },
        onCancel = { viewModel.cancel(it.id) },
    )
    if (LocalIsTv.current) {
        TvDownloads(downloads, storage, actions, viewModel::deleteAll, focusRegistry, allowFocusRestore)
    } else {
        PhoneDownloads(downloads, storage, actions, viewModel::deleteAll)
    }

    downloads.find { it.id == pendingRemoval }?.let { download ->
        DownloadRemovalDialog(
            download = download,
            onConfirm = {
                viewModel.delete(download.id)
                pendingRemoval = null
            },
            onDismiss = { pendingRemoval = null },
        )
    }
}

private const val EMPTY_KEY = "dl_empty"

internal fun DownloadEntity.statusText(): String {
    val qualityLabel = quality.takeIf { it != DownloadQuality.ORIGINAL }?.label
    return when (status) {
        DownloadState.QUEUED -> listOfNotNull("Queued", qualityLabel).joinToString(", ")
        DownloadState.PREPARING ->
            if (isConverting) "Server converting to $qualityLabel… $preparePercent%" else "Preparing…"
        DownloadState.DOWNLOADING -> {
            val total = if (totalBytes > 0L) " / ${formatBytes(totalBytes)}" else ""
            listOfNotNull(qualityLabel, formatBytes(downloadedBytes) + total).joinToString(", ")
        }
        DownloadState.COMPLETED ->
            "Ready offline   ${formatBytes(totalBytes)}" + if (lastPercent > 0) "   $lastPercent% watched" else ""
        DownloadState.FAILED -> errorMessage ?: "Download failed"
    }
}
