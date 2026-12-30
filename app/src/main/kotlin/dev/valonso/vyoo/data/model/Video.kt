package dev.valonso.vyoo.data.model

import androidx.annotation.StringRes
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.LanguageMatcher
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.textOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FullVideo(
    val id: String,
    val path: String? = null,
    val slugs: List<String> = emptyList(),
    val progress: Progress? = null,
    val entries: List<Entry> = emptyList(),
    val next: Neighbour? = null,
    val previous: Neighbour? = null,
    val show: Show? = null,
)

@Serializable
data class VideoTrackInfo(
    val title: String? = null,
    val codec: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val isDefault: Boolean = false,
)

@Serializable
data class AudioTrackInfo(
    val title: String? = null,
    val language: String? = null,
    val codec: String? = null,
    val channels: Int? = null,
    val isDefault: Boolean = false,
)

@Serializable
data class SubtitleTrackInfo(
    val index: Int? = null,
    val title: String? = null,
    val language: String? = null,
    val codec: String? = null,
    val extension: String? = null,
    val isDefault: Boolean = false,
    val isForced: Boolean = false,
    val isHearingImpaired: Boolean = false,
    val isExternal: Boolean = false,
    val path: String? = null,
    val link: String? = null,
) {
    val isAssOrSsa: Boolean get() = isAssOrSsa(extension) || isAssOrSsa(codec)

    fun displayLabel(): UiText {
        val parts = buildList {
            if (!title.isNullOrBlank()) add(title.asText())
            val langName = language?.let { LanguageMatcher.displayName(it) }
            if (langName != null && (title == null || !title.contains(langName, ignoreCase = true))) {
                add(langName.asText())
            }
            if (isForced) add(textOf(R.string.forced))
            if (isHearingImpaired) add(textOf(R.string.sdh))
            val fmt = (extension ?: codec)?.uppercase()?.takeIf { it.isNotBlank() }
            if (fmt != null) add(fmt.asText())
        }
        return parts.joinText(", ") ?: index?.let { textOf(R.string.subtitle_number, it) } ?: textOf(R.string.subtitle_unnamed)
    }
}

/** Whether a file extension or codec name is one of the styled SubStation formats libass renders. */
fun isAssOrSsa(format: String?): Boolean = format.equals("ass", ignoreCase = true) || format.equals("ssa", ignoreCase = true)

@Serializable
enum class ChapterKind(@param:StringRes val label: Int) {
    @SerialName("content") CONTENT(R.string.content),
    @SerialName("recap") RECAP(R.string.recap),
    @SerialName("intro") INTRO(R.string.intro),
    @SerialName("credits") CREDITS(R.string.credits),
    @SerialName("preview") PREVIEW(R.string.preview),
}

@Serializable
data class ChapterInfo(
    val startTime: Double = 0.0,
    val endTime: Double = 0.0,
    val name: String = "",
    @SerialName("type")
    val kind: ChapterKind = ChapterKind.CONTENT,
    val firstAppearance: Boolean? = null,
) {
    val startMs: Long get() = (startTime * 1000.0).toLong()
    val endMs: Long get() = (endTime * 1000.0).toLong()

    /** The end belongs to the next chapter. */
    operator fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs

    fun displayName(): UiText = if (name.isBlank()) textOf(kind.label) else name.asText()
}

@Serializable
data class VideoInfo(
    val path: String? = null,
    val extension: String? = null,
    val container: String? = null,
    val size: Long? = null,
    val duration: Double? = null,
    val videos: List<VideoTrackInfo> = emptyList(),
    val audios: List<AudioTrackInfo> = emptyList(),
    val subtitles: List<SubtitleTrackInfo> = emptyList(),
    val fonts: List<String> = emptyList(),
    val chapters: List<ChapterInfo> = emptyList(),
)

@Serializable
data class HistoryItem(
    val entry: String,
    val videoId: String? = null,
    val percent: Int,
    val time: Long,
    val playedDate: String? = null,
    val external: Boolean = false,
)

/** How far the transcoder is with converting a file for download. */
@Serializable
data class ConversionStatus(
    val progress: Double = 0.0,
    val retryAfter: Int = 2,
    val error: String? = null,
)
