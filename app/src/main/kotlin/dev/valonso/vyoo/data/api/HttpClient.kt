package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.BuildConfig
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

/**
 * Adds the server's Bearer token and custom headers to the requests that go to its own origin (scheme,
 * host and port). As a network interceptor it sees each redirect as a request of its own, so those
 * secrets never follow one that leads elsewhere.
 *
 * A request tagged with a [ServerSession] uses it; others (Coil, ExoPlayer) use the active one.
 */
internal class SessionAuthInterceptor(private val sessions: SessionHolder) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = request.tag(ServerSession::class.java) ?: sessions.current
        val base = session.baseHttpUrl
        if (base == null || !KyooUrl.sameOrigin(base, request.url)) return chain.proceed(request)
        val authenticated = request.newBuilder().apply {
            session.customHeaders.forEach { (name, value) -> header(name, value) }
            if (session.isSignedIn) header("Authorization", "Bearer ${session.token}")
        }
        return chain.proceed(authenticated.build())
    }
}

/** Says what the app is and the language it is in, for the server to answer in it. */
private val clientInfo = Interceptor { chain ->
    val language = Locale.getDefault().language.ifBlank { "en" }
    chain.proceed(
        chain.request().newBuilder()
            .header("User-Agent", "vyoo-mobile/${BuildConfig.VERSION_NAME}")
            .header("Accept-Language", if (language == "en") "en, *" else "$language, en, *")
            .build(),
    )
}

fun createHttpClient(sessions: SessionHolder): OkHttpClient =
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(clientInfo)
        .addNetworkInterceptor(SessionAuthInterceptor(sessions))
        .build()
