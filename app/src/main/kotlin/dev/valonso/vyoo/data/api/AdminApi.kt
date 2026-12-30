package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.HttpMethod.DELETE
import dev.valonso.vyoo.data.api.HttpMethod.PATCH
import dev.valonso.vyoo.data.api.HttpMethod.POST
import dev.valonso.vyoo.data.api.HttpMethod.PUT
import dev.valonso.vyoo.data.api.KyooHttp.Companion.jsonBody
import dev.valonso.vyoo.data.api.KyooUrl.encodeSegment
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.ApiKey
import dev.valonso.vyoo.data.model.FullVideo
import dev.valonso.vyoo.data.model.GuessedEpisode
import dev.valonso.vyoo.data.model.KyooPermission
import dev.valonso.vyoo.data.model.LibraryTitle
import dev.valonso.vyoo.data.model.LinkTarget
import dev.valonso.vyoo.data.model.LinkedVideo
import dev.valonso.vyoo.data.model.MetadataMatch
import dev.valonso.vyoo.data.model.Page
import dev.valonso.vyoo.data.model.ScanRequest
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.TranscodeStream
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.data.model.VideoMapping
import dev.valonso.vyoo.util.checkForUser
import dev.valonso.vyoo.util.textOf
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Managing the server: titles and their files, scans, running streams, users and API keys. */
@Inject
class AdminApi(private val http: KyooHttp) {

    // --- titles ---

    suspend fun deleteShow(show: Show) =
        http.send<Unit>(DELETE, "/api/${show.kind.resource}/${encodeSegment(show.slug)}")

    suspend fun refreshMetadata(show: Show) =
        http.send<Unit>(POST, "/scanner/${show.kind.resource}/${encodeSegment(show.slug)}/refresh")

    suspend fun searchProviders(kind: ShowKind, query: String): List<MetadataMatch> =
        http.get<Page<MetadataMatch>>("/scanner/${kind.resource}", "query" to query).items

    /** Titles of [kind] in the library that may be [name], and the last ones added. */
    suspend fun libraryTitles(kind: ShowKind, name: String): List<LibraryTitle> {
        val path = "/api/${kind.resource}"
        return http.get<Page<LibraryTitle>>(path, "query" to name, "limit" to 50).items +
            http.get<Page<LibraryTitle>>(path, "sort" to "-createdAt", "limit" to 50).items
    }

    suspend fun libraryTitle(show: Show): LibraryTitle =
        http.get("/api/${show.kind.resource}/${encodeSegment(show.slug)}")

    // --- video files ---

    suspend fun mappedVideos(show: Show): List<VideoMapping> {
        val slug = encodeSegment(show.slug)
        if (!show.isMovie) return http.getAll("/api/series/$slug/videos")
        return http.get<Show>("/api/movies/$slug", "with" to "videos")
            .videos.orEmpty().map { VideoMapping(it.id, it.path ?: it.slug) }
    }

    /** The files of a series with the entries of it they are linked to, along with loose ones of the same name. */
    suspend fun serieVideos(slug: String): List<FullVideo> = http.getAll("/api/series/${encodeSegment(slug)}/videos")

    suspend fun searchVideos(query: String): List<VideoMapping> =
        http.get<Page<VideoMapping>>("/api/videos", "sort" to "path", "limit" to 50, "query" to query).items

    /**
     * Links a video to [selectedSlugs] among [showEntrySlugs], the entries of [show]. Links to other
     * titles are kept.
     */
    suspend fun saveVideoMapping(videoId: String, show: Show, showEntrySlugs: Set<String>, selectedSlugs: Set<String>) {
        val kept = http.get<FullVideo>("/api/videos/${encodeSegment(videoId)}").entries
            .filterNot { it.slug in showEntrySlugs }
            .map { LinkTarget.Entry(it.slug) }
        val selected = selectedSlugs.map { if (show.isMovie) LinkTarget.Movie(it) else LinkTarget.Entry(it) }
        replaceLinks(videoId, kept + selected)
    }

    suspend fun unmatched(query: String, next: String? = null): Page<UnmatchedVideo> =
        http.getPage(next, "/api/videos/unmatched", "limit" to 50, "query" to query.trim().ifEmpty { null })

    /** Links a file to a title already in the library: a movie, or [episodes] of a series. */
    suspend fun linkVideo(video: UnmatchedVideo, show: Show, episodes: List<GuessedEpisode> = video.guess.episodes) {
        val targets = if (show.isSerie) {
            episodes.distinct().mapNotNull { guess -> guess.episode?.let { LinkTarget.Numbered(show.slug, guess.season, it) } }
        } else {
            listOf(LinkTarget.Movie(show.slug))
        }
        checkForUser(targets.isNotEmpty()) { textOf(R.string.choose_an_episode_before_linking_this_file) }
        try {
            replaceLinks(video.id, targets)
        } catch (e: KyooApiException) {
            if (e.statusCode != UNPROCESSABLE || !show.isSerie) throw e
            throw KyooApiException(e.statusCode, textOf(R.string.no_such_episode, show.name))
        }
    }

    /** Links a file to [targets] and nothing else. The server changes nothing if one of them doesn't exist. */
    private suspend fun replaceLinks(videoId: String, targets: List<LinkTarget>) =
        http.send<Unit>(PUT, "/api/videos/link", jsonBody(linkRequest(mapOf(videoId to targets))))

    /** Links files, by id, to more entries. The answer leaves out the targets that don't exist. */
    suspend fun addLinks(links: Map<String, List<LinkTarget>>): List<LinkedVideo> =
        http.send(POST, "/api/videos/link", jsonBody(linkRequest(links)))

    private fun linkRequest(links: Map<String, List<LinkTarget>>) = buildJsonArray {
        links.forEach { (videoId, targets) ->
            addJsonObject {
                put("id", videoId)
                put("for", JsonArray(targets.distinct().map { it.toJson() }))
            }
        }
    }

    private fun LinkTarget.toJson(): JsonObject = buildJsonObject {
        when (val target = this@toJson) {
            is LinkTarget.Movie -> put("movie", target.slug)
            is LinkTarget.Entry -> put("slug", target.slug)
            is LinkTarget.Numbered -> {
                put("serie", target.serie)
                when (target.season) {
                    null -> put("order", target.episode)
                    0 -> put("special", target.episode)
                    else -> {
                        put("season", target.season)
                        put("episode", target.episode)
                    }
                }
            }
        }
    }

    /**
     * Asks the scanner to add a title from a metadata provider, with [videos] linked to it. The request
     * stays in [scanStatus] until it is done, or for good if it failed.
     */
    suspend fun addFromProvider(kind: ShowKind, match: MetadataMatch, videos: List<UnmatchedVideo> = emptyList()): ScanRequest {
        val videoLinks = buildJsonArray {
            videos.forEach { video ->
                addJsonObject {
                    put("id", video.id)
                    putJsonArray("episodes") {
                        video.guess.episodes.forEach { episode ->
                            addJsonObject {
                                put("season", episode.season)
                                put("episode", episode.episode)
                            }
                        }
                    }
                }
            }
        }
        return http.send(POST, "/scanner/${kind.resource}", jsonBody(titleRequest(match, videoLinks)))
    }

    private fun titleRequest(match: MetadataMatch, videos: JsonArray): JsonObject {
        val ids = match.providerIds
        checkForUser(ids.isNotEmpty()) { textOf(R.string.the_selected_title_has_no_provider_ids) }
        return buildJsonObject {
            put("title", match.name)
            put("year", match.year)
            putJsonObject("externalId") { ids.forEach { (provider, id) -> put(provider, id) } }
            put("videos", videos)
        }
    }

    // --- scans and streams ---

    suspend fun scanStatus(): List<ScanRequest> = http.getList("/scanner/scan")

    /** Starts a full scan of the library. */
    suspend fun rescan() = http.send<Unit>(PUT, "/scanner/scan")

    /** Streams the transcoder is serving now. */
    suspend fun streams(): List<TranscodeStream> = http.getList("/api/videos/streams")

    // --- users ---

    suspend fun users(next: String? = null): Page<Account> = http.getPage(next, "/auth/users", "limit" to 50)

    suspend fun verifyUser(id: String): Account = editUserClaims(id, buildJsonObject { put("verified", true) })

    /** Grants every permission, which the web app calls making someone an administrator. */
    suspend fun makeAdmin(id: String): Account = setPermissions(id, KyooPermission.ALL)

    suspend fun setPermissions(id: String, permissions: List<String>): Account =
        editUserClaims(id, claimsWith(permissions))

    private suspend fun editUserClaims(id: String, claims: JsonObject): Account =
        http.send(PATCH, "/auth/users/${encodeSegment(id)}", jsonBody(buildJsonObject { put("claims", claims) }))

    suspend fun deleteUser(id: String) = http.send<Unit>(DELETE, "/auth/users/${encodeSegment(id)}")

    // --- API keys ---

    suspend fun apiKeys(): List<ApiKey> = http.getList("/auth/keys")

    /** Creates a key. The answer holds the token, which the server never shows again. */
    suspend fun createKey(name: String, permissions: List<String>): ApiKey {
        val body = buildJsonObject {
            put("name", name)
            put("claims", claimsWith(permissions))
        }
        return http.send(POST, "/auth/keys", jsonBody(body))
    }

    suspend fun editKey(key: ApiKey, name: String, permissions: List<String>): ApiKey {
        val body = buildJsonObject {
            put("claims", claimsWith(permissions, existing = key.claims))
            if (name != key.name) put("name", name)
        }
        return http.send(PATCH, "/auth/keys/${encodeSegment(key.id)}", jsonBody(body))
    }

    suspend fun deleteKey(id: String) = http.send<Unit>(DELETE, "/auth/keys/${encodeSegment(id)}")

    /** The [existing] claims with their permissions replaced. */
    private fun claimsWith(permissions: List<String>, existing: JsonObject = JsonObject(emptyMap())): JsonObject =
        JsonObject(existing + ("permissions" to JsonArray(permissions.map(::JsonPrimitive))))

    private companion object {
        const val UNPROCESSABLE = 422
    }
}
