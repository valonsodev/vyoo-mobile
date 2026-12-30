package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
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
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.followedBy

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
        title = stringResource(R.string.select_season),
        options = state.seasons.map { season ->
            val label = season.displayName(show.name).followedBy(season.entriesCount?.let { "($it)".asText() }, "  ")
            SelectionOption(label, season.seasonNumber == state.selectedSeasonNumber) {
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
        DetailPanel.CHOOSE_PLAY -> VersionDialog(stringResource(R.string.play_a_version), show, page) { video ->
            page.closePanel()
            page.play(video.slug)
        }
        DetailPanel.CHOOSE_DOWNLOAD -> VersionDialog(stringResource(R.string.download_a_version), show, page) { video ->
            page.closePanel()
            page.onDownloadClick(state.downloadsBySlug[video.slug]) { viewModel.downloadMovie(video, it) }
        }
        DetailPanel.CHOOSE_INFO -> VersionDialog(stringResource(R.string.file_info), show, page) { page.openFileInfo(it.slug) }
        DetailPanel.FILE_INFO -> page.fileInfoSlug?.let { MediaFileInfoDialog(it, viewModel, page::closePanel) }
        DetailPanel.DELETE -> ConfirmDialog(
            title = stringResource(R.string.delete_question, show.name),
            description = stringResource(R.string.this_removes_the_title_and_its_saved),
            action = stringResource(R.string.delete),
            onConfirm = viewModel::deleteShow,
            onDismiss = page::closePanel,
            busy = state.isManaging,
            error = state.managementError?.asString(),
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
