package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.util.UserException
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KyooUrlTest {
    @Test
    fun normalizeServerUrl_handlesSchemesSubpathsAndLocalHosts() {
        assertEquals("https://kyoo.example.com", KyooUrl.normalizeServerUrl("kyoo.example.com"))
        assertEquals("https://kyoo.example.com/media", KyooUrl.normalizeServerUrl("https://kyoo.example.com/media/"))
        assertEquals("http://192.168.1.25:8901", KyooUrl.normalizeServerUrl("192.168.1.25:8901/"))
        assertEquals("http://localhost:8901", KyooUrl.normalizeServerUrl("localhost:8901"))
        assertEquals("http://kyoo.lan/sub", KyooUrl.normalizeServerUrl("kyoo.lan/sub/"))
    }

    @Test(expected = UserException::class)
    fun normalizeServerUrl_rejectsEmbeddedCredentials() {
        KyooUrl.normalizeServerUrl("https://user:pass@kyoo.example.com")
    }

    @Test(expected = UserException::class)
    fun normalizeServerUrl_rejectsNonHttpScheme() {
        KyooUrl.normalizeServerUrl("ftp://kyoo.example.com")
    }

    @Test
    fun resolveAndSameOrigin_preserveSubpathAndCheckPorts() {
        assertEquals(
            "https://host.example/kyoo/api/shows",
            KyooUrl.resolve("https://host.example/kyoo", "/api/shows"),
        )
        assertEquals(
            "https://host.example/kyoo/settings#:~:text=Login%20a%20TV",
            KyooUrl.resolve("https://host.example/kyoo", "/settings#:~:text=Login%20a%20TV"),
        )
        assertEquals(
            "https://other.example/img.jpg",
            KyooUrl.resolve("https://host.example/kyoo", "https://other.example/img.jpg"),
        )
        assertTrue(KyooUrl.sameOrigin("https://host.example/kyoo".toHttpUrl(), "https://host.example:443/video/abc".toHttpUrl()))
        assertTrue(KyooUrl.sameOrigin("http://10.0.0.2:8901/api".toHttpUrl(), "http://10.0.0.2:8901/video/1".toHttpUrl()))
        assertFalse(KyooUrl.sameOrigin("http://10.0.0.2:8901/api".toHttpUrl(), "http://10.0.0.2:8902/video/1".toHttpUrl()))
        assertFalse(KyooUrl.sameOrigin("https://host.example".toHttpUrl(), "http://host.example".toHttpUrl()))
    }
}
