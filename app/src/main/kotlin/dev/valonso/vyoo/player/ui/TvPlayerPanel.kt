package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.TvRowSurface
import dev.valonso.vyoo.ui.settings.SubtitleStyleControlsColumn
import dev.valonso.vyoo.ui.theme.VyooColors

internal val TV_PANEL_WIDTH = 390.dp

/** A player menu on TV: a drawer over the right side. It has no close button, as Back closes it. */
@Composable
internal fun TvPlayerPanel(
    panel: PlayerPanel,
    state: PlayerUiState,
    screen: PlayerScreenState,
    onResetSubtitleStyle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocus = remember { FocusRequester() }
    val options = panelOptions(panel, state, screen.player, subtitlesOffLabel = stringResource(R.string.switch_off))
    // Again when the first option changes, as tracks may only be known once the panel is open.
    LaunchedEffect(panel, options.firstOrNull()?.key) {
        withFrameNanos { }
        // Not on its way out, when picking a track changes their order.
        if (screen.panel == panel) runCatching { firstFocus.requestFocus() }
    }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(min = 320.dp, max = TV_PANEL_WIDTH),
        shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
        color = Color(0xFF121212).copy(alpha = 0.96f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 18.dp),
        ) {
            Text(
                text = stringResource(panel.title),
                style = MaterialTheme.typography.titleLarge,
                color = VyooColors.TextOnMedia,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            TvPanelDivider(Modifier.padding(top = 10.dp, bottom = 6.dp))

            when (panel) {
                PlayerPanel.AUDIO,
                PlayerPanel.QUALITY,
                PlayerPanel.CHAPTERS,
                -> key(panel) {
                    TvOptionList(options, firstFocus, onClose = screen::closePanel) {
                        if (panel == PlayerPanel.AUDIO && options.isEmpty()) item(key = "empty") { NoAudioTracks() }
                    }
                }
                PlayerPanel.SUBTITLES -> TvOptionList(options, firstFocus, onClose = screen::closePanel) {
                    tvSubtitleControls(
                        state = state,
                        player = screen.player,
                        onOpenStyle = { screen.panel = PlayerPanel.SUBTITLE_STYLE },
                    )
                }
                PlayerPanel.SUBTITLE_STYLE -> SubtitleStylePanel(
                    style = state.settings.subtitleStyle,
                    player = screen.player,
                    onReset = onResetSubtitleStyle,
                )
                PlayerPanel.SPEED ->
                    TvSpeedPanel(state.playbackSpeed, state.settings.speedStep, screen.player, firstFocus)
                PlayerPanel.EPISODES -> TvEpisodesPanel(screen.player, firstFocus, onClose = screen::closePanel)
            }
        }
    }
}

@Composable
private fun TvPanelDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, color = VyooColors.Border.copy(alpha = 0.65f))
}

/** Choices to pick one from, which closes the panel. */
@Composable
private fun TvOptionList(
    options: List<PanelOption>,
    firstFocus: FocusRequester,
    onClose: () -> Unit,
    footer: LazyListScope.() -> Unit,
) {
    // Opens on what is selected, with something above it to show there is more.
    val initialIndex = remember { options.indexOfFirst { it.selected }.coerceAtLeast(0) }
    LazyColumn(
        state = rememberLazyListState(initialFirstVisibleItemIndex = (initialIndex - 2).coerceAtLeast(0)),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        itemsIndexed(options, key = { _, option -> option.key }) { index, option ->
            TvOptionRow(
                label = listOfNotNull(option.time, option.label).joinToString("   "),
                selected = option.selected,
                onClick = {
                    option.onSelect()
                    onClose()
                },
                modifier = if (index == initialIndex) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
        footer()
    }
}

@Composable
private fun NoAudioTracks() {
    Text(
        text = stringResource(R.string.no_alternate_audio_tracks_detected),
        style = MaterialTheme.typography.bodyMedium,
        color = VyooColors.TextMuted,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
    )
}

/** What comes below the subtitle tracks: their timing, and the way to their style. */
private fun LazyListScope.tvSubtitleControls(
    state: PlayerUiState,
    player: VyooPlayerController,
    onOpenStyle: () -> Unit,
) {
    item(key = "sub_delay") {
        TvPanelDivider(Modifier.padding(vertical = 10.dp))
        SubtitleTimingSection(state, player, horizontalPadding = 20.dp)
    }
    item(key = "sub_style") {
        Spacer(Modifier.height(10.dp))
        AdaptiveActionButton(
            text = stringResource(PlayerPanel.SUBTITLE_STYLE.title),
            primary = false,
            onClick = onOpenStyle,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )
    }
}

@Composable
private fun SubtitleStylePanel(
    style: SubtitleStyleSettings,
    player: VyooPlayerController,
    onReset: () -> Unit,
) {
    val customFonts by player.customFonts.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = stringResource(R.string.doesnt_apply_to_ass),
            style = MaterialTheme.typography.bodySmall,
            color = VyooColors.TextMuted,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        SubtitleStyleControlsColumn(
            style = style,
            onUpdate = player::updateSubtitleStyle,
            customFonts = customFonts,
            modifier = Modifier.weight(1f),
            requestInitialFocus = true,
        )
        AdaptiveActionButton(
            text = stringResource(R.string.reset_defaults),
            primary = false,
            onClick = onReset,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun TvOptionRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TvRowSurface(onClick, modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Takes up its room even without a check mark, to keep the labels aligned.
            Box(modifier = Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = stringResource(R.string.option_selected),
                        tint = VyooColors.AccentHover,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) VyooColors.TextOnMedia else VyooColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
