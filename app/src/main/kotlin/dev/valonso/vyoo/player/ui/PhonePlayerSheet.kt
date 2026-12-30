package dev.valonso.vyoo.player.ui

import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.VyooColors
import kotlin.math.roundToInt

internal fun phoneLandscapeSheetWidth(windowWidth: Dp): Dp = (windowWidth * 0.58f).coerceAtMost(460.dp)

internal fun phoneSheetMaxHeight(windowHeight: Dp, isLandscape: Boolean): Dp =
    windowHeight * if (isLandscape) 0.86f else 0.72f

/** A player menu on phones: a floating sheet that closes with a swipe down. */
@Composable
internal fun PhonePlayerSheet(
    panel: PlayerPanel,
    state: PlayerUiState,
    screen: PlayerScreenState,
    isLandscape: Boolean,
    onResetSubtitleStyle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val window = LocalWindowInfo.current.containerDpSize
    var dismissDrag by remember { mutableFloatStateOf(0f) }
    // Opened again while it was still leaving from where it was dragged to.
    LaunchedEffect(screen.panel) { if (screen.panel != null) dismissDrag = 0f }
    val placement = if (isLandscape) {
        Modifier
            .width(phoneLandscapeSheetWidth(window.width))
            .padding(bottom = 12.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    }

    Surface(
        modifier = modifier
            .then(placement)
            .offset { IntOffset(0, dismissDrag.roundToInt()) }
            .heightIn(max = phoneSheetMaxHeight(window.height, isLandscape))
            // Keeps taps on the sheet from reaching the scrim, which would close it.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF0E0E0E),
        contentColor = VyooColors.TextOnMedia,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(screen) {
                        detectVerticalDragGestures(
                            onDragStart = { dismissDrag = 0f },
                            onVerticalDrag = { _, amount -> dismissDrag = (dismissDrag + amount).coerceAtLeast(0f) },
                            onDragEnd = {
                                if (dismissDrag > DISMISS_DRAG.toPx()) screen.closePanel() else dismissDrag = 0f
                            },
                            onDragCancel = { dismissDrag = 0f },
                        )
                    }
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
            }

            val options = panelOptions(
                panel,
                state,
                screen.player,
                subtitlesOffLabel = stringResource(R.string.turn_off_subtitles),
            )
            when (panel) {
                PlayerPanel.AUDIO -> PhoneOptionList(options, onClose = screen::closePanel) {
                    header(panel.title)
                    if (options.isEmpty()) item(key = "empty") { EmptyMessage(stringResource(R.string.no_alternate_audio_tracks_detected)) }
                }
                PlayerPanel.SUBTITLES -> PhoneOptionList(
                    options = options,
                    onClose = screen::closePanel,
                    footer = {
                        phoneSubtitleControls(
                            state = state,
                            player = screen.player,
                            onOpenStyle = { screen.panel = PlayerPanel.SUBTITLE_STYLE },
                        )
                    },
                )
                PlayerPanel.SUBTITLE_STYLE -> PhoneSubtitleStylePanel(
                    style = state.settings.subtitleStyle,
                    player = screen.player,
                    onBack = { screen.panel = PlayerPanel.SUBTITLES },
                    onReset = onResetSubtitleStyle,
                )
                PlayerPanel.QUALITY -> PhoneOptionList(
                    options = options,
                    onClose = screen::closePanel,
                    footer = { qualityScope() },
                ) {
                    header(panel.title, detail = state.currentQuality.label)
                }
                PlayerPanel.CHAPTERS -> PhoneOptionList(options, onClose = screen::closePanel) { header(panel.title) }
                PlayerPanel.EPISODES -> PhoneEpisodesPanel(screen.player, onClose = screen::closePanel)
                PlayerPanel.SPEED -> PhoneSpeedPanel(state.playbackSpeed, state.settings.speedStep, screen.player)
            }
        }
    }
}

private val DISMISS_DRAG = 28.dp

/** Choices to pick one from, which closes the sheet. */
@Composable
private fun PhoneOptionList(
    options: List<PanelOption>,
    onClose: () -> Unit,
    footer: LazyListScope.() -> Unit = {},
    header: LazyListScope.() -> Unit = {},
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
        header()
        items(options, key = { it.key }) { option ->
            PhoneOptionRow(
                option = option,
                onClick = {
                    option.onSelect()
                    onClose()
                },
            )
        }
        footer()
    }
}

private fun LazyListScope.header(@StringRes title: Int, @StringRes detail: Int? = null) = item(key = "header") {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = VyooColors.TextOnMedia,
        )
        if (detail != null) {
            Text(
                text = stringResource(detail),
                style = MaterialTheme.typography.bodyMedium,
                color = VyooColors.TextMuted,
            )
        }
    }
}

private fun LazyListScope.qualityScope() = item(key = "quality_scope") {
    PhoneSheetDivider(Modifier.padding(top = 8.dp, bottom = 10.dp))
    Text(
        text = stringResource(R.string.applies_to_current_video),
        style = MaterialTheme.typography.bodySmall,
        color = VyooColors.TextMuted,
        modifier = Modifier.padding(horizontal = 18.dp),
    )
}

@Composable
private fun EmptyMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = VyooColors.TextMuted,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
    )
}

@Composable
internal fun PhoneSheetDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, color = Color.White.copy(alpha = 0.12f))
}

@Composable
private fun PhoneOptionRow(option: PanelOption, onClick: () -> Unit) {
    val haptic = rememberHapticAction()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptic(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Takes up its room even without a check mark, to keep the labels aligned.
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            if (option.selected) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.option_selected),
                    tint = VyooColors.TextOnMedia,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = option.label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (option.selected) FontWeight.Medium else FontWeight.Normal,
            color = VyooColors.TextOnMedia,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (option.time != null) {
            Text(
                text = option.time,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = VyooColors.TextMuted,
            )
        }
    }
}
