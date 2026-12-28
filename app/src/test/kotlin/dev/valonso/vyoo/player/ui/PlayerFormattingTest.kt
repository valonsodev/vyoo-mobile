package dev.valonso.vyoo.player.ui

import dev.valonso.vyoo.data.prefs.SeekAcceleration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerFormattingTest {
    @Test
    fun playerSpeedAndDelayParsersHandleUnitsAndBounds() {
        assertEquals(1.25f, parseSpeedInput("1.25"))
        assertEquals(1.5f, parseSpeedInput("1.5x"))
        assertEquals(1.5f, parseSpeedInput("1,5"))
        assertEquals(1.5f, parseSpeedInput("1.5×"))
        assertEquals(1.5f, parseSpeedInput("150%"))
        assertEquals(4.0f, parseSpeedInput("9.0"))
        assertEquals(0.25f, parseSpeedInput("0.05"))
        assertNull(parseSpeedInput("0"))
        assertNull(parseSpeedInput("fast"))

        assertEquals(400L, parseDelayMsInput("0.4"))
        assertEquals(400L, parseDelayMsInput("0,4s"))
        assertEquals(400L, parseDelayMsInput("+0.4s"))
        assertEquals(-250L, parseDelayMsInput("-250ms"))
        assertEquals(-500L, parseDelayMsInput("−500ms"))
        assertEquals(0L, parseDelayMsInput("0"))
        assertEquals(30_000L, parseDelayMsInput("99s"))
        assertNull(parseDelayMsInput("abc"))

        assertEquals("0 ms", formatDelayMs(0L))
        assertEquals("+100 ms", formatDelayMs(100L))
        assertEquals("-250 ms", formatDelayMs(-250L))
    }

    @Test
    fun tvSeekStepRampsByElapsedTimeAndRespectsAccelerationSetting() {
        val episodeMs = 24 * 60 * 1000L
        assertEquals(5_000L, tvSeekStepMs(0L, episodeMs, SeekAcceleration.GENTLE))
        assertEquals(5_000L, tvSeekStepMs(1_500L, episodeMs, SeekAcceleration.GENTLE))
        assertEquals(10_000L, tvSeekStepMs(2_000L, episodeMs, SeekAcceleration.GENTLE))
        assertEquals(20_000L, tvSeekStepMs(5_000L, episodeMs, SeekAcceleration.GENTLE))
        assertEquals(30_000L, tvSeekStepMs(8_000L, episodeMs, SeekAcceleration.GENTLE))

        // Off mode always uses the configured fixed step regardless of hold time.
        assertEquals(15_000L, tvSeekStepMs(9_000L, episodeMs, SeekAcceleration.OFF, fixedStepMs = 15_000L))

        // Fast mode ramps sooner and reaches higher ceiling for long movies.
        val longMovieMs = 180 * 60 * 1000L
        assertEquals(10_000L, tvSeekStepMs(800L, longMovieMs, SeekAcceleration.FAST))
        assertEquals(90_000L, tvSeekStepMs(3_500L, longMovieMs, SeekAcceleration.FAST))
        assertEquals(45_000L, tvSeekStepMs(8_000L, longMovieMs, SeekAcceleration.GENTLE))
    }

    @Test
    fun computeEndsAtMillisAccountsForPlaybackSpeed() {
        val now = 1_700_000_000_000L
        val duration = 30 * 60 * 1000L // 30m
        val position = 10 * 60 * 1000L // 20m left
        assertEquals(now + 20 * 60 * 1000L, computeEndsAtMillis(now, position, duration, 1.0f))
        assertEquals(now + 10 * 60 * 1000L, computeEndsAtMillis(now, position, duration, 2.0f))
        assertEquals(now + 40 * 60 * 1000L, computeEndsAtMillis(now, position, duration, 0.5f))
    }
}
