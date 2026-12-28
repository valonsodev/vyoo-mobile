package dev.valonso.vyoo.player.ui

import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.KeyEvent.KEYCODE_ENTER
import android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
import android.view.KeyEvent.KEYCODE_MEDIA_NEXT
import android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
import android.view.KeyEvent.KEYCODE_MEDIA_PLAY
import android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
import android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
import android.view.KeyEvent.KEYCODE_MEDIA_REWIND
import android.view.KeyEvent.KEYCODE_SPACE
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

/**
 * Handles the keys of a remote or keyboard ahead of whatever has the focus: the media keys, and on
 * TV the D-pad while there is no HUD for it to move through. Returns whether the key was used.
 */
internal fun PlayerScreenState.onKeyEvent(event: KeyEvent, overlays: PlayerOverlays, focus: PlayerFocus): Boolean {
    val keyCode = event.nativeKeyEvent.keyCode
    val repeatCount = event.nativeKeyEvent.repeatCount
    return when (event.type) {
        KeyEventType.KeyDown -> onKeyDown(keyCode, repeatCount, overlays, focus).also { used ->
            if (used) usedKey = keyCode else if (repeatCount == 0) usedKey = null
        }
        // Its release is used too. The focus may be on a button by now, such as play/pause in the HUD
        // that OK just brought up, and buttons on TV take any release of OK for a click.
        KeyEventType.KeyUp -> (usedKey == keyCode).also { used -> if (used) usedKey = null }
        else -> false
    }
}

private fun PlayerScreenState.onKeyDown(
    keyCode: Int,
    repeatCount: Int,
    overlays: PlayerOverlays,
    focus: PlayerFocus,
): Boolean {
    if (onMediaKey(keyCode, repeatCount, overlays.controlsAvailable)) return true
    if (!overlays.controlsAvailable) return false
    if (isTv && (!hud.visible || scrub.source == ScrubSource.VIDEO)) {
        if (hiddenHudScrubber.onKeyDown(keyCode, repeatCount)) return true
    }
    if (isTv && !hud.visible) {
        when (keyCode) {
            KEYCODE_DPAD_CENTER, KEYCODE_ENTER -> when {
                !overlays.skipButton -> hud.show()
                // The focused button handles its own click.
                focus.skipButtonFocused -> return false
                else -> player.triggerSkipPrompt()
            }
            KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN -> hud.show()
            else -> return false
        }
        return true
    }
    hud.keepVisible()
    return false
}

private fun PlayerScreenState.onMediaKey(keyCode: Int, repeatCount: Int, controlsAvailable: Boolean): Boolean {
    // Only seeking goes on while the button is held.
    val isHeld = repeatCount > 0
    when (keyCode) {
        KEYCODE_MEDIA_REWIND -> onSeekKey(isForward = false, repeatCount)
        KEYCODE_MEDIA_FAST_FORWARD -> onSeekKey(isForward = true, repeatCount)
        KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_MEDIA_PLAY, KEYCODE_MEDIA_PAUSE, KEYCODE_MEDIA_NEXT, KEYCODE_MEDIA_PREVIOUS ->
            if (!isHeld) onPlaybackKey(keyCode)
        // Elsewhere space may be meant for a menu or a text field.
        KEYCODE_SPACE -> if (!controlsAvailable) return false else if (!isHeld) togglePlayPause()
        else -> return false
    }
    return true
}

private fun PlayerScreenState.onPlaybackKey(keyCode: Int) {
    when (keyCode) {
        KEYCODE_MEDIA_PLAY_PAUSE -> togglePlayPause()
        KEYCODE_MEDIA_PLAY -> {
            player.play()
            hud.show()
        }
        KEYCODE_MEDIA_PAUSE -> {
            player.pause()
            hud.show()
        }
        KEYCODE_MEDIA_NEXT -> if (player.state.value.hasNext) player.playNextEpisode()
        KEYCODE_MEDIA_PREVIOUS -> if (player.state.value.hasPrevious) player.playPreviousEpisode()
    }
}

private fun PlayerScreenState.onSeekKey(isForward: Boolean, repeatCount: Int) =
    if (isTv) hiddenHudScrubber.step(isForward, repeatCount) else burstSeek(isForward)
