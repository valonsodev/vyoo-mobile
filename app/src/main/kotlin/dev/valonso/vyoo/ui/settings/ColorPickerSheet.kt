package dev.valonso.vyoo.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import dev.valonso.vyoo.R
import dev.valonso.vyoo.subtitles.ColorPreset
import dev.valonso.vyoo.subtitles.SubtitleColors
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveSheet
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import kotlin.math.roundToInt

/** The faintest a color can be made here. */
private const val MIN_ALPHA = 0.1f

private const val OPAQUE = 0xFF shl 24
private const val RGB_MASK = 0xFFFFFF

/**
 * The color being picked. It is kept as hue, saturation and value because going through RGB loses
 * the hue of grays and blacks, which would make the hue jump while dragging.
 */
@Stable
private class ColorPickerState(
    initialArgb: Int,
    val allowAlpha: Boolean,
    private val onColorChanged: (Int) -> Unit,
) {
    var hue by mutableFloatStateOf(0f)
        private set
    var saturation by mutableFloatStateOf(0f)
        private set
    var value by mutableFloatStateOf(0f)
        private set
    var alpha by mutableFloatStateOf(if (allowAlpha) AndroidColor.alpha(initialArgb) / 255f else 1f)
        private set

    /** The hex field's text, without the `#`. It may be half typed, and then isn't [argb]. */
    var hexInput by mutableStateOf(hexOf(if (allowAlpha) initialArgb else initialArgb or OPAQUE))
        private set

    val argb: Int
        get() {
            val alphaByte = if (allowAlpha) (alpha.coerceIn(0f, 1f) * 255f).roundToInt() else 0xFF
            return AndroidColor.HSVToColor(alphaByte, floatArrayOf(hue, saturation, value))
        }

    init {
        setRgb(initialArgb)
    }

    fun change(
        hue: Float = this.hue,
        saturation: Float = this.saturation,
        value: Float = this.value,
        alpha: Float = this.alpha,
    ) {
        this.hue = hue
        this.saturation = saturation
        this.value = value
        this.alpha = alpha
        emit()
    }

    /** Switches to a preset, keeping the opacity. */
    fun pick(preset: ColorPreset) {
        setRgb(preset.argb)
        emit()
    }

    fun typeHex(input: String) {
        hexInput = input.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(if (allowAlpha) 8 else 6)
        val typed = SubtitleColors.parseHex(hexInput) ?: return
        setRgb(typed)
        if (allowAlpha) alpha = (AndroidColor.alpha(typed) / 255f).coerceIn(MIN_ALPHA, 1f)
        onColorChanged(typed)
    }

    private fun setRgb(argb: Int) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
    }

    private fun emit() {
        val color = argb
        hexInput = hexOf(color)
        onColorChanged(color)
    }

    private fun hexOf(argb: Int): String = SubtitleColors.formatHex(argb).removePrefix("#")
}

/** Picks a color, reporting every change as it is made. */
@Composable
internal fun ColorPickerSheet(
    title: String,
    initialArgb: Int,
    presets: List<ColorPreset>,
    allowAlpha: Boolean,
    onColorChanged: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val latestOnColorChanged by rememberUpdatedState(onColorChanged)
    val picker = remember { ColorPickerState(initialArgb, allowAlpha) { latestOnColorChanged(it) } }
    AdaptiveSheet(onDismiss, tvWidth = 400.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ColorPickerHeader(title, picker.argb)
            if (LocalIsTv.current) TvColorControls(picker) else PhoneColorControls(picker)
            PresetRow(presets, picker)
            AdaptiveActionButton(
                text = stringResource(R.string.done),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun ColorPickerHeader(title: String, argb: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = SubtitleColors.formatHex(argb),
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
    }
}

@Composable
private fun TvColorControls(picker: ColorPickerState) {
    val hueFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { hueFocus.requestFocus() }
    }
    val hueStep = 15f
    ValueHeader(stringResource(R.string.hue), "${picker.hue.roundToInt()}°") {
        TvStepSlider(
            fraction = picker.hue / 360f,
            onDecrease = { picker.change(hue = (picker.hue - hueStep + 360f) % 360f) },
            onIncrease = { picker.change(hue = (picker.hue + hueStep) % 360f) },
            decreaseModifier = Modifier.focusRequester(hueFocus),
        )
    }
    TvPercentSlider(stringResource(R.string.saturation), { picker.saturation }, 0f, onChange = { picker.change(saturation = it) })
    TvPercentSlider(stringResource(R.string.brightness), { picker.value }, 0f, onChange = { picker.change(value = it) })
    if (picker.allowAlpha) {
        TvPercentSlider(stringResource(R.string.opacity), { picker.alpha }, MIN_ALPHA, onChange = { picker.change(alpha = it) })
    }
}

/** [current] is read on each press, so presses faster than a frame all count. */
@Composable
private fun TvPercentSlider(label: String, current: () -> Float, min: Float, onChange: (Float) -> Unit) {
    val step = 0.1f
    ValueHeader(label, percent(current())) {
        TvStepSlider(
            fraction = current(),
            onDecrease = { onChange((current() - step).coerceIn(min, 1f)) },
            onIncrease = { onChange((current() + step).coerceIn(min, 1f)) },
        )
    }
}

@Composable
private fun ValueHeader(label: String, valueText: String, spacing: Dp = 6.dp, control: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        control()
    }
}

@Composable
private fun PhoneColorControls(picker: ColorPickerState) {
    SaturationValuePanel(picker, Modifier.fillMaxWidth().height(168.dp))
    HueBar(picker, Modifier.fillMaxWidth().height(26.dp))
    if (picker.allowAlpha) {
        ValueHeader(stringResource(R.string.opacity), percent(picker.alpha), spacing = 2.dp) {
            Slider(
                value = picker.alpha.coerceIn(MIN_ALPHA, 1f),
                onValueChange = { picker.change(alpha = it) },
                valueRange = MIN_ALPHA..1f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    OutlinedTextField(
        value = picker.hexInput,
        onValueChange = picker::typeHex,
        prefix = { Text("#", fontFamily = FontFamily.Monospace) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
        ),
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PresetRow(presets: List<ColorPreset>, picker: ColorPickerState) {
    val currentRgb = picker.argb and RGB_MASK
    LazyRow(
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(presets, key = { it.argb }) { preset ->
            PresetSwatch(
                name = stringResource(preset.name),
                color = Color(preset.argb),
                selected = (preset.argb and RGB_MASK) == currentRgb,
                onClick = { picker.pick(preset) },
            )
        }
    }
}

@Composable
private fun PresetSwatch(name: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    val swatch = Modifier
        .size(30.dp)
        .clip(CircleShape)
        .background(color)
        .border(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            shape = CircleShape,
        )
    val description = Modifier.semantics {
        contentDescription = name
        this.selected = selected
    }
    if (LocalIsTv.current) {
        TvSurface(
            onClick = onClick,
            modifier = description,
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.5.dp, VyooColors.Accent), shape = CircleShape),
            ),
        ) {
            Box(swatch)
        }
    } else {
        Box(description.then(swatch).clickable(onClick = onClick))
    }
}

/** Saturation from left to right and value from bottom to top, for the hue picked. */
@Composable
private fun SaturationValuePanel(picker: ColorPickerState, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Canvas(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .onTouchFraction(picker) { x, y -> picker.change(saturation = x, value = 1f - y) },
    ) {
        val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(picker.hue, 1f, 1f)))
        drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        drawThumb(
            center = Offset(picker.saturation * size.width, (1f - picker.value) * size.height),
            radius = 8.dp,
            shadow = Color.Black.copy(alpha = 0.65f),
            shadowWidth = 3.dp,
        )
    }
}

private val Rainbow = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000),
)

@Composable
private fun HueBar(picker: ColorPickerState, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.hue)
    val shape = RoundedCornerShape(13.dp)
    Canvas(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .onTouchFraction(picker) { x, _ -> picker.change(hue = x * 360f) }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(picker.hue, 0f..360f)
                setProgress { hue ->
                    picker.change(hue = hue)
                    true
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(Rainbow))
        drawThumb(
            center = Offset((picker.hue / 360f).coerceIn(0f, 1f) * size.width, size.height / 2f),
            radius = 9.dp,
            shadow = Color.Black.copy(alpha = 0.6f),
            shadowWidth = 2.5.dp,
        )
    }
}

/** Reports where a tap or drag is, from 0 to 1 across and down. */
private fun Modifier.onTouchFraction(key: Any, onTouch: (x: Float, y: Float) -> Unit): Modifier {
    fun report(position: Offset, size: IntSize) = onTouch(
        (position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
        (position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
    )
    return this
        .pointerInput(key) { detectTapGestures { report(it, size) } }
        .pointerInput(key) {
            detectDragGestures { change, _ ->
                change.consume()
                report(change.position, size)
            }
        }
}

/** A white ring inside a dark one, to show on any color. */
private fun DrawScope.drawThumb(center: Offset, radius: Dp, shadow: Color, shadowWidth: Dp) {
    drawCircle(shadow, (radius + 2.dp).toPx(), center, style = Stroke(shadowWidth.toPx()))
    drawCircle(Color.White, radius.toPx(), center, style = Stroke(2.dp.toPx()))
}
