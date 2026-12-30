package dev.valonso.vyoo.player.ui

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.StreamQualityPreference
import dev.valonso.vyoo.player.PlaybackProgress
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.VideoAspectMode
import dev.valonso.vyoo.ui.components.TvAccentButton
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatDurationSeconds
import dev.valonso.vyoo.util.textOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/**
 * The seek bar, with the time above it and the menus below. It stays composed from the HUD to a
 * scrub and back, because the finger or focus doing the scrub is on it. With the HUD hidden, only
 * the bar shows.
 */
@Composable
internal fun AnimatedVisibilityScope.PlayerBottomBar(
    state: PlayerUiState,
    screen: PlayerScreenState,
    focus: PlayerFocus,
    isLandscape: Boolean,
    onToggleOrientation: () -> Unit,
) {
    val isTv = screen.isTv
    // On its way out, the bar stays as it was, to fade as a whole.
    var hudVisible by remember { mutableStateOf(screen.hud.visible) }
    if (transition.targetState != EnterExitState.PostExit) hudVisible = screen.hud.visible
    val isScrubbing = screen.scrub.isActive
    val horizontalPadding = when {
        isTv -> 40.dp
        isLandscape -> 24.dp
        else -> 14.dp
    }
    // Kept here, as the time itself goes away during a scrub.
    var showRemaining by remember { mutableStateOf(false) }
    val controlsAlpha = animateFloatAsState(
        targetValue = if (hudVisible && !isScrubbing) 1f else 0f,
        animationSpec = tween(140),
        label = "bottomControlsAlpha",
    )
    val fadingControls = Modifier
        .fillMaxWidth()
        .graphicsLayer { alpha = controlsAlpha.value }

    Box(modifier = Modifier.fillMaxWidth()) {
        if (hudVisible || isScrubbing) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLandscape) 152.dp else 172.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = if (isScrubbing) 0.55f else 0.84f)),
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .displayCutoutPadding()
                .then(if (isTv) Modifier else Modifier.clearOfSystemGestures(horizontalPadding))
                .then(if (!isLandscape && !isTv) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = horizontalPadding, vertical = if (isLandscape) 12.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 6.dp),
        ) {
            if (isScrubbing) {
                ScrubPreview(
                    screen = screen,
                    chapters = state.chapters,
                    durationMs = state.durationMs,
                    frameWidth = if (isTv) 256.dp else if (isLandscape) 176.dp else 144.dp,
                )
            } else if (hudVisible) {
                Row(
                    modifier = fadingControls,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimePill(
                        progressFlow = screen.player.progress,
                        durationMs = state.durationMs,
                        showRemaining = showRemaining,
                        onClick = { showRemaining = !showRemaining },
                    )
                    if (!isTv) {
                        PhoneViewButtons(
                            aspectMode = state.aspectMode,
                            isLandscape = isLandscape,
                            onCycleAspect = screen.player::cycleAspectMode,
                            onToggleOrientation = onToggleOrientation,
                        )
                    }
                }
            }
            SeekBar(state, screen, focus, minimal = !hudVisible && !isScrubbing)
            // Kept, though invisible, while the bar is dragged, so the bar doesn't jump down.
            if (hudVisible || screen.scrub.source == ScrubSource.BAR) {
                LazyRow(
                    modifier = fadingControls,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 6.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions(state, screen, focus, isLandscape, enabled = screen.hud.visible && !isScrubbing)
                }
            }
        }
    }
}

/** Keeps sideways drags on the seek bar from being taken as the system's back gesture. */
@Composable
private fun Modifier.clearOfSystemGestures(alreadyClear: Dp): Modifier = windowInsetsPadding(
    WindowInsets.systemGestures
        .only(WindowInsetsSides.Horizontal)
        .exclude(WindowInsets(alreadyClear, 0.dp, alreadyClear, 0.dp)),
)

/** The position, and the duration or the time left. */
@Composable
private fun TimePill(
    progressFlow: StateFlow<PlaybackProgress>,
    durationMs: Long,
    showRemaining: Boolean,
    onClick: () -> Unit,
) {
    // Only what the time shows, not every step of the progress.
    val progress = progressFlow.collectAsStateWithLifecycle()
    val positionSeconds by remember { derivedStateOf { progress.value.positionMs / 1000L } }
    val numbers = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        modifier = Modifier
            .clip(CircleShape)
            // Not focusable on TV, so that up from the seek bar goes straight to play/pause.
            .then(if (LocalIsTv.current) Modifier else Modifier.clickable(onClick = onClick)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = formatDurationSeconds(positionSeconds),
                style = numbers,
                color = VyooColors.TextOnMedia,
            )
            Text(
                text = "/",
                style = MaterialTheme.typography.labelSmall,
                color = VyooColors.TextOnMedia.copy(alpha = 0.55f),
            )
            Text(
                text = if (showRemaining) {
                    "−${formatDurationSeconds((durationMs / 1000L - positionSeconds).coerceAtLeast(0L))}"
                } else {
                    formatDurationSeconds(durationMs / 1000L)
                },
                style = numbers,
                color = VyooColors.TextOnMedia.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun PhoneViewButtons(
    aspectMode: VideoAspectMode,
    isLandscape: Boolean,
    onCycleAspect: () -> Unit,
    onToggleOrientation: () -> Unit,
) {
    val aspectChanged = aspectMode != VideoAspectMode.FIT
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlayerIconButton(
            icon = R.drawable.ic_aspect_ratio,
            contentDescription = stringResource(R.string.aspect_ratio_description, stringResource(aspectMode.label)),
            size = 34.dp,
            iconSize = 18.dp,
            containerColor = if (aspectChanged) {
                VyooColors.AccentContainer.copy(alpha = 0.85f)
            } else {
                Color.Black.copy(alpha = 0.45f)
            },
            contentColor = if (aspectChanged) VyooColors.AccentHover else VyooColors.TextOnMedia,
            onClick = onCycleAspect,
        )
        PlayerIconButton(
            icon = if (isLandscape) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
            contentDescription = stringResource(if (isLandscape) R.string.exit_landscape else R.string.rotate_to_landscape),
            size = 34.dp,
            iconSize = 19.dp,
            containerColor = Color.Black.copy(alpha = 0.45f),
            onClick = onToggleOrientation,
        )
    }
}

@Composable
private fun SeekBar(state: PlayerUiState, screen: PlayerScreenState, focus: PlayerFocus, minimal: Boolean) {
    val progress = screen.player.progress.collectAsStateWithLifecycle()
    val positionMs = { if (screen.scrub.isActive) screen.scrub.targetMs else progress.value.positionMs }
    val bufferedMs = { progress.value.bufferedMs }
    val chapterStartsMs = remember(state.chapters) { state.chapters.map { it.startMs } }
    val isSeeking = screen.seekIndicator.shimmering
    if (screen.isTv) {
        TvSeekBar(
            scrubber = screen.seekBarScrubber,
            positionMs = positionMs,
            bufferedMs = bufferedMs,
            durationMs = state.durationMs,
            chapterStartsMs = chapterStartsMs,
            isSeeking = isSeeking,
            onSeek = screen::seekTo,
            modifier = Modifier
                .focusRequester(focus.seekBar)
                .focusProperties {
                    canFocus = screen.hud.visible
                    up = focus.playPause
                },
        )
    } else {
        PhoneSeekBar(
            screen = screen,
            positionMs = positionMs,
            bufferedMs = bufferedMs,
            durationMs = state.durationMs,
            chapterStartsMs = chapterStartsMs,
            isSeeking = isSeeking,
            minimal = minimal,
        )
    }
}

/** The buttons that open the menus and, on TV, the one for the aspect ratio. */
private fun LazyListScope.actions(
    state: PlayerUiState,
    screen: PlayerScreenState,
    focus: PlayerFocus,
    isLandscape: Boolean,
    enabled: Boolean,
) {
    fun menuPill(panel: PlayerPanel, @DrawableRes icon: Int, label: UiText, active: Boolean = false) =
        item(key = panel.name) {
            ActionPill(
                icon = icon,
                label = label.asString(),
                active = active,
                enabled = enabled,
                onClick = { screen.panel = panel },
                modifier = Modifier.focusRequester(focus.panelButton(panel)),
            )
        }

    fun nextPill() = item(key = "next") {
        ActionPill(
            icon = R.drawable.ic_skip_next,
            label = stringResource(R.string.next),
            active = false,
            enabled = enabled,
            onClick = screen.player::playNextEpisode,
        )
    }

    // TV has the next episode among its center controls.
    val hasNextPill = !screen.isTv && state.hasNext
    if (state.hasEpisodes) menuPill(PlayerPanel.EPISODES, R.drawable.ic_video_library, textOf(R.string.episodes))
    // Upright, the last ones are out of sight until the row is scrolled.
    if (hasNextPill && !isLandscape) nextPill()
    val speedChanged = !isSameSpeed(state.playbackSpeed, 1f)
    menuPill(
        panel = PlayerPanel.SPEED,
        icon = R.drawable.ic_speed,
        label = if (speedChanged) formatSpeedShort(state.playbackSpeed).asText() else textOf(R.string.speed),
        active = speedChanged,
    )
    menuPill(PlayerPanel.AUDIO, R.drawable.ic_music_note, textOf(R.string.audio))
    menuPill(
        panel = PlayerPanel.SUBTITLES,
        icon = R.drawable.ic_subtitles,
        label = textOf(if (state.subtitlesDisabled) R.string.subs_off else R.string.subtitles),
        active = !state.subtitlesDisabled,
    )
    if (state.chapters.isNotEmpty()) menuPill(PlayerPanel.CHAPTERS, R.drawable.ic_toc, textOf(R.string.chapters))
    if (!state.isOffline) {
        menuPill(
            panel = PlayerPanel.QUALITY,
            icon = R.drawable.ic_high_quality,
            label = textOf(
                when (state.currentQuality) {
                    StreamQualityPreference.ORIGINAL -> R.string.original
                    StreamQualityPreference.HLS_AUTO -> R.string.auto
                    else -> state.currentQuality.label
                },
            ),
            active = !state.currentQuality.isDirectPlay,
        )
    }
    if (hasNextPill && isLandscape) nextPill()
    if (screen.isTv) {
        item(key = "aspect") {
            ActionPill(
                icon = R.drawable.ic_aspect_ratio,
                label = stringResource(state.aspectMode.label).substringBefore(" "),
                active = state.aspectMode != VideoAspectMode.FIT,
                enabled = enabled,
                onClick = screen.player::cycleAspectMode,
                // As wide for every mode, so the row doesn't move while cycling through them.
                modifier = Modifier.width(106.dp),
            )
        }
    }
}

@Composable
private fun ActionPill(
    @DrawableRes icon: Int,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = rememberHapticAction()
    val handleClick = {
        if (enabled) {
            haptic(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }
    val containerColor =
        if (active) VyooColors.AccentContainer.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.42f)
    val contentColor = if (active) VyooColors.AccentHover else VyooColors.TextOnMedia

    if (LocalIsTv.current) {
        // Stays focusable while disabled, or the focus would jump away during a scrub.
        TvAccentButton(handleClick, CircleShape, containerColor, contentColor, modifier) {
            ActionLabel(
                icon = icon,
                label = label,
                spacing = 8.dp,
                iconSize = 18.dp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    } else {
        Surface(
            onClick = handleClick,
            enabled = enabled,
            modifier = modifier,
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            ActionLabel(
                icon = icon,
                label = label,
                spacing = 6.dp,
                iconSize = 17.dp,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun ActionLabel(@DrawableRes icon: Int, label: String, spacing: Dp, iconSize: Dp, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(iconSize))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
