package dev.valonso.vyoo.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.ui.downloads.rememberDownloadNotificationRequest
import dev.valonso.vyoo.ui.navigation.PlayVideo

/** The menus and dialogs of a title's management actions. */
internal enum class DetailPanel {
    ACTIONS, CHOOSE_INFO, CHOOSE_PLAY, CHOOSE_DOWNLOAD, FILE_INFO, DELETE, REMAP, MAPPINGS,
}

/**
 * What is open over a title's page, and the actions that may have to ask something before they run:
 * a download for its quality, or for a confirmation to remove it.
 */
@Stable
internal class DetailPageState(
    private val viewModel: ShowDetailViewModel,
    panel: MutableState<DetailPanel?>,
    fileInfoSlug: MutableState<String?>,
    private val asksDownloadQuality: () -> Boolean,
    private val requestNotifications: () -> Unit,
    private val onPlayVideo: PlayVideo,
) {
    var panel by panel
        private set

    /** The file [DetailPanel.FILE_INFO] is about. */
    var fileInfoSlug by fileInfoSlug
        private set

    var isSeasonSheetOpen by mutableStateOf(false)
    var isWatchStatusSheetOpen by mutableStateOf(false)
    var downloadToRemove by mutableStateOf<DownloadEntity?>(null)

    /** Starts the download that waits for its quality to be chosen. */
    var downloadAwaitingQuality by mutableStateOf<((DownloadQuality) -> Unit)?>(null)
        private set

    fun open(panel: DetailPanel) {
        this.panel = panel
    }

    fun openFileInfo(videoSlug: String) {
        fileInfoSlug = videoSlug
        panel = DetailPanel.FILE_INFO
    }

    fun closePanel() {
        viewModel.clearManagementError()
        panel = null
    }

    /** Plays a video. The player finds its download by itself, if there is one. */
    fun play(videoSlug: String, fromStart: Boolean = false) = onPlayVideo(videoSlug, fromStart, null)

    /** What tapping a download button does: start, retry, or offer to remove the [download]. */
    fun onDownloadClick(download: DownloadEntity?, start: (DownloadQuality?) -> Unit) {
        when (download?.status) {
            null -> startDownload(start)
            DownloadState.FAILED -> {
                viewModel.retryDownload(download.id)
                requestNotifications()
            }
            else -> downloadToRemove = download
        }
    }

    fun startDownload(start: (DownloadQuality?) -> Unit) {
        val startAndNotify = { quality: DownloadQuality? ->
            start(quality)
            requestNotifications()
        }
        if (asksDownloadQuality()) downloadAwaitingQuality = startAndNotify else startAndNotify(null)
    }

    /** Starts the waiting download with [quality], or drops it for null. */
    fun answerQuality(quality: DownloadQuality?) {
        val start = downloadAwaitingQuality
        downloadAwaitingQuality = null
        if (quality != null) start?.invoke(quality)
    }
}

@Composable
internal fun rememberDetailPageState(
    viewModel: ShowDetailViewModel,
    askDownloadQuality: Boolean,
    onPlayVideo: PlayVideo,
): DetailPageState {
    val asksQuality by rememberUpdatedState(askDownloadQuality)
    val playVideo by rememberUpdatedState(onPlayVideo)
    val requestNotifications by rememberUpdatedState(rememberDownloadNotificationRequest())
    val panel = rememberSaveable { mutableStateOf<DetailPanel?>(null) }
    val fileInfoSlug = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(viewModel) {
        DetailPageState(
            viewModel = viewModel,
            panel = panel,
            fileInfoSlug = fileInfoSlug,
            asksDownloadQuality = { asksQuality },
            requestNotifications = { requestNotifications() },
            onPlayVideo = { slug, fromStart, downloadId -> playVideo(slug, fromStart, downloadId) },
        )
    }
}
