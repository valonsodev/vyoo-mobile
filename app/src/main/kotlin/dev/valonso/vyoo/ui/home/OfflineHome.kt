package dev.valonso.vyoo.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.SectionHeader
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.downloads.DownloadArtwork
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** The home page without a server: what is on this device. */
@Composable
internal fun OfflineHome(
    downloads: List<DownloadEntity>,
    onPlay: (DownloadEntity) -> Unit,
    onGoOnline: () -> Unit,
    focusRegistry: TvFocusRegistry?,
    allowFocusRestore: Boolean,
) {
    val isTv = LocalIsTv.current
    val firstKey = downloads.firstOrNull()?.let { "offline:${it.id}" } ?: "offline_empty"
    DefaultFocusEffect(focusRegistry, firstKey)
    LaunchedEffect(isTv, firstKey) {
        if (isTv && allowFocusRestore) {
            withFrameNanos { }
            focusRegistry?.restoreFocus(firstKey)
        }
    }
    if (downloads.isEmpty()) {
        CenteredMessage(
            title = stringResource(R.string.offline_mode_is_on),
            body = stringResource(R.string.no_downloaded_videos_yet_turn_off_offline),
            actionLabel = stringResource(R.string.go_back_online),
            onAction = onGoOnline,
            actionModifier = Modifier.tvFocusItem(focusRegistry, firstKey),
            requestActionFocus = allowFocusRestore,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = pagePadding, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item("header") { SectionHeader(stringResource(R.string.offline_library), actionLabel = stringResource(R.string.go_online), onAction = onGoOnline) }
        items(downloads, key = { it.id }) { download ->
            OfflineCard(
                download = download,
                onClick = { onPlay(download) },
                modifier = Modifier.fillMaxWidth().tvFocusItem(focusRegistry, "offline:${download.id}"),
            )
        }
    }
}

@Composable
internal fun OfflineCard(download: DownloadEntity, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AdaptiveFocusCard(onClick = onClick, modifier = modifier.widthIn(min = 240.dp)) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DownloadArtwork(download, Modifier.height(68.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = download.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                download.subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
