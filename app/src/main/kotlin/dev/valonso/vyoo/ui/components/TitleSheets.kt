package dev.valonso.vyoo.ui.components

import androidx.compose.runtime.Composable
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.prefs.DownloadQuality

/** Picks the watch status of a title, or null to take it off the watchlist. */
@Composable
internal fun WatchStatusSheet(
    current: WatchStatusValue?,
    onChoose: (WatchStatusValue?) -> Unit,
    onDismiss: () -> Unit,
) = AdaptiveSelectionSheet(
    title = "Watchlist status",
    options = buildList {
        WatchStatusValue.entries.forEach { status ->
            add(SelectionOption(status.label, status == current) { onChoose(status) })
        }
        if (current != null) add(SelectionOption("Remove from watchlist", false) { onChoose(null) })
    },
    onDismiss = onDismiss,
)

/** Picks what quality to download in; null for not downloading after all. */
@Composable
internal fun DownloadQualitySheet(onAnswer: (DownloadQuality?) -> Unit) = AdaptiveSelectionSheet(
    title = "Download quality",
    options = DownloadQuality.choices.map { quality ->
        val isConverted = quality != DownloadQuality.ORIGINAL
        val label = if (isConverted) "${quality.label} (server converts it first)" else quality.label
        SelectionOption(label, selected = false) { onAnswer(quality) }
    },
    onDismiss = { onAnswer(null) },
)
