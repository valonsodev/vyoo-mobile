package dev.valonso.vyoo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.TvAccentButton
import dev.valonso.vyoo.ui.components.TvSideSheet
import dev.valonso.vyoo.ui.components.TvStepDial
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.textOf
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/** The values a numeric setting takes, how its editor steps through them, and how they read. */
internal data class NumberSpec(
    val unit: String,
    val range: ClosedFloatingPointRange<Double>,
    val fineStep: Double,
    val coarseStep: Double,
    val decimals: Int,
    val presets: List<Double>,
    val format: (Double) -> UiText,
) {
    /** The allowed value nearest to [value]. */
    fun snap(value: Double): Double {
        val factor = 10.0.pow(decimals)
        return round(value.coerceIn(range) * factor) / factor
    }

    /** [value] as the user would type it, without the unit. */
    fun toInput(value: Double): String =
        if (decimals == 0) {
            round(value).toLong().toString()
        } else {
            "%.${decimals}f".format(Locale.US, value).trimEnd('0').trimEnd('.')
        }

    /** Reads what the user typed, with a point or a comma. */
    fun parse(input: String): Double? = input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}

/** Edits [initialValue]: with the arrow keys and applied at once on TV, typed and then saved on phones. */
@Composable
internal fun NumericSettingEditor(
    title: String,
    initialValue: Double,
    spec: NumberSpec,
    onApply: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    if (LocalIsTv.current) {
        TvNumberEditor(title, initialValue, spec, onApply, onDismiss)
    } else {
        PhoneNumberEditor(title, initialValue, spec, onApply, onDismiss)
    }
}

@Composable
private fun TvNumberEditor(
    title: String,
    initialValue: Double,
    spec: NumberSpec,
    onApply: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var current by remember { mutableDoubleStateOf(initialValue) }
    val change = { value: Double ->
        current = spec.snap(value)
        onApply(current)
    }
    val dialFocus = remember { FocusRequester() }
    TvSideSheet(onDismiss = onDismiss, width = 380.dp) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { dialFocus.requestFocus() }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TvStepDial(
                value = spec.format(current).asString(),
                stepLabel = spec.toInput(spec.fineStep),
                canDecrease = current > spec.range.start + EPSILON,
                canIncrease = current < spec.range.endInclusive - EPSILON,
                onStep = { direction -> change(current + direction * spec.fineStep) },
                modifier = Modifier.focusRequester(dialFocus),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val coarseLabel = spec.toInput(spec.coarseStep)
                TvCoarseStepButton("−$coarseLabel", { change(current - spec.coarseStep) }, Modifier.weight(1f))
                TvCoarseStepButton("+$coarseLabel", { change(current + spec.coarseStep) }, Modifier.weight(1f))
            }
            NumberPresets(spec, current, onPick = change)
        }
    }
}

@Composable
private fun TvCoarseStepButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TvAccentButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        containerColor = Color.White.copy(alpha = 0.08f),
        contentColor = VyooColors.TextPrimary,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun PhoneNumberEditor(
    title: String,
    initialValue: Double,
    spec: NumberSpec,
    onApply: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    // What the buttons step from while the text isn't a number.
    var lastValue by remember { mutableDoubleStateOf(initialValue) }
    var text by remember { mutableStateOf(spec.toInput(initialValue)) }
    var error by remember { mutableStateOf<UiText?>(null) }
    val current = spec.parse(text) ?: lastValue

    fun show(value: Double) {
        lastValue = value
        text = spec.toInput(value)
        error = null
    }

    fun save() {
        val typed = spec.parse(text)
        if (typed == null || typed !in spec.range) {
            error = textOf(
                R.string.enter_a_value_between_and,
                spec.format(spec.range.start),
                spec.format(spec.range.endInclusive),
            )
            return
        }
        onApply(spec.snap(typed))
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SettingsIconButton(
                        icon = R.drawable.ic_remove,
                        contentDescription = stringResource(R.string.decrease),
                        onClick = { show(spec.snap(current - spec.fineStep)) },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            error = null
                        },
                        singleLine = true,
                        isError = error != null,
                        suffix = { Text(spec.unit) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (spec.decimals == 0) KeyboardType.Number else KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.weight(1f),
                    )
                    SettingsIconButton(
                        icon = R.drawable.ic_add,
                        contentDescription = stringResource(R.string.increase),
                        onClick = { show(spec.snap(current + spec.fineStep)) },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
                error?.let {
                    Text(
                        text = it.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                NumberPresets(spec, current, onPick = ::show)
            }
        },
        confirmButton = { TextButton(onClick = ::save) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun NumberPresets(spec: NumberSpec, current: Double, onPick: (Double) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        spec.presets.forEach { preset ->
            AdaptiveChip(
                label = spec.format(preset).asString(),
                selected = abs(current - preset) < 1e-4,
                onClick = { onPick(preset) },
            )
        }
    }
}

/** Slack for comparing a value with the ends of its range. */
private const val EPSILON = 1e-6
