package dev.valonso.vyoo.player.ui

import android.content.res.Configuration
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** The video and everything over it. Layers are drawn in the order they are written here. */
@Composable
fun PlayerScreen(
    controller: VyooPlayerController,
    isTv: Boolean,
    isInPipMode: Boolean,
    controlsLocked: Boolean,
    onToggleLock: (Boolean) -> Unit,
    onToggleOrientation: () -> Unit,
    onEnterPip: () -> Unit,
    onVideoView: (View) -> Unit,
    onExit: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val isLandscape = isTv || LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screen = rememberPlayerScreenState(controller, isTv)
    val focus = remember { PlayerFocus() }
    val overlays = playerOverlays(state, screen, isInPipMode, controlsLocked)

    PlayerTimers(state, screen, overlays, controlsLocked)
    if (isTv) TvFocusEffect(focus, overlays, screen.panel)
    PlayerBackHandler(screen, overlays, onExit)

    // On TV, controls go at once when something covers them, so they can't hold on to the focus.
    val leavesAtOnce = isTv && !overlays.controlsAvailable

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { screen.onKeyEvent(it, overlays, focus) }
            // Every touch counts as using the HUD, whatever it lands on.
            .pointerInput(screen) {
                awaitPointerEventScope {
                    while (true) {
                        if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) screen.hud.keepVisible()
                    }
                }
            },
    ) {
        if (overlays.keySink) {
            // On its own: as a focusable parent of the controls it would compete with them for the focus.
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .focusRequester(focus.keySink)
                    .focusable(),
            )
        }
        VideoSurface(
            player = controller,
            aspectMode = state.aspectMode,
            subtitleStyle = state.settings.subtitleStyle,
            onVideoView = onVideoView,
            modifier = Modifier.fillMaxSize(),
        )
        if (!isTv && !isInPipMode) {
            PhoneGestureOverlay(
                screen = screen,
                enabled = state.settings.gesturesEnabled && !controlsLocked && overlays.controlsAvailable,
            )
        }
        if (overlays.spinner) {
            CircularProgressIndicator(
                color = VyooColors.TextOnMedia,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
            )
        }
        state.errorMessage?.let { PlaybackError(it.asString(), onRetry = controller::retry, retryFocus = focus.retry) }
        DoubleTapSeekOverlay(
            burst = screen.doubleTap.burst,
            visible = !isInPipMode && !screen.scrub.isActive && screen.panel == null,
            modifier = Modifier.fillMaxSize(),
        )
        AnimatedVisibility(
            visible = overlays.centerControls,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(if (leavesAtOnce) 0 else 160)),
            modifier = Modifier.fillMaxSize(),
        ) {
            PlayerHud(
                state = state,
                screen = screen,
                focus = focus,
                isLandscape = isLandscape,
                skipButtonVisible = overlays.skipButton,
                onExit = onExit,
                onLock = { onToggleLock(true) },
                onEnterPip = onEnterPip,
            )
        }
        AnimatedVisibility(
            visible = overlays.bottomBar,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(if (leavesAtOnce) 0 else 200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            PlayerBottomBar(state, screen, focus, isLandscape, onToggleOrientation)
        }
        PlayerNotice(
            message = { screen.gestureNotice ?: state.noticeMessage },
            visible = !isInPipMode && !screen.scrub.isActive,
            belowTitle = overlays.hud,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        SkipButton(
            prompt = state.activeSkipPrompt,
            visible = overlays.skipButton,
            onSkip = controller::triggerSkipPrompt,
            focus = focus,
            besideCenterControls = overlays.centerControls,
            aboveBottomBar = screen.hud.visible,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
        state.upNext?.takeIf { overlays.upNext }?.let { upNext ->
            UpNextCard(
                upNext = upNext,
                onPlayNow = controller::playNextEpisode,
                onCancel = controller::cancelUpNext,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .padding(if (isTv) 32.dp else 18.dp),
            )
        }
        if (controlsLocked && screen.hud.visible && !isInPipMode) {
            UnlockButton(onUnlock = { onToggleLock(false) }, modifier = Modifier.align(Alignment.TopStart))
        }
        PlayerMenu(
            state = state,
            screen = screen,
            visible = screen.panel != null && !isInPipMode && !overlays.error,
            isLandscape = isLandscape,
        )
    }
}

/**
 * Ends what doesn't last: the HUD, notices, and gestures that something else has interrupted.
 * Apart from [PlayerScreen], so that counting an interaction doesn't recompose all of it.
 */
@Composable
private fun PlayerTimers(
    state: PlayerUiState,
    screen: PlayerScreenState,
    overlays: PlayerOverlays,
    controlsLocked: Boolean,
) {
    val hud = screen.hud
    val hudMayHide = hud.visible && state.isPlaying && screen.panel == null && !controlsLocked &&
        !screen.scrub.isActive
    LaunchedEffect(hudMayHide, hud.interactions) {
        if (hudMayHide) {
            delay(4_500L)
            hud.hide()
        }
    }
    LaunchedEffect(overlays.error) {
        if (overlays.error) screen.closePanel()
    }
    LaunchedEffect(overlays.controlsAvailable) {
        if (!overlays.controlsAvailable) screen.hiddenHudScrubber.cancel()
    }
    LaunchedEffect(screen.gestureNotice) {
        if (screen.gestureNotice != null && !screen.speedHold.isActive) {
            delay(1_100L)
            screen.gestureNotice = null
        }
    }
    LaunchedEffect(screen.seekIndicator.seeks) {
        if (screen.seekIndicator.seeks > 0) {
            screen.seekIndicator.show { screen.player.state.first { !it.isBuffering } }
        }
    }
}

/** Back closes one thing at a time. A phone only closes the panels, and leaves right from the HUD. */
@Composable
private fun PlayerBackHandler(screen: PlayerScreenState, overlays: PlayerOverlays, onExit: () -> Unit) {
    val closesSomethingOnTv = screen.isTv && (overlays.hud || overlays.upNext || screen.scrub.isActive)
    BackHandler(enabled = !overlays.error && (screen.panel != null || closesSomethingOnTv)) {
        when {
            screen.panel == PlayerPanel.SUBTITLE_STYLE -> screen.panel = PlayerPanel.SUBTITLES
            screen.panel != null -> screen.closePanel()
            overlays.upNext -> screen.player.cancelUpNext()
            screen.scrub.source == ScrubSource.VIDEO -> screen.hiddenHudScrubber.cancel()
            screen.scrub.source == ScrubSource.BAR -> screen.seekBarScrubber.cancel()
            overlays.hud -> screen.hud.hide()
            else -> onExit()
        }
    }
}
