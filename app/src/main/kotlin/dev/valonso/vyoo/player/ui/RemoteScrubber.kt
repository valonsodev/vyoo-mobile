package dev.valonso.vyoo.player.ui

import android.os.SystemClock
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.KeyEvent.KEYCODE_ENTER
import androidx.compose.runtime.Stable
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.SeekAcceleration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Scrubbing with a remote. Left and right move a pending target instead of seeking at once, faster
 * the longer the button is held. OK, or [idleCommitMs] without a step, seeks there.
 */
@Stable
internal class RemoteScrubber(
    private val scrub: ScrubState,
    private val source: ScrubSource,
    private val scope: CoroutineScope,
    private val idleCommitMs: Long,
    private val positionMs: () -> Long,
    private val durationMs: () -> Long,
    private val settings: () -> AppSettings,
    private val onCommit: (targetMs: Long) -> Unit,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) {
    private var lastForward: Boolean? = null
    private var lastStepAt = 0L
    private var streakStartedAt = 0L
    private var idleCommit: Job? = null

    private val isPending: Boolean get() = scrub.source == source

    /** Moves the target. [repeatCount] is the key event's: above 0 while the button is held. */
    fun step(forward: Boolean, repeatCount: Int) {
        val duration = durationMs()
        if (duration <= 0L) return
        val now = clock()
        val sameDirection = lastForward == forward
        // Android TV repeats a held key about 20 times a second, too fast to follow.
        if (repeatCount > 0 && sameDirection && now - lastStepAt < REPEAT_INTERVAL_MS) return
        val continuing = sameDirection && (repeatCount > 0 || now - lastStepAt < STREAK_TIMEOUT_MS)
        if (!continuing) streakStartedAt = now
        lastForward = forward
        lastStepAt = now

        if (!isPending) scrub.start(positionMs().coerceAtLeast(0L), source)
        val settings = settings()
        val stepMs = tvSeekStepMs(
            elapsedMs = (now - streakStartedAt).coerceAtLeast(0L),
            durationMs = duration,
            acceleration = settings.seekAcceleration,
            fixedStepMs = (if (forward) settings.seekForwardSeconds else settings.seekBackSeconds) * 1000L,
        )
        scrub.moveTo((scrub.targetMs + if (forward) stepMs else -stepMs).coerceIn(0L, duration))

        idleCommit?.cancel()
        idleCommit = scope.launch {
            delay(idleCommitMs)
            commit()
        }
    }

    fun commit() {
        val target = scrub.targetMs
        if (stop()) onCommit(target)
    }

    fun cancel() {
        stop()
    }

    /** Returns whether there was a pending target. */
    private fun stop(): Boolean {
        idleCommit?.cancel()
        lastForward = null
        val wasPending = isPending
        if (wasPending) scrub.end()
        return wasPending
    }

    /** Handles left and right, and while a target is pending also OK, up and down. */
    fun onKeyDown(keyCode: Int, repeatCount: Int): Boolean {
        when (keyCode) {
            KEYCODE_DPAD_LEFT -> step(forward = false, repeatCount)
            KEYCODE_DPAD_RIGHT -> step(forward = true, repeatCount)
            KEYCODE_DPAD_CENTER, KEYCODE_ENTER -> if (isPending) commit() else return false
            KEYCODE_DPAD_UP, KEYCODE_DPAD_DOWN -> return isPending
            else -> return false
        }
        return true
    }

    private companion object {
        const val REPEAT_INTERVAL_MS = 130L

        /** Presses closer together than this speed up like a held button. */
        const val STREAK_TIMEOUT_MS = 600L
    }
}

/**
 * How far one step of the remote seeks, [elapsedMs] into a run of steps. It grows with time and not
 * with the number of steps, so holding the button doesn't cross an episode in under a second.
 */
internal fun tvSeekStepMs(
    elapsedMs: Long,
    durationMs: Long,
    acceleration: SeekAcceleration = SeekAcceleration.GENTLE,
    fixedStepMs: Long = 10_000L,
): Long = when (acceleration) {
    SeekAcceleration.OFF -> fixedStepMs.coerceAtLeast(1_000L)
    SeekAcceleration.GENTLE -> when {
        elapsedMs < 1_800L -> 5_000L
        elapsedMs < 4_000L -> 10_000L
        elapsedMs < 7_000L -> 20_000L
        else -> (durationMs / 120L).coerceIn(30_000L, 45_000L)
    }
    SeekAcceleration.NORMAL -> when {
        elapsedMs < 1_100L -> 5_000L
        elapsedMs < 2_600L -> 10_000L
        elapsedMs < 4_500L -> 20_000L
        else -> (durationMs / 80L).coerceIn(30_000L, 60_000L)
    }
    SeekAcceleration.FAST -> when {
        elapsedMs < 600L -> 5_000L
        elapsedMs < 1_500L -> 10_000L
        elapsedMs < 2_800L -> 20_000L
        else -> (durationMs / 50L).coerceIn(45_000L, 90_000L)
    }
}
