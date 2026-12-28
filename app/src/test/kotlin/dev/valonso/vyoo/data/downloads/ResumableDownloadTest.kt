package dev.valonso.vyoo.data.downloads

import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.data.api.KyooApiException
import dev.valonso.vyoo.data.api.KyooHttp
import java.io.File
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ResumableDownloadTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val folder = TemporaryFolder()

    private val target by lazy { File(folder.root, "video.mkv") }
    private val part by lazy { File(folder.root, "video.mkv.part") }
    private val etag by lazy { File(folder.root, "video.mkv.part.etag") }
    private val converting = mutableListOf<Double>()

    private suspend fun download(vararg answers: MockResponse): Long {
        val queue = ArrayDeque(answers.toList())
        server.answer = { queue.removeFirst() }
        val http = KyooHttp(OkHttpClient()) { server.session }
        return ResumableDownload(http, target)
            .run(http.url("/video"), onConverting = { converting += it.progress }, onProgress = { _, _ -> })
    }

    private fun answer(code: Int, body: String = "", vararg headers: String) =
        MockResponse(code = code, body = body, headers = headersOf(*headers))

    @Test
    fun resumesWhatItHasOfTheSameFile() = runTest {
        part.writeText("hello ")
        etag.writeText("\"v1\"")
        assertEquals(11, download(answer(206, "world")))
        assertEquals("bytes=6-", server.requests.single().headers["Range"])
        assertEquals("\"v1\"", server.requests.single().headers["If-Range"])
        assertEquals("hello world", target.readText())
        assertFalse(part.exists() || etag.exists())
    }

    @Test
    fun startsOverWhenTheFileChanged() = runTest {
        part.writeText("old")
        download(answer(200, "new file"))
        assertEquals("new file", target.readText())
    }

    @Test
    fun startsOverWhenWhatItHasDoesNotFit() = runTest {
        part.writeText("more than there is")
        download(answer(416), answer(200, "short"))
        assertEquals(null, server.requests[1].headers["Range"])
        assertEquals("short", target.readText())
    }

    @Test
    fun waitsForTheServerToConvertTheFile() = runTest {
        download(
            answer(202, """{"progress":10.0}""", "Retry-After", "1"),
            answer(202, """{"progress":60.5,"retryAfter":1}"""),
            answer(200, "converted"),
        )
        assertEquals(listOf(10.0, 60.5), converting)
        assertEquals("converted", target.readText())
    }

    @Test
    fun tellsWhyTheConversionFailed() = runTest {
        val failure = runCatching {
            download(answer(500, """{"error":"ffmpeg log\nNo space left\n"}""", "Content-Type", "application/json"))
        }.exceptionOrNull()
        assertTrue(failure is KyooApiException)
        assertEquals("No space left", failure?.message)
        assertFalse(target.exists())
    }
}
