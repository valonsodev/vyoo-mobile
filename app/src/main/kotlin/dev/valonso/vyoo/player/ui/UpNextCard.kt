package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.UpNextState
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString

/** Offers the next episode at the end of this one. */
@Composable
internal fun UpNextCard(
    upNext: UpNextState,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playFocus = remember { FocusRequester() }
    if (LocalIsTv.current) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { playFocus.requestFocus() }
        }
    }

    Surface(
        modifier = modifier.widthIn(min = 260.dp, max = 400.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF141414).copy(alpha = 0.94f),
        border = BorderStroke(1.dp, VyooColors.Border),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val header = upNext.secondsRemaining?.let { stringResource(R.string.up_next_in_s, it) } ?: stringResource(R.string.up_next)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (upNext.thumbnail != null) VideoThumbnail(upNext.thumbnail, Modifier.width(140.dp))
                Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(header, style = MaterialTheme.typography.labelLarge, color = VyooColors.AccentHover)
                    Text(
                        text = upNext.title.asString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = VyooColors.TextOnMedia,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    upNext.subtitle?.let {
                        Text(it.asString(), style = MaterialTheme.typography.bodySmall, color = VyooColors.TextMuted)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdaptiveActionButton(
                    text = stringResource(R.string.play_now),
                    icon = R.drawable.ic_play_arrow,
                    primary = true,
                    progress = upNext.countdownFraction,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playFocus),
                )
                AdaptiveActionButton(
                    text = stringResource(R.string.dismiss),
                    primary = false,
                    onClick = onCancel,
                )
            }
        }
    }
}
