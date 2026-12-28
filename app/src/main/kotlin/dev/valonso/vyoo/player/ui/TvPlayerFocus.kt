package dev.valonso.vyoo.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay

/** The places in the player that the TV focus is sent to. */
internal class PlayerFocus {
    /** Holds the focus while the HUD is hidden, so the D-pad still reaches the player. */
    val keySink = FocusRequester()
    val retry = FocusRequester()
    val playPause = FocusRequester()

    /** The rightmost of the center controls, next to the skip button. */
    val lastCenterControl = FocusRequester()
    val seekBar = FocusRequester()
    val skipButton = FocusRequester()

    var skipButtonFocused = false

    private val panelButtons = PlayerPanel.entries.associateWith { FocusRequester() }

    /** The button that opens [panel]. The subtitle style is reached through the subtitles. */
    fun panelButton(panel: PlayerPanel): FocusRequester =
        panelButtons.getValue(if (panel == PlayerPanel.SUBTITLE_STYLE) PlayerPanel.SUBTITLES else panel)
}

/**
 * Moves the TV focus as parts of the player come and go:
 * - the HUD opens on play/pause, or on the skip button if there is one;
 * - a panel that closes gives the focus back to the button that opened it;
 * - the skip button takes the focus when it appears, except while scrubbing, and gives it back if it still has it;
 * - with the HUD hidden, the focus stays on the skip button or the key sink.
 */
@Composable
internal fun TvFocusEffect(focus: PlayerFocus, overlays: PlayerOverlays, panel: PlayerPanel?) {
    var previous by remember { mutableStateOf(FocusSnapshot()) }
    LaunchedEffect(
        overlays.hud,
        panel,
        overlays.skipButton,
        overlays.error,
        overlays.upNext,
        overlays.keySink,
    ) {
        val before = previous
        previous = FocusSnapshot(overlays.hud, panel, overlays.skipButton)

        // The panel and the up next card focus their own content.
        if (panel != null || overlays.upNext) return@LaunchedEffect
        if (overlays.error) {
            withFrameNanos { }
            focus.retry.tryRequestFocus()
            return@LaunchedEffect
        }
        when {
            before.panel != null -> {
                // Lets the panel start to leave first, or it may take the focus back.
                delay(60L)
                val restored = overlays.hud && focus.panelButton(before.panel).tryRequestFocus()
                if (!restored) focus.focusHudOrSink(overlays)
            }
            overlays.skipButton && !before.skipButton && !overlays.barScrubbing -> {
                withFrameNanos { }
                if (runCatching { focus.skipButton.requestFocus() }.isFailure) {
                    delay(50L)
                    focus.skipButton.tryRequestFocus()
                }
            }
            before.skipButton && !overlays.skipButton && focus.skipButtonFocused -> focus.focusHudOrSink(overlays)
            overlays.hud && !before.hud -> focus.focusHud(overlays)
            before.hud && !overlays.hud || overlays.keySink -> {
                withFrameNanos { }
                (if (overlays.skipButton) focus.skipButton else focus.keySink).tryRequestFocus()
            }
        }
    }
}

private data class FocusSnapshot(
    val hud: Boolean = false,
    val panel: PlayerPanel? = null,
    val skipButton: Boolean = false,
)

private suspend fun PlayerFocus.focusHudOrSink(overlays: PlayerOverlays) {
    if (overlays.hud) focusHud(overlays) else keySink.tryRequestFocus()
}

private suspend fun PlayerFocus.focusHud(overlays: PlayerOverlays) {
    withFrameNanos { }
    val primary = if (overlays.skipButton) skipButton else playPause
    if (primary.tryRequestFocus()) return
    // The controls may still be on their way in.
    delay(50L)
    if (!primary.tryRequestFocus()) seekBar.tryRequestFocus()
}

/** Asks for the focus. False if refused, or if what it is for isn't on screen. */
private fun FocusRequester.tryRequestFocus(): Boolean = runCatching { requestFocus() }.getOrDefault(false)
