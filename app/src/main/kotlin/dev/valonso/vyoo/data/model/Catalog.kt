package dev.valonso.vyoo.data.model

import androidx.annotation.StringRes
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.followedBy
import dev.valonso.vyoo.util.formatTimeLeft
import dev.valonso.vyoo.util.textOf
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ShowKind(val apiValue: String, /** The path segment the API files titles of this kind under. */ val resource: String) {
    @SerialName("movie") MOVIE("movie", "movies"),
    @SerialName("serie") SERIE("serie", "series"),
    @SerialName("collection") COLLECTION("collection", "collections"),
}

@Serializable
enum class EntryKind {
    @SerialName("episode") EPISODE,
    @SerialName("special") SPECIAL,
    @SerialName("movie") MOVIE,
}

@Serializable
enum class WatchStatusValue(val apiValue: String, @param:StringRes val label: Int) {
    @SerialName("watching") WATCHING("watching", R.string.watching),
    @SerialName("completed") COMPLETED("completed", R.string.completed),
    @SerialName("planned") PLANNED("planned", R.string.plan_to_watch),
    @SerialName("rewatching") REWATCHING("rewatching", R.string.rewatching),
    @SerialName("dropped") DROPPED("dropped", R.string.dropped),
}

@Serializable
enum class AiringStatus(val apiValue: String, @param:StringRes val label: Int) {
    @SerialName("airing") AIRING("airing", R.string.airing),
    @SerialName("finished") FINISHED("finished", R.string.finished),
    @SerialName("planned") PLANNED("planned", R.string.planned),
}

@Serializable
data class KImage(
    val id: String,
)

@Serializable
data class OriginalMetadata(
    val name: String? = null,
    val latinName: String? = null,
    val language: String? = null,
    val poster: KImage? = null,
    val thumbnail: KImage? = null,
    val banner: KImage? = null,
    val logo: KImage? = null,
    val backdrop: KImage? = null,
)

@Serializable
data class WatchStatus(
    val status: WatchStatusValue? = null,
    val percent: Double? = null,
)

@Serializable
data class EmbeddedVideo(
    val id: String,
    val slug: String,
    val path: String? = null,
    val rendering: String? = null,
)

@Serializable
data class Studio(
    val id: String = "",
    val slug: String,
    val name: String,
    val logo: KImage? = null,
)

@Serializable
data class CollectionRef(
    val id: String = "",
    val slug: String,
    val name: String,
    val description: String? = null,
    val thumbnail: KImage? = null,
    val backdrop: KImage? = null,
    val poster: KImage? = null,
) {
    fun bestBackdrop(): KImage? = backdrop ?: thumbnail ?: poster
}

@Serializable
data class StaffMember(
    val id: String = "",
    val slug: String,
    val name: String,
    val latinName: String? = null,
    val image: KImage? = null,
)

@Serializable
data class CharacterInfo(
    val name: String? = null,
    val latinName: String? = null,
    val image: KImage? = null,
)

@Serializable
data class StaffRole(
    val kind: String = "",
    val order: Int = 0,
    val character: CharacterInfo? = null,
    val staff: StaffMember,
)

/** One credit on a person's page (`/api/staff/{slug}/roles`). */
@Serializable
data class PersonRole(
    val id: String = "",
    val kind: String = "",
    val character: CharacterInfo? = null,
    val show: Show,
)

/** A trailer, opening, interview or behind-the-scenes clip attached to a series. */
@Serializable
data class Extra(
    val id: String,
    val slug: String,
    val kind: String = "",
    val name: String = "",
    val runtime: Double? = null,
    val thumbnail: KImage? = null,
    val progress: Progress? = null,
) {
    @StringRes
    fun kindLabel(): Int = when (kind.lowercase(Locale.ROOT)) {
        "trailer" -> R.string.trailer
        "interview" -> R.string.interview
        "behind-the-scene" -> R.string.behind_the_scenes
        "deleted-scene" -> R.string.deleted_scene
        "blooper" -> R.string.bloopers
        else -> R.string.extra
    }
}

@Serializable
data class Show(
    val kind: ShowKind,
    val id: String,
    val slug: String,
    val name: String,
    val description: String? = null,
    val tagline: String? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val status: AiringStatus? = null,
    val rating: Map<String, Int> = emptyMap(),
    val runtime: Double? = null,
    val airDate: String? = null,
    val startAir: String? = null,
    val endAir: String? = null,
    val poster: KImage? = null,
    val thumbnail: KImage? = null,
    val banner: KImage? = null,
    val logo: KImage? = null,
    val backdrop: KImage? = null,
    val trailerUrl: String? = null,
    val original: OriginalMetadata? = null,
    val watchStatus: WatchStatus? = null,
    val videos: List<EmbeddedVideo>? = null,
    val studios: List<Studio>? = null,
    val collection: CollectionRef? = null,
    val firstEntry: Entry? = null,
    val nextEntry: Entry? = null,
    /** The first title of a collection that can be played, by release date. */
    val firstShow: Show? = null,
    val entriesCount: Int? = null,
    val availableCount: Int? = null,
    val isAvailable: Boolean? = null,
) {
    val isMovie: Boolean get() = kind == ShowKind.MOVIE
    val isSerie: Boolean get() = kind == ShowKind.SERIE
    val isCollection: Boolean get() = kind == ShowKind.COLLECTION

    fun bestPoster(preferOriginal: Boolean): KImage? = pick(preferOriginal, original?.poster, poster)

    fun bestBackdrop(preferOriginal: Boolean): KImage? =
        pick(preferOriginal, original?.backdrop, backdrop)
            ?: pick(preferOriginal, original?.thumbnail, thumbnail)
            ?: banner
            ?: original?.banner
            ?: bestPoster(preferOriginal)

    private fun pick(preferOriginal: Boolean, original: KImage?, localized: KImage?): KImage? =
        if (preferOriginal) original ?: localized else localized ?: original

    fun yearLabel(): String? {
        val start = (startAir ?: airDate)?.take(4)?.takeIf { it.length == 4 }
        val end = endAir?.take(4)?.takeIf { it.length == 4 }
        return when {
            start == null -> null
            isSerie && status == AiringStatus.AIRING -> "$start –"
            isSerie && end != null && end != start -> "$start – $end"
            else -> start
        }
    }

    fun bestLogo(preferOriginal: Boolean): KImage? = pick(preferOriginal, original?.logo, logo)

    fun topRatingOutOfTen(): String? {
        val score = rating["themoviedatabase"]
            ?: rating["imdb"]
            ?: rating.values.firstOrNull()
            ?: return null
        if (score <= 0) return null
        return String.format(Locale.getDefault(), "%.1f", score / 10.0)
    }

    fun playableVideoSlug(): String? = when (kind) {
        ShowKind.MOVIE -> videos?.firstOrNull()?.slug
        ShowKind.SERIE -> nextEntry?.playableVideoSlug() ?: firstEntry?.playableVideoSlug()
        ShowKind.COLLECTION -> firstShow?.playableVideoSlug()
    }
}

@Serializable
data class Progress(
    val percent: Double? = null,
    val time: Double? = null,
    val videoId: String? = null,
    val playedDate: String? = null,
) {
    val resumeSeconds: Long
        get() {
            val pct = percent ?: 0.0
            val sec = time ?: 0.0
            return if (pct < 95.0 && sec > 5.0) sec.toLong() else 0L
        }

    val progressFraction: Float
        get() = ((percent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)

    /** Left halfway: neither barely started nor nearly finished. */
    val isOngoing: Boolean get() = isOngoing(percent)

    val isWatched: Boolean get() = isWatched(percent)
}

/** From here on, what is left of a video is its credits. */
private const val WATCHED_PERCENT = 95.0

internal fun isWatched(percent: Double?): Boolean = percent != null && percent >= WATCHED_PERCENT

internal fun isOngoing(percent: Double?): Boolean = percent != null && percent >= 1.0 && !isWatched(percent)

/** The minutes left of something [runtime] minutes long and watched up to [percent]; null unless it was left halfway. */
internal fun minutesLeft(runtime: Double?, percent: Double?): Double? {
    if (runtime == null || runtime <= 0.0 || percent == null || !isOngoing(percent)) return null
    return (runtime * (1 - percent / 100)).coerceAtLeast(1.0)
}

@Serializable
data class Entry(
    val kind: EntryKind = EntryKind.EPISODE,
    val id: String,
    val slug: String,
    val order: Double? = null,
    val name: String? = null,
    val description: String? = null,
    val airDate: String? = null,
    val runtime: Double? = null,
    val thumbnail: KImage? = null,
    val poster: KImage? = null,
    /** For a special or a movie, the season it is watched along with. The Specials season lists it too. */
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val number: Int? = null,
    val content: String? = null,
    val videos: List<EmbeddedVideo> = emptyList(),
    val progress: Progress? = null,
    val show: Show? = null,
) {
    fun playableVideoSlug(): String? = videos.firstOrNull()?.slug

    fun displayCode(): UiText? = when (kind) {
        EntryKind.EPISODE -> when {
            episodeNumber == null -> null
            seasonNumber == null -> textOf(R.string.episode_code, episodeNumber)
            else -> textOf(R.string.season_episode_code, seasonNumber, episodeNumber)
        }
        EntryKind.SPECIAL -> number?.let { textOf(R.string.special_code, it) } ?: textOf(R.string.special)
        EntryKind.MOVIE -> null
    }

    fun displayTitle(): UiText = name?.takeIf { it.isNotBlank() }?.asText()
        ?: displayCode()
        ?: slug.asText()

    /** The title in a list of its season: "3. The Dragon". */
    fun numberedTitle(): UiText =
        if (kind == EntryKind.EPISODE && episodeNumber != null) "$episodeNumber.".asText().followedBy(displayTitle(), " ") else displayTitle()

    val isOngoing: Boolean get() = progress?.isOngoing == true

    val isWatched: Boolean get() = progress?.isWatched == true

    /** "14m left" of an entry left halfway. */
    fun timeLeftLabel(): UiText? = formatTimeLeft(minutesLeft(runtime, progress?.percent))

    fun bestThumbnail(preferOriginal: Boolean): KImage? =
        thumbnail ?: show?.bestBackdrop(preferOriginal) ?: poster ?: show?.bestPoster(preferOriginal)
}

@Serializable
data class Season(
    val id: String,
    val slug: String,
    val seasonNumber: Int,
    val name: String? = null,
    val description: String? = null,
    val entriesCount: Int? = null,
    val availableCount: Int? = null,
    val startAir: String? = null,
    val endAir: String? = null,
    val poster: KImage? = null,
) {
    fun displayName(showName: String? = null): UiText {
        val numbered = if (seasonNumber == 0) textOf(R.string.specials) else textOf(R.string.season_number, seasonNumber)
        val repeatsShow = !showName.isNullOrBlank() && name.orEmpty().startsWith(showName, ignoreCase = true)
        return if (name.isNullOrBlank() || repeatsShow) numbered else name.asText()
    }
}

@Serializable
data class Page<T>(
    val items: List<T> = emptyList(),
    val next: String? = null,
)

@Serializable
data class Neighbour(
    val video: String? = null,
    val entry: Entry? = null,
)
