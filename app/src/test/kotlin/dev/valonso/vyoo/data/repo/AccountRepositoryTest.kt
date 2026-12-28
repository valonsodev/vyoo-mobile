package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.InMemorySettings
import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.TestSession
import dev.valonso.vyoo.bodyText
import dev.valonso.vyoo.data.api.AuthApi
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.prefs.AccountSettings
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.util.ApplicationScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountRepositoryTest {
    @get:Rule
    val server = TestServer()

    private val store = SettingsStore(InMemorySettings(AppSettings(preferredAudioLanguage = "en")), ApplicationScope())
    private val sessions = SessionHolder().apply { set(TestSession) }

    private fun repository(answer: (RecordedRequest) -> String) =
        AccountRepository(AuthApi(server.http { 200 to answer(it) }), sessions, store)

    private fun account(settings: String?) =
        """{"id":"1","username":"ana","claims":{${settings?.let { "\"settings\":$it" }.orEmpty()}}}"""

    @Test
    fun aSettingChangedDuringARefreshIsNotUndoneByIt() = runTest {
        val repository = repository {
            // The user changes a setting while the server is answering with the old one.
            runBlocking { store.update { it.copy(preferredAudioLanguage = "ja") } }
            account("""{"audioLanguage":"fr","defaultDownloadQuality":"720p"}""")
        }

        repository.refresh()

        assertEquals("ja", store.current().preferredAudioLanguage)
        assertEquals(DownloadQuality.Q720, store.current().downloadQuality)
    }

    @Test
    fun anAccountWithoutSettingsGetsThisDevices() = runTest {
        val writes = mutableListOf<String>()
        val repository = repository { request ->
            if (request.method == "GET") account(settings = null) else account("{}").also { writes += request.bodyText }
        }

        repository.refresh()

        assertEquals(1, writes.size)
        AccountSettings.KEYS.forEach { key -> assertTrue(key, "\"$key\"" in writes.single()) }
    }

    @Test
    fun aGuestHasNoAccount() = runTest {
        sessions.set(TestSession.copy(token = null))
        assertNull(repository { error("No request expected") }.refresh())
    }
}
