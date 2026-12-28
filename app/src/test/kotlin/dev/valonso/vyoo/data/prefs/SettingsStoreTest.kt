package dev.valonso.vyoo.data.prefs

import dev.valonso.vyoo.InMemorySettings
import dev.valonso.vyoo.data.api.KyooJson
import dev.valonso.vyoo.util.ApplicationScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsStoreTest {
    @Test
    fun keepsEveryValueInItsRange() = runTest {
        val store = SettingsStore(InMemorySettings(), ApplicationScope())
        val saved = store.update { it.copy(seekBackSeconds = 900, holdSpeed = 0.5f) }
        assertEquals(300, saved.seekBackSeconds)
        assertEquals(1.1f, saved.holdSpeed)
        store.updateSubtitleStyle { it.copy(fontScale = 9f) }
        assertEquals(SubtitleStyleSettings.MAX_FONT_SCALE, store.current().subtitleStyle.fontScale)
    }

    @Test
    fun changesApplyAtOnceAndAreSavedBehind() = runBlocking {
        val file = InMemorySettings()
        val store = SettingsStore(file, ApplicationScope())
        repeat(50) { step -> store.update { it.copy(seekForwardSeconds = 100 + step) } }
        assertEquals(149, store.settings.first().seekForwardSeconds)
        withTimeout(5_000) { file.data.first { it.seekForwardSeconds == 149 } }
        // Settings saved by the last run of the app are read back.
        assertEquals(149, SettingsStore(file, ApplicationScope()).current().seekForwardSeconds)
    }

    @Test
    fun survivesBeingSavedAndReadByAnotherVersion() {
        val settings = AppSettings(themeMode = ThemeMode.LIGHT, subtitleStyle = SubtitleStyleSettings(bold = true))
        assertEquals("""{"themeMode":"LIGHT","subtitleStyle":{"bold":true}}""", KyooJson.encodeToString(settings))
        assertEquals(settings, KyooJson.decodeFromString<AppSettings>(KyooJson.encodeToString(settings)))
        // A setting or a value of one that is gone falls back to the default.
        assertEquals(
            AppSettings(offlineMode = true),
            KyooJson.decodeFromString<AppSettings>("""{"themeMode":"SEPIA","gone":1,"offlineMode":true}"""),
        )
    }
}
