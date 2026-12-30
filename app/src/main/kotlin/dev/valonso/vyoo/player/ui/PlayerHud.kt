package dev.valonso.vyoo.player.ui

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PlaybackProgress
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/** The top bar and the center controls. [PlayerBottomBar] is separate, as it outlives them. */
@Composable
internal fun PlayerHud(
    state: PlayerUiState,
    screen: PlayerScreenState,
    focus: PlayerFocus,
    isLandscape: Boolean,
    skipButtonVisible: Boolean,
    onExit: () -> Unit,
    onLock: () -> Unit,
    onEnterPip: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 112.dp else 136.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent))),
        )
        TopBar(
            state = state,
            progressFlow = screen.player.progress,
            isLandscape = isLandscape,
            onExit = onExit,
            onLock = onLock,
            onEnterPip = onEnterPip,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        CenterControls(
            state = state,
            screen = screen,
            focus = focus,
            isLandscape = isLandscape,
            skipButtonVisible = skipButtonVisible,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun TopBar(
    state: PlayerUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    isLandscape: Boolean,
    onExit: () -> Unit,
    onLock: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (!isLandscape && !isTv) Modifier.statusBarsPadding() else Modifier)
            .displayCutoutPadding()
            .padding(horizontal = if (isTv) 40.dp else 24.dp, vertical = if (isLandscape) 14.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TopBarButton(R.drawable.ic_arrow_back, stringResource(R.string.exit_player), onExit)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = state.title.asString(),
                style = with(MaterialTheme.typography) { if (isLandscape) titleMedium else titleSmall },
                fontWeight = FontWeight.SemiBold,
                color = VyooColors.TextOnMedia,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val details = listOfNotNull(
                state.subtitle?.asString(),
                stringResource(R.string.offline).takeIf { state.isOffline },
            ).joinToString("   ")
            if (details.isNotBlank()) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = VyooColors.TextOnMedia.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!isTv) {
            TopBarButton(R.drawable.ic_lock, stringResource(R.string.lock_controls), onLock)
            TopBarButton(R.drawable.ic_picture_in_picture_alt, stringResource(R.string.enter_picture_in_picture), onEnterPip)
        } else if (state.durationMs > 0L) {
            EndsAtTime(progressFlow, state.durationMs, state.playbackSpeed)
        }
    }
}

@Composable
private fun TopBarButton(@DrawableRes icon: Int, contentDescription: String, onClick: () -> Unit) {
    PlayerIconButton(icon, contentDescription, onClick, size = 40.dp, containerColor = Color.Transparent)
}

@Composable
private fun CenterControls(
    state: PlayerUiState,
    screen: PlayerScreenState,
    focus: PlayerFocus,
    isLandscape: Boolean,
    skipButtonVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    val isTv = screen.isTv
    val sideSize = if (isLandscape) 46.dp else 42.dp
    val lastControl = if (isTv) {
        Modifier
            .focusRequester(focus.lastCenterControl)
            .focusProperties { right = if (skipButtonVisible) focus.skipButton else FocusRequester.Default }
    } else {
        Modifier
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            when {
                isTv -> 28.dp
                isLandscape -> 24.dp
                else -> 16.dp
            },
        ),
    ) {
        // Phones only seek from here: the next episode is among the menus below, and the others in their list.
        if (isTv && state.hasPrevious) {
            PlayerIconButton(
                icon = R.drawable.ic_skip_previous,
                contentDescription = stringResource(R.string.previous_episode),
                onClick = screen.player::playPreviousEpisode,
                size = sideSize,
            )
        }
        PlayerIconButton(
            icon = R.drawable.ic_replay,
            contentDescription = stringResource(R.string.rewind_s, state.settings.seekBackSeconds),
            onClick = { screen.seekStep(isForward = false) },
            size = sideSize,
        )
        // Shows the spinner inside while loading instead of making way for it, to keep the TV focus.
        PlayerIconButton(
            icon = if (state.showsPause) R.drawable.ic_pause else R.drawable.ic_play_arrow,
            contentDescription = stringResource(if (state.showsPause) R.string.pause else R.string.play),
            onClick = screen::togglePlayPause,
            size = if (isLandscape) 62.dp else 56.dp,
            iconSize = if (isLandscape) 32.dp else 28.dp,
            containerColor = Color.Black.copy(alpha = 0.50f),
            loading = state.isWaiting,
            modifier = Modifier
                .focusRequester(focus.playPause)
                .then(if (isTv) Modifier.focusProperties { down = focus.seekBar } else Modifier),
        )
        PlayerIconButton(
            icon = R.drawable.ic_forward_media,
            contentDescription = stringResource(R.string.forward_s, state.settings.seekForwardSeconds),
            onClick = { screen.seekStep(isForward = true) },
            size = sideSize,
            modifier = if (state.hasNext) Modifier else lastControl,
        )
        if (isTv && state.hasNext) {
            PlayerIconButton(
                icon = R.drawable.ic_skip_next,
                contentDescription = stringResource(R.string.next_episode),
                onClick = screen.player::playNextEpisode,
                size = sideSize,
                modifier = lastControl,
            )
        }
    }
}

@Composable
internal fun PlayerIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    containerColor: Color = Color.Black.copy(alpha = 0.44f),
    contentColor: Color = VyooColors.TextOnMedia,
    loading: Boolean = false,
) = AdaptiveIconCircleButton(
    icon = icon,
    contentDescription = contentDescription,
    onClick = onClick,
    modifier = modifier,
    size = size,
    iconSize = iconSize,
    containerColor = containerColor,
    contentColor = contentColor,
    loading = loading,
)

/** When the video will be over, at the current speed. */
@Composable
private fun EndsAtTime(progressFlow: StateFlow<PlaybackProgress>, durationMs: Long, playbackSpeed: Float) {
    val context = LocalContext.current
    val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
    fun endsAt(): String {
        val now = System.currentTimeMillis()
        return timeFormat.format(Date(computeEndsAtMillis(now, progressFlow.value.positionMs, durationMs, playbackSpeed)))
    }
    // Worked out every second, but it only changes with the minute.
    val endsAt by produceState(endsAt(), durationMs, playbackSpeed) {
        while (true) {
            value = endsAt()
            delay(1_000L)
        }
    }
    Text(
        text = stringResource(R.string.ends_at, endsAt),
        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        color = VyooColors.TextOnMedia.copy(alpha = 0.78f),
        maxLines = 1,
    )
}
