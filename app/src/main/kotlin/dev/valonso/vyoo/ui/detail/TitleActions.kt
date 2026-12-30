package dev.valonso.vyoo.ui.detail

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.core.view.HapticFeedbackConstantsCompat
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.navigation.isMovieInProgress
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.textOf

/** An entry of the "More actions" menu. */
internal data class TitleAction(
    val label: UiText,
    @DrawableRes val icon: Int,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/** What the user can do with [show], given its files and their permissions. */
@Composable
internal fun rememberTitleActions(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
): List<TitleAction> {
    val context = LocalContext.current
    val haptic by rememberUpdatedState(rememberHapticAction())
    val canMarkSeason = show.isSerie && !state.isGuest && state.selectedSeasonNumber != null
    return remember(show, state.permissions, state.isManaging, canMarkSeason, page, viewModel, context) {
        buildList {
            if (show.isMovie) addMovieFileActions(show, page)
            if (canMarkSeason) add(TitleAction(textOf(R.string.mark_season_watched), R.drawable.ic_visibility) {
                page.closePanel()
                haptic(HapticFeedbackConstantsCompat.CONFIRM)
                viewModel.markCurrentSeasonWatched()
            })
            show.trailerUrl?.takeIf { it.isNotBlank() }?.let { trailer ->
                add(TitleAction(textOf(R.string.watch_trailer), R.drawable.ic_play_arrow) {
                    page.closePanel()
                    // There may be no app to open it with.
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, trailer.toUri())) }
                })
            }
            addManagementActions(show, state, page, viewModel)
        }
    }
}

private fun MutableList<TitleAction>.addMovieFileActions(show: Show, page: DetailPageState) {
    val files = show.videos.orEmpty()
    val first = files.firstOrNull() ?: return
    val hasVersions = files.size > 1
    if (show.isMovieInProgress) add(TitleAction(textOf(R.string.play_from_start), R.drawable.ic_replay) {
        page.closePanel()
        page.play(first.slug, fromStart = true)
    })
    if (hasVersions) add(TitleAction(textOf(R.string.play_a_version), R.drawable.ic_play_arrow) {
        page.open(DetailPanel.CHOOSE_PLAY)
    })
    add(TitleAction(textOf(R.string.file_info), R.drawable.ic_info) {
        if (hasVersions) page.open(DetailPanel.CHOOSE_INFO) else page.openFileInfo(first.slug)
    })
    if (hasVersions) add(TitleAction(textOf(R.string.download_a_version), R.drawable.ic_download) {
        page.open(DetailPanel.CHOOSE_DOWNLOAD)
    })
}

private fun MutableList<TitleAction>.addManagementActions(
    show: Show,
    state: ShowDetailUiState,
    page: DetailPageState,
    viewModel: ShowDetailViewModel,
) {
    if (!show.isCollection) {
        if (state.canWriteCatalog) add(TitleAction(textOf(R.string.edit_video_mappings), R.drawable.ic_video_library) {
            page.open(DetailPanel.MAPPINGS)
        })
        if (state.canRemap) add(TitleAction(textOf(R.string.remap_title), R.drawable.ic_search) {
            page.open(DetailPanel.REMAP)
        })
        if (state.canRefreshMetadata && !state.isManaging) add(TitleAction(textOf(R.string.refresh_metadata), R.drawable.ic_refresh) {
            page.closePanel()
            viewModel.refreshMetadata()
        })
    }
    if (state.canWriteCatalog) add(TitleAction(textOf(R.string.delete_from_library), R.drawable.ic_delete, destructive = true) {
        page.open(DetailPanel.DELETE)
    })
}
