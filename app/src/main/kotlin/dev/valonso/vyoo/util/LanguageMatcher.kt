package dev.valonso.vyoo.util

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import java.util.Locale

/**
 * Compares languages however they are written: `en-US`, `eng`, `fra` or `fre`. They are normalized as
 * Media3 does it, because that is how the tracks it reads come: Croatian, for one, is `hbs-hrv`.
 */
object LanguageMatcher {
    @OptIn(UnstableApi::class)
    fun canonicalTag(code: String?): String? =
        code?.trim()?.takeIf { it.isNotEmpty() }?.let(Util::normalizeLanguageCode)

    /** Whether both are the same language, if maybe in different regions or variants. */
    fun matches(a: String?, b: String?): Boolean {
        val language = canonicalTag(a)?.substringBefore('-') ?: return false
        return language == canonicalTag(b)?.substringBefore('-')
    }

    fun displayName(code: String): String {
        val tag = canonicalTag(code) ?: return code
        // In `hbs-hrv`, the second part is a language of its own, and the one with a name people use.
        val individual = tag.split('-').getOrNull(1)?.takeIf { part -> part.length == 3 && part.all(Char::isLetter) }
        val locale = Locale.forLanguageTag(individual ?: tag)
        val name = locale.displayName
        return if (name.isBlank() || name.equals(locale.language, ignoreCase = true)) {
            code.uppercase(Locale.ROOT)
        } else {
            name.replaceFirstChar { it.titlecase() }
        }
    }
}
