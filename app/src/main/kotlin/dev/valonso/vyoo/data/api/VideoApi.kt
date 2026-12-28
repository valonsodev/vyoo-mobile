package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.data.api.HttpMethod.POST
import dev.valonso.vyoo.data.api.KyooHttp.Companion.jsonBody
import dev.valonso.vyoo.data.api.KyooUrl.encodeSegment
import dev.valonso.vyoo.data.model.FullVideo
import dev.valonso.vyoo.data.model.HistoryItem
import dev.valonso.vyoo.data.model.VideoInfo
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.Json

/** Playing videos: their streams, what is known about their files, and reporting progress. */
@Inject
class VideoApi(private val http: KyooHttp) {

    suspend fun video(slug: String): FullVideo =
        http.get("/api/videos/${encodeSegment(slug)}", "with" to "next,previous,show")

    suspend fun info(slug: String): VideoInfo = http.get("/api/videos/${encodeSegment(slug)}/info")

    /** Asks the server to warm a video (typically the next episode) ahead of playback. */
    suspend fun prepare(slug: String) = http.get<Unit>("/api/videos/${encodeSegment(slug)}/prepare")

    suspend fun reportHistory(items: List<HistoryItem>) {
        if (items.isEmpty() || !http.session.isSignedIn) return
        http.send<Unit>(POST, "/api/profiles/me/history", jsonBody(items, HISTORY_JSON))
    }

    suspend fun bytes(path: String, maxBytes: Long = 32L * 1024 * 1024): ByteArray = http.bytes(path, maxBytes)

    fun thumbnailsPath(slug: String): String = "/api/videos/${encodeSegment(slug)}/thumbnails.vtt"

    // --- stream URLs ---

    fun directPlayUrl(slug: String, clientId: String? = null): String =
        http.url("/api/videos/${encodeSegment(slug)}/direct", "clientId" to clientId).toString()

    fun hlsMasterUrl(slug: String, clientId: String): String =
        http.url("/api/videos/${encodeSegment(slug)}/master.m3u8", "clientId" to clientId).toString()

    fun resolveUrl(path: String): String = http.url(path).toString()

    private companion object {
        /** The history endpoint rejects items whose null keys are left out. */
        val HISTORY_JSON = Json {
            encodeDefaults = true
            explicitNulls = true
        }
    }
}
