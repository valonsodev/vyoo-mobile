package dev.valonso.vyoo.ui.settings

import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SubtitleEdgeStyle
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.data.prefs.SubtitleTypefaceStyle
import dev.valonso.vyoo.subtitles.ColorPreset
import dev.valonso.vyoo.subtitles.CustomFont
import dev.valonso.vyoo.subtitles.SubtitleColors
import dev.valonso.vyoo.ui.components.AdaptiveSelectionSheet
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.SelectionOption
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.textOf
import kotlin.math.roundToInt

/** A color of the subtitle style. The background's opacity is a setting of its own, so it takes no alpha. */
private enum class StyleColor(@param:StringRes val title: Int, val presets: List<ColorPreset>, val allowsAlpha: Boolean) {
    TEXT(R.string.text_color, SubtitleColors.TEXT, allowsAlpha = true),
    OUTLINE(R.string.outline_color, SubtitleColors.EDGE, allowsAlpha = true),
    BACKGROUND(R.string.background_color, SubtitleColors.BACKGROUND, allowsAlpha = false),
    ;

    fun of(style: SubtitleStyleSettings): Int = when (this) {
        TEXT -> style.textColor
        OUTLINE -> style.edgeColor
        BACKGROUND -> style.backgroundColor
    }

    fun applyTo(style: SubtitleStyleSettings, argb: Int): SubtitleStyleSettings = when (this) {
        TEXT -> style.copy(textColor = argb)
        OUTLINE -> style.copy(edgeColor = argb)
        BACKGROUND -> style.copy(backgroundColor = argb)
    }
}

private sealed interface StyleSheet {
    data object Font : StyleSheet
    data object Edge : StyleSheet
    data class PickColor(val color: StyleColor) : StyleSheet
}

/** Below this the background doesn't show. */
private const val MIN_VISIBLE_OPACITY = 0.01f

/** Every control of the subtitle style, for its page in the settings and for the player's panels. */
@Composable
fun SubtitleStyleControlsColumn(
    style: SubtitleStyleSettings,
    onUpdate: ((SubtitleStyleSettings) -> SubtitleStyleSettings) -> Unit,
    modifier: Modifier = Modifier,
    customFonts: List<CustomFont> = emptyList(),
    onImportFont: (() -> Unit)? = null,
    onDeleteCustomFont: ((CustomFont) -> Unit)? = null,
    requestInitialFocus: Boolean = false,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) runCatching { firstFocus.requestFocus() }
    }
    var openSheet by remember { mutableStateOf<StyleSheet?>(null) }
    val navigationBar =
        if (LocalIsTv.current) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp + navigationBar),
    ) {
        item(key = "typography_group") {
            TypographyGroup(style, onUpdate, onOpenSheet = { openSheet = it }, Modifier.focusRequester(firstFocus))
        }
        item(key = "group_divider") {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        item(key = "appearance_group") {
            AppearanceGroup(style, onUpdate, onOpenSheet = { openSheet = it })
        }
    }

    val closeSheet = { openSheet = null }
    when (val sheet = openSheet) {
        null -> Unit
        StyleSheet.Font -> FontPickerSheet(
            style = style,
            customFonts = customFonts,
            onSelectBuiltIn = { typeface ->
                onUpdate { it.copy(typeface = typeface, customFontPath = null, customFontName = null) }
                closeSheet()
            },
            onSelectCustom = { font ->
                onUpdate {
                    it.copy(
                        typeface = SubtitleTypefaceStyle.CUSTOM,
                        customFontPath = font.path,
                        customFontName = font.name,
                    )
                }
                closeSheet()
            },
            onDeleteCustom = onDeleteCustomFont,
            onImportFont = onImportFont?.let { import ->
                {
                    closeSheet()
                    import()
                }
            },
            onDismiss = closeSheet,
        )
        StyleSheet.Edge -> AdaptiveSelectionSheet(
            title = stringResource(R.string.outline_and_shadow),
            options = SubtitleEdgeStyle.entries.map { edge ->
                SelectionOption(textOf(edge.label), selected = edge == style.edgeStyle) {
                    onUpdate { it.copy(edgeStyle = edge) }
                    closeSheet()
                }
            },
            onDismiss = closeSheet,
        )
        is StyleSheet.PickColor -> ColorPickerSheet(
            title = stringResource(sheet.color.title),
            initialArgb = sheet.color.of(style),
            presets = sheet.color.presets,
            allowAlpha = sheet.color.allowsAlpha,
            onColorChanged = { argb -> onUpdate { sheet.color.applyTo(it, argb) } },
            onDismiss = closeSheet,
        )
    }
}

@Composable
private fun TypographyGroup(
    style: SubtitleStyleSettings,
    onUpdate: ((SubtitleStyleSettings) -> SubtitleStyleSettings) -> Unit,
    onOpenSheet: (StyleSheet) -> Unit,
    fontRowModifier: Modifier,
) {
    GroupCard {
        SettingPickerRow(
            title = stringResource(R.string.font),
            value = style.displayFontName.asString(),
            onClick = { onOpenSheet(StyleSheet.Font) },
            modifier = fontRowModifier,
        )
        SettingToggleRow(
            title = stringResource(R.string.bold),
            checked = style.bold,
            onToggle = { bold -> onUpdate { it.copy(bold = bold) } },
        )
        SliderSettingRow(
            title = stringResource(R.string.size),
            valueLabel = percent(style.fontScale),
            value = style.fontScale,
            valueRange = SubtitleStyleSettings.MIN_FONT_SCALE..SubtitleStyleSettings.MAX_FONT_SCALE,
            step = 0.1f,
            onValueChange = { value -> onUpdate { it.copy(fontScale = value) } },
        )
        SliderSettingRow(
            title = stringResource(R.string.vertical_position),
            valueLabel = percent(style.bottomPaddingFraction),
            value = style.bottomPaddingFraction,
            valueRange = SubtitleStyleSettings.MIN_BOTTOM_PADDING..SubtitleStyleSettings.MAX_BOTTOM_PADDING,
            step = 0.03f,
            onValueChange = { value -> onUpdate { it.copy(bottomPaddingFraction = value) } },
        )
    }
}

@Composable
private fun AppearanceGroup(
    style: SubtitleStyleSettings,
    onUpdate: ((SubtitleStyleSettings) -> SubtitleStyleSettings) -> Unit,
    onOpenSheet: (StyleSheet) -> Unit,
) {
    val hasBackground = style.backgroundOpacity > MIN_VISIBLE_OPACITY
    val colorRow: @Composable (StyleColor) -> Unit = { color ->
        ColorSettingRow(stringResource(color.title), color.of(style), onClick = { onOpenSheet(StyleSheet.PickColor(color)) })
    }
    GroupCard {
        colorRow(StyleColor.TEXT)
        SettingPickerRow(
            title = stringResource(R.string.outline_and_shadow),
            value = stringResource(style.edgeStyle.label),
            onClick = { onOpenSheet(StyleSheet.Edge) },
        )
        if (style.edgeStyle != SubtitleEdgeStyle.NONE) colorRow(StyleColor.OUTLINE)
        SliderSettingRow(
            title = stringResource(R.string.background_opacity),
            valueLabel = if (hasBackground) percent(style.backgroundOpacity) else stringResource(R.string.switch_off),
            value = style.backgroundOpacity,
            valueRange = 0f..1f,
            step = 0.1f,
            onValueChange = { value -> onUpdate { it.copy(backgroundOpacity = value) } },
        )
        if (hasBackground) colorRow(StyleColor.BACKGROUND)
    }
}

internal fun percent(fraction: Float): String = "${(fraction * 100).roundToInt()}%"

/** A slider on phones. On TV, where sliders are awkward, buttons that move the value by [step]. */
@Composable
private fun SliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    onValueChange: (Float) -> Unit,
) {
    val isTv = LocalIsTv.current
    val haptic = rememberHapticAction()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (isTv) {
            TvStepSlider(
                fraction = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start),
                onDecrease = { onValueChange((value - step).coerceIn(valueRange)) },
                onIncrease = { onValueChange((value + step).coerceIn(valueRange)) },
            )
        } else {
            Slider(
                value = value.coerceIn(valueRange),
                onValueChange = onValueChange,
                onValueChangeFinished = { haptic(HapticFeedbackConstants.CLOCK_TICK) },
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ColorSettingRow(title: String, argb: Int, onClick: () -> Unit) {
    SettingRow(title, onClick) {
        Text(
            text = SubtitleColors.formatHex(argb),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(argb))
                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}
