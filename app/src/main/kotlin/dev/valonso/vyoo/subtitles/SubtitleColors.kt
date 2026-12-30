package dev.valonso.vyoo.subtitles

import android.graphics.Color
import androidx.annotation.StringRes
import dev.valonso.vyoo.R

data class ColorPreset(@param:StringRes val name: Int, val argb: Int)

object SubtitleColors {
    val TEXT = listOf(
        ColorPreset(R.string.white, Color.WHITE),
        ColorPreset(R.string.warm_ivory, 0xFFF5F0DC.toInt()),
        ColorPreset(R.string.yellow, 0xFFFFD84D.toInt()),
        ColorPreset(R.string.amber, 0xFFE5A93B.toInt()),
        ColorPreset(R.string.cyan, 0xFF67E8F9.toInt()),
        ColorPreset(R.string.soft_green, 0xFF86EFAC.toInt()),
        ColorPreset(R.string.silver, 0xFFD1D5DB.toInt()),
    )

    val EDGE = listOf(
        ColorPreset(R.string.black, Color.BLACK),
        ColorPreset(R.string.charcoal, 0xFF1E2228.toInt()),
        ColorPreset(R.string.navy, 0xFF0F172A.toInt()),
        ColorPreset(R.string.white, Color.WHITE),
    )

    val BACKGROUND = listOf(
        ColorPreset(R.string.black, Color.BLACK),
        ColorPreset(R.string.obsidian, 0xFF121212.toInt()),
        ColorPreset(R.string.slate, 0xFF1F2937.toInt()),
    )

    /** `#RRGGBB` when opaque, or `#RRGGBBAA`. */
    fun formatHex(argb: Int): String {
        val rgb = "#%06X".format(argb and 0xFFFFFF)
        val alpha = argb ushr 24
        return if (alpha == 0xFF) rgb else rgb + "%02X".format(alpha)
    }

    /** Parses `#RRGGBB` (opaque) or `#RRGGBBAA`, with or without the `#`. */
    fun parseHex(raw: String): Int? {
        val digits = raw.trim().removePrefix("#")
        if (digits.length != 6 && digits.length != 8) return null
        val rgb = digits.take(6).toIntOrNull(16) ?: return null
        val alpha = if (digits.length == 8) digits.drop(6).toIntOrNull(16) ?: return null else 0xFF
        return (alpha shl 24) or rgb
    }
}
