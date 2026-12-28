package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.TestServer
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import okhttp3.Headers.Companion.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class HttpClientTest {
    @get:Rule
    val server = TestServer()

    /** Another origin: the same machine, but another port. */
    @get:Rule
    val elsewhere = TestServer()

    private val session = server.session.copy(customHeaders = mapOf("CF-Access-Client-Id" to "cf-id"))
    private val sessions = SessionHolder().apply { set(session) }
    private val http = KyooHttp(createHttpClient(sessions), sessions)

    private fun redirect(code: Int, location: String) = MockResponse(code = code, headers = headersOf("Location", location))

    @Test
    fun redirectsKeepTheSecretsOnTheServerOnly() = runTest {
        server.answer = { request ->
            if (request.url.encodedPath == "/sub/api/videos/ep1/direct") {
                redirect(302, "/sub/video/ep1/direct")
            } else {
                redirect(302, "${elsewhere.session.baseUrl}/file.mkv")
            }
        }
        elsewhere.answer = { MockResponse(code = 200, body = "video") }

        assertEquals("video", http.bytes("/api/videos/ep1/direct").decodeToString())

        assertEquals(2, server.requests.size)
        server.requests.forEach {
            assertEquals("Bearer tok", it.headers["Authorization"])
            assertEquals("cf-id", it.headers["CF-Access-Client-Id"])
        }
        val outside = elsewhere.requests.single()
        assertNull(outside.headers["Authorization"])
        assertNull(outside.headers["CF-Access-Client-Id"])
    }

    @Test
    fun aRedirectFromElsewhereBackToTheServerIsAuthenticatedAgain() = runTest {
        elsewhere.answer = { redirect(307, "${server.session.baseUrl}/image") }
        server.answer = { MockResponse(code = 200, body = "image") }

        assertEquals("image", http.bytes("${elsewhere.session.baseUrl}/image").decodeToString())
        assertNull(elsewhere.requests.single().headers["Authorization"])
        assertEquals("Bearer tok", server.requests.single().headers["Authorization"])
    }

    /** A request belongs to the session it was built with, whatever server is active when it goes out. */
    @Test
    fun authenticatesWithItsOwnSessionAndNotTheActiveOne() = runTest {
        server.answer = { MockResponse(code = 200, body = "[]") }
        http.getList<String>("/a")
        http.boundTo(session.copy(token = "other")).getList<String>("/a")
        assertEquals(listOf("Bearer tok", "Bearer other"), server.requests.map { it.headers["Authorization"] })
    }

    @Test
    fun aUsersOwnAuthorizationHeaderNeverReplacesTheToken() = runTest {
        sessions.set(session.copy(customHeaders = mapOf("Authorization" to "Basic x")))
        server.answer = { MockResponse(code = 200, body = "[]") }
        http.getList<String>("/a")
        assertEquals("Bearer tok", server.requests.single().headers["Authorization"])
    }
}
