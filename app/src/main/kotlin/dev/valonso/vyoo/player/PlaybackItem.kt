package dev.valonso.vyoo.player

import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.downloads.OfflineExtras
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.FullVideo
import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.joinText

/** A video being played, and what is known about it. */
internal sealed interface PlaybackItem {
    val videoSlug: String
    val title: UiText
    val subtitle: UiText?
    val chapters: List<ChapterInfo>

    /** As known before the player reads the file; 0 when unknown. */
    val durationMs: Long

    /** Where the user left it. */
    val resumePositionMs: Long
    val hasPrevious: Boolean
    val hasNext: Boolean
    val hasEpisodes: Boolean

    /** The entry its progress is reported on. */
    val entryId: String?
    val videoId: String

    /** What remembered track choices are kept under: the show or, without one, the video itself. */
    val trackPreferenceKey: String

    /** The language the title was made in, if known. */
    val originalLanguage: String?

    /** A video streamed from the active server. */
    class Online(override val videoSlug: String, val video: FullVideo, val info: VideoInfo?) : PlaybackItem {
        /** The one it is played as; a file can hold several. */
        val entry = video.entries.firstOrNull()

        override val title = entry?.displayTitle() ?: (video.show?.name ?: videoSlug).asText()
        override val subtitle = listOfNotNull(video.show?.name?.asText()?.takeIf { it != title }, entry?.displayCode())
            .joinText("  ")
        override val chapters = info?.chapters.orEmpty()
        override val durationMs = secondsToMs(info?.duration)
        override val resumePositionMs = ((video.progress ?: entry?.progress)?.resumeSeconds ?: 0L) * 1000L
        override val hasPrevious = video.previous?.video != null
        override val hasNext = video.next?.video != null
        override val hasEpisodes = video.show?.isSerie == true
        override val entryId = entry?.id
        override val videoId = video.id
        override val trackPreferenceKey =
            (video.show ?: video.entries.firstNotNullOfOrNull { it.show })?.slug ?: "video:$videoSlug"
        override val originalLanguage = video.show?.original?.language
    }

    /** A video downloaded to this device. */
    class Offline(
        val download: DownloadEntity,
        val extras: OfflineExtras,
        override val hasNext: Boolean,
    ) : PlaybackItem {
        override val videoSlug = download.videoSlug
        override val title = download.title.asText()
        override val subtitle = (download.subtitle ?: download.showName).asText()
        override val chapters = extras.chapters
        override val durationMs = secondsToMs(download.durationSec)
        override val resumePositionMs = download.resumePositionMs
        override val hasPrevious = false
        override val hasEpisodes = download.seasonNumber != null || download.episodeNumber != null
        override val entryId = download.entryId
        override val videoId = download.videoId
        override val trackPreferenceKey = download.showSlug
        override val originalLanguage = null
    }
}

private fun secondsToMs(seconds: Double?): Long = ((seconds ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)
