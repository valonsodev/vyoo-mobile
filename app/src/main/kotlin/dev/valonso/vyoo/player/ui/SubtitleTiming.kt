package dev.valonso.vyoo.player.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.components.TvAccentButton
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors

/** Delays or advances the subtitles, in the steps set in the settings. */
@Composable
internal fun SubtitleTimingSection(state: PlayerUiState, player: VyooPlayerController, horizontalPadding: Dp) {
    val isTv = LocalIsTv.current
    val delayMs = state.subtitleDelayMs
    val smallStep = state.settings.subtitleDelayStepMs
    val bigStep = (smallStep * 5L).coerceAtMost(10_000L)
    val stepFocus = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }

    if (typing) {
        TypedNumberDialog(
            title = stringResource(R.string.subtitle_timing_offset),
            initialValue = formatDelayMs(delayMs),
            hint = stringResource(R.string.e_g_0_4s_250ms_or_1),
            onConfirm = { raw ->
                val typed = parseDelayMsInput(raw)
                if (typed != null) {
                    player.setSubtitleDelayMs(typed)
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
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Always as tall, and with the reset in it even when there's nothing to, so nothing moves.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.timing_offset),
                style = MaterialTheme.typography.titleSmall,
                color = VyooColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatDelayMs(delayMs),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (delayMs != 0L) VyooColors.AccentHover else VyooColors.TextMuted,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(min = 74.dp)
                    .then(
                        if (isTv) {
                            Modifier
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { typing = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        },
                    ),
            )
            Spacer(Modifier.width(6.dp))
            if (isTv) {
                TvResetButton(
                    enabled = delayMs != 0L,
                    onClick = {
                        // Before the button goes away with the focus on it.
                        runCatching { stepFocus.requestFocus() }
                        player.resetSubtitleDelay()
                    },
                )
            } else {
                PhoneResetButton(enabled = delayMs != 0L, onClick = player::resetSubtitleDelay)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StepButton("−$bigStep", Modifier.weight(1f)) { player.adjustSubtitleDelay(-bigStep) }
            StepButton("−$smallStep", Modifier.weight(1f).focusRequester(stepFocus)) {
                player.adjustSubtitleDelay(-smallStep)
            }
            StepButton("+$smallStep", Modifier.weight(1f)) { player.adjustSubtitleDelay(smallStep) }
            StepButton("+$bigStep", Modifier.weight(1f)) { player.adjustSubtitleDelay(bigStep) }
        }
    }
}

@Composable
private fun TvResetButton(enabled: Boolean, onClick: () -> Unit) {
    val label = @Composable { color: Color ->
        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.reset), style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
    if (enabled) {
        TvAccentButton(
            onClick = onClick,
            shape = RoundedCornerShape(6.dp),
            containerColor = Color.White.copy(alpha = 0.08f),
            contentColor = VyooColors.AccentHover,
            modifier = Modifier.height(28.dp),
        ) {
            label(Color.Unspecified)
        }
    } else {
        Box(modifier = Modifier.height(28.dp), contentAlignment = Alignment.Center) {
            label(VyooColors.TextMuted.copy(alpha = 0.35f))
        }
    }
}

@Composable
private fun PhoneResetButton(enabled: Boolean, onClick: () -> Unit) {
    val haptic = rememberHapticAction()
    TextButton(
        onClick = {
            haptic(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier
            .height(30.dp)
            .alpha(if (enabled) 1f else 0.35f),
    ) {
        Text(
            text = stringResource(R.string.reset),
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) VyooColors.AccentHover else VyooColors.TextMuted,
        )
    }
}

@Composable
private fun StepButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptic = rememberHapticAction()
    val handleClick = {
        haptic(HapticFeedbackConstants.CLOCK_TICK)
        onClick()
    }
    val shape = RoundedCornerShape(8.dp)
    val text = @Composable { color: Color ->
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
        )
    }
    if (LocalIsTv.current) {
        TvAccentButton(
            onClick = handleClick,
            shape = shape,
            containerColor = Color.White.copy(alpha = 0.09f),
            contentColor = VyooColors.TextPrimary,
            modifier = modifier,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                text(Color.Unspecified)
            }
        }
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(onClick = handleClick)
                .padding(vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            text(VyooColors.TextOnMedia)
        }
    }
}
