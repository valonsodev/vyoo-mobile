package dev.valonso.vyoo.ui.downloads

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.db.DownloadState
import dev.valonso.vyoo.data.downloads.StorageSpace
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.HairlineProgressBar
import dev.valonso.vyoo.ui.components.MoreButton
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.textOf

/** What can be done with a download. */
internal class DownloadRowActions(
    val onPlay: (DownloadEntity) -> Unit,
    val onRetry: (DownloadEntity) -> Unit,
    /** Asks first. */
    val onRemove: (DownloadEntity) -> Unit,
    val onCancel: (DownloadEntity) -> Unit,
)

/** Which series show their episodes, and what is picked to be removed. */
@Stable
private class DownloadsPageState(expanded: Set<String>, picked: Set<Long>?) {
    var expanded by mutableStateOf(expanded)
        private set

    /** Null while not editing. */
    var picked by mutableStateOf(picked)

    fun toggleExpanded(key: String) {
        expanded = if (key in expanded) expanded - key else expanded + key
    }

    /** Picks all of [ids], or drops them if they already are. */
    fun togglePicked(ids: Set<Long>) {
        val current = picked ?: return
        picked = if (current.containsAll(ids)) current - ids else current + ids
    }

    companion object {
        val Saver = listSaver<DownloadsPageState, Any?>(
            save = { listOf(ArrayList(it.expanded), it.picked?.let { ids -> ArrayList(ids) }) },
            restore = { (expanded, picked) ->
                @Suppress("UNCHECKED_CAST")
                DownloadsPageState((expanded as List<String>).toSet(), (picked as List<Long>?)?.toSet())
            },
        )
    }
}

/** The downloads on phones: what is on its way, then a row for each movie and series. */
@Composable
internal fun PhoneDownloads(
    downloads: List<DownloadEntity>,
    storage: StorageSpace?,
    actions: DownloadRowActions,
    onRemoveAll: (Set<Long>) -> Unit,
) {
    val groups = remember(downloads) { groupDownloads(downloads) }
    val page = rememberSaveable(saver = DownloadsPageState.Saver) { DownloadsPageState(emptySet(), null) }
    // Some may have gone since they were picked.
    val picked = page.picked?.let { ids -> downloads.mapNotNullTo(HashSet()) { it.id.takeIf(ids::contains) } }
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = picked != null) { page.picked = null }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp)) {
        item("header") {
            Header(
                usedBytes = downloads.sumOf { it.downloadedBytes },
                storage = storage,
                pickedCount = picked?.size,
                onEdit = { page.picked = emptySet() },
                onDone = { page.picked = null },
                onRemove = { isConfirming = true },
            )
        }
        if (groups.pending.isNotEmpty()) {
            sectionTitle(R.string.downloads_in_progress)
            items(groups.pending, key = { it.id }) { download ->
                Pickable(picked, setOf(download.id), page::togglePicked) { onPick -> PendingRow(download, actions, onPick) }
            }
        }
        if (groups.finished.isNotEmpty()) {
            sectionTitle(R.string.on_this_device)
            groups.finished.forEach { title -> downloadedTitle(title, page, picked, actions) }
        }
    }

    if (isConfirming && !picked.isNullOrEmpty()) {
        val count = picked.size
        ConfirmDialog(
            title = pluralStringResource(R.plurals.remove_downloads_title, count, count),
            description = stringResource(R.string.they_will_be_removed_from_this_device),
            action = stringResource(R.string.remove),
            onConfirm = {
                onRemoveAll(picked)
                isConfirming = false
                page.picked = null
            },
            onDismiss = { isConfirming = false },
        )
    }
}

private fun LazyListScope.sectionTitle(@StringRes title: Int) = item("section_$title") {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = pagePadding, end = pagePadding, top = 18.dp, bottom = 4.dp),
    )
}

private fun LazyListScope.downloadedTitle(
    title: DownloadedTitle,
    page: DownloadsPageState,
    picked: Set<Long>?,
    actions: DownloadRowActions,
) {
    val ids = title.downloads.mapTo(HashSet()) { it.id }
    if (!title.isSeries) {
        items(title.downloads, key = { it.id }) { download ->
            Pickable(picked, setOf(download.id), page::togglePicked) { onPick -> MovieRow(download, actions, onPick) }
        }
        return
    }
    val isExpanded = title.key in page.expanded
    item(title.key) {
        Pickable(picked, ids, page::togglePicked) { onPick ->
            SeriesRow(title, isExpanded, onExpand = { page.toggleExpanded(title.key) }, onPick)
        }
    }
    if (isExpanded) {
        items(title.downloads, key = { it.id }) { download ->
            Pickable(picked, setOf(download.id), page::togglePicked) { onPick ->
                EpisodeRow(download, withSeason = title.hasSeveralSeasons, actions, onPick)
            }
        }
    }
}

/** The title of the page, over how full the device is. While editing, over what to do with what is picked. */
@Composable
private fun Header(
    usedBytes: Long,
    storage: StorageSpace?,
    pickedCount: Int?,
    onEdit: () -> Unit,
    onDone: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.padding(horizontal = pagePadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = when (pickedCount) {
                    null -> stringResource(R.string.downloads)
                    0 -> stringResource(R.string.select_downloads)
                    else -> pluralStringResource(R.plurals.selected_count, pickedCount, pickedCount)
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (pickedCount == null) {
                AdaptiveChip(stringResource(R.string.edit), selected = false, onClick = onEdit)
            } else {
                if (pickedCount > 0) {
                    AdaptiveChip(
                        stringResource(R.string.remove),
                        selected = false,
                        trailingIcon = R.drawable.ic_delete,
                        onClick = onRemove,
                    )
                }
                AdaptiveChip(stringResource(R.string.done), selected = false, onClick = onDone)
            }
        }
        StorageBar(usedBytes, storage)
    }
}

/** How full the device is, and how much of it is ours. */
@Composable
internal fun StorageBar(usedBytes: Long, storage: StorageSpace?) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (storage != null && storage.totalBytes > 0) {
            val total = storage.totalBytes.toFloat()
            val ours = (usedBytes / total).coerceIn(0f, 1f)
            val others = ((storage.totalBytes - storage.freeBytes - usedBytes) / total).coerceIn(0f, 1f - ours)
            Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(2.dp)).background(colors.surfaceContainerHigh)) {
                if (others > 0f) Box(Modifier.fillMaxWidth(others).fillMaxHeight().background(colors.onSurfaceVariant))
                // Of what is left of the row. Never too thin to be seen.
                val width = if (others < 1f) (ours / (1f - others)).coerceIn(0.01f, 1f) else 1f
                Box(Modifier.fillMaxWidth(width).fillMaxHeight().background(colors.primary))
            }
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Vyoo ${formatBytes(usedBytes)}", style = MaterialTheme.typography.bodySmall, color = colors.primary)
            if (storage != null) {
                Text(
                    text = stringResource(R.string.free_space, formatBytes(storage.freeBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * While [picked] isn't null, puts a check mark next to [content]. That gets what a press on it does then,
 * instead of what it usually does.
 */
@Composable
private fun Pickable(
    picked: Set<Long>?,
    ids: Set<Long>,
    onToggle: (Set<Long>) -> Unit,
    content: @Composable (onPick: (() -> Unit)?) -> Unit,
) {
    if (picked == null) return content(null)
    val state = when (ids.count(picked::contains)) {
        0 -> ToggleableState.Off
        ids.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TriStateCheckbox(
            state = state,
            onClick = null,
            modifier = Modifier
                .triStateToggleable(state, role = Role.Checkbox) { onToggle(ids) }
                .padding(start = pagePadding, top = 12.dp, bottom = 12.dp),
        )
        Box(Modifier.weight(1f)) { content { onToggle(ids) } }
    }
}

@Composable
private fun PendingRow(download: DownloadEntity, actions: DownloadRowActions, onPick: (() -> Unit)?) {
    val hasFailed = download.status == DownloadState.FAILED
    ArtworkRow(
        download = download,
        title = download.showName,
        detail = (download.episodeTitle(withSeason = true).takeIf { download.isEpisode })?.asString(),
        onClick = onPick ?: { actions.onRetry(download) },
        isClickable = hasFailed || onPick != null,
        trailing = {
            if (onPick == null) {
                RowMenu(download.title) {
                    if (hasFailed) add(MenuItem(textOf(R.string.retry), R.drawable.ic_refresh) { actions.onRetry(download) })
                    if (hasFailed) {
                        add(MenuItem(textOf(R.string.remove_download), R.drawable.ic_delete) { actions.onRemove(download) })
                    } else {
                        add(MenuItem(textOf(R.string.cancel_download), R.drawable.ic_close) { actions.onCancel(download) })
                    }
                }
            }
        },
    ) {
        if (download.status.isActive && (download.totalBytes > 0L || download.isConverting)) {
            HairlineProgressBar(download.progressFraction, Modifier.padding(vertical = 3.dp))
        }
        Text(
            text = download.statusText().asString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.run { if (hasFailed) error else onSurfaceVariant },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MovieRow(download: DownloadEntity, actions: DownloadRowActions, onPick: (() -> Unit)?) = ArtworkRow(
    download = download,
    title = download.title,
    detail = download.finishedDetail().asString(),
    onClick = onPick ?: { actions.onPlay(download) },
    trailing = { if (onPick == null) FinishedMenu(download, actions) },
)

@Composable
private fun SeriesRow(title: DownloadedTitle, isExpanded: Boolean, onExpand: () -> Unit, onPick: (() -> Unit)?) {
    val expandLabel = stringResource(if (isExpanded) R.string.hide_episodes else R.string.show_episodes)
    val turn by animateFloatAsState(if (isExpanded) 180f else 0f, label = "seriesChevron")
    ArtworkRow(
        download = title.downloads.first(),
        title = title.name,
        detail = title.detail().asString(),
        onClick = onPick ?: onExpand,
        clickLabel = expandLabel.takeIf { onPick == null },
        // It is about the episode in the artwork, not the series.
        showsProgress = false,
        trailing = {
            // Still there while picking, to pick some of the episodes.
            IconButton(onExpand, Modifier.size(40.dp)) {
                Icon(
                    painterResource(R.drawable.ic_keyboard_arrow_down),
                    contentDescription = expandLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp).rotate(turn),
                )
            }
        },
    )
}

@Composable
private fun EpisodeRow(download: DownloadEntity, withSeason: Boolean, actions: DownloadRowActions, onPick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.play).takeIf { onPick == null },
                onClick = onPick ?: { actions.onPlay(download) },
            )
            .padding(start = pagePadding + 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            RowTitle(download.episodeTitle(withSeason).asString(), isSmall = true)
            RowDetail(download.finishedDetail().asString())
        }
        if (onPick == null) {
            Icon(
                painterResource(R.drawable.ic_play_arrow),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            FinishedMenu(download, actions)
        }
    }
}

@Composable
private fun ArtworkRow(
    download: DownloadEntity,
    title: String,
    detail: String?,
    onClick: () -> Unit,
    isClickable: Boolean = true,
    clickLabel: String? = null,
    showsProgress: Boolean = true,
    trailing: @Composable () -> Unit,
    below: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isClickable, onClickLabel = clickLabel, onClick = onClick)
            .padding(start = pagePadding, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DownloadArtwork(download, Modifier.width(128.dp)) {
            if (showsProgress && download.lastPercent > 0) {
                HairlineProgressBar(download.lastPercent / 100f, Modifier.align(Alignment.BottomCenter))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            RowTitle(title)
            if (detail != null) RowDetail(detail)
            below()
        }
        trailing()
    }
}

@Composable
private fun RowTitle(text: String, isSmall: Boolean = false) = Text(
    text = text,
    style = MaterialTheme.typography.run { if (isSmall) titleSmall else titleMedium },
    color = MaterialTheme.colorScheme.onSurface,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun RowDetail(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun FinishedMenu(download: DownloadEntity, actions: DownloadRowActions) = RowMenu(download.title) {
    add(MenuItem(textOf(R.string.remove_download), R.drawable.ic_delete) { actions.onRemove(download) })
}

private class MenuItem(val label: UiText, val icon: Int, val onClick: () -> Unit)

@Composable
private fun RowMenu(name: String, items: MutableList<MenuItem>.() -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        MoreButton(stringResource(R.string.options_for, name), onClick = { isOpen = true })
        DropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            buildList(items).forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label.asString()) },
                    leadingIcon = { Icon(painterResource(item.icon), contentDescription = null) },
                    onClick = {
                        isOpen = false
                        item.onClick()
                    },
                )
            }
        }
    }
}
