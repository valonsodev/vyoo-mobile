package dev.valonso.vyoo.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.DownloadQualitySheet
import dev.valonso.vyoo.ui.components.EntrySheet
import dev.valonso.vyoo.ui.components.SheetAction
import dev.valonso.vyoo.ui.components.WatchStatusSheet
import dev.valonso.vyoo.ui.downloads.rememberDownloadNotificationRequest
import dev.valonso.vyoo.ui.navigation.PlayVideo
import dev.valonso.vyoo.ui.navigation.playOrOpen
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.textOf

/** The menu of an entry on Home, and what it goes on to ask. One of these is open at most. */
@Stable
internal class EntryMenuState {
    enum class Step { MENU, WATCH_STATUS, DOWNLOAD_QUALITY, REMOVE }

    data class Open(val entry: Entry, val isNextUp: Boolean, val step: Step = Step.MENU)

    var open by mutableStateOf<Open?>(null)
        private set

    fun open(entry: Entry, isNextUp: Boolean) {
        open = Open(entry, isNextUp)
    }

    fun goTo(from: Open, step: Step) {
        open = from.copy(step = step)
    }

    fun close() {
        open = null
    }
}

@Composable
internal fun EntryMenu(
    menu: EntryMenuState,
    viewModel: HomeViewModel,
    state: HomeUiState,
    askDownloadQuality: Boolean,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
    onPlayVideo: PlayVideo,
) {
    val requestNotifications = rememberDownloadNotificationRequest()
    val open = menu.open ?: return
    val entry = open.entry
    val show = entry.show
    val title = show?.name ?: entry.displayTitle().asString()
    val download = { quality: DownloadQuality? ->
        viewModel.download(entry, quality)
        requestNotifications()
    }
    when (open.step) {
        EntryMenuState.Step.MENU -> EntrySheet(
            entry = entry,
            title = title,
            details = listOfNotNull(
                listOfNotNull(entry.displayCode(), entry.name?.takeIf { it.isNotBlank() && it != title }?.asText())
                    .joinText(", "),
                entry.timeLeftLabel(),
            ),
            onDismiss = menu::close,
            actions = buildList {
                val videoSlug = entry.playableVideoSlug()
                if (videoSlug != null) {
                    add(SheetAction(textOf(if (entry.isOngoing) R.string.resume else R.string.play), R.drawable.ic_play_arrow) {
                        entry.playOrOpen(onPlayVideo, onOpenShow)
                    })
                    if (entry.isOngoing) add(SheetAction(textOf(R.string.play_from_the_beginning), R.drawable.ic_replay) {
                        onPlayVideo(videoSlug, true, null)
                    })
                }
                if (show != null) add(SheetAction(textOf(if (show.isSerie) R.string.go_to_series else R.string.details), R.drawable.ic_info) {
                    onOpenShow(show.kind, show.slug)
                })
                if (show != null && videoSlug != null && videoSlug !in state.downloadedSlugs) {
                    add(SheetAction(textOf(if (show.isMovie) R.string.download_movie else R.string.download_episode), R.drawable.ic_download) {
                        if (askDownloadQuality) menu.goTo(open, EntryMenuState.Step.DOWNLOAD_QUALITY) else download(null)
                    })
                }
                // Guests have no next up, nor anything to mark.
                if (state.isSignedIn) {
                    if (!entry.isWatched) add(SheetAction(textOf(R.string.mark_as_watched), R.drawable.ic_visibility) {
                        viewModel.markWatched(entry)
                    })
                    if (show != null) add(SheetAction(textOf(R.string.change_watch_status), R.drawable.ic_bookmark) {
                        menu.goTo(open, EntryMenuState.Step.WATCH_STATUS)
                    })
                }
                if (open.isNextUp && show != null) {
                    add(SheetAction(textOf(R.string.remove_from_continue_watching), R.drawable.ic_close) {
                        menu.goTo(open, EntryMenuState.Step.REMOVE)
                    })
                }
            },
        )
        EntryMenuState.Step.WATCH_STATUS -> WatchStatusSheet(
            current = show?.watchStatus?.status,
            onChoose = { status ->
                viewModel.setWatchStatus(entry, status)
                menu.close()
            },
            onDismiss = menu::close,
        )
        EntryMenuState.Step.DOWNLOAD_QUALITY -> DownloadQualitySheet { quality ->
            if (quality != null) download(quality)
            menu.close()
        }
        EntryMenuState.Step.REMOVE -> ConfirmDialog(
            title = stringResource(R.string.remove_question, title),
            description = stringResource(R.string.it_leaves_continue_watching_and_your_watchlist),
            action = stringResource(R.string.remove),
            onConfirm = {
                viewModel.setWatchStatus(entry, null)
                menu.close()
            },
            onDismiss = menu::close,
        )
    }
}
