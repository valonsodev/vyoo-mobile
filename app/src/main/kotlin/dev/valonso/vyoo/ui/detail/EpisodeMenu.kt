package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.ArtworkImage
import dev.valonso.vyoo.ui.components.EntrySheet
import dev.valonso.vyoo.ui.components.HairlineProgressBar
import dev.valonso.vyoo.ui.components.SheetAction
import dev.valonso.vyoo.ui.components.WIDE_RATIO
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.textOf

/** What can be done with an episode besides playing it, starting with that. */
@Composable
internal fun EpisodeMenu(
    entry: Entry,
    download: DownloadEntity?,
    isGuest: Boolean,
    onPlay: (fromStart: Boolean) -> Unit,
    onSetWatched: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onFileInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    EntrySheet(
        entry = entry,
        title = entry.numberedTitle().asString(),
        details = listOfNotNull(
            entry.displayCode(),
            listOfNotNull(formatRuntimeMinutes(entry.runtime), entry.airDate?.take(10)?.asText()).joinText(", "),
        ),
        description = entry.description,
        onDismiss = onDismiss,
        actions = buildList {
            add(SheetAction(textOf(if (entry.isOngoing) R.string.resume else R.string.play), R.drawable.ic_play_arrow) { onPlay(false) })
            if (entry.isOngoing) {
                add(SheetAction(textOf(R.string.play_from_the_beginning), R.drawable.ic_replay) { onPlay(true) })
            }
            add(downloadAction(download, onDownloadClick, onCancelDownload))
            if (!isGuest) {
                add(SheetAction(textOf(if (entry.isWatched) R.string.mark_as_unwatched else R.string.mark_as_watched), R.drawable.ic_visibility) {
                    onSetWatched(!entry.isWatched)
                })
            }
            add(SheetAction(textOf(R.string.file_info), R.drawable.ic_info, onClick = onFileInfo))
        },
    )
}

private fun downloadAction(download: DownloadEntity?, onClick: () -> Unit, onCancel: () -> Unit): SheetAction =
    when (download?.status) {
        null -> SheetAction(textOf(R.string.download_episode), R.drawable.ic_download, onClick = onClick)
        DownloadState.COMPLETED -> SheetAction(textOf(R.string.remove_download), R.drawable.ic_delete, onClick = onClick)
        DownloadState.FAILED -> SheetAction(textOf(R.string.retry_download), R.drawable.ic_refresh, onClick = onClick)
        DownloadState.QUEUED, DownloadState.PREPARING, DownloadState.DOWNLOADING ->
            SheetAction(textOf(R.string.cancel_download), R.drawable.ic_close, onClick = onCancel)
    }

/** Dimmed once there is nothing to play in it anymore, or not yet. */
@Composable
internal fun EpisodeThumbnail(entry: Entry, modifier: Modifier = Modifier) {
    val isDimmed = entry.isWatched || entry.playableVideoSlug() == null
    Box(modifier.aspectRatio(WIDE_RATIO).clipToBounds().background(VyooColors.SurfaceRaised)) {
        Box(Modifier.matchParentSize().alpha(if (isDimmed) 0.6f else 1f)) {
            ArtworkImage(
                url = LocalArtwork.current.thumbnail(entry, ImageQuality.LOW),
                contentDescription = null,
                fallbackTitle = (entry.displayCode() ?: entry.displayTitle()).asString(),
            )
        }
        if (entry.isOngoing) {
            HairlineProgressBar(entry.progress?.progressFraction ?: 0f, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Whether it was watched, or how long it is, and how its download is going. */
@Composable
internal fun EpisodeDetail(entry: Entry, download: DownloadEntity?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val isPlayable = entry.playableVideoSlug() != null
        if (entry.isWatched) SmallIcon(R.drawable.ic_check, contentDescription = null)
        val text = listOfNotNull(
            when {
                !isPlayable -> textOf(R.string.not_available)
                entry.isWatched -> textOf(R.string.watched)
                else -> entry.timeLeftLabel() ?: formatRuntimeMinutes(entry.runtime)
            },
            // Tells why there is nothing to play yet.
            entry.airDate?.take(10)?.takeIf { !isPlayable }?.asText(),
            download?.progressText(),
        ).joinText(", ")
        Text(
            text = text?.asString().orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (download?.isCompleted == true) SmallIcon(R.drawable.ic_download_done, contentDescription = stringResource(R.string.downloaded))
    }
}

private fun DownloadEntity.progressText(): UiText? = when (status) {
    DownloadState.QUEUED -> textOf(R.string.download_queued_inline)
    DownloadState.PREPARING -> textOf(R.string.preparing_download)
    DownloadState.DOWNLOADING -> textOf(R.string.downloading, (progressFraction * 100).toInt())
    DownloadState.FAILED -> textOf(R.string.download_failed_inline)
    DownloadState.COMPLETED -> null
}

@Composable
private fun SmallIcon(icon: Int, contentDescription: String?) = Icon(
    painterResource(icon),
    contentDescription = contentDescription,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(14.dp),
)
