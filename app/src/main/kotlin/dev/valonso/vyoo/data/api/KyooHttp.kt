package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Page
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.UserError
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.forLog
import dev.valonso.vyoo.util.textOf
import dev.zacsweers.metro.Inject
import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.serializer
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import timber.log.Timber

val KyooJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    isLenient = true
}

class KyooApiException(val statusCode: Int, override val text: UiText) : IOException(text.forLog()), UserError {
    constructor(statusCode: Int, message: String) : this(statusCode, message.asText())
}

enum class HttpMethod { POST, PUT, PATCH, DELETE }

/**
 * Sends requests to a Kyoo server and decodes its answers. The typed endpoints ([AuthApi],
 * [CatalogApi], [VideoApi], [AdminApi]) are built on it.
 *
 * Requests go to the active server; [boundTo] gives a client for another one, as sign-in and
 * background work need. Paths are relative to the server unless absolute, and dynamic segments must
 * go through [KyooUrl.encodeSegment]. Query parameters with a null value are left out.
 */
class KyooHttp(
    private val client: OkHttpClient,
    private val sessionProvider: () -> ServerSession,
) {
    @Inject
    constructor(client: OkHttpClient, sessions: SessionHolder) : this(client, { sessions.current })

    val session: ServerSession get() = sessionProvider()

    fun boundTo(session: ServerSession): KyooHttp = KyooHttp(client) { session }

    fun url(path: String, vararg query: Pair<String, Any?>): HttpUrl {
        val session = session
        if (!session.hasServer) throw KyooApiException(0, textOf(R.string.no_active_server_configured))
        return KyooUrl.resolve(session.baseUrl, path).toHttpUrl().newBuilder().apply {
            query.forEach { (name, value) -> if (value != null) addQueryParameter(name, value.toString()) }
        }.build()
    }

    suspend inline fun <reified T> get(path: String, vararg query: Pair<String, Any?>): T =
        get(url(path, *query), serializer<T>())

    /** One page of a list: the one [next] links to, or else the first. */
    suspend inline fun <reified T> getPage(next: String?, path: String, vararg query: Pair<String, Any?>): Page<T> =
        if (next != null) get(next) else get(path, *query)

    /** Every item of a paged list, following its links. */
    suspend inline fun <reified T> getAll(path: String, vararg query: Pair<String, Any?>): List<T> =
        getAll(url(path, "limit" to FULL_PAGE, *query), serializer<T>())

    /** An endpoint that answers either a bare JSON array or a page of items. */
    suspend inline fun <reified T> getList(path: String): List<T> = getList(path, serializer<T>())

    /** Sends a write. Ask for [Unit] when the answer has no body worth reading. */
    suspend inline fun <reified T> send(
        method: HttpMethod,
        path: String,
        body: RequestBody? = null,
        vararg query: Pair<String, Any?>,
    ): T = send(method, url(path, *query), body, serializer<T>())

    /** Downloads a small resource into memory. */
    suspend fun bytes(path: String, maxBytes: Long = 32L * 1024 * 1024): ByteArray =
        read(request(url(path))) { response ->
            val body = response.requireSuccess().body
            // One byte over the limit is enough to know, whatever Content-Length claims.
            val source = body.source()
            if (body.contentLength() > maxBytes || source.request(maxBytes + 1)) {
                throw IOException("Resource larger than $maxBytes bytes")
            }
            source.readByteArray()
        }

    @PublishedApi
    internal suspend fun <T> get(url: HttpUrl, serializer: KSerializer<T>): T =
        read(request(url)) { it.decode(serializer) }

    @PublishedApi
    internal suspend fun <T> getAll(url: HttpUrl, serializer: KSerializer<T>): List<T> {
        val pageSerializer = Page.serializer(serializer)
        val items = mutableListOf<T>()
        val seen = hashSetOf<HttpUrl>()
        var next: HttpUrl? = url
        while (next != null && seen.size < MAX_PAGES && seen.add(next)) {
            val page = get(next, pageSerializer)
            items += page.items
            next = page.next?.takeIf { page.items.isNotEmpty() }?.let { url(it) }
        }
        return items
    }

    @PublishedApi
    internal suspend fun <T> getList(path: String, serializer: KSerializer<T>): List<T> {
        val element = get(url(path), JsonElement.serializer())
        return if (element is JsonArray) {
            KyooJson.decodeFromJsonElement(ListSerializer(serializer), element)
        } else {
            KyooJson.decodeFromJsonElement(Page.serializer(serializer), element).items
        }
    }

    @PublishedApi
    internal suspend fun <T> send(method: HttpMethod, url: HttpUrl, body: RequestBody?, serializer: KSerializer<T>): T {
        val requestBody = body ?: EMPTY_BODY.takeIf { method != HttpMethod.DELETE }
        // Runs to completion even if the caller is cancelled: leaving a screen must not abort a write
        // that may already have reached the server.
        return withContext(Dispatchers.IO) {
            client.newCall(request(url) { method(method.name, requestBody) }).execute().use { it.decode(serializer) }
        }
    }

    fun request(url: HttpUrl, configure: Request.Builder.() -> Unit = {}): Request =
        Request.Builder().url(url).tag(ServerSession::class.java, session).apply(configure).build()

    /**
     * Runs a read whose result is only useful to a live caller: cancelling the coroutine cancels the
     * OkHttp call, aborting the connection while headers or the body are still being read.
     */
    suspend fun <T> read(request: Request, handle: suspend (Response) -> T): T = withContext(Dispatchers.IO) {
        val call = client.newCall(request)
        coroutineScope {
            val canceller = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
            try {
                call.execute().use { handle(it) }
            } catch (e: IOException) {
                ensureActive()
                throw e
            } finally {
                canceller.cancel()
            }
        }
    }

    /** Decodes straight from the stream: library and episode pages can be hundreds of KB. */
    @OptIn(ExperimentalSerializationApi::class)
    private fun <T> Response.decode(serializer: KSerializer<T>): T {
        requireSuccess()
        @Suppress("UNCHECKED_CAST")
        if (serializer === Unit.serializer()) return Unit as T
        return body.byteStream().use { KyooJson.decodeFromStream(serializer, it) }
    }

    private fun Response.requireSuccess(): Response {
        if (isSuccessful) return this
        val raw = body.string()
        Timber.w("Kyoo HTTP %d %s %s: %s", code, request.method, request.url, raw.take(300))
        val message = runCatching { KyooJson.decodeFromString<ErrorBody>(raw).message }.getOrNull()
        throw KyooApiException(code, message?.takeIf { it.isNotBlank() }?.asText() ?: defaultMessage(code))
    }

    private fun defaultMessage(code: Int): UiText = when (code) {
        401 -> textOf(R.string.session_expired_sign_in_again)
        403 -> textOf(R.string.access_denied)
        404 -> textOf(R.string.not_found_on_server)
        in 500..599 -> textOf(R.string.server_error, code)
        else -> textOf(R.string.request_failed_code, code)
    }

    @Serializable
    private data class ErrorBody(val message: String? = null)

    companion object {
        /** The largest page the API serves. */
        const val FULL_PAGE = 250
        private const val MAX_PAGES = 20
        private val EMPTY_BODY = ByteArray(0).toRequestBody()
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        inline fun <reified T> jsonBody(value: T, json: Json = KyooJson): RequestBody =
            jsonBody(json.encodeToString(value))

        fun jsonBody(encoded: String): RequestBody = encoded.toRequestBody(JSON_MEDIA_TYPE)
    }
}
