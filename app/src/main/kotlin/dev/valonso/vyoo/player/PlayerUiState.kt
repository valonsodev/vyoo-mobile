package dev.valonso.vyoo.player

import androidx.annotation.StringRes
import androidx.compose.ui.layout.ContentScale
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.Season
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.StreamQualityPreference
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import kotlin.math.round

enum class VideoAspectMode(@param:StringRes val label: Int, val contentScale: ContentScale) {
    FIT(R.string.fit, ContentScale.Fit),
    ZOOM(R.string.fill_crop, ContentScale.Crop),
    STRETCH(R.string.stretch, ContentScale.FillBounds),
}

/** An audio or subtitle track of the media playing. The indices locate it in the player's track groups. */
data class SelectableTrack(
    val id: String,
    val label: String,
    val language: String?,
    val isAss: Boolean,
    val isSelected: Boolean,
    val groupIndex: Int,
    val trackIndex: Int,
)

/** The button offered over a chapter that can be skipped. */
data class SkipPrompt(
    val chapterIndex: Int,
    @param:StringRes val label: Int,
    val targetPositionMs: Long,
    val advancesToNextEpisode: Boolean,
)

/** The episode to play after this one. */
data class UpNextState(
    val title: UiText,
    val subtitle: UiText?,
    /** Until it starts by itself; null when autoplay is off. */
    val secondsRemaining: Int?,
    /** A URL or a file. */
    val thumbnail: Any? = null,
    /** How far the countdown has got, from 0 to 1; null without one. */
    val countdownFraction: Float? = null,
)

/** An episode to pick in the player: of the server or, for one that is downloaded, of this device. */
data class PlayerEpisode(
    val videoSlug: String,
    val downloadId: Long?,
    val title: UiText,
    /** Whether it was watched, or how long it is. */
    val detail: UiText?,
    /** A URL or a file. */
    val thumbnail: Any?,
    /** How much of it was watched, from 0 to 1. */
    val progress: Float,
    val isCurrent: Boolean,
)

/** What the list of episodes of the player shows. */
data class PlayerEpisodes(
    val showSlug: String = "",
    /** Empty when there is nothing to choose between. */
    val seasons: List<Season> = emptyList(),
    val seasonNumber: Int? = null,
    val episodes: List<PlayerEpisode> = emptyList(),
    val isLoading: Boolean = true,
    val error: UiText? = null,
)

/**
 * Playhead and buffer position, updated every 500ms while either moves. Kept out of [PlayerUiState] so
 * only the composables that draw the timeline recompose on every tick, not the whole player.
 */
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val bufferedMs: Long = 0L,
)

data class PlayerUiState(
    val isLoading: Boolean = true,
    val errorMessage: UiText? = null,
    val noticeMessage: UiText? = null,
    val title: UiText = "".asText(),
    val subtitle: UiText? = null,
    val isOffline: Boolean = false,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = true,
    val isBuffering: Boolean = true,
    val isEnded: Boolean = false,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val aspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val currentQuality: StreamQualityPreference = StreamQualityPreference.ORIGINAL,
    val audioTracks: List<SelectableTrack> = emptyList(),
    val subtitleTracks: List<SelectableTrack> = emptyList(),
    val subtitlesDisabled: Boolean = false,
    val subtitleDelayMs: Long = 0L,
    val chapters: List<ChapterInfo> = emptyList(),
    val activeSkipPrompt: SkipPrompt? = null,
    val upNext: UpNextState? = null,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    /** Whether this is one of several episodes, which can be picked from a list. */
    val hasEpisodes: Boolean = false,
    val settings: AppSettings = AppSettings(),
) {
    /** Whether the play button is there to pause: also while loading, which goes on to play. */
    val showsPause: Boolean get() = playWhenReady && !isEnded
}

internal val PLAYBACK_SPEEDS = 0.25f..4.0f

/** [speed] to the nearest hundredth, within what the player takes. */
internal fun roundSpeed(speed: Float): Float = (round(speed * 100f) / 100f).coerceIn(PLAYBACK_SPEEDS)

internal const val MAX_SUBTITLE_DELAY_MS = 30_000L
