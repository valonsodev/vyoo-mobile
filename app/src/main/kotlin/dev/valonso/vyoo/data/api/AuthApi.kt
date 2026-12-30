package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.HttpMethod.DELETE
import dev.valonso.vyoo.data.api.HttpMethod.PATCH
import dev.valonso.vyoo.data.api.HttpMethod.POST
import dev.valonso.vyoo.data.api.KyooHttp.Companion.jsonBody
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.AccountSession
import dev.valonso.vyoo.data.model.DeviceApproveResponse
import dev.valonso.vyoo.data.model.DeviceLoginResponse
import dev.valonso.vyoo.data.model.OidcLinkUrl
import dev.valonso.vyoo.data.model.ServerAuthInfo
import dev.valonso.vyoo.data.model.SessionResponse
import dev.valonso.vyoo.util.textOf
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

sealed interface DevicePollResult {
    data object Pending : DevicePollResult
    data object Expired : DevicePollResult
    data class Approved(val token: String) : DevicePollResult
}

/** Signing in, and the signed-in account and its sessions. */
@Inject
class AuthApi(private val http: KyooHttp) {

    /** This API on another server, or before its session is saved. */
    fun boundTo(session: ServerSession) = AuthApi(http.boundTo(session))

    suspend fun serverInfo(): ServerAuthInfo = http.get("/auth/info")

    // --- signing in ---

    /** Signs in and returns the session's token. */
    suspend fun login(login: String, password: String, deviceName: String): String {
        val body = buildJsonObject {
            put("login", login)
            put("password", password)
        }
        try {
            return http.send<SessionResponse>(POST, "/auth/sessions", jsonBody(body), "device" to deviceName).token
        } catch (e: KyooApiException) {
            throw KyooApiException(
                e.statusCode,
                when (e.statusCode) {
                    403 -> textOf(R.string.incorrect_password)
                    404 -> textOf(R.string.no_account_matches, login)
                    422 -> textOf(R.string.this_account_uses_sso_oidc_sign_in)
                    else -> e.text
                },
            )
        }
    }

    suspend fun register(email: String, username: String, password: String, deviceName: String): String {
        val body = buildJsonObject {
            put("email", email)
            put("username", username)
            put("password", password)
        }
        http.send<Unit>(POST, "/auth/users", jsonBody(body), "device" to deviceName)
        return login(username, password, deviceName)
    }

    suspend fun startDeviceLogin(deviceName: String): DeviceLoginResponse =
        http.send(POST, "/auth/device", null, "device" to deviceName)

    suspend fun pollDeviceLogin(deviceCode: String, deviceName: String): DevicePollResult {
        val body = buildJsonObject { put("deviceCode", deviceCode) }
        return try {
            DevicePollResult.Approved(
                http.send<SessionResponse>(DELETE, "/auth/device", jsonBody(body), "device" to deviceName).token,
            )
        } catch (e: KyooApiException) {
            when (e.statusCode) {
                428 -> DevicePollResult.Pending
                410 -> DevicePollResult.Expired
                else -> throw e
            }
        }
    }

    /** Signs in the device showing [code], in the server's `ABCD-1234` form. */
    suspend fun approveDeviceCode(code: String): DeviceApproveResponse =
        http.send(PATCH, "/auth/device", jsonBody(buildJsonObject { put("code", code) }))

    suspend fun logout() = http.send<Unit>(DELETE, "/auth/sessions/current")

    // --- the account ---

    suspend fun me(): Account = http.get("/auth/users/me")

    suspend fun editMe(changes: JsonObject): Account = http.send(PATCH, "/auth/users/me", jsonBody(changes))

    suspend fun deleteMe() = http.send<Unit>(DELETE, "/auth/users/me")

    suspend fun changePassword(old: String?, new: String) = http.send<Unit>(
        PATCH,
        "/auth/users/me/password",
        jsonBody(
            buildJsonObject {
                put("oldPassword", old)
                put("newPassword", new)
            },
        ),
    )

    /** Uploads a profile picture (the server takes up to 5 MB). */
    suspend fun uploadLogo(bytes: ByteArray, mimeType: String) {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("logo", "logo", bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        http.send<Unit>(POST, "/auth/users/me/logo", body)
    }

    suspend fun deleteLogo() = http.send<Unit>(DELETE, "/auth/users/me/logo")

    /** Unlinks an SSO provider; the account must keep a password or another provider to sign in. */
    suspend fun unlinkOidc(provider: String) =
        http.send<Unit>(DELETE, "/auth/oidc/login/${KyooUrl.encodeSegment(provider)}")

    /**
     * Starts linking an SSO provider to the account and returns the provider's page to sign in on. It
     * ends up at [redirectUrl], with the token that [finishOidcLink] takes.
     */
    suspend fun startOidcLink(provider: String, redirectUrl: String): String = http.send<OidcLinkUrl>(
        POST,
        "/auth/oidc/login/${KyooUrl.encodeSegment(provider)}",
        null,
        "redirectUrl" to redirectUrl,
    ).url

    suspend fun finishOidcLink(provider: String, token: String) =
        http.get<Unit>("/auth/oidc/callback/${KyooUrl.encodeSegment(provider)}", "token" to token)

    suspend fun sessions(): List<AccountSession> = http.getList("/auth/users/me/sessions")

    suspend fun revokeSession(id: String) = http.send<Unit>(DELETE, "/auth/sessions/${KyooUrl.encodeSegment(id)}")

    /** Signs out every device but this one. */
    suspend fun revokeOtherSessions() = http.send<Unit>(DELETE, "/auth/sessions")
}
