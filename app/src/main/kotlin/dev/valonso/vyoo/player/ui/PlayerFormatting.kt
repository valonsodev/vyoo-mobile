package dev.valonso.vyoo.player.ui

import dev.valonso.vyoo.player.MAX_SUBTITLE_DELAY_MS
import dev.valonso.vyoo.player.PLAYBACK_SPEEDS
import dev.valonso.vyoo.player.roundSpeed
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

internal fun formatStepNumber(step: Float): String {
    val hundredths = (step * 100f).roundToInt()
    return when {
        hundredths % 100 == 0 -> "${hundredths / 100}"
        hundredths % 10 == 0 -> "${hundredths / 100}.${(hundredths / 10) % 10}"
        else -> String.format(Locale.US, "%.2f", step)
    }
}

internal fun formatDelayMs(ms: Long): String {
    if (ms == 0L) return "0 ms"
    val sign = if (ms > 0L) "+" else ""
    return "$sign$ms ms"
}

/** Parses user-typed playback speed like `1.25`, `1,5x`, `1.5×`, or `150%`. */
internal fun parseSpeedInput(raw: String): Float? {
    val s = raw.trim().lowercase(Locale.ROOT).replace(',', '.')
    if (s.isEmpty()) return null
    val parsed = when {
        s.endsWith("%") -> s.dropLast(1).trim().toFloatOrNull()?.div(100f)
        s.endsWith("x") || s.endsWith("×") -> s.dropLast(1).trim().toFloatOrNull()
        else -> s.toFloatOrNull()
    } ?: return null
    if (!parsed.isFinite() || parsed <= 0f) return null
    return roundSpeed(parsed)
}

/** Parses user-typed subtitle delay like `0.4`, `+0.4s`, `-250ms`, or `400ms`. */
internal fun parseDelayMsInput(raw: String): Long? {
    val s = raw.trim().lowercase(Locale.ROOT).replace('−', '-').replace(',', '.')
    if (s.isEmpty()) return null
    val ms = when {
        s.endsWith("ms") -> s.dropLast(2).trim().toDoubleOrNull()
        s.endsWith("s") -> s.dropLast(1).trim().toDoubleOrNull()?.times(1000.0)
        else -> s.toDoubleOrNull()?.times(1000.0)
    } ?: return null
    if (!ms.isFinite()) return null
    return round(ms).toLong().coerceIn(-MAX_SUBTITLE_DELAY_MS, MAX_SUBTITLE_DELAY_MS)
}

/** With as many decimals as it needs, but at least one: `1.0×`, `1.25×`. */
internal fun formatSpeedShort(speed: Float): String {
    val hundredths = (speed * 100f).roundToInt()
    return String.format(Locale.US, if (hundredths % 10 == 0) "%.1f×" else "%.2f×", speed)
}

internal fun formatSpeed(speed: Float): String = String.format(Locale.US, "%.2f×", speed)

internal fun computeEndsAtMillis(
    nowMs: Long,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
): Long {
    val remainingMediaMs = (durationMs - positionMs).coerceAtLeast(0L)
    return nowMs + (remainingMediaMs / playbackSpeed.coerceIn(PLAYBACK_SPEEDS)).toLong()
}

/** How far along a seek bar of [durationMs] a position is, from 0 to 1. */
internal fun timelineFraction(positionMs: Long, durationMs: Long): Float =
    if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

/** Whether [speed] is the one of a preset: the same to the hundredth, the finest step there is. */
internal fun isSameSpeed(speed: Float, preset: Float): Boolean = abs(speed - preset) < 0.005f
