package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.util.asString

/**
 * An episode on TV. Its menu opens from the button next to it, or with a long press of OK.
 * [cardModifier] is for the part that plays it.
 */
@Composable
internal fun TvEpisodeRow(
    entry: Entry,
    download: DownloadEntity?,
    isGuest: Boolean,
    onPlay: (videoSlug: String, fromStart: Boolean) -> Unit,
    onSetWatched: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onFileInfo: (videoSlug: String) -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
) {
    var isMenuOpen by rememberSaveable { mutableStateOf(false) }
    val videoSlug = entry.playableVideoSlug()
    val openMenu = { isMenuOpen = true }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AdaptiveFocusCard(
            onClick = { if (videoSlug != null) onPlay(videoSlug, false) },
            onLongClick = openMenu.takeIf { videoSlug != null },
            shape = RoundedCornerShape(4.dp),
            modifier = cardModifier.weight(1f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                EpisodeThumbnail(entry, Modifier.width(160.dp))
                Summary(entry, download, Modifier.weight(1f))
            }
        }
        if (videoSlug != null) {
            AdaptiveIconCircleButton(
                icon = R.drawable.ic_more_vert,
                contentDescription = stringResource(R.string.options_for, entry.numberedTitle().asString()),
                onClick = openMenu,
                size = 42.dp,
                shape = RoundedCornerShape(6.dp),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (isMenuOpen && videoSlug != null) {
        EpisodeMenu(
            entry = entry,
            download = download,
            isGuest = isGuest,
            onPlay = { fromStart -> onPlay(videoSlug, fromStart) },
            onSetWatched = onSetWatched,
            onDownloadClick = onDownloadClick,
            onCancelDownload = onCancelDownload,
            onFileInfo = { onFileInfo(videoSlug) },
            onDismiss = { isMenuOpen = false },
        )
    }
}

@Composable
private fun Summary(entry: Entry, download: DownloadEntity?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val isToWatch = entry.playableVideoSlug() != null && !entry.isWatched
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = entry.numberedTitle().asString(),
            style = MaterialTheme.typography.titleMedium,
            color = if (isToWatch) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        EpisodeDetail(entry, download)
        entry.description?.takeIf { it.isNotBlank() }?.let { description ->
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
