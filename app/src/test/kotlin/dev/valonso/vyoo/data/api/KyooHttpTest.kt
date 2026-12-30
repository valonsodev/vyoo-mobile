package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.TestSession
import dev.valonso.vyoo.english
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KyooHttpTest {
    @get:Rule
    val server = TestServer()

    @Test
    fun cancelingAReadAbortsItsRequest() = runBlocking {
        val started = CompletableDeferred<Call>()
        val canceled = CountDownLatch(1)
        val client = OkHttpClient.Builder()
            .eventListener(object : EventListener() {
                override fun canceled(call: Call) = canceled.countDown()
            })
            .addInterceptor { chain ->
                started.complete(chain.call())
                canceled.await(5, TimeUnit.SECONDS)
                throw IOException("Test response withheld")
            }
            .build()
        val http = KyooHttp(client) { TestSession }

        withTimeout(5_000) {
            val request = launch { http.get<Unit>("/api/shows") }
            val call = started.await()
            request.cancelAndJoin()
            assertTrue(call.isCanceled())
        }
    }

    @Test
    fun saysWhatTheServerSaidWentWrong() {
        fun failure(code: Int, body: String) = assertThrows(KyooApiException::class.java) {
            runBlocking { server.http { code to body }.get<Unit>("/x") }
        }
        assertEquals("Title is locked", failure(409, """{"status":409,"message":"Title is locked"}""").message)
        assertEquals("Not found on server.", failure(404, "<html>").text.english)
        assertEquals(502, failure(502, "").statusCode)
    }

    @Test
    fun refusesResourcesOverTheLimit() = runTest {
        val http = server.http { 200 to "12345" }
        assertEquals("12345", http.bytes("/f", maxBytes = 5).decodeToString())
        assertTrue(runCatching { http.bytes("/f", maxBytes = 4) }.exceptionOrNull() is IOException)
    }
}
