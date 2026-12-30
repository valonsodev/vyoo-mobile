package dev.valonso.vyoo.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.prefs.StreamQualityPreference
import dev.valonso.vyoo.player.PlaybackProgress
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.SelectableTrack
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.formatDurationSeconds
import kotlinx.coroutines.flow.StateFlow

/** One choice in a panel, however the phone or the TV shows it. */
internal class PanelOption(
    val key: Any,
    val label: String,
    val selected: Boolean,
    val time: String? = null,
    val onSelect: () -> Unit,
)

/** What there is to choose from in [panel]; nothing for the panels that aren't lists. */
@Composable
internal fun panelOptions(
    panel: PlayerPanel,
    state: PlayerUiState,
    player: VyooPlayerController,
    subtitlesOffLabel: String,
): List<PanelOption> = when (panel) {
    PlayerPanel.AUDIO -> state.audioTracks.sortedByDescending { it.isSelected }.map { track ->
        PanelOption(track.id, track.label, track.isSelected) { player.selectAudioTrack(track) }
    }
    PlayerPanel.SUBTITLES -> subtitleChoices(state).map { track ->
        PanelOption(
            key = track?.id ?: "sub_off",
            label = track?.label ?: subtitlesOffLabel,
            selected = if (track == null) state.subtitlesDisabled else !state.subtitlesDisabled && track.isSelected,
        ) { player.selectSubtitleTrack(track) }
    }
    PlayerPanel.QUALITY -> StreamQualityPreference.entries.map { quality ->
        PanelOption(
            quality.name,
            stringResource(quality.label),
            quality == state.currentQuality,
        ) { player.selectQuality(quality) }
    }
    PlayerPanel.CHAPTERS -> {
        val current = currentChapters(state.chapters, player.progress)
        state.chapters.mapIndexed { index, chapter ->
            PanelOption(
                key = index,
                label = chapter.displayName().asString(),
                selected = index in current,
                time = formatDurationSeconds(chapter.startMs / 1000L),
            ) { player.seekTo(chapter.startMs) }
        }
    }
    PlayerPanel.SUBTITLE_STYLE, PlayerPanel.SPEED, PlayerPanel.EPISODES -> emptyList()
}

/** The subtitle tracks and null for none, with the selected track first. */
private fun subtitleChoices(state: PlayerUiState): List<SelectableTrack?> {
    val choices = listOf(null) + state.subtitleTracks
    return if (state.subtitlesDisabled) choices else choices.sortedByDescending { it?.isSelected == true }
}

/**
 * Indices of the chapters the playhead is in. Derived, so that their list recomposes when it enters
 * another chapter and not on every tick of the progress.
 */
@Composable
private fun currentChapters(chapters: List<ChapterInfo>, progressFlow: StateFlow<PlaybackProgress>): List<Int> {
    val progress = progressFlow.collectAsStateWithLifecycle()
    val current by remember(chapters) {
        derivedStateOf {
            val positionMs = progress.value.positionMs
            chapters.indices.filter { positionMs in chapters[it] }
        }
    }
    return current
}
