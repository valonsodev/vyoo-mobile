package dev.valonso.vyoo.util

import dev.valonso.vyoo.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormattingTest {
    @Test
    fun formatsDurationsAndSizes() {
        assertEquals("0:00", formatDurationSeconds(0))
        assertEquals("4:05", formatDurationSeconds(245))
        assertEquals("1:02:03", formatDurationSeconds(3723))
        assertEquals("1h 45m", formatRuntimeMinutes(105.0).english)
        assertEquals("24m", formatRuntimeMinutes(24.0).english)
        assertNull(formatRuntimeMinutes(null))
        assertEquals("1.0 GB", formatBytes(1024L * 1024L * 1024L))
    }

    @Test
    fun languageMatcher_matchesIsoVariantsAndBcp47() {
        assertTrue(LanguageMatcher.matches("eng", "en-US"))
        assertTrue(LanguageMatcher.matches("fre", "fra"))
        assertTrue(LanguageMatcher.matches("FRA", "fr-CA"))
        assertTrue(LanguageMatcher.matches("jpn", "ja"))
        assertTrue(LanguageMatcher.matches("es-419", "spa"))
        assertTrue(LanguageMatcher.matches("bul", "bg"))
        assertTrue(LanguageMatcher.matches("per", "fa"))
        assertTrue(LanguageMatcher.matches("heb", "iw"))
        // As Media3 gives them: the language after the group it belongs to.
        assertTrue(LanguageMatcher.matches("hbs-hrv", "hr"))
        assertTrue(LanguageMatcher.matches("ms-ind", "id"))
        assertTrue(LanguageMatcher.matches("no-nob", "nb"))
        assertFalse(LanguageMatcher.matches("eng", "jpn"))
        assertFalse(LanguageMatcher.matches("", "eng"))
        assertFalse(LanguageMatcher.matches(null, "eng"))
    }
}
