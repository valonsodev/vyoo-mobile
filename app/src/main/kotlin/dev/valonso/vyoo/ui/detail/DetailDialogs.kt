package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import dev.valonso.vyoo.data.model.EmbeddedVideo
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.components.AdaptiveSelectionSheet
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.DownloadQualitySheet
import dev.valonso.vyoo.ui.components.ListDialog
import dev.valonso.vyoo.ui.components.ListDialogRow
import dev.valonso.vyoo.ui.components.SelectionOption
import dev.valonso.vyoo.ui.components.WatchStatusSheet
import dev.valonso.vyoo.ui.downloads.DownloadRemovalDialog

/** Whatever [page] has open: pickers, questions and the management dialogs. */
@Composable
internal fun DetailDialogs(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
) {
    if (page.isSeasonSheetOpen && state.seasons.isNotEmpty()) SeasonSheet(show, state, page, viewModel)
    if (page.isWatchStatusSheetOpen) {
        WatchStatusSheet(
            current = show.watchStatus?.status,
            onChoose = { status ->
                viewModel.setWatchStatus(status)
                page.isWatchStatusSheetOpen = false
            },
            onDismiss = { page.isWatchStatusSheetOpen = false },
        )
    }
    ManagementDialog(show, state, page, viewModel)
    if (page.downloadAwaitingQuality != null) DownloadQualitySheet(onAnswer = page::answerQuality)
    page.downloadToRemove?.let { download ->
        DownloadRemovalDialog(
            download = download,
            onConfirm = {
                viewModel.deleteDownload(download.id)
                page.downloadToRemove = null
            },
            onDismiss = { page.downloadToRemove = null },
        )
    }
}

@Composable
private fun SeasonSheet(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
) {
    AdaptiveSelectionSheet(
        title = "Select season",
        options = state.seasons.map { season ->
            val count = season.entriesCount?.let { "  ($it)" }.orEmpty()
            SelectionOption(season.displayName(show.name) + count, season.seasonNumber == state.selectedSeasonNumber) {
                viewModel.selectSeason(season.seasonNumber)
                page.isSeasonSheetOpen = false
            }
        },
        onDismiss = { page.isSeasonSheetOpen = false },
    )
}

@Composable
private fun ManagementDialog(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
) {
    when (page.panel) {
        DetailPanel.CHOOSE_PLAY -> VersionDialog("Play a version", show, page) { video ->
            page.closePanel()
            page.play(video.slug)
        }
        DetailPanel.CHOOSE_DOWNLOAD -> VersionDialog("Download a version", show, page) { video ->
            page.closePanel()
            page.onDownloadClick(state.downloadsBySlug[video.slug]) { viewModel.downloadMovie(video, it) }
        }
        DetailPanel.CHOOSE_INFO -> VersionDialog("File info", show, page) { page.openFileInfo(it.slug) }
        DetailPanel.FILE_INFO -> page.fileInfoSlug?.let { MediaFileInfoDialog(it, viewModel, page::closePanel) }
        DetailPanel.DELETE -> ConfirmDialog(
            title = "Delete ${show.name}?",
            description = "This removes the title and its saved watch history and watch statuses " +
                "from the server’s library.",
            action = "Delete",
            onConfirm = viewModel::deleteShow,
            onDismiss = page::closePanel,
            busy = state.isManaging,
            error = state.managementError,
        )
        DetailPanel.REMAP -> RemapTitleDialog(show, state, viewModel, page::closePanel)
        DetailPanel.MAPPINGS -> VideoMappingsDialog(show, state, viewModel, page::closePanel)
        // The menu is part of the hero.
        DetailPanel.ACTIONS, null -> Unit
    }
}

/** Picks one of a movie's files. */
@Composable
private fun VersionDialog(title: String, show: Show, page: DetailPageState, onChoose: (EmbeddedVideo) -> Unit) =
    ListDialog(title = title, onDismiss = page::closePanel) {
        items(show.videos.orEmpty(), key = { it.id }) { video ->
            ListDialogRow(video.path ?: video.slug, onClick = { onChoose(video) })
        }
    }
