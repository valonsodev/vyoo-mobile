package dev.valonso.vyoo.ui.library

import dev.valonso.vyoo.InMemorySettings
import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.TestSession
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.model.WatchStatus
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.repo.CatalogChange
import dev.valonso.vyoo.data.repo.CatalogEvents
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.util.ApplicationScope
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule
    val server = TestServer()

    private val requests = AtomicInteger()
    private val http = server.http { request ->
        requests.incrementAndGet()
        fun page(id: String, next: String? = null) =
            200 to """{"items":[{"kind":"movie","id":"$id","slug":"$id","name":"$id"}],"next":${next?.let { "\"$it\"" }}}"""
        when {
            request.url.queryParameter("page") == "2" -> page("second")
            request.url.queryParameter("ignoreInCollection") == "false" -> page("third")
            else -> page("first", next = "/api/shows?page=2")
        }
    }
    private val settings = SettingsStore(InMemorySettings(), ApplicationScope())
    private val sessions = SessionHolder().apply { set(TestSession) }
    private val events = CatalogEvents()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun library() = LibraryViewModel(CatalogApi(http), ContentSources(sessions, settings), events)

    // Requests run on real threads, so waiting for them must too.
    private suspend fun LibraryViewModel.loaded() = withContext(Dispatchers.Default) {
        withTimeout(5_000) { shows.state.first { !it.isLoading && !it.isLoadingMore }.items }
    }

    private suspend fun TestScope.showing(library: LibraryViewModel, block: suspend () -> Unit) {
        val screen = launch(UnconfinedTestDispatcher(testScheduler)) { library.refreshWhileShown() }
        block()
        screen.cancel()
    }

    @Test
    fun keepsItsPagesUntilTheSourceChanges() = runTest {
        val library = library()
        showing(library) {
            assertEquals(listOf("first"), library.loaded().map { it.id })
            library.shows.loadMore()
            assertEquals(listOf("first", "second"), library.loaded().map { it.id })
        }
        showing(library) {
            assertEquals(listOf("first", "second"), library.loaded().map { it.id })
            assertEquals(2, requests.get())
            settings.update { it.copy(showCollectionItems = true) }
            assertEquals(listOf("third"), library.loaded().map { it.id })
            settings.update { it.copy(offlineMode = true) }
            assertEquals(emptyList<String>(), library.loaded().map { it.id })
            assertEquals(3, requests.get())
        }
    }

    @Test
    fun followsChangesMadeOnATitlesPage() = runTest {
        val library = library()
        showing(library) {
            library.loaded()
            val watched = WatchStatus(WatchStatusValue.COMPLETED)
            events.publish(CatalogChange.WatchStatusChanged("first", watched))
            assertEquals(watched, library.loaded().single().watchStatus)
            events.publish(CatalogChange.Removed("first"))
            assertEquals(0, library.loaded().size)
        }
    }
}
