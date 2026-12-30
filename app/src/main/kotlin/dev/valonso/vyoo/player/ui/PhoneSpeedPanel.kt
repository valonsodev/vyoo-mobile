package dev.valonso.vyoo.player.ui

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PLAYBACK_SPEEDS
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.player.roundSpeed
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.VyooColors
import java.util.Locale
import kotlin.math.roundToInt

private val PRESETS = listOf(
    listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f),
    listOf(1.5f, 2.0f, 2.5f, 3.0f, 4.0f),
)

/** The playback speed, to type, slide, step or pick. */
@Composable
internal fun PhoneSpeedPanel(speed: Float, speedStep: Float, player: VyooPlayerController) {
    var typing by remember { mutableStateOf(false) }
    if (typing) {
        TypedNumberDialog(
            title = stringResource(R.string.playback_speed),
            initialValue = String.format(Locale.US, "%.2f", speed),
            hint = stringResource(R.string.e_g_1_25_1_5x_or),
            onConfirm = { raw ->
                val typed = parseSpeedInput(raw)
                if (typed != null) {
                    player.setPlaybackSpeed(typed)
                    typing = false
                }
                typed != null
            },
            onDismiss = { typing = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            onClick = { typing = true },
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
        ) {
            Text(
                text = formatSpeed(speed),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = VyooColors.TextOnMedia,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StepButton(R.drawable.ic_remove, stringResource(R.string.slower)) { player.stepPlaybackSpeed(-1) }
            SpeedSlider(speed, speedStep, player::setPlaybackSpeed, Modifier.weight(1f))
            StepButton(R.drawable.ic_add, stringResource(R.string.faster)) { player.stepPlaybackSpeed(1) }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PRESETS.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { preset ->
                        SpeedPreset(
                            preset = preset,
                            selected = isSameSpeed(speed, preset),
                            onClick = { player.setPlaybackSpeed(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedSlider(speed: Float, speedStep: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Slider(
        value = speed.coerceIn(PLAYBACK_SPEEDS),
        onValueChange = { raw ->
            val snapped = roundSpeed((raw / speedStep).roundToInt() * speedStep)
            if (!isSameSpeed(snapped, speed)) onChange(snapped)
        },
        valueRange = PLAYBACK_SPEEDS,
        colors = SliderDefaults.colors(
            thumbColor = VyooColors.TextOnMedia,
            activeTrackColor = VyooColors.TextOnMedia,
            inactiveTrackColor = Color.White.copy(alpha = 0.24f),
        ),
        modifier = modifier,
    )
}

@Composable
private fun StepButton(@DrawableRes icon: Int, contentDescription: String, onClick: () -> Unit) {
    PlayerIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        size = 38.dp,
        iconSize = 20.dp,
        containerColor = Color.White.copy(alpha = 0.12f),
    )
}

@Composable
private fun SpeedPreset(preset: Float, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = rememberHapticAction()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(CircleShape)
                .background(if (selected) VyooColors.Accent else Color.White.copy(alpha = 0.11f))
                .selectable(selected, role = Role.RadioButton) {
                    haptic(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = formatSpeedShort(preset),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = if (selected) VyooColors.AccentText else VyooColors.TextOnMedia,
                maxLines = 1,
            )
        }
        if (preset == 1.0f) {
            Text(
                text = stringResource(R.string.normal),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) VyooColors.TextOnMedia else VyooColors.TextMuted,
                maxLines = 1,
            )
        }
    }
}
