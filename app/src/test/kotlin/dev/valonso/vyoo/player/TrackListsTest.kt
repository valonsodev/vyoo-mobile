package dev.valonso.vyoo.player

import dev.valonso.vyoo.util.LanguageMatcher
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrackListsTest {
    @Test
    fun preferredTrackRestoresEuropeanSpanishWhenLatinAmericanSpanishIsListedFirst() {
        val latinAmerican = audioTrack("es-419", "Español latino")
        val european = audioTrack("spa_ES", "Castellano")

        assertEquals(european, preferredTrack(listOf(latinAmerican, european), "es-ES", null) { it.label })
        assertEquals(latinAmerican, preferredTrack(listOf(european, latinAmerican), "es-419", null) { it.label })
        assertEquals(latinAmerican, preferredTrack(listOf(latinAmerican), "es-ES", null) { it.label })
    }

    @Test
    fun preferredTrackUsesSavedLabelWhenBothTracksHaveTheSameLanguageCode() {
        val latinAmerican = audioTrack("spa", "Español latino")
        val european = audioTrack("es", "Castellano")

        assertEquals(european, preferredTrack(listOf(latinAmerican, european), "spa", "Castellano") { it.label })
    }

    @Test
    fun preferredTrackIdentifiesOtherwiseIdenticalTracksWhenReopeningTheSameVideo() {
        val first = audioTrack("spa", "Spanish").copy(id = "first")
        val second = first.copy(id = "second")

        assertEquals(second, preferredTrack(listOf(first, second), "spa", null, second.id) { null })
    }

    @Test
    fun preferredTrackFindsLanguagesThatMedia3FilesUnderAGroup() {
        val serbian = audioTrack("hbs-srp", "Srpski")
        val croatian = audioTrack("hbs-hrv", "Hrvatski")
        assertEquals(croatian, preferredTrack(listOf(serbian, croatian), "hr", null) { it.label })
        assertEquals("Croatian", LanguageMatcher.displayName("hbs-hrv"))
        assertEquals("Spanish (Latin America)", LanguageMatcher.displayName("es-419"))
    }

    private fun audioTrack(language: String, label: String) = SelectableTrack(
        id = label,
        label = label,
        language = language,
        isAss = false,
        isSelected = false,
        groupIndex = 0,
        trackIndex = 0,
    )
}
