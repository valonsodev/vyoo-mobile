package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.bodyText
import dev.valonso.vyoo.data.model.GuessedEpisode
import dev.valonso.vyoo.data.model.MetadataMatch
import dev.valonso.vyoo.data.model.MetadataProviderId
import dev.valonso.vyoo.data.model.ScanStatus
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.data.model.VideoGuess
import dev.valonso.vyoo.english
import dev.valonso.vyoo.show
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdminApiTest {
    @get:Rule
    val server = TestServer()

    /** Requests seen, as `METHOD path body`. */
    private val seen = mutableListOf<String>()

    private fun admin(answer: (RecordedRequest) -> Pair<Int, String>) = AdminApi(
        server.http { request ->
            seen += "${request.method} ${request.url.encodedPath} ${request.bodyText}".trim()
            answer(request)
        },
    )

    private fun body(index: Int): JsonElement = KyooJson.parseToJsonElement(seen[index].split(' ', limit = 3)[2])

    @Test
    fun managesATitleKeepingTheLinksOfItsFilesToOthers() = runTest {
        val api = admin { request ->
            when (request.url.encodedPath) {
                "/sub/api/videos/file" -> 200 to
                    """{"id":"file","entries":[{"id":"1","kind":"movie","slug":"this-movie"},{"id":"2","kind":"movie","slug":"other-movie"},{"id":"3","slug":"other-episode"}]}"""
                else -> 204 to ""
            }
        }
        val movie = show("this-movie")
        api.refreshMetadata(movie)
        api.saveVideoMapping("file", movie, setOf(movie.slug), emptySet())
        api.deleteShow(movie)
        assertEquals(
            listOf(
                "POST /sub/scanner/movies/this-movie/refresh",
                "GET /sub/api/videos/file",
                """PUT /sub/api/videos/link [{"id":"file","for":[{"slug":"other-movie"},{"slug":"other-episode"}]}]""",
                "DELETE /sub/api/movies/this-movie",
            ),
            seen,
        )
    }

    @Test
    fun parsesBareAndPagedLists() = runTest {
        val api = admin { req ->
            when (req.url.encodedPath) {
                "/sub/api/videos/streams" -> 200 to """[{"id":"v","path":"/m/s.mkv","duration":1200.0,
                    "show":{"kind":"serie","id":"s","slug":"s","name":"Show"},
                    "entries":[{"kind":"episode","id":"e","slug":"e","seasonNumber":1,"episodeNumber":2}],
                    "viewers":[{"user":null,"progress":30.0,"video":{"index":0,"quality":"720p","head":4},"audio":null}],
                    "videos":[{"index":0,"quality":"720p","heads":[{"start":0,"end":60,"startHead":0,"endHead":6,"isRunning":true}]}],
                    "audios":[]}]"""
                else -> 200 to """{"items":[{"id":"1","kind":"movie","title":"A","year":null,"status":"failed",
                    "error":{"title":"E","message":"boom","traceback":[]},"videos":["v1"]}],"this":"","next":null}"""
            }
        }
        val stream = api.streams().single()
        assertEquals("Show S1 E2", stream.title().english)
        assertTrue(stream.videos[0].heads[0].isRunning)
        assertEquals("720p", stream.viewers[0].video?.quality)

        val scan = api.scanStatus().single()
        assertEquals(ScanStatus.FAILED, scan.status)
        assertEquals("boom", scan.error?.message)
        assertEquals(listOf("v1"), scan.videos)
    }

    @Test
    fun linksAFileToEpisodesOrAMovie() = runTest {
        val api = admin { 204 to "" }
        val video = UnmatchedVideo(
            id = "v1",
            guess = VideoGuess(episodes = listOf(GuessedEpisode(1, 2), GuessedEpisode(null, 155), GuessedEpisode(0, 3), GuessedEpisode(2, null))),
        )
        api.linkVideo(video, Show(kind = ShowKind.SERIE, id = "s", slug = "show", name = "Show"))
        assertTrue(seen[0].startsWith("PUT /sub/api/videos/link "))
        val links = body(0).jsonArray[0].jsonObject["for"]!!.jsonArray
        assertEquals("""{"serie":"show","season":1,"episode":2}""", links[0].toString())
        assertEquals("""{"serie":"show","order":155}""", links[1].toString())
        assertEquals("""{"serie":"show","special":3}""", links[2].toString())
        assertEquals(3, links.size)

        api.linkVideo(video, Show(kind = ShowKind.MOVIE, id = "m", slug = "film", name = "Film"))
        assertEquals("""[{"id":"v1","for":[{"movie":"film"}]}]""", body(1).toString())
    }

    @Test
    fun saysWhenASeriesHasNoSuchEpisode() = runTest {
        val api = admin { 422 to """{"status":422,"message":"Some entries to link do not exist."}""" }
        val video = UnmatchedVideo("v1", guess = VideoGuess(episodes = listOf(GuessedEpisode(9, 9))))
        val error = runCatching { api.linkVideo(video, show("Show", ShowKind.SERIE)) }.exceptionOrNull()
        assertEquals("Show has no such episode. Check the season and episode numbers.", (error as KyooApiException).text.english)
    }

    @Test
    fun addsATitleFromAProviderWithItsVideos() = runTest {
        val api = admin { 201 to """{"id":"7"}""" }
        val match = MetadataMatch(
            name = "Show",
            startAir = "2020-04-01",
            externalId = mapOf("themoviedatabase" to listOf(MetadataProviderId("42"))),
        )
        api.addFromProvider(ShowKind.SERIE, match, listOf(UnmatchedVideo("v1", guess = VideoGuess(episodes = listOf(GuessedEpisode(1, 2))))))
        assertTrue(seen[0].startsWith("POST /sub/scanner/series "))
        assertEquals(
            """{"title":"Show","year":2020,"externalId":{"themoviedatabase":"42"},"videos":[{"id":"v1","episodes":[{"season":1,"episode":2}]}]}""",
            body(0).toString(),
        )
    }

    @Test
    fun usersAndKeysSendTheWebAppsBodies() = runTest {
        val user = """{"id":"u1","username":"z","claims":{"permissions":[]}}"""
        val api = admin { req ->
            if (req.url.encodedPath.startsWith("/sub/auth/keys")) {
                200 to """{"id":"k","name":"app","claims":{"permissions":["core.read"],"sub":"x"},"kind":"custom","token":"secret","createAt":"2026-01-01T00:00:00Z"}"""
            } else {
                200 to user
            }
        }
        api.verifyUser("u1")
        assertEquals("PATCH /sub/auth/users/u1 {\"claims\":{\"verified\":true}}", seen[0])
        api.makeAdmin("u1")
        assertEquals(12, body(1).jsonObject["claims"]!!.jsonObject["permissions"]!!.jsonArray.size)

        val key = api.createKey("app", listOf("core.read"))
        assertEquals("secret", key.token)
        assertEquals("""{"name":"app","claims":{"permissions":["core.read"]}}""", body(2).toString())

        api.editKey(key, "app", listOf("users.read"))
        // Other claims are kept, permissions replaced, the unchanged name left out.
        assertEquals("""{"claims":{"permissions":["users.read"],"sub":"x"}}""", body(3).toString())
    }
}
