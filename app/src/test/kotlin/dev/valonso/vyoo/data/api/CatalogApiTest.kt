package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.R
import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.TestSession
import dev.valonso.vyoo.bodyText
import dev.valonso.vyoo.data.model.AiringStatus
import dev.valonso.vyoo.data.model.HistoryItem
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibraryKindFilter
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.WatchStatusValue
import kotlinx.coroutines.test.runTest
import mockwebserver3.RecordedRequest
import okhttp3.HttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CatalogApiTest {
    @get:Rule
    val server = TestServer()

    private val requests = mutableListOf<RecordedRequest>()
    private val urls: List<HttpUrl> get() = requests.map { it.url }

    private fun http(session: ServerSession = TestSession, answer: (RecordedRequest) -> String = { """{"items":[]}""" }) =
        server.http(session) { request ->
            requests += request
            200 to answer(request)
        }

    @Test
    fun browsesTheLibraryWithSortFiltersAndSubpath() = runTest {
        val api = CatalogApi(
            http { """{"items":[{"kind":"movie","id":"m1","slug":"spirited-away","name":"Spirited Away"}],"next":null}""" },
        )
        val filters = LibraryFilters(
            kindFilter = LibraryKindFilter.SERIES,
            watchStatus = WatchStatusValue.WATCHING,
            airingStatus = AiringStatus.AIRING,
            minRating = 70,
            genres = setOf("fantasy", "adventure"),
            availableOnly = true,
        )
        val page = api.shows(sort = LibrarySort.TOP_RATED, filters = filters, showCollectionItems = true)

        assertEquals("Spirited Away", page.items.single().name)
        val url = urls.single()
        assertEquals("/sub/api/shows", url.encodedPath)
        assertEquals("-rating:themoviedatabase", url.queryParameter("sort"))
        assertEquals("false", url.queryParameter("ignoreInCollection"))
        assertEquals(
            "kind eq serie and watchStatus eq watching and status eq airing and rating:themoviedatabase ge 70 " +
                "and genres has adventure and genres has fantasy and isAvailable eq true",
            url.queryParameter("filter"),
        )
    }

    @Test
    fun searchesByRelevanceAndLeavesOutWhatDoesNotApply() = runTest {
        val guest = TestSession.copy(token = null)
        CatalogApi(http(guest)).shows(query = " a&b c ", filters = LibraryFilters(watchStatus = WatchStatusValue.PLANNED))
        val url = urls.single()
        assertEquals("a&b c", url.queryParameter("query"))
        assertNull(url.queryParameter("sort"))
        assertNull(url.queryParameter("filter"))
        assertNull(url.queryParameter("ignoreInCollection"))
    }

    @Test
    fun followsThePagesOfAListToTheEnd() = runTest {
        val api = CatalogApi(
            http { request ->
                when (request.url.queryParameter("after")) {
                    null -> """{"items":[{"id":"1","slug":"s1","seasonNumber":1}],"next":"/api/series/x/seasons?after=1"}"""
                    // A server that keeps linking to the same page must not be asked forever.
                    else -> """{"items":[{"id":"2","slug":"s2","seasonNumber":2}],"next":"/api/series/x/seasons?after=1"}"""
                }
            },
        )
        assertEquals(listOf(1, 2), api.seasons("x").map { it.seasonNumber })
        assertEquals(2, requests.size)
    }

    @Test
    fun usesTheServersPathsForPeopleStudiosAndExtras() = runTest {
        val api = CatalogApi(
            http { request ->
                val path = request.url.encodedPath
                when {
                    path.endsWith("/extras") ->
                        """{"items":[{"id":"ex1","slug":"op1","kind":"behind-the-scene","name":"Making Of"}]}"""
                    path.endsWith("/roles") || path.endsWith("/shows") -> """{"items":[]}"""
                    else -> """{"id":"1","slug":"x","name":"Name"}"""
                }
            },
        )
        assertEquals("Name", api.person("hayao-miyazaki").name)
        assertTrue(api.personRoles("hayao-miyazaki").isEmpty())
        assertEquals("Name", api.studio("ghibli").name)
        assertTrue(api.studioShows("ghibli", LibrarySort.TOP_RATED, LibraryKindFilter.MOVIES).items.isEmpty())
        assertEquals(R.string.behind_the_scenes, api.extras("a/b").single().kindLabel())
        assertEquals(
            listOf(
                "/sub/api/staff/hayao-miyazaki",
                "/sub/api/staff/hayao-miyazaki/roles",
                "/sub/api/studios/ghibli",
                "/sub/api/studios/ghibli/shows",
                "/sub/api/series/a%2Fb/extras",
            ),
            urls.map { it.encodedPath },
        )
    }

    @Test
    fun savesWatchStatusAndHistory() = runTest {
        val http = http { """{"status":"completed","percent":100}""" }
        val status = CatalogApi(http).setWatchStatus(ShowKind.SERIE, "frieren", WatchStatusValue.COMPLETED)
        assertEquals(WatchStatusValue.COMPLETED, status.status)
        CatalogApi(http).markSeasonWatched("frieren", 1)
        VideoApi(http).reportHistory(listOf(HistoryItem(entry = "entry-1", percent = 100, time = 0, external = true)))

        assertEquals(
            listOf(
                "POST /sub/api/series/frieren/watchstatus {\"status\":\"completed\"}",
                "POST /sub/api/series/frieren/seasons/1/history ",
                // The server rejects items whose null keys are left out.
                "POST /sub/api/profiles/me/history " +
                    """[{"entry":"entry-1","videoId":null,"percent":100,"time":0,"playedDate":null,"external":true}]""",
            ),
            requests.map { "${it.method} ${it.url.encodedPath} ${it.bodyText}" },
        )
    }
}
