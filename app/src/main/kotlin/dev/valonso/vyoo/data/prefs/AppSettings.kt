package dev.valonso.vyoo.data.prefs

import android.graphics.Color
import dev.valonso.vyoo.data.model.ChapterKind
import kotlinx.serialization.Serializable

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class StreamQualityPreference(val label: String, val maxHeight: Int?) {
    ORIGINAL("Original (Direct Play)", null),
    HLS_AUTO("HLS Auto", null),
    HLS_1080P("1080p", 1080),
    HLS_720P("720p", 720),
    HLS_480P("480p", 480),
    HLS_360P("360p", 360),
    ;

    val isDirectPlay: Boolean get() = this == ORIGINAL
}

/**
 * The quality to download in: the file as it is, or one the server converts it to first. [ASK]
 * picks each time. [apiValue] is what the web app and transcoder call it.
 */
enum class DownloadQuality(val apiValue: String, val label: String, val height: Int?) {
    ASK("ask", "Ask every time", null),
    ORIGINAL("original", "Original file", null),
    Q8K("8k", "8K", 4320),
    Q4K("4k", "4K", 2160),
    Q1440("1440p", "1440p", 1440),
    Q1080("1080p", "1080p", 1080),
    Q720("720p", "720p", 720),
    Q480("480p", "480p", 480),
    Q360("360p", "360p", 360),
    Q240("240p", "240p", 240),
    ;

    companion object {
        fun fromApi(value: String?): DownloadQuality? = entries.firstOrNull { it.apiValue == value }

        /** What can be picked for one download (everything but [ASK]). */
        val choices: List<DownloadQuality> get() = entries.filter { it != ASK }
    }
}

/** What to do with a skippable chapter. [apiValue] is what the web app calls it. */
enum class ChapterSkipBehavior(val apiValue: String, val label: String) {
    SHOW_BUTTON("showSkipButton", "Show button"),
    AUTO_SKIP("autoSkip", "Auto-skip"),
    AUTO_SKIP_EXCEPT_FIRST("autoSkipExceptFirstAppearance", "After first"),
    DISABLED("disabled", "Off"),
    ;

    companion object {
        /** "After first" only exists for intros and credits, as in the web app. */
        fun optionsFor(chapter: ChapterKind): List<ChapterSkipBehavior> =
            if (chapter == ChapterKind.INTRO || chapter == ChapterKind.CREDITS) entries else entries - AUTO_SKIP_EXCEPT_FIRST
    }
}

enum class AssRenderMode(val label: String) {
    OVERLAY_OPEN_GL("Hardware overlay"),
    OVERLAY_CANVAS("Compatibility mode"),
}

enum class SeekAcceleration(val label: String) {
    OFF("Off (fixed step)"),
    GENTLE("Gentle"),
    NORMAL("Normal"),
    FAST("Fast"),
}

enum class SubtitleEdgeStyle(val label: String) {
    OUTLINE("Outline"),
    DROP_SHADOW("Drop shadow"),
    NONE("None"),
    RAISED("Raised"),
    DEPRESSED("Depressed"),
}

enum class SubtitleTypefaceStyle(val label: String) {
    SANS_SERIF("Sans-serif"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
    CUSTOM("Custom font"),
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
    val displayFontName: String
        get() = if (typeface == SubtitleTypefaceStyle.CUSTOM && !customFontName.isNullOrBlank()) {
            customFontName
        } else {
            typeface.label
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
