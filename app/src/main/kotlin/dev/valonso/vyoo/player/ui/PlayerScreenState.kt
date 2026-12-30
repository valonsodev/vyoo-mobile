package dev.valonso.vyoo.player.ui

import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.textOf
import kotlinx.coroutines.CoroutineScope

/** The menus of the player. */
internal enum class PlayerPanel(@param:StringRes val title: Int) {
    AUDIO(R.string.audio),
    SUBTITLES(R.string.subtitles),
    SUBTITLE_STYLE(R.string.subtitle_style),
    QUALITY(R.string.quality),
    CHAPTERS(R.string.chapters),
    SPEED(R.string.playback_speed),
    EPISODES(R.string.episodes),
}

/** What the player screen is doing besides playing: its HUD, menus, and gestures under way. */
@Stable
internal class PlayerScreenState(
    val player: VyooPlayerController,
    val isTv: Boolean,
    scope: CoroutineScope,
    private val haptic: (Int) -> Unit,
) {
    val hud = HudState()
    val scrub = ScrubState()
    val doubleTap = DoubleTapSeek(scope)
    val seekIndicator = SeekIndicator()
    val speedHold = SpeedHold({ player.state.value.playbackSpeed }, player::setPlaybackSpeed)

    var panel by mutableStateOf<PlayerPanel?>(null)

    /** The last key pressed that [onKeyEvent] used, until it is released. */
    var usedKey: Int? = null

    /** Feedback for a gesture over the video: brightness, volume, or the speed being held. */
    var gestureNotice by mutableStateOf<UiText?>(null)

    /** Scrubs with left and right while the HUD is hidden. */
    val hiddenHudScrubber = RemoteScrubber(
        scrub = scrub,
        source = ScrubSource.VIDEO,
        scope = scope,
        idleCommitMs = 900L,
        positionMs = { player.exoPlayer.currentPosition },
        durationMs = { player.state.value.durationMs },
        settings = { player.state.value.settings },
        onCommit = ::seekTo,
    )

    /** Scrubs with left and right on the focused seek bar. */
    val seekBarScrubber = RemoteScrubber(
        scrub = scrub,
        source = ScrubSource.BAR,
        scope = scope,
        idleCommitMs = 1_100L,
        positionMs = { player.progress.value.positionMs },
        durationMs = { player.state.value.durationMs },
        settings = { player.state.value.settings },
        onCommit = ::seekTo,
    )

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        seekIndicator.onSeek()
    }

    fun togglePlayPause() {
        player.togglePlayPause()
        hud.show()
    }

    /** Seeks by the step set for that direction. */
    fun seekStep(isForward: Boolean) {
        seekBySetting(isForward)
        hud.show()
    }

    private fun seekBySetting(isForward: Boolean): Int {
        val settings = player.state.value.settings
        val seconds = if (isForward) settings.seekForwardSeconds else settings.seekBackSeconds
        player.seekBy((if (isForward) seconds else -seconds) * 1000L)
        seekIndicator.onSeek()
        return seconds
    }

    fun closePanel() {
        panel = null
    }

    // --- touch gestures ---

    fun onTap(zone: TapZone) {
        when {
            doubleTap.continuesWith(zone) -> onDoubleTap(zone)
            else -> {
                doubleTap.end()
                hud.toggle()
            }
        }
    }

    fun onDoubleTap(zone: TapZone) = when (zone) {
        TapZone.LEFT -> burstSeek(isForward = false)
        TapZone.RIGHT -> burstSeek(isForward = true)
        TapZone.CENTER -> {
            haptic(HapticFeedbackConstants.CONTEXT_CLICK)
            player.togglePlayPause()
        }
    }

    fun burstSeek(isForward: Boolean) {
        haptic(HapticFeedbackConstants.CLOCK_TICK)
        hud.hide()
        doubleTap.add(isForward, seconds = seekBySetting(isForward))
    }

    fun startScrub(positionMs: Long, source: ScrubSource) {
        haptic(HapticFeedbackConstants.CLOCK_TICK)
        doubleTap.end()
        scrub.start(positionMs, source)
    }

    fun commitScrub(targetMs: Long) {
        haptic(HapticFeedbackConstants.CLOCK_TICK)
        scrub.end()
        seekTo(targetMs)
    }

    fun startSpeedHold() {
        haptic(HapticFeedbackConstants.LONG_PRESS)
        val speed = player.state.value.settings.holdSpeed
        speedHold.start(speed)
        gestureNotice = textOf(R.string.speed_notice, formatSpeedShort(speed))
    }

    fun endSpeedHold() {
        if (speedHold.end()) gestureNotice = null
    }
}

@Composable
internal fun rememberPlayerScreenState(player: VyooPlayerController, isTv: Boolean): PlayerScreenState {
    val scope = rememberCoroutineScope()
    val haptic = rememberHapticAction()
    return remember(player, isTv) { PlayerScreenState(player, isTv, scope, haptic) }
}

/** Which parts of the player show over the video. */
internal data class PlayerOverlays(
    val error: Boolean,
    val upNext: Boolean,
    /** Nothing covers the video, so the keys and controls that act on playback work. */
    val controlsAvailable: Boolean,
    /** The TV seek bar is being scrubbed, which keeps the HUD but not its center controls. */
    val barScrubbing: Boolean,
    val hud: Boolean,
    val centerControls: Boolean,
    val bottomBar: Boolean,
    val skipButton: Boolean,
    /** Loading, with no center controls to show it in. */
    val spinner: Boolean,
    /** On TV, nothing on screen can hold the focus that key events need. */
    val keySink: Boolean,
)

internal fun playerOverlays(
    state: PlayerUiState,
    screen: PlayerScreenState,
    isInPipMode: Boolean,
    controlsLocked: Boolean,
): PlayerOverlays {
    val error = state.errorMessage != null
    val uncovered = screen.panel == null && !error && !isInPipMode
    val upNext = uncovered && state.upNext != null
    val controlsAvailable = uncovered && !upNext

    val isScrubbing = screen.scrub.isActive
    val barScrubbing = screen.isTv && screen.scrub.source == ScrubSource.BAR
    val unlocked = controlsAvailable && !controlsLocked
    val hud = unlocked && screen.hud.visible && (!isScrubbing || barScrubbing) && !screen.doubleTap.isActive
    return PlayerOverlays(
        error = error,
        upNext = upNext,
        controlsAvailable = controlsAvailable,
        barScrubbing = barScrubbing,
        hud = hud,
        centerControls = hud && !barScrubbing,
        bottomBar = unlocked &&
            (screen.hud.visible || isScrubbing || screen.doubleTap.isActive || screen.seekIndicator.visible),
        skipButton = unlocked && state.activeSkipPrompt != null && (!isScrubbing || barScrubbing),
        spinner = state.isWaiting && !isScrubbing && !(uncovered && !controlsLocked && screen.hud.visible),
        keySink = screen.isTv && controlsAvailable && !hud,
    )
}

/** Playback is held up by loading, and not by the user. */
internal val PlayerUiState.isWaiting: Boolean get() = isLoading || (isBuffering && playWhenReady)
