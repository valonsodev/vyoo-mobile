package dev.valonso.vyoo.player.ui

import android.app.Activity
import android.media.AudioManager
import android.view.Window
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.textOf
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Touch over the video: a tap toggles the HUD, a double tap seeks or pauses, a long press holds a
 * faster speed, and a drag scrubs (sideways) or sets the brightness (left half) or volume (right).
 * Only the single tap works when not [enabled].
 */
@Composable
internal fun PhoneGestureOverlay(screen: PlayerScreenState, enabled: Boolean) {
    val context = LocalContext.current
    val drag = remember(screen, context) {
        VideoDrag(
            screen = screen,
            audio = context.getSystemService(AudioManager::class.java),
            window = (context as? Activity)?.window,
        )
    }
    val toggleLabel = stringResource(R.string.show_or_hide_the_controls)
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Leaves the edges to the system's own gestures.
            .windowInsetsPadding(WindowInsets.systemGestures.union(WindowInsets(24.dp, 24.dp, 24.dp, 24.dp)))
            .semantics {
                onClick(label = toggleLabel) {
                    screen.hud.toggle()
                    true
                }
            }
            .pointerInput(screen, enabled) {
                detectTapGestures(
                    onTap = { screen.onTap(TapZone.at(it.x, size.width)) },
                    onDoubleTap = { if (enabled) screen.onDoubleTap(TapZone.at(it.x, size.width)) },
                    onLongPress = { if (enabled) screen.startSpeedHold() },
                    onPress = {
                        // Also when this leaves the screen under the finger, such as for picture-in-picture.
                        try {
                            tryAwaitRelease()
                        } finally {
                            screen.endSpeedHold()
                        }
                    },
                )
            }
            .pointerInput(drag, enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { drag.start(it) },
                    onDrag = { change, amount ->
                        change.consume()
                        drag.move(amount, size)
                    },
                    onDragEnd = { drag.end() },
                    onDragCancel = { drag.cancel() },
                )
            },
    )
}

/** One drag at a time over the video, which settles on a [Kind] once it has gone some way. */
private class VideoDrag(
    private val screen: PlayerScreenState,
    private val audio: AudioManager,
    private val window: Window?,
) {
    private enum class Kind { SEEK, BRIGHTNESS, VOLUME }

    private val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private var kind: Kind? = null
    private var startX = 0f
    private var total = Offset.Zero
    private var startPositionMs = 0L
    private var startBrightness = DEFAULT_BRIGHTNESS
    private var startVolume = 0
    private var lastVolume: Int? = null

    private val durationMs: Long get() = screen.player.state.value.durationMs

    fun start(at: Offset) {
        kind = null
        lastVolume = null
        startX = at.x
        total = Offset.Zero
        startPositionMs = screen.player.exoPlayer.currentPosition
        // Negative while the window follows the system's brightness.
        startBrightness = window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: DEFAULT_BRIGHTNESS
        startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    fun move(amount: Offset, size: IntSize) {
        total += amount
        if (kind == null) {
            kind = pickKind(size)
            if (kind == Kind.SEEK) screen.startScrub(startPositionMs, ScrubSource.VIDEO)
        }
        val down = total.y / size.height.coerceAtLeast(1)
        when (kind) {
            Kind.SEEK -> screen.scrub.moveTo(seekTarget(right = total.x / size.width.coerceAtLeast(1)))
            Kind.BRIGHTNESS -> setBrightness((startBrightness - down * 1.4f).coerceIn(0.02f, 1f))
            Kind.VOLUME -> setVolume((startVolume + (-down * maxVolume * 1.3f).roundToInt()).coerceIn(0, maxVolume))
            null -> Unit
        }
    }

    fun end() {
        if (kind == Kind.SEEK) screen.commitScrub(screen.scrub.targetMs)
        kind = null
    }

    fun cancel() {
        if (kind == Kind.SEEK) screen.scrub.end()
        kind = null
    }

    private fun pickKind(size: IntSize): Kind? = when {
        abs(total.x) <= MIN_DRAG_PX && abs(total.y) <= MIN_DRAG_PX -> null
        abs(total.x) > abs(total.y) -> Kind.SEEK.takeIf { durationMs > 0L }
        startX < size.width / 2f -> Kind.BRIGHTNESS
        else -> Kind.VOLUME
    }

    /** Dragging across the whole width covers 2.5 minutes, or all of a shorter video. */
    private fun seekTarget(right: Float): Long {
        val sweepMs = durationMs.coerceIn(30_000L, 150_000L)
        return (startPositionMs + (right * sweepMs).toLong()).coerceIn(0L, durationMs.coerceAtLeast(0L))
    }

    private fun setBrightness(brightness: Float) {
        window?.let { it.attributes = it.attributes.apply { screenBrightness = brightness } }
        screen.gestureNotice = textOf(R.string.brightness_notice, (brightness * 100).roundToInt())
    }

    private fun setVolume(volume: Int) {
        // The level changes far less often than the finger moves, and setting it is a call to the system.
        if (volume == lastVolume) return
        lastVolume = volume
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
        screen.gestureNotice = textOf(R.string.volume_notice, (volume * 100f / maxVolume).roundToInt())
    }

    private companion object {
        const val DEFAULT_BRIGHTNESS = 0.5f
        const val MIN_DRAG_PX = 20f
    }
}
