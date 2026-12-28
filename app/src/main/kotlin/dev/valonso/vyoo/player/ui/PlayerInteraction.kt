package dev.valonso.vyoo.player.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether the controls over the video are up. They hide after a while without interaction. */
@Stable
internal class HudState {
    var visible by mutableStateOf(true)
        private set

    /** Changes with every interaction, which starts the wait before hiding over. */
    var interactions by mutableIntStateOf(0)
        private set

    fun show() {
        visible = true
        interactions++
    }

    fun hide() {
        visible = false
    }

    fun toggle() = if (visible) hide() else show()

    /** Counts an interaction, without bringing back a hidden HUD. */
    fun keepVisible() {
        if (visible) interactions++
    }
}

internal enum class ScrubSource {
    /** A drag across the video, or the remote while the HUD is hidden. */
    VIDEO,

    /** The seek bar, which stays where it is while it is being used. */
    BAR,
}

/**
 * A seek being aimed, before it happens. [source] is kept apart from [targetMs] so that only what
 * draws the target recomposes as it moves.
 */
@Stable
internal class ScrubState {
    var source by mutableStateOf<ScrubSource?>(null)
        private set
    var startMs by mutableLongStateOf(0L)
        private set
    var targetMs by mutableLongStateOf(0L)
        private set

    val isActive: Boolean get() = source != null

    fun start(positionMs: Long, from: ScrubSource) {
        startMs = positionMs
        targetMs = positionMs
        source = from
    }

    fun moveTo(positionMs: Long) {
        if (isActive) targetMs = positionMs
    }

    fun end() {
        source = null
    }
}

/** Seeks added up by tapping one side of the video over and over. */
internal data class SeekBurst(val isForward: Boolean, val seconds: Int)

@Stable
internal class DoubleTapSeek(private val scope: CoroutineScope) {
    var burst by mutableStateOf<SeekBurst?>(null)
        private set
    val isActive: Boolean by derivedStateOf { burst != null }

    private var expiry: Job? = null

    /** Adds to the current burst, or starts another if that one went the other way. */
    fun add(isForward: Boolean, seconds: Int) {
        val before = burst?.takeIf { it.isForward == isForward }?.seconds ?: 0
        burst = SeekBurst(isForward, before + seconds)
        expiry?.cancel()
        expiry = scope.launch {
            delay(BURST_TIMEOUT_MS)
            burst = null
        }
    }

    fun end() {
        expiry?.cancel()
        burst = null
    }

    /** During a burst, one more tap on the same side is enough to go on with it. */
    fun continuesWith(zone: TapZone): Boolean = when (zone) {
        TapZone.LEFT -> burst?.isForward == false
        TapZone.RIGHT -> burst?.isForward == true
        TapZone.CENTER -> false
    }

    private companion object {
        const val BURST_TIMEOUT_MS = 780L
    }
}

/** The part of the video a tap landed on. */
internal enum class TapZone {
    LEFT,
    CENTER,
    RIGHT,
    ;

    companion object {
        fun at(x: Float, width: Int): TapZone {
            val fraction = x / width.coerceAtLeast(1)
            return when {
                fraction < 0.35f -> LEFT
                fraction > 0.65f -> RIGHT
                else -> CENTER
            }
        }
    }
}

/** The thin progress bar that shows for a moment after a seek, even with the HUD hidden. */
@Stable
internal class SeekIndicator {
    var visible by mutableStateOf(false)
        private set
    var shimmering by mutableStateOf(false)
        private set

    /** Changes with every seek. */
    var seeks by mutableIntStateOf(0)
        private set

    fun onSeek() {
        seeks++
    }

    /** Shows the bar and, once [awaitLoaded] returns, hides it again. */
    suspend fun show(awaitLoaded: suspend () -> Unit) {
        visible = true
        shimmering = true
        delay(SHIMMER_MS)
        awaitLoaded()
        shimmering = false
        delay(LINGER_MS)
        visible = false
    }

    private companion object {
        const val SHIMMER_MS = 550L
        const val LINGER_MS = 650L
    }
}

/** Another playback speed for as long as a finger is held on the video. */
internal class SpeedHold(private val currentSpeed: () -> Float, private val setSpeed: (Float) -> Unit) {
    private var speedBefore: Float? = null

    val isActive: Boolean get() = speedBefore != null

    fun start(speed: Float) {
        speedBefore = currentSpeed()
        setSpeed(speed)
    }

    /** Goes back to the speed from before the hold. Returns false if there was none. */
    fun end(): Boolean {
        val speed = speedBefore ?: return false
        speedBefore = null
        setSpeed(speed)
        return true
    }
}
