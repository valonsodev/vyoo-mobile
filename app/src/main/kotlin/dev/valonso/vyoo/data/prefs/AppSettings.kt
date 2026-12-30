package dev.valonso.vyoo.data.prefs

import android.graphics.Color
import androidx.annotation.StringRes
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.ChapterKind
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.textOf
import kotlinx.serialization.Serializable

enum class ThemeMode(@param:StringRes val label: Int) {
    SYSTEM(R.string.theme_system),
    DARK(R.string.theme_dark),
    LIGHT(R.string.theme_light),
}

enum class StreamQualityPreference(@param:StringRes val label: Int, val maxHeight: Int?) {
    ORIGINAL(R.string.original_direct_play, null),
    HLS_AUTO(R.string.hls_auto, null),
    HLS_1080P(R.string.quality_1080p, 1080),
    HLS_720P(R.string.quality_720p, 720),
    HLS_480P(R.string.quality_480p, 480),
    HLS_360P(R.string.quality_360p, 360),
    ;

    val isDirectPlay: Boolean get() = this == ORIGINAL
}

/**
 * The quality to download in: the file as it is, or one the server converts it to first. [ASK]
 * picks each time. [apiValue] is what the web app and transcoder call it.
 */
enum class DownloadQuality(val apiValue: String, @param:StringRes val label: Int, val height: Int?) {
    ASK("ask", R.string.ask_every_time, null),
    ORIGINAL("original", R.string.original_file, null),
    Q8K("8k", R.string.quality_8k, 4320),
    Q4K("4k", R.string.quality_4k, 2160),
    Q1440("1440p", R.string.quality_1440p, 1440),
    Q1080("1080p", R.string.quality_1080p, 1080),
    Q720("720p", R.string.quality_720p, 720),
    Q480("480p", R.string.quality_480p, 480),
    Q360("360p", R.string.quality_360p, 360),
    Q240("240p", R.string.quality_240p, 240),
    ;

    companion object {
        fun fromApi(value: String?): DownloadQuality? = entries.firstOrNull { it.apiValue == value }

        /** What can be picked for one download (everything but [ASK]). */
        val choices: List<DownloadQuality> get() = entries.filter { it != ASK }
    }
}

/** What to do with a skippable chapter. [apiValue] is what the web app calls it. */
enum class ChapterSkipBehavior(val apiValue: String, @param:StringRes val label: Int) {
    SHOW_BUTTON("showSkipButton", R.string.show_button),
    AUTO_SKIP("autoSkip", R.string.auto_skip),
    AUTO_SKIP_EXCEPT_FIRST("autoSkipExceptFirstAppearance", R.string.after_first),
    DISABLED("disabled", R.string.switch_off),
    ;

    companion object {
        /** "After first" only exists for intros and credits, as in the web app. */
        fun optionsFor(chapter: ChapterKind): List<ChapterSkipBehavior> =
            if (chapter == ChapterKind.INTRO || chapter == ChapterKind.CREDITS) entries else entries - AUTO_SKIP_EXCEPT_FIRST
    }
}

enum class AssRenderMode(@param:StringRes val label: Int) {
    OVERLAY_OPEN_GL(R.string.hardware_overlay),
    OVERLAY_CANVAS(R.string.compatibility_mode),
}

enum class SeekAcceleration(@param:StringRes val label: Int) {
    OFF(R.string.off_fixed_step),
    GENTLE(R.string.gentle),
    NORMAL(R.string.normal),
    FAST(R.string.fast),
}

enum class SubtitleEdgeStyle(@param:StringRes val label: Int) {
    OUTLINE(R.string.outline),
    DROP_SHADOW(R.string.drop_shadow),
    NONE(R.string.none),
    RAISED(R.string.raised),
    DEPRESSED(R.string.depressed),
}

enum class SubtitleTypefaceStyle(@param:StringRes val label: Int) {
    SANS_SERIF(R.string.sans_serif),
    SERIF(R.string.serif),
    MONOSPACE(R.string.monospace),
    CUSTOM(R.string.custom_font),
}

@Serializable
data class SubtitleStyleSettings(
    val fontScale: Float = 1.0f,
    val bold: Boolean = false,
    val textColor: Int = Color.WHITE,
    val edgeStyle: SubtitleEdgeStyle = SubtitleEdgeStyle.OUTLINE,
    val edgeColor: Int = Color.BLACK,
    val backgroundColor: Int = Color.BLACK,
    val backgroundOpacity: Float = 0.0f,
    val bottomPaddingFraction: Float = 0.08f,
    val typeface: SubtitleTypefaceStyle = SubtitleTypefaceStyle.SANS_SERIF,
    val customFontPath: String? = null,
    val customFontName: String? = null,
) {
    val displayFontName: UiText
        get() = if (typeface == SubtitleTypefaceStyle.CUSTOM && !customFontName.isNullOrBlank()) {
            customFontName.asText()
        } else {
            textOf(typeface.label)
        }

    /** These settings with every value in its allowed range. */
    fun coerced() = copy(
        fontScale = fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
        backgroundOpacity = backgroundOpacity.coerceIn(0f, 1f),
        bottomPaddingFraction = bottomPaddingFraction.coerceIn(MIN_BOTTOM_PADDING, MAX_BOTTOM_PADDING),
    )

    companion object {
        const val MIN_FONT_SCALE = 0.5f
        const val MAX_FONT_SCALE = 3.0f
        const val MIN_BOTTOM_PADDING = 0.02f
        const val MAX_BOTTOM_PADDING = 0.70f
    }
}

/** Values of the language settings that aren't an ISO code. */
object LanguagePreference {
    /** Leave it to the file. */
    const val DEFAULT = "default"

    /** The language the title was made in. */
    const val ORIGINAL = "original"
    const val OFF = "off"
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val offlineMode: Boolean = false,
    val showCollectionItems: Boolean = false,
    val preferOriginalArtwork: Boolean = true,
    val defaultQuality: StreamQualityPreference = StreamQualityPreference.ORIGINAL,
    val preferredAudioLanguage: String = LanguagePreference.DEFAULT, // or ORIGINAL, or an ISO code
    val preferredSubtitleLanguage: String = LanguagePreference.DEFAULT, // or OFF, or an ISO code
    val seekBackSeconds: Int = 10,
    val seekForwardSeconds: Int = 15,
    val seekAcceleration: SeekAcceleration = SeekAcceleration.GENTLE,
    val speedStep: Float = 0.05f,
    val holdSpeed: Float = 2.0f,
    val subtitleDelayStepMs: Long = 100L,
    val autoplayNextEpisode: Boolean = true,
    val introSkip: ChapterSkipBehavior = ChapterSkipBehavior.SHOW_BUTTON,
    val recapSkip: ChapterSkipBehavior = ChapterSkipBehavior.SHOW_BUTTON,
    val creditsSkip: ChapterSkipBehavior = ChapterSkipBehavior.SHOW_BUTTON,
    val previewSkip: ChapterSkipBehavior = ChapterSkipBehavior.SHOW_BUTTON,
    val assRenderMode: AssRenderMode = AssRenderMode.OVERLAY_OPEN_GL,
    val assDropAnimations: Boolean = false,
    val gesturesEnabled: Boolean = true,
    val pipAutoEnter: Boolean = true,
    val wifiOnlyDownloads: Boolean = true,
    val downloadQuality: DownloadQuality = DownloadQuality.ORIGINAL,
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings(),
    /** What was last searched for, newest first. */
    val recentSearches: List<String> = emptyList(),
) {
    val asksDownloadQuality: Boolean get() = downloadQuality == DownloadQuality.ASK

    fun withRecentSearch(query: String): AppSettings {
        val search = query.trim().ifEmpty { return this }
        val others = recentSearches.filterNot { it.equals(search, ignoreCase = true) }
        return copy(recentSearches = (listOf(search) + others).take(MAX_RECENT_SEARCHES))
    }

    fun skipBehaviorFor(chapter: ChapterKind): ChapterSkipBehavior = when (chapter) {
        ChapterKind.INTRO -> introSkip
        ChapterKind.RECAP -> recapSkip
        ChapterKind.CREDITS -> creditsSkip
        ChapterKind.PREVIEW -> previewSkip
        ChapterKind.CONTENT -> ChapterSkipBehavior.DISABLED
    }

    fun withSkipBehavior(chapter: ChapterKind, behavior: ChapterSkipBehavior): AppSettings = when (chapter) {
        ChapterKind.INTRO -> copy(introSkip = behavior)
        ChapterKind.RECAP -> copy(recapSkip = behavior)
        ChapterKind.CREDITS -> copy(creditsSkip = behavior)
        ChapterKind.PREVIEW -> copy(previewSkip = behavior)
        ChapterKind.CONTENT -> this
    }

    /** These settings with every value in its allowed range. */
    fun coerced() = copy(
        seekBackSeconds = seekBackSeconds.coerceIn(SEEK_SECONDS),
        seekForwardSeconds = seekForwardSeconds.coerceIn(SEEK_SECONDS),
        speedStep = speedStep.coerceIn(SPEED_STEP),
        holdSpeed = holdSpeed.coerceIn(HOLD_SPEED),
        subtitleDelayStepMs = subtitleDelayStepMs.coerceIn(SUBTITLE_DELAY_STEP_MS),
        subtitleStyle = subtitleStyle.coerced(),
    )

    companion object {
        const val MAX_RECENT_SEARCHES = 6
        val SEEK_SECONDS = 1..300
        val SPEED_STEP = 0.01f..1.0f
        val HOLD_SPEED = 1.1f..4.0f
        val SUBTITLE_DELAY_STEP_MS = 10L..5_000L
    }
}
