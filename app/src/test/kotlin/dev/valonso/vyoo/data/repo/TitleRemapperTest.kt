package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.bodyText
import dev.valonso.vyoo.data.api.AdminApi
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.MetadataMatch
import dev.valonso.vyoo.data.model.MetadataProviderId
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.english
import dev.valonso.vyoo.show
import dev.valonso.vyoo.util.UserException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TitleRemapperTest {
    @get:Rule
    val server = TestServer()

    private val match = MetadataMatch(name = "Right", externalId = mapOf("tvdb" to listOf(MetadataProviderId("42"))))
    private val wrong = show("wrong", ShowKind.SERIE)

    /** Writes the server got, as `METHOD path body`. */
    private val writes = mutableListOf<String>()

    /** What the scanner's list says each time it is asked, the last answer for good. */
    private var scans = ArrayDeque(listOf("[]"))
    private var library = listOf<String>()
    private var libraryOnceAdded = listOf(title("right", "42"))
    private var linkAnswer = """[{"id":"f1","entries":[{"slug":"right-s1e1"}]},{"id":"f2","entries":[{"slug":"right-sp1"}]}]"""
    private var files = """{"id":"f1","path":"/a/1.mkv","entries":[{"kind":"episode","id":"1","slug":"wrong-s1e1","seasonNumber":1,"episodeNumber":1}]},
        {"id":"f2","path":"/a/sp1.mkv","entries":[{"kind":"special","id":"2","slug":"wrong-sp1","seasonNumber":1,"number":1}]},
        {"id":"loose","path":"/a/loose.mkv","entries":[]}"""

    private fun title(slug: String, tvdb: String, id: String = slug) =
        """{"kind":"serie","id":"$id","slug":"$slug","name":"$slug","externalId":{"tvdb":[{"dataId":"$tvdb","link":null}]}}"""

    private fun remapper(): TitleRemapper {
        val http = server.http { request ->
            val path = request.url.encodedPath.removePrefix("/sub")
            if (request.method != "GET") writes += "${request.method} $path ${request.bodyText}".trim()
            when ("${request.method} $path") {
                "GET /api/series" -> 200 to """{"items":[${library.joinToString()}]}"""
                "GET /api/series/wrong" -> 200 to (library.find { "\"id\":\"wrong\"" in it } ?: title("wrong", "1"))
                "GET /api/series/wrong/videos" -> 200 to """{"items":[$files]}"""
                "GET /api/series/right/entries" -> 200 to """{"items":[
                    {"kind":"episode","id":"a","slug":"right-s1e1","seasonNumber":1,"episodeNumber":1},
                    {"kind":"special","id":"b","slug":"right-sp1","seasonNumber":2,"number":1}]}"""
                "POST /scanner/series" -> 201 to """{"id":"7","status":"pending"}"""
                "GET /scanner/scan" -> {
                    val scan = if (scans.size > 1) scans.removeFirst() else scans.first()
                    if (scan == "[]") library = libraryOnceAdded
                    200 to """{"items":$scan}"""
                }
                "POST /api/videos/link" -> 201 to linkAnswer
                else -> 200 to "{}"
            }
        }
        return TitleRemapper(AdminApi(http), CatalogApi(http))
    }

    @Test
    fun addsTheTitleWaitsForItMovesTheFilesThenDeletesTheOldOne() = runTest {
        scans = ArrayDeque(listOf("""[{"id":"7","status":"pending"}]""", """[{"id":"7","status":"running"}]""", "[]"))
        val remapper = remapper()
        val plan = remapper.plan(wrong, match)
        assertEquals(emptyList<String>(), plan.misfits)
        assertEquals(1, writes.size)

        remapper.apply(plan)
        assertEquals(
            listOf(
                """POST /scanner/series {"title":"Right","year":null,"externalId":{"tvdb":"42"},"videos":[]}""",
                """POST /api/videos/link [{"id":"f1","for":[{"slug":"right-s1e1"}]},{"id":"f2","for":[{"slug":"right-sp1"}]}]""",
                "DELETE /api/series/wrong",
            ),
            writes,
        )
    }

    @Test
    fun usesATitleAlreadyInTheLibraryAndTellsWhichFilesDontFit() = runTest {
        library = libraryOnceAdded
        files = """{"id":"f1","path":"/a/9.mkv","entries":[{"kind":"episode","id":"1","slug":"wrong-s1e9","seasonNumber":1,"episodeNumber":9}]}"""
        val plan = remapper().plan(wrong, match)
        assertEquals(listOf("/a/9.mkv"), plan.misfits)
        assertTrue(plan.links.isEmpty())
        assertTrue(writes.isEmpty())
    }

    @Test
    fun keepsTheOldTitleWhenTheNewOneCannotBeAdded() = runTest {
        scans = ArrayDeque(listOf("""[{"id":"7","status":"failed","error":{"title":"E","message":"No provider has it."}}]"""))
        val error = runCatching { remapper().plan(wrong, match) }.exceptionOrNull()
        assertEquals("Kyoo couldn't add Right. No provider has it.", (error as UserException).text.english)
        assertEquals(1, writes.size)
    }

    @Test
    fun keepsTheOldTitleWhenAFileWasNotLinked() = runTest {
        library = libraryOnceAdded
        linkAnswer = """[{"id":"f1","entries":[{"slug":"right-s1e1"}]},{"id":"f2","entries":[]}]"""
        val remapper = remapper()
        assertTrue(runCatching { remapper.apply(remapper.plan(wrong, match)) }.isFailure)
        assertTrue(writes.none { it.startsWith("DELETE") })
    }

    @Test
    fun neverDeletesATitleTheServerTurnedIntoTheNewOne() = runTest {
        libraryOnceAdded = listOf(title("wrong", "42"))
        val remapper = remapper()
        val plan = remapper.plan(wrong, match)
        assertTrue(plan.isInPlace)
        remapper.apply(plan)
        assertEquals(1, writes.size)
    }

    @Test
    fun refusesTheTitleItAlreadyIs() = runTest {
        library = listOf(title("wrong", "42"))
        val error = runCatching { remapper().plan(wrong, match) }.exceptionOrNull()
        assertEquals("wrong is already matched to this title.", (error as UserException).text.english)
        assertTrue(writes.isEmpty())
    }
}
