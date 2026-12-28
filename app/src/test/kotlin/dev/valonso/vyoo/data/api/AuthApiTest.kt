package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.TestServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AuthApiTest {
    @get:Rule
    val server = TestServer()

    @Test
    fun pollingADeviceCodeTellsPendingExpiredAndApproved() = runTest {
        val answers = ArrayDeque(listOf(428 to "", 200 to """{"token":"new-tv-token"}""", 410 to ""))
        val api = AuthApi(server.http { answers.removeFirst() })
        assertEquals(DevicePollResult.Pending, api.pollDeviceLogin("dev1", "TV"))
        assertEquals(DevicePollResult.Approved("new-tv-token"), api.pollDeviceLogin("dev1", "TV"))
        assertEquals(DevicePollResult.Expired, api.pollDeviceLogin("dev1", "TV"))
    }

    @Test
    fun linksAnSsoProviderAndSignsOutOtherDevices() = runTest {
        val api = AuthApi(
            server.http { if (it.method == "POST") 200 to """{"url":"https://sso.test/authorize?state=abc"}""" else 204 to "" },
        )
        assertEquals("https://sso.test/authorize?state=abc", api.startOidcLink("google", "kyoo://oidc-link"))
        api.finishOidcLink("google", "abc")
        api.revokeOtherSessions()

        assertEquals(
            listOf(
                "POST /sub/auth/oidc/login/google?redirectUrl=kyoo%3A%2F%2Foidc-link",
                "GET /sub/auth/oidc/callback/google?token=abc",
                "DELETE /sub/auth/sessions",
            ),
            server.requests.map { "${it.method} ${it.target}" },
        )
    }

    @Test
    fun parsesCustomHeadersWithoutCommentsBlankLinesOrAuthorization() {
        val raw = """
            # Cloudflare Access: both are needed
            CF-Access-Client-Id: id-123

            CF-Access-Client-Secret: secret:456
            Authorization: Bearer should-not-override
            InvalidLineWithoutColon
        """.trimIndent()
        assertEquals(
            mapOf("CF-Access-Client-Id" to "id-123", "CF-Access-Client-Secret" to "secret:456"),
            parseCustomHeaders(raw),
        )
    }
}
