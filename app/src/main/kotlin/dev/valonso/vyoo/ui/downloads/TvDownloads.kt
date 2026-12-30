package dev.valonso.vyoo.ui.downloads

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.downloads.StorageSpace
import dev.valonso.vyoo.ui.components.ActionSheet
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.DefaultFocusEffect
import dev.valonso.vyoo.ui.components.HairlineProgressBar
import dev.valonso.vyoo.ui.components.SectionHeader
import dev.valonso.vyoo.ui.components.SheetAction
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.rememberListKeepingFocus
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.textOf

/** What a row of the page is about. */
private sealed interface TvDownloadItem {
    val key: String

    /** A download on its own, or an episode under its series. */
    data class Single(val download: DownloadEntity, val withSeason: Boolean? = null) : TvDownloadItem {
        override val key get() = "dl_row:${download.id}"
    }

    data class Series(val title: DownloadedTitle) : TvDownloadItem {
        override val key get() = "dl_show:${title.key}"
    }
}

/**
 * The downloads on TV: what is on its way, then a row for each movie and series. OK on a series opens it
 * to its episodes. What else can be done is in a menu, next to each row or with a long press of OK.
 */
@Composable
internal fun TvDownloads(
    downloads: List<DownloadEntity>,
    storage: StorageSpace?,
    actions: DownloadRowActions,
    onRemoveAll: (Set<Long>) -> Unit,
    focusRegistry: TvFocusRegistry?,
    allowFocusRestore: Boolean,
) {
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var menuKey by rememberSaveable { mutableStateOf<String?>(null) }
    var seriesToRemove by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = remember(downloads) { groupDownloads(downloads) }
    val items = rememberListKeepingFocus(
        items = remember(groups, expanded) {
            groups.pending.map { TvDownloadItem.Single(it) } + groups.finished.flatMap { it.rows(isExpanded = it.key in expanded) }
        },
        registry = focusRegistry,
        enabled = allowFocusRestore,
        key = TvDownloadItem::key,
    )
    val (pending, finished) = items.partition { it is TvDownloadItem.Single && !it.download.isCompleted }

    val firstKey = items.first().key
    DefaultFocusEffect(focusRegistry, firstKey)
    LaunchedEffect(allowFocusRestore) {
        if (allowFocusRestore) {
            withFrameNanos { }
            focusRegistry?.restoreFocus(firstKey)
        }
    }

    val row: @Composable LazyItemScope.(TvDownloadItem) -> Unit = { item ->
        TvDownloadRow(
            item = item,
            isExpanded = item is TvDownloadItem.Series && item.title.key in expanded,
            onClick = {
                when (item) {
                    is TvDownloadItem.Series -> item.title.key.let { expanded = if (it in expanded) expanded - it else expanded + it }
                    is TvDownloadItem.Single -> when (item.download.status) {
                        DownloadState.COMPLETED -> actions.onPlay(item.download)
                        DownloadState.FAILED -> actions.onRetry(item.download)
                        // There is nothing to do with it but what is in the menu.
                        DownloadState.QUEUED, DownloadState.PREPARING, DownloadState.DOWNLOADING -> menuKey = item.key
                    }
                }
            },
            onOpenMenu = { menuKey = item.key },
            focusRegistry = focusRegistry,
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = pagePadding, end = pagePadding, top = 22.dp, bottom = 64.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("header") {
            Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionHeader(stringResource(R.string.downloads))
                StorageBar(usedBytes = downloads.sumOf { it.downloadedBytes }, storage)
            }
        }
        section(R.string.downloads_in_progress, pending, row)
        section(R.string.on_this_device, finished, row)
    }

    when (val item = items.find { it.key == menuKey }) {
        is TvDownloadItem.Single -> SingleMenu(item, actions, onDismiss = { menuKey = null })
        is TvDownloadItem.Series -> SeriesMenu(
            title = item.title,
            onRemove = { seriesToRemove = item.title.key },
            onDismiss = { menuKey = null },
        )
        null -> Unit
    }
    groups.finished.find { it.key == seriesToRemove }?.let { title ->
        ConfirmDialog(
            title = stringResource(R.string.remove_question, title.name),
            description = stringResource(R.string.remove_title_description, title.countLabel().asString()),
            action = stringResource(R.string.remove),
            onConfirm = {
                onRemoveAll(title.downloads.mapTo(HashSet()) { it.id })
                seriesToRemove = null
            },
            onDismiss = { seriesToRemove = null },
        )
    }
}

private fun LazyListScope.section(
    @StringRes title: Int,
    items: List<TvDownloadItem>,
    row: @Composable LazyItemScope.(TvDownloadItem) -> Unit,
) {
    if (items.isEmpty()) return
    item("section_$title") {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = VyooColors.TextMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    items(items, key = { it.key }, itemContent = row)
}

private fun DownloadedTitle.rows(isExpanded: Boolean): List<TvDownloadItem> = when {
    !isSeries -> downloads.map { TvDownloadItem.Single(it) }
    isExpanded -> listOf(TvDownloadItem.Series(this)) + downloads.map { TvDownloadItem.Single(it, withSeason = hasSeveralSeasons) }
    else -> listOf(TvDownloadItem.Series(this))
}

@Composable
private fun TvDownloadRow(
    item: TvDownloadItem,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    focusRegistry: TvFocusRegistry?,
) {
    val isEpisode = item is TvDownloadItem.Single && item.withSeason != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isEpisode) 32.dp else 0.dp)
            // The button counts as its row, which is where the focus goes when the row is removed.
            .onFocusChanged { if (it.hasFocus) focusRegistry?.onItemFocused(item.key) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AdaptiveFocusCard(
            onClick = onClick,
            onLongClick = onOpenMenu,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.weight(1f).tvFocusItem(focusRegistry, item.key),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (item) {
                    is TvDownloadItem.Series -> SeriesContent(item.title, isExpanded)
                    is TvDownloadItem.Single -> SingleContent(item)
                }
            }
        }
        AdaptiveIconCircleButton(
            icon = R.drawable.ic_more_vert,
            contentDescription = stringResource(R.string.options),
            onClick = onOpenMenu,
            size = 42.dp,
            shape = RoundedCornerShape(6.dp),
            containerColor = VyooColors.Surface,
            contentColor = VyooColors.TextMuted,
        )
    }
}

@Composable
private fun RowScope.SeriesContent(title: DownloadedTitle, isExpanded: Boolean) {
    val turn by animateFloatAsState(if (isExpanded) 180f else 0f, label = "seriesChevron")
    DownloadArtwork(title.downloads.first(), Modifier.width(ARTWORK_WIDTH))
    Titles(title.name, title.detail().asString())
    Icon(
        painterResource(R.drawable.ic_keyboard_arrow_down),
        contentDescription = stringResource(if (isExpanded) R.string.hide_episodes else R.string.show_episodes),
        tint = VyooColors.TextMuted,
        modifier = Modifier.padding(end = 6.dp).size(26.dp).rotate(turn),
    )
}

@Composable
private fun RowScope.SingleContent(item: TvDownloadItem.Single) {
    val download = item.download
    val isEpisodeRow = item.withSeason != null
    DownloadArtwork(download, Modifier.width(if (isEpisodeRow) 104.dp else ARTWORK_WIDTH)) {
        if (download.lastPercent > 0) {
            HairlineProgressBar(download.lastPercent / 100f, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (download.isCompleted) {
        return Titles(
            if (item.withSeason != null) download.episodeTitle(item.withSeason).asString() else download.title,
            download.finishedDetail().asString(),
        )
    }
    val hasFailed = download.status == DownloadState.FAILED
    Titles(download.showName, (download.episodeTitle(withSeason = true).takeIf { download.isEpisode })?.asString()) {
        if (download.status.isActive && (download.totalBytes > 0L || download.isConverting)) {
            HairlineProgressBar(download.progressFraction, Modifier.padding(vertical = 3.dp))
        }
        Text(
            text = download.statusText().asString(),
            style = MaterialTheme.typography.bodySmall,
            color = if (hasFailed) VyooColors.Error else VyooColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RowScope.Titles(
    title: String,
    detail: String?,
    below: @Composable () -> Unit = {},
) = Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (detail != null) {
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = VyooColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    below()
}

@Composable
private fun SingleMenu(item: TvDownloadItem.Single, actions: DownloadRowActions, onDismiss: () -> Unit) {
    val download = item.download
    ActionSheet(
        title = download.showName,
        details = listOfNotNull(
            download.episodeTitle(withSeason = true).takeIf { download.isEpisode },
            if (download.isCompleted) download.finishedDetail() else download.statusText(),
        ),
        actions = when (download.status) {
            DownloadState.COMPLETED -> listOf(
                SheetAction(textOf(R.string.play), R.drawable.ic_play_arrow) { actions.onPlay(download) },
                SheetAction(textOf(R.string.remove_download), R.drawable.ic_delete) { actions.onRemove(download) },
            )
            DownloadState.FAILED -> listOf(
                SheetAction(textOf(R.string.retry), R.drawable.ic_refresh) { actions.onRetry(download) },
                SheetAction(textOf(R.string.remove_download), R.drawable.ic_delete) { actions.onRemove(download) },
            )
            DownloadState.QUEUED, DownloadState.PREPARING, DownloadState.DOWNLOADING ->
                listOf(SheetAction(textOf(R.string.cancel_download), R.drawable.ic_close) { actions.onCancel(download) })
        },
        onDismiss = onDismiss,
    ) { modifier -> DownloadArtwork(download, modifier) }
}

@Composable
private fun SeriesMenu(title: DownloadedTitle, onRemove: () -> Unit, onDismiss: () -> Unit) = ActionSheet(
    title = title.name,
    details = listOf(title.detail()),
    actions = listOf(SheetAction(textOf(R.string.remove_all_episodes), R.drawable.ic_delete, onClick = onRemove)),
    onDismiss = onDismiss,
) { modifier -> DownloadArtwork(title.downloads.first(), modifier) }

private val ARTWORK_WIDTH: Dp = 128.dp
