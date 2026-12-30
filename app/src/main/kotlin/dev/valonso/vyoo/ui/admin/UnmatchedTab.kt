package dev.valonso.vyoo.ui.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.KyooPermission
import dev.valonso.vyoo.data.model.ScanRequest
import dev.valonso.vyoo.data.model.ScanStatus
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString

@Composable
internal fun UnmatchedTab(
    state: AdminUiState,
    viewModel: AdminViewModel,
    contentPadding: PaddingValues,
    onOpenDialog: (AdminDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    val videos by viewModel.unmatched.collectAsStateWithLifecycle()
    val folders = remember(videos.items) { groupUnmatchedByFolder(videos.items) }
    val canMatch = state.can(KyooPermission.SCANNER_ADD)
    val emptyMessage =
        if (state.unmatchedQuery.isBlank()) R.string.all_videos_are_matched else R.string.no_unmatched_file_matches_your_search
    LazyColumn(modifier, contentPadding = contentPadding) {
        item(key = "tools") {
            UnmatchedTools(
                query = state.unmatchedQuery,
                onQueryChange = viewModel::setUnmatchedQuery,
                rescanning = state.rescanning,
                onRescan = viewModel::rescan,
                onAddTitle = { onOpenDialog(AdminDialog.Match(null)) }
                    .takeIf { canMatch && state.can(KyooPermission.SCANNER_SEARCH) },
                scanSummary = state.scanSummary,
            )
        }
        pagedContent(videos, emptyMessage, viewModel::reload, viewModel::loadMore) {
            folders.forEach { folder ->
                item(key = "folder_${folder.path}") { UnmatchedFolderHeader(folder) }
                items(folder.videos, key = { "video_${it.id}" }) { video ->
                    UnmatchedRow(
                        video = video,
                        scan = state.scanByVideo[video.id],
                        onClick = { if (canMatch) onOpenDialog(AdminDialog.Match(video)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UnmatchedTools(
    query: String,
    onQueryChange: (String) -> Unit,
    rescanning: Boolean,
    onRescan: () -> Unit,
    onAddTitle: (() -> Unit)?,
    scanSummary: UiText?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text(stringResource(R.string.search_video_files)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdaptiveActionButton(
                text = stringResource(if (rescanning) R.string.starting_scan else R.string.rescan_library),
                onClick = onRescan,
                icon = R.drawable.ic_refresh,
                primary = false,
                enabled = !rescanning,
            )
            if (onAddTitle != null) {
                AdaptiveActionButton(
                    text = stringResource(R.string.add_a_title),
                    onClick = onAddTitle,
                    icon = R.drawable.ic_add,
                    primary = false,
                )
            }
        }
        if (scanSummary != null) DetailText(scanSummary.asString())
    }
}

internal data class UnmatchedFolder(
    val path: String,
    val videos: List<UnmatchedVideo>,
)

/** Groups unmatched videos by their parent folder, sorting folders and files by path. */
internal fun groupUnmatchedByFolder(videos: List<UnmatchedVideo>): List<UnmatchedFolder> =
    videos.groupBy { it.path.substringBeforeLast('/', "") }
        .toSortedMap()
        .map { (path, files) -> UnmatchedFolder(path, files.sortedBy { it.path }) }

/**
 * Returns `(title, parentPath)` for a folder: last two segments minus provider ids (` [tvdbid-...]`)
 * as the heading, and the segments above them as the secondary path. Null for the root.
 */
internal fun formatUnmatchedFolderLabel(path: String): Pair<String, String>? {
    val parts = path.split('/').filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val split = (parts.size - 2).coerceAtLeast(0)
    val shown = parts.drop(split).map { it.substringBefore(" [").trim() }
    val above = if (split > 0) "/" + parts.take(split).joinToString("/") else ""
    return shown.joinToString(" / ") to above
}

/**
 * Returns a file's stem without the show name when it already repeats the folder name:
 * `Show (2016) - S03E10 - Title.mkv` in `.../Show (2016) [tvdbid-1]/Season 03` -> `S03E10 - Title`.
 */
internal fun formatUnmatchedFileLabel(path: String): String {
    val dir = path.substringBeforeLast('/', "")
    val file = path.substringAfterLast('/')
    val stem = file.substringBeforeLast('.').ifBlank { file }
    val segments = dir.split('/').filter { it.isNotEmpty() }
    val own = segments.lastOrNull().orEmpty()
    val showFolder = if (own.startsWith("Season", ignoreCase = true) || own.equals("Specials", ignoreCase = true)) {
        segments.dropLast(1).lastOrNull().orEmpty()
    } else {
        own
    }
    val showPrefix = showFolder.substringBefore(" [").trim()
    if (showPrefix.isNotEmpty() && stem.startsWith(showPrefix, ignoreCase = true)) {
        val rest = stem.substring(showPrefix.length).trimStart(' ', '-', '.', '_')
        if (rest.isNotBlank()) return rest
    }
    return stem
}

@Composable
private fun UnmatchedFolderHeader(folder: UnmatchedFolder) {
    val (name, above) = formatUnmatchedFolderLabel(folder.path) ?: (stringResource(R.string.root) to "")
    val countLabel = pluralStringResource(R.plurals.file_count, folder.videos.size, folder.videos.size)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (above.isNotBlank()) {
                    Text(
                        text = above,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UnmatchedRow(video: UnmatchedVideo, scan: ScanRequest?, onClick: () -> Unit) {
    val guess = video.guess
    val meta = listOfNotNull(
        guess.title.takeIf { it.isNotBlank() },
        guess.episodesLabel().takeIf { it.isNotBlank() } ?: if (guess.kind == "movie") stringResource(R.string.guessed_movie) else null,
        video.version?.takeIf { it > 1 }?.let { stringResource(R.string.file_version, it) },
    ).joinToString(", ")
    GroupRow(onClick = onClick) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                formatUnmatchedFileLabel(video.path),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (meta.isNotEmpty()) DetailText(meta, Modifier.weight(1f, fill = false))
                when (scan?.status) {
                    ScanStatus.RUNNING -> Tag(stringResource(R.string.scanning), VyooColors.AccentHover)
                    ScanStatus.FAILED -> Tag(stringResource(R.string.failed), MaterialTheme.colorScheme.error)
                    ScanStatus.PENDING -> Tag(stringResource(R.string.pending), MaterialTheme.colorScheme.onSurfaceVariant)
                    null -> Unit
                }
            }
            scan?.error?.takeIf { scan.status == ScanStatus.FAILED }?.let { error ->
                Text(
                    listOf(error.title, error.message).filter { it.isNotBlank() }.joinToString(": "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
