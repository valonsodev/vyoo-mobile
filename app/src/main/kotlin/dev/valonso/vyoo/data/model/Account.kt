package dev.valonso.vyoo.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class OidcProvider(
    val name: String = "",
    val logo: String? = null,
)

@Serializable
data class ServerAuthInfo(
    val allowGuests: Boolean = false,
    val allowRegister: Boolean = false,
    val oidc: Map<String, OidcProvider> = emptyMap(),
)

@Serializable
data class SessionResponse(
    val token: String,
)

@Serializable
data class DeviceLoginResponse(
    val deviceCode: String,
    val userCode: String,
    val expiresIn: Long = 600,
    val interval: Long = 5,
) {
    fun formattedUserCode(): String =
        if (userCode.length == 8) "${userCode.substring(0, 4)}-${userCode.substring(4)}" else userCode
}

@Serializable
data class DeviceApproveResponse(
    val device: String? = null,
)

@Serializable
data class Account(
    val id: String,
    val username: String,
    val email: String = "",
    val hasPassword: Boolean = true,
    val lastSeen: String? = null,
    // Kept as raw JSON: settings are written back whole, so keys this client doesn't know survive.
    val claims: JsonObject? = null,
    val oidc: Map<String, OidcLink> = emptyMap(),
) {
    val permissions: Set<String>
        get() = permissionsOf(claims).toSet()

    fun can(permission: String): Boolean = permission in permissions

    /** The web app's definition of an administrator. */
    val isAdmin: Boolean get() = can(KyooPermission.USERS_WRITE)

    /** Accounts are verified unless the claim says otherwise. */
    val verified: Boolean
        get() = (claims?.get("verified") as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true

    val settings: JsonObject?
        get() = claims?.get("settings") as? JsonObject
}

/** The permission names in an account's or API key's claims. */
fun permissionsOf(claims: JsonObject?): List<String> =
    (claims?.get("permissions") as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }

/** A signed-in device, as `/auth/users/me/sessions` lists it. */
@Serializable
data class AccountSession(
    val id: String,
    val lastUsed: String? = null,
    val device: String? = null,
    val current: Boolean = false,
)

@Serializable
data class OidcLink(
    val id: String? = null,
    val username: String? = null,
)

/** The page of an SSO provider that links it to an account. */
@Serializable
data class OidcLinkUrl(val url: String)

/** Permission names the auth service puts in `claims.permissions`. */
object KyooPermission {
    const val USERS_READ = "users.read"
    const val USERS_WRITE = "users.write"
    const val USERS_DELETE = "users.delete"
    const val APIKEYS_READ = "apikeys.read"
    const val APIKEYS_WRITE = "apikeys.write"
    const val CORE_READ = "core.read"
    const val CORE_WRITE = "core.write"
    const val CORE_PLAY = "core.play"
    const val SCANNER_TRIGGER = "scanner.trigger"
    const val SCANNER_GUESS = "scanner.guess"
    const val SCANNER_SEARCH = "scanner.search"
    const val SCANNER_ADD = "scanner.add"

    /** Every permission, in the order the web app lists them. Granting all of them makes an administrator. */
    val ALL = listOf(
        USERS_READ, USERS_WRITE, USERS_DELETE,
        APIKEYS_READ, APIKEYS_WRITE,
        CORE_READ, CORE_WRITE, CORE_PLAY,
        SCANNER_TRIGGER, SCANNER_GUESS, SCANNER_SEARCH, SCANNER_ADD,
    )
}
