package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.ui.components.MoreButton
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.util.asString

/** An episode on phones. What can be done with it besides playing it is in a menu. */
@Composable
internal fun PhoneEpisodeRow(
    entry: Entry,
    download: DownloadEntity?,
    isGuest: Boolean,
    onPlay: (videoSlug: String, fromStart: Boolean) -> Unit,
    onSetWatched: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onFileInfo: (videoSlug: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isMenuOpen by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val videoSlug = entry.playableVideoSlug()
    val openMenu = { isMenuOpen = true }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (entry.isOngoing) colors.surfaceVariant else Color.Transparent)
            .then(
                if (videoSlug == null) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        onLongClickLabel = stringResource(R.string.more_options),
                        onLongClick = openMenu,
                    ) { onPlay(videoSlug, false) }
                },
            )
            .padding(horizontal = pagePadding, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EpisodeThumbnail(entry, Modifier.width(136.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = entry.numberedTitle().asString(),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (videoSlug != null && !entry.isWatched) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                EpisodeDetail(entry, download)
            }
            if (videoSlug != null) MoreButton(stringResource(R.string.options_for, entry.numberedTitle().asString()), openMenu)
        }
        // What was watched is known, and is still in the menu.
        entry.description?.takeIf { it.isNotBlank() && !entry.isWatched }?.let { description ->
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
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
