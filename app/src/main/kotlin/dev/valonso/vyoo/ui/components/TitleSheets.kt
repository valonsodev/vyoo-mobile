package dev.valonso.vyoo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.util.textOf

/** Picks the watch status of a title, or null to take it off the watchlist. */
@Composable
internal fun WatchStatusSheet(
    current: WatchStatusValue?,
    onChoose: (WatchStatusValue?) -> Unit,
    onDismiss: () -> Unit,
) = AdaptiveSelectionSheet(
    title = stringResource(R.string.watchlist_status),
    options = buildList {
        WatchStatusValue.entries.forEach { status ->
            add(SelectionOption(textOf(status.label), status == current) { onChoose(status) })
        }
        if (current != null) add(SelectionOption(textOf(R.string.remove_from_watchlist), false) { onChoose(null) })
    },
    onDismiss = onDismiss,
)

/** Picks what quality to download in; null for not downloading after all. */
@Composable
internal fun DownloadQualitySheet(onAnswer: (DownloadQuality?) -> Unit) = AdaptiveSelectionSheet(
    title = stringResource(R.string.download_quality),
    options = DownloadQuality.choices.map { quality ->
        val isConverted = quality != DownloadQuality.ORIGINAL
        val name = textOf(quality.label)
        val label = if (isConverted) textOf(R.string.server_converts_it_first, name) else name
        SelectionOption(label, selected = false) { onAnswer(quality) }
    },
    onDismiss = { onAnswer(null) },
)
