package dev.valonso.vyoo.data.model

import androidx.annotation.StringRes
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.followedBy
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// --- unmatched videos and the scanner -------------------------------------------------------

@Serializable
data class UnmatchedVideo(
    val id: String,
    val path: String = "",
    val version: Int? = null,
    val guess: VideoGuess = VideoGuess(),
)

@Serializable
data class VideoGuess(
    val title: String = "",
    val kind: String? = null,
    val episodes: List<GuessedEpisode> = emptyList(),
) {
    /** `S1E2, S?E3`, as the web app lists guessed episodes. */
    fun episodesLabel(): String = episodes.joinToString(", ") { ep ->
        "S${ep.season ?: "?"}E${ep.episode ?: "?"}"
    }
}

/** An episode by its numbers: season 0 holds the specials, and without a season it counts from the first episode. */
@Serializable
data class GuessedEpisode(
    val season: Int? = null,
    val episode: Int? = null,
)

@Serializable
enum class ScanStatus {
    @SerialName("pending") PENDING,
    @SerialName("running") RUNNING,
    @SerialName("failed") FAILED,
}

@Serializable
data class ScanRequest(
    val id: String,
    val title: String = "",
    val status: ScanStatus = ScanStatus.PENDING,
    val error: ScanError? = null,
    val videos: List<String> = emptyList(),
)

@Serializable
data class ScanError(
    val title: String = "",
    val message: String = "",
)

// --- streams --------------------------------------------------------------------------------

@Serializable
data class TranscodeStream(
    val id: String,
    val path: String = "",
    val duration: Double = 0.0,
    val show: Show? = null,
    val entries: List<Entry> = emptyList(),
    val viewers: List<StreamViewer> = emptyList(),
    val videos: List<TranscodeTrack> = emptyList(),
    val audios: List<TranscodeTrack> = emptyList(),
) {
    /** `Show S1 E2` for an episode, the show's name for a movie, else the file. */
    fun title(): UiText {
        val show = show ?: return path.substringAfterLast('/').asText()
        val code = entries.firstOrNull()?.takeIf { show.isSerie }?.displayCode()
        return show.name.asText().followedBy(code, " ")
    }
}

@Serializable
data class StreamViewer(
    val user: Account? = null,
    val progress: Double? = null,
    val video: ViewerTrack? = null,
    val audio: ViewerTrack? = null,
)

@Serializable
data class ViewerTrack(
    val index: Int = 0,
    val quality: String = "",
)

@Serializable
data class TranscodeTrack(
    val index: Int = 0,
    val quality: String = "",
    val heads: List<TranscodeHead> = emptyList(),
)

@Serializable
data class TranscodeHead(
    val start: Double = 0.0,
    val end: Double = 0.0,
    val isRunning: Boolean = false,
)

// --- API keys -------------------------------------------------------------------------------

@Serializable
enum class ApiKeyKind(@param:StringRes val label: Int) {
    @SerialName("custom") CUSTOM(R.string.key_kind_custom),
    @SerialName("env") ENV(R.string.key_kind_env),
    @SerialName("lazy") LAZY(R.string.key_kind_lazy),
}

@Serializable
data class ApiKey(
    val id: String,
    val name: String,
    /** Spelled so by the server. */
    val createAt: String? = null,
    val lastUsed: String? = null,
    val claims: JsonObject = JsonObject(emptyMap()),
    val kind: ApiKeyKind = ApiKeyKind.CUSTOM,
    /** Only in the answer to a creation. */
    val token: String? = null,
) {
    val permissions: List<String> get() = permissionsOf(claims)

    /** Environment keys and unclaimed lazy keys live outside the database. */
    val isStored: Boolean get() = isRealDate(createAt)

    /** Keys defined in the server's environment can't be edited. */
    val readOnly: Boolean get() = kind != ApiKeyKind.CUSTOM

    /** Why a key can't be edited, if it can't. */
    @get:StringRes
    val origin: Int?
        get() = when {
            kind == ApiKeyKind.ENV -> R.string.defined_via_environment_variables
            kind == ApiKeyKind.LAZY && isStored -> R.string.key_origin_claimed
            kind == ApiKeyKind.LAZY -> R.string.key_origin_unclaimed
            else -> null
        }

    companion object {
        /** Key names may only hold ASCII letters. */
        fun sanitizeName(input: String): String = input.filter { it in 'a'..'z' || it in 'A'..'Z' }
    }
}

/** Whether a server timestamp is a real one. Keys the server does not store carry year 1. */
fun isRealDate(iso: String?): Boolean = parseDate(iso) != null

/** A server timestamp such as `2025-03-29T18:20:05.267Z` as the user writes dates, in their time zone. */
fun shortDate(iso: String?, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String? =
    parseDate(iso)?.let {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(zone).format(it)
    }

private fun parseDate(iso: String?): Instant? =
    iso?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }?.takeIf { it.year > 1 }?.toInstant()

// --- matching files to titles ---------------------------------------------------------------

/** A title offered by a metadata provider. */
@Serializable
data class MetadataMatch(
    val id: String = "",
    val name: String,
    val airDate: String? = null,
    val startAir: String? = null,
    /** An absolute provider URL, not a Kyoo image id. */
    val poster: String? = null,
    val externalId: Map<String, List<MetadataProviderId>> = emptyMap(),
) {
    val year: Int? get() = (airDate ?: startAir)?.take(4)?.toIntOrNull()

    /** This title's id with each provider that knows it, as the scanner takes them. */
    val providerIds: Map<String, String>
        get() = externalId.mapNotNull { (provider, ids) -> ids.firstOrNull()?.let { provider to it.dataId } }.toMap()
}

@Serializable
data class MetadataProviderId(val dataId: String)

/** A title in the library, with its id at each metadata provider. */
@Serializable
data class LibraryTitle(
    val id: String,
    val slug: String,
    val name: String = "",
    val externalId: Map<String, List<MetadataProviderId>> = emptyMap(),
) {
    fun isSameAs(match: MetadataMatch): Boolean =
        match.providerIds.any { (provider, id) -> externalId[provider].orEmpty().any { it.dataId == id } }
}

/** What a video file is linked to. */
sealed interface LinkTarget {
    data class Movie(val slug: String) : LinkTarget

    /** An entry of any title: an episode, a special, or a movie that is part of a series. */
    data class Entry(val slug: String) : LinkTarget

    /** An episode by its numbers, as [GuessedEpisode] has them. */
    data class Numbered(val serie: String, val season: Int?, val episode: Int) : LinkTarget
}

/** A file and the entries just linked to it. */
@Serializable
data class LinkedVideo(val id: String, val entries: List<Entry> = emptyList()) {
    @Serializable
    data class Entry(val slug: String)
}

/** What an unmatched file can be linked to. */
sealed interface MatchCandidate {
    /** A title already in the library. */
    data class InLibrary(val show: Show) : MatchCandidate

    /** A title the scanner would add. */
    data class FromProvider(val kind: ShowKind, val match: MetadataMatch) : MatchCandidate
}

/** A video file and the path it is stored at on the server. */
@Serializable
data class VideoMapping(val id: String, val path: String)
