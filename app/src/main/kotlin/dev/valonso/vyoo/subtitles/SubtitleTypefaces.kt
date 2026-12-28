package dev.valonso.vyoo.subtitles

import android.graphics.Typeface
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.data.prefs.SubtitleTypefaceStyle
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Typefaces for subtitle styles, with custom fonts kept once read. */
object SubtitleTypefaces {
    private val customFonts = ConcurrentHashMap<String, Typeface>()

    fun invalidate(path: String) {
        customFonts.remove(path)
    }

    /** Reads a custom font off the main thread, so a later [resolve] on it finds the font cached. */
    suspend fun preload(style: SubtitleStyleSettings): Typeface = withContext(Dispatchers.IO) { resolve(style) }

    /** The typeface for [style], or sans-serif if its custom font can't be read. Reads the file if it isn't cached. */
    fun resolve(style: SubtitleStyleSettings): Typeface {
        val base = when (style.typeface) {
            SubtitleTypefaceStyle.SANS_SERIF -> Typeface.SANS_SERIF
            SubtitleTypefaceStyle.SERIF -> Typeface.SERIF
            SubtitleTypefaceStyle.MONOSPACE -> Typeface.MONOSPACE
            SubtitleTypefaceStyle.CUSTOM -> style.customFontPath?.let(::customFont) ?: Typeface.SANS_SERIF
        }
        return if (style.bold) Typeface.create(base, Typeface.BOLD) else base
    }

    private fun customFont(path: String): Typeface? =
        customFonts[path] ?: runCatching { Typeface.createFromFile(path) }.getOrNull()?.also { customFonts[path] = it }
}
