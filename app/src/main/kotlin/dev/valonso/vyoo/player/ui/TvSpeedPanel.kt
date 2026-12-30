package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PLAYBACK_SPEEDS
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.components.TvAccentButton
import dev.valonso.vyoo.ui.components.TvStepDial
import dev.valonso.vyoo.ui.theme.VyooColors

private val PRESETS = listOf(
    listOf(0.5f, 0.75f, 1.0f),
    listOf(1.25f, 1.5f, 2.0f),
    listOf(2.5f, 3.0f, 4.0f),
)

/** The playback speed, to step with left and right or pick from presets. */
@Composable
internal fun TvSpeedPanel(speed: Float, speedStep: Float, player: VyooPlayerController, firstFocus: FocusRequester) {
    var dialFocused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TvStepDial(
                value = formatSpeed(speed),
                stepLabel = formatStepNumber(speedStep),
                canDecrease = speed > PLAYBACK_SPEEDS.start,
                canIncrease = speed < PLAYBACK_SPEEDS.endInclusive,
                onStep = player::stepPlaybackSpeed,
                onReset = { player.setPlaybackSpeed(1f) },
                modifier = Modifier
                    .focusRequester(firstFocus)
                    .onFocusChanged { dialFocused = it.isFocused },
            )
            // Takes up its room even without the hint, so the presets don't move.
            Box(modifier = Modifier.height(18.dp), contentAlignment = Alignment.Center) {
                if (dialFocused && !isSameSpeed(speed, 1f)) {
                    Text(
                        text = stringResource(R.string.press_ok_for_1x),
                        style = MaterialTheme.typography.labelSmall,
                        color = VyooColors.TextMuted,
                    )
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
private fun SpeedPreset(preset: Float, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TvAccentButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        containerColor = if (selected) VyooColors.AccentContainer else Color.White.copy(alpha = 0.08f),
        contentColor = if (selected) VyooColors.AccentHover else VyooColors.TextPrimary,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = formatSpeedShort(preset),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
    }
}
