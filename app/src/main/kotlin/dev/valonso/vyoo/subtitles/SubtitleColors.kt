package dev.valonso.vyoo.subtitles

import android.graphics.Color

data class ColorPreset(val name: String, val argb: Int)

object SubtitleColors {
    val TEXT = listOf(
        ColorPreset("White", Color.WHITE),
        ColorPreset("Warm ivory", 0xFFF5F0DC.toInt()),
        ColorPreset("Yellow", 0xFFFFD84D.toInt()),
        ColorPreset("Amber", 0xFFE5A93B.toInt()),
        ColorPreset("Cyan", 0xFF67E8F9.toInt()),
        ColorPreset("Soft green", 0xFF86EFAC.toInt()),
        ColorPreset("Silver", 0xFFD1D5DB.toInt()),
    )

    val EDGE = listOf(
        ColorPreset("Black", Color.BLACK),
        ColorPreset("Charcoal", 0xFF1E2228.toInt()),
        ColorPreset("Navy", 0xFF0F172A.toInt()),
        ColorPreset("White", Color.WHITE),
    )

    val BACKGROUND = listOf(
        ColorPreset("Black", Color.BLACK),
        ColorPreset("Obsidian", 0xFF121212.toInt()),
        ColorPreset("Slate", 0xFF1F2937.toInt()),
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
