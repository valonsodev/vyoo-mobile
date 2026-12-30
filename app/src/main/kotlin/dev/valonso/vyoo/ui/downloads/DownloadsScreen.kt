package dev.valonso.vyoo.ui.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.FocusableMessage
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.followedBy
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.textOf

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
        FocusableMessage(
            stringResource(R.string.no_downloads),
            stringResource(R.string.downloaded_titles_appear_here_for_offline_playback),
            focusRegistry,
            EMPTY_KEY,
        )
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

internal fun DownloadEntity.statusText(): UiText {
    val qualityLabel = quality.takeIf { it != DownloadQuality.ORIGINAL }?.label?.let { textOf(it) }
    return when (status) {
        DownloadState.QUEUED -> textOf(R.string.queued).followedBy(qualityLabel, ", ")
        DownloadState.PREPARING ->
            if (isConverting && qualityLabel != null) textOf(R.string.server_converting_to, qualityLabel, preparePercent) else textOf(R.string.preparing)
        DownloadState.DOWNLOADING -> {
            val downloaded = formatBytes(downloadedBytes)
            val size =
                if (totalBytes > 0L) textOf(R.string.transferred, downloaded, formatBytes(totalBytes)) else downloaded.asText()
            qualityLabel?.followedBy(size, ", ") ?: size
        }
        DownloadState.COMPLETED ->
            textOf(R.string.ready_offline, formatBytes(totalBytes))
                .followedBy(if (lastPercent > 0) textOf(R.string.watched_percent, lastPercent) else null, "   ")
        DownloadState.FAILED -> errorMessage?.asText() ?: textOf(R.string.download_failed)
    }
}
