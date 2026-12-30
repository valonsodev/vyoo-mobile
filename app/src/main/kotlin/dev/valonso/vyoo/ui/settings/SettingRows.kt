package dev.valonso.vyoo.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.components.SelectionOption
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString

/** What every setting's row is made of: its name, a line about it, and its value or control at the end. */
@Composable
internal fun SettingRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    feedback: Int = HapticFeedbackConstants.CLOCK_TICK,
    verticalPadding: Dp = 14.dp,
    spacing: Dp = 12.dp,
    checked: Boolean? = null,
    trailing: @Composable RowScope.() -> Unit,
) {
    val haptic = rememberHapticAction()
    GroupRow(
        modifier = modifier,
        checked = checked,
        onClick = {
            haptic(feedback)
            onClick()
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = titleColor)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            trailing()
        }
    }
}

/** A setting changed in a sheet or dialog. */
@Composable
internal fun SettingPickerRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    SettingRow(title, onClick, modifier, subtitle) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A setting that is one of [choices], picked in a sheet. */
@Composable
internal fun <T> SettingChoiceRow(
    title: String,
    choices: List<T>,
    current: T,
    label: (T) -> UiText,
    onOpenDialog: (SettingsDialog) -> Unit,
    onPick: (T) -> Unit,
    subtitle: String? = null,
    choiceLabel: (T) -> UiText = label,
) {
    SettingPickerRow(
        title = title,
        subtitle = subtitle,
        value = label(current).asString(),
        onClick = {
            val options = choices.map { choice ->
                SelectionOption(choiceLabel(choice), selected = choice == current) { onPick(choice) }
            }
            onOpenDialog(SettingsDialog.Picker(title, options))
        },
    )
}

/** A setting that is any number [spec] allows. */
@Composable
internal fun SettingNumberRow(
    title: String,
    value: Double,
    spec: NumberSpec,
    onOpenDialog: (SettingsDialog) -> Unit,
    onApply: (Double) -> Unit,
) {
    SettingPickerRow(
        title = title,
        value = spec.format(value).asString(),
        onClick = { onOpenDialog(SettingsDialog.Number(title, value, spec, onApply)) },
    )
}

@Composable
internal fun SettingNavigationRow(title: String, subtitle: String, onClick: () -> Unit) {
    SettingRow(title, onClick, subtitle = subtitle, feedback = HapticFeedbackConstants.CONTEXT_CLICK) {
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun SettingActionRow(
    title: String,
    trailingText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    SettingRow(
        title = title,
        onClick = onClick,
        modifier = modifier,
        subtitle = subtitle,
        titleColor = if (destructive) colors.error else colors.onSurface,
        feedback = HapticFeedbackConstants.CONTEXT_CLICK,
    ) {
        Text(
            text = trailingText,
            style = MaterialTheme.typography.labelLarge,
            color = if (destructive) colors.error else colors.onSurfaceVariant,
        )
    }
}

/** A setting that is on or off: a switch on phones, the word on TV. */
@Composable
internal fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    SettingRow(
        title = title,
        checked = checked,
        onClick = { onToggle(!checked) },
        subtitle = subtitle,
        verticalPadding = 12.dp,
        spacing = 14.dp,
    ) {
        if (LocalIsTv.current) {
            Text(
                text = stringResource(if (checked) R.string.switch_on else R.string.switch_off),
                style = MaterialTheme.typography.labelLarge,
                color = if (checked) VyooColors.AccentHover else VyooColors.TextMuted,
            )
        } else {
            // The whole row is what toggles.
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}
