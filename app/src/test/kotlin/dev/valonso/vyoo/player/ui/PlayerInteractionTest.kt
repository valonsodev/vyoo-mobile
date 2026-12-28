package dev.valonso.vyoo.player.ui

import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.SeekAcceleration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerInteractionTest {
    private val scrub = ScrubState()
    private val seeks = mutableListOf<Long>()
    private var durationMs = 24 * 60_000L

    private fun TestScope.scrubber(
        source: ScrubSource = ScrubSource.VIDEO,
        settings: AppSettings = AppSettings(seekAcceleration = SeekAcceleration.GENTLE),
    ) = RemoteScrubber(
        scrub = scrub,
        source = source,
        scope = backgroundScope,
        idleCommitMs = 900L,
        positionMs = { 60_000L },
        durationMs = { durationMs },
        settings = { settings },
        onCommit = { seeks += it },
        clock = { currentTime },
    )

    @Test
    fun remoteStepMovesATargetAndSeeksOnlyAfterAPause() = runTest {
        val scrubber = scrubber()
        scrubber.step(forward = true, repeatCount = 0)
        assertEquals(ScrubSource.VIDEO, scrub.source)
        assertEquals(60_000L, scrub.startMs)
        assertEquals(65_000L, scrub.targetMs)

        // Another step puts the seek off.
        advanceTimeBy(800L)
        scrubber.step(forward = true, repeatCount = 0)
        advanceTimeBy(899L)
        assertTrue(seeks.isEmpty())

        advanceTimeBy(2L)
        assertEquals(listOf(70_000L), seeks)
        assertFalse(scrub.isActive)
    }

    @Test
    fun heldRemoteButtonIsThrottledAndSpeedsUp() = runTest {
        val scrubber = scrubber()
        scrubber.step(forward = true, repeatCount = 0)
        advanceTimeBy(50L)
        scrubber.step(forward = true, repeatCount = 1)
        assertEquals(65_000L, scrub.targetMs)

        advanceTimeBy(100L)
        scrubber.step(forward = true, repeatCount = 2)
        assertEquals(70_000L, scrub.targetMs)

        repeat(13) {
            advanceTimeBy(150L)
            scrubber.step(forward = true, repeatCount = 3 + it)
        }
        val before = scrub.targetMs
        advanceTimeBy(150L)
        scrubber.step(forward = true, repeatCount = 16)
        assertEquals(10_000L, scrub.targetMs - before)

        // Turning around starts slow again, and isn't throttled.
        scrubber.step(forward = false, repeatCount = 0)
        assertEquals(5_000L, scrub.targetMs - before)
    }

    @Test
    fun remoteStepUsesTheFixedStepsAndStaysInsideTheVideo() = runTest {
        durationMs = 70_000L
        val scrubber = scrubber(
            settings = AppSettings(
                seekAcceleration = SeekAcceleration.OFF,
                seekForwardSeconds = 15,
                seekBackSeconds = 40,
            ),
        )
        scrubber.step(forward = true, repeatCount = 0)
        assertEquals(70_000L, scrub.targetMs)
        scrubber.step(forward = false, repeatCount = 0)
        assertEquals(30_000L, scrub.targetMs)
        scrubber.step(forward = false, repeatCount = 0)
        assertEquals(0L, scrub.targetMs)
    }

    @Test
    fun remoteStepDoesNothingWithoutADuration() = runTest {
        durationMs = 0L
        scrubber().step(forward = true, repeatCount = 0)
        assertFalse(scrub.isActive)
    }

    @Test
    fun okCommitsAPendingScrubAtOnceAndOnlyOnce() = runTest {
        val scrubber = scrubber()
        assertFalse(scrubber.onKeyDown(KEYCODE_DPAD_CENTER, repeatCount = 0))
        assertFalse(scrubber.onKeyDown(KEYCODE_DPAD_UP, repeatCount = 0))

        assertTrue(scrubber.onKeyDown(KEYCODE_DPAD_RIGHT, repeatCount = 0))
        assertTrue(scrubber.onKeyDown(KEYCODE_DPAD_UP, repeatCount = 0))
        assertTrue(scrubber.onKeyDown(KEYCODE_DPAD_CENTER, repeatCount = 0))
        assertEquals(listOf(65_000L), seeks)

        advanceTimeBy(5_000L)
        assertEquals(1, seeks.size)
    }

    @Test
    fun aCancelledScrubNeverSeeks() = runTest {
        val scrubber = scrubber()
        scrubber.onKeyDown(KEYCODE_DPAD_RIGHT, repeatCount = 0)
        scrubber.cancel()
        assertFalse(scrub.isActive)

        advanceTimeBy(5_000L)
        assertTrue(seeks.isEmpty())
    }

    @Test
    fun remoteScrubberLeavesAScrubFromElsewhereAlone() = runTest {
        val scrubber = scrubber(source = ScrubSource.VIDEO)
        scrub.start(10_000L, ScrubSource.BAR)
        scrubber.commit()
        scrubber.cancel()
        assertEquals(ScrubSource.BAR, scrub.source)
        assertTrue(seeks.isEmpty())
    }

    @Test
    fun scrubIgnoresMovesOnceEnded() {
        scrub.moveTo(5_000L)
        assertEquals(0L, scrub.targetMs)
        scrub.start(10_000L, ScrubSource.BAR)
        scrub.moveTo(20_000L)
        assertEquals(10_000L, scrub.startMs)
        assertEquals(20_000L, scrub.targetMs)
        scrub.end()
        scrub.moveTo(30_000L)
        assertEquals(20_000L, scrub.targetMs)
    }

    @Test
    fun doubleTapsAddUpUntilAPauseOrATurn() = runTest {
        val doubleTap = DoubleTapSeek(backgroundScope)
        doubleTap.add(isForward = true, seconds = 15)
        advanceTimeBy(700L)
        doubleTap.add(isForward = true, seconds = 15)
        advanceTimeBy(700L)
        assertEquals(SeekBurst(isForward = true, seconds = 30), doubleTap.burst)

        doubleTap.add(isForward = false, seconds = 10)
        assertEquals(SeekBurst(isForward = false, seconds = 10), doubleTap.burst)

        advanceTimeBy(781L)
        assertNull(doubleTap.burst)
        assertFalse(doubleTap.isActive)
    }

    @Test
    fun oneTapContinuesABurstOnlyOnItsSide() = runTest {
        val doubleTap = DoubleTapSeek(backgroundScope)
        assertFalse(TapZone.entries.any(doubleTap::continuesWith))

        doubleTap.add(isForward = true, seconds = 15)
        assertEquals(listOf(TapZone.RIGHT), TapZone.entries.filter(doubleTap::continuesWith))

        doubleTap.end()
        assertFalse(TapZone.entries.any(doubleTap::continuesWith))
    }

    @Test
    fun tapZonesSplitTheVideoInThree() {
        assertEquals(TapZone.LEFT, TapZone.at(x = 340f, width = 1000))
        assertEquals(TapZone.CENTER, TapZone.at(x = 500f, width = 1000))
        assertEquals(TapZone.RIGHT, TapZone.at(x = 660f, width = 1000))
    }

    @Test
    fun seekIndicatorHidesAMomentAfterTheVideoLoads() = runTest {
        val indicator = SeekIndicator()
        val loaded = CompletableDeferred<Unit>()
        backgroundScope.launch { indicator.show(loaded::await) }
        advanceTimeBy(5_000L)
        assertTrue(indicator.visible)
        assertTrue(indicator.shimmering)

        loaded.complete(Unit)
        runCurrent()
        assertFalse(indicator.shimmering)
        assertTrue(indicator.visible)
        advanceTimeBy(651L)
        assertFalse(indicator.visible)
    }

    @Test
    fun speedHoldRestoresThePreviousSpeedOnce() {
        var speed = 1.25f
        val hold = SpeedHold(currentSpeed = { speed }, setSpeed = { speed = it })
        assertFalse(hold.end())

        hold.start(2f)
        assertEquals(2f, speed)
        assertTrue(hold.isActive)

        assertTrue(hold.end())
        assertEquals(1.25f, speed)
        speed = 1.5f
        assertFalse(hold.end())
        assertEquals(1.5f, speed)
    }

    @Test
    fun hudCountsInteractionsOnlyWhileShown() {
        val hud = HudState()
        hud.keepVisible()
        assertEquals(1, hud.interactions)
        hud.toggle()
        assertFalse(hud.visible)
        hud.keepVisible()
        assertEquals(1, hud.interactions)
        hud.toggle()
        assertTrue(hud.visible)
        assertEquals(2, hud.interactions)
    }
}
