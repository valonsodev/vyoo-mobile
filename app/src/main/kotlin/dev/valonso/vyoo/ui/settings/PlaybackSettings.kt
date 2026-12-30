package dev.valonso.vyoo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.ChapterKind
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior
import dev.valonso.vyoo.data.prefs.LanguagePreference
import dev.valonso.vyoo.data.prefs.SeekAcceleration
import dev.valonso.vyoo.data.prefs.StreamQualityPreference
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.LanguageMatcher
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.textOf
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val Languages = listOf("eng", "jpn", "fre", "spa", "ger")

private val AudioLanguages = mapOf(
    LanguagePreference.DEFAULT to R.string.server_default,
    LanguagePreference.ORIGINAL to R.string.original,
)

private val SubtitleLanguages = mapOf(
    LanguagePreference.OFF to R.string.subtitles_off,
    LanguagePreference.DEFAULT to R.string.default_track,
)

// Another client may have saved a language on the account that isn't offered here.
internal fun audioLanguageLabel(code: String): UiText =
    AudioLanguages[code]?.let { textOf(it) } ?: LanguageMatcher.displayName(code).asText()

internal fun subtitleLanguageLabel(code: String): UiText =
    SubtitleLanguages[code]?.let { textOf(it) } ?: LanguageMatcher.displayName(code).asText()

private val SeekStep = NumberSpec(
    unit = "s",
    range = AppSettings.SEEK_SECONDS.run { first.toDouble()..last.toDouble() },
    fineStep = 1.0,
    coarseStep = 5.0,
    decimals = 0,
    presets = listOf(5.0, 10.0, 15.0, 30.0, 60.0),
    format = { textOf(R.string.seconds, it.roundToInt()) },
)

private val SpeedStep = NumberSpec(
    unit = "×",
    range = AppSettings.SPEED_STEP.toDoubles(),
    fineStep = 0.01,
    coarseStep = 0.05,
    decimals = 2,
    presets = listOf(0.05, 0.10, 0.25, 0.50),
    format = { formatSpeed(it).asText() },
)

private val HoldSpeed = NumberSpec(
    unit = "×",
    range = AppSettings.HOLD_SPEED.toDoubles(),
    fineStep = 0.05,
    coarseStep = 0.25,
    decimals = 2,
    presets = listOf(1.5, 2.0, 2.5, 3.0),
    format = { formatSpeed(it).asText() },
)

private val SubtitleDelayStep = NumberSpec(
    unit = "ms",
    range = AppSettings.SUBTITLE_DELAY_STEP_MS.run { first.toDouble()..last.toDouble() },
    fineStep = 10.0,
    coarseStep = 50.0,
    decimals = 0,
    presets = listOf(50.0, 100.0, 250.0, 500.0),
    format = { textOf(R.string.milliseconds, it.roundToLong()) },
)

/** Goes through the decimal text: 1.1f widened directly is a bit over 1.1, which would then be refused. */
private fun ClosedFloatingPointRange<Float>.toDoubles(): ClosedFloatingPointRange<Double> =
    start.toString().toDouble()..endInclusive.toString().toDouble()

/** `1.0×`, `1.5×` or `1.25×`. */
private fun formatSpeed(speed: Double): String {
    val decimals = if ((speed * 100).roundToInt() % 10 == 0) 1 else 2
    return "%.${decimals}f×".format(Locale.US, speed)
}

@Composable
internal fun PlaybackSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PlayerSettings(settings, onUpdate, onOpenDialog)
        ChapterSkipSettings(settings, onUpdate, onOpenDialog)
        if (!LocalIsTv.current) TouchSettings(settings, onUpdate, onOpenDialog)
    }
}

@Composable
private fun PlayerSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    GroupCard {
        SettingChoiceRow(
            title = stringResource(R.string.default_quality),
            choices = StreamQualityPreference.entries,
            current = settings.defaultQuality,
            label = { textOf(it.label) },
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(defaultQuality = picked) } },
        )
        GroupDivider()
        SettingChoiceRow(
            title = stringResource(R.string.audio_language),
            choices = (AudioLanguages.keys + Languages + settings.preferredAudioLanguage).toList(),
            current = settings.preferredAudioLanguage,
            label = ::audioLanguageLabel,
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(preferredAudioLanguage = picked) } },
        )
        GroupDivider()
        SettingChoiceRow(
            title = stringResource(R.string.subtitle_language),
            choices = (SubtitleLanguages.keys + Languages + settings.preferredSubtitleLanguage).toList(),
            current = settings.preferredSubtitleLanguage,
            label = ::subtitleLanguageLabel,
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(preferredSubtitleLanguage = picked) } },
        )
        GroupDivider()
        SettingNumberRow(
            title = stringResource(R.string.rewind_step),
            value = settings.seekBackSeconds.toDouble(),
            spec = SeekStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(seekBackSeconds = value.roundToInt()) } },
        )
        GroupDivider()
        SettingNumberRow(
            title = stringResource(R.string.forward_step),
            value = settings.seekForwardSeconds.toDouble(),
            spec = SeekStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(seekForwardSeconds = value.roundToInt()) } },
        )
        if (LocalIsTv.current) {
            GroupDivider()
            SettingChoiceRow(
                title = stringResource(R.string.seek_ramp_up),
                subtitle = stringResource(R.string.how_fast_holding_left_or_right_speeds),
                choices = SeekAcceleration.entries,
                current = settings.seekAcceleration,
                label = { textOf(it.label) },
                onOpenDialog = onOpenDialog,
                onPick = { picked -> onUpdate { it.copy(seekAcceleration = picked) } },
            )
        }
        GroupDivider()
        SettingNumberRow(
            title = stringResource(R.string.speed_step),
            value = settings.speedStep.toDouble(),
            spec = SpeedStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(speedStep = value.toFloat()) } },
        )
        GroupDivider()
        SettingNumberRow(
            title = stringResource(R.string.subtitle_timing_step),
            value = settings.subtitleDelayStepMs.toDouble(),
            spec = SubtitleDelayStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(subtitleDelayStepMs = value.roundToLong()) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = stringResource(R.string.auto_play_next_episode),
            subtitle = stringResource(R.string.after_an_8_second_countdown),
            checked = settings.autoplayNextEpisode,
            onToggle = { enabled -> onUpdate { it.copy(autoplayNextEpisode = enabled) } },
        )
    }
}

private val SkippableChapters = listOf(
    ChapterKind.INTRO to R.string.skip_intro,
    ChapterKind.RECAP to R.string.skip_recap,
    ChapterKind.CREDITS to R.string.skip_credits,
    ChapterKind.PREVIEW to R.string.skip_preview,
)

@Composable
private fun ChapterSkipSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    GroupCard {
        SkippableChapters.forEachIndexed { index, (chapter, title) ->
            if (index > 0) GroupDivider()
            SettingChoiceRow(
                title = stringResource(title),
                choices = ChapterSkipBehavior.optionsFor(chapter),
                current = settings.skipBehaviorFor(chapter),
                label = { textOf(it.label) },
                onOpenDialog = onOpenDialog,
                onPick = { picked -> onUpdate { it.withSkipBehavior(chapter, picked) } },
            )
        }
    }
}

/** What only makes sense on a device held in the hand. */
@Composable
private fun TouchSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    GroupCard {
        SettingToggleRow(
            title = stringResource(R.string.touch_gestures),
            subtitle = stringResource(R.string.swipe_for_brightness_volume_and_seeking_double),
            checked = settings.gesturesEnabled,
            onToggle = { enabled -> onUpdate { it.copy(gesturesEnabled = enabled) } },
        )
        if (settings.gesturesEnabled) {
            GroupDivider()
            SettingNumberRow(
                title = stringResource(R.string.long_press_speed),
                value = settings.holdSpeed.toDouble(),
                spec = HoldSpeed,
                onOpenDialog = onOpenDialog,
                onApply = { value -> onUpdate { it.copy(holdSpeed = value.toFloat()) } },
            )
        }
        GroupDivider()
        SettingToggleRow(
            title = stringResource(R.string.picture_in_picture),
            subtitle = stringResource(R.string.keep_playing_in_a_small_window_when),
            checked = settings.pipAutoEnter,
            onToggle = { enabled -> onUpdate { it.copy(pipAutoEnter = enabled) } },
        )
    }
}
