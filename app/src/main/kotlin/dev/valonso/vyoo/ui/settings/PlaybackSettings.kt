package dev.valonso.vyoo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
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
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val Languages = mapOf(
    "eng" to "English",
    "jpn" to "Japanese",
    "fre" to "French",
    "spa" to "Spanish",
    "ger" to "German",
)

private val AudioLanguages = mapOf(
    LanguagePreference.DEFAULT to "Server default",
    LanguagePreference.ORIGINAL to "Original",
) + Languages

private val SubtitleLanguages = mapOf(
    LanguagePreference.OFF to "Off",
    LanguagePreference.DEFAULT to "Default track",
) + Languages

// Another client may have saved a language on the account that isn't offered here.
internal fun audioLanguageLabel(code: String): String = AudioLanguages[code] ?: LanguageMatcher.displayName(code)

internal fun subtitleLanguageLabel(code: String): String = SubtitleLanguages[code] ?: LanguageMatcher.displayName(code)

private val SeekStep = NumberSpec(
    unit = "s",
    range = AppSettings.SEEK_SECONDS.run { first.toDouble()..last.toDouble() },
    fineStep = 1.0,
    coarseStep = 5.0,
    decimals = 0,
    presets = listOf(5.0, 10.0, 15.0, 30.0, 60.0),
    format = { "${it.roundToInt()}s" },
)

private val SpeedStep = NumberSpec(
    unit = "×",
    range = AppSettings.SPEED_STEP.toDoubles(),
    fineStep = 0.01,
    coarseStep = 0.05,
    decimals = 2,
    presets = listOf(0.05, 0.10, 0.25, 0.50),
    format = ::formatSpeed,
)

private val HoldSpeed = NumberSpec(
    unit = "×",
    range = AppSettings.HOLD_SPEED.toDoubles(),
    fineStep = 0.05,
    coarseStep = 0.25,
    decimals = 2,
    presets = listOf(1.5, 2.0, 2.5, 3.0),
    format = ::formatSpeed,
)

private val SubtitleDelayStep = NumberSpec(
    unit = "ms",
    range = AppSettings.SUBTITLE_DELAY_STEP_MS.run { first.toDouble()..last.toDouble() },
    fineStep = 10.0,
    coarseStep = 50.0,
    decimals = 0,
    presets = listOf(50.0, 100.0, 250.0, 500.0),
    format = { "${it.roundToLong()} ms" },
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
            title = "Default quality",
            choices = StreamQualityPreference.entries,
            current = settings.defaultQuality,
            label = StreamQualityPreference::label,
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(defaultQuality = picked) } },
        )
        GroupDivider()
        SettingChoiceRow(
            title = "Audio language",
            choices = (AudioLanguages.keys + settings.preferredAudioLanguage).toList(),
            current = settings.preferredAudioLanguage,
            label = ::audioLanguageLabel,
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(preferredAudioLanguage = picked) } },
        )
        GroupDivider()
        SettingChoiceRow(
            title = "Subtitle language",
            choices = (SubtitleLanguages.keys + settings.preferredSubtitleLanguage).toList(),
            current = settings.preferredSubtitleLanguage,
            label = ::subtitleLanguageLabel,
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(preferredSubtitleLanguage = picked) } },
        )
        GroupDivider()
        SettingNumberRow(
            title = "Rewind step",
            value = settings.seekBackSeconds.toDouble(),
            spec = SeekStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(seekBackSeconds = value.roundToInt()) } },
        )
        GroupDivider()
        SettingNumberRow(
            title = "Forward step",
            value = settings.seekForwardSeconds.toDouble(),
            spec = SeekStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(seekForwardSeconds = value.roundToInt()) } },
        )
        if (LocalIsTv.current) {
            GroupDivider()
            SettingChoiceRow(
                title = "Seek ramp-up",
                subtitle = "How fast holding left or right speeds up scrubbing",
                choices = SeekAcceleration.entries,
                current = settings.seekAcceleration,
                label = SeekAcceleration::label,
                onOpenDialog = onOpenDialog,
                onPick = { picked -> onUpdate { it.copy(seekAcceleration = picked) } },
            )
        }
        GroupDivider()
        SettingNumberRow(
            title = "Speed step",
            value = settings.speedStep.toDouble(),
            spec = SpeedStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(speedStep = value.toFloat()) } },
        )
        GroupDivider()
        SettingNumberRow(
            title = "Subtitle timing step",
            value = settings.subtitleDelayStepMs.toDouble(),
            spec = SubtitleDelayStep,
            onOpenDialog = onOpenDialog,
            onApply = { value -> onUpdate { it.copy(subtitleDelayStepMs = value.roundToLong()) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = "Auto-play next episode",
            subtitle = "After an 8-second countdown",
            checked = settings.autoplayNextEpisode,
            onToggle = { enabled -> onUpdate { it.copy(autoplayNextEpisode = enabled) } },
        )
    }
}

private val SkippableChapters = listOf(
    ChapterKind.INTRO to "Skip intro",
    ChapterKind.RECAP to "Skip recap",
    ChapterKind.CREDITS to "Skip credits",
    ChapterKind.PREVIEW to "Skip preview",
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
                title = title,
                choices = ChapterSkipBehavior.optionsFor(chapter),
                current = settings.skipBehaviorFor(chapter),
                label = ChapterSkipBehavior::label,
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
            title = "Touch gestures",
            subtitle = "Swipe for brightness, volume and seeking, double-tap to skip, hold to speed up",
            checked = settings.gesturesEnabled,
            onToggle = { enabled -> onUpdate { it.copy(gesturesEnabled = enabled) } },
        )
        if (settings.gesturesEnabled) {
            GroupDivider()
            SettingNumberRow(
                title = "Long-press speed",
                value = settings.holdSpeed.toDouble(),
                spec = HoldSpeed,
                onOpenDialog = onOpenDialog,
                onApply = { value -> onUpdate { it.copy(holdSpeed = value.toFloat()) } },
            )
        }
        GroupDivider()
        SettingToggleRow(
            title = "Picture-in-Picture",
            subtitle = "Keep playing in a small window when you leave the player",
            checked = settings.pipAutoEnter,
            onToggle = { enabled -> onUpdate { it.copy(pipAutoEnter = enabled) } },
        )
    }
}
