package dev.valonso.vyoo.data.api

import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import okhttp3.HttpUrl

object KyooUrl {
    private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    /**
     * Normalizes a user-entered server URL:
     * - Trims whitespace
     * - Defaults bare host[:port] to https:// unless localhost/IP/port-80 looks local (then http://)
     * - Preserves reverse-proxy subpaths (e.g. https://example.com/kyoo)
     * - Strips trailing slash, query, fragment, and embedded userinfo
     */
    fun normalizeServerUrl(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Enter a server address." }
        val withScheme = if (trimmed.contains("://")) {
            trimmed
        } else {
            val host = trimmed.substringBefore('/').substringBefore(':')
            val isLocal = host == "localhost" ||
                host.endsWith(".local") ||
                host.endsWith(".lan") ||
                host.matches(IPV4) ||
                trimmed.contains(':')
            if (isLocal) "http://$trimmed" else "https://$trimmed"
        }
        val uri = try {
            URI(withScheme)
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException("Invalid server URL: ${e.message}", e)
        }
        val scheme = uri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") { "Server URL must start with http:// or https://." }
        require(!uri.host.isNullOrBlank()) { "Server URL must include a host name or IP address." }
        require(uri.userInfo == null) { "Do not include credentials in the server URL." }
        val cleanPath = (uri.rawPath ?: "").trimEnd('/')
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        return "$scheme://${uri.host}$portPart$cleanPath"
    }

    /**
     * Resolves an API path (e.g. "/api/shows" or "/video/abc/subtitle/0.ass" or an absolute URL)
     * against a normalized server base URL while preserving reverse-proxy subpaths.
     */
    fun resolve(serverBaseUrl: String, pathOrUrl: String): String {
        if (pathOrUrl.startsWith("http://", ignoreCase = true) ||
            pathOrUrl.startsWith("https://", ignoreCase = true)
        ) {
            return pathOrUrl
        }
        val base = serverBaseUrl.trimEnd('/')
        val rel = pathOrUrl.trimStart('/')
        return "$base/$rel"
    }

    fun host(url: String): String? = runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() }

    /** Exact origin comparison (scheme + host + effective port) to prevent leaking tokens cross-origin. */
    fun sameOrigin(a: HttpUrl, b: HttpUrl): Boolean =
        a.scheme == b.scheme && a.host == b.host && a.port == b.port

    fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
}
