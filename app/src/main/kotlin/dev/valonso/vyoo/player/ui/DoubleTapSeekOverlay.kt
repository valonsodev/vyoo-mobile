package dev.valonso.vyoo.player.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.VyooColors

/** The seconds sought so far by double-tapping, over the side being tapped. */
@Composable
internal fun DoubleTapSeekOverlay(burst: SeekBurst?, visible: Boolean, modifier: Modifier = Modifier) {
    val shown = rememberLastNonNull(burst)
    AnimatedVisibility(
        visible = visible && burst != null,
        enter = fadeIn(tween(110)),
        exit = fadeOut(tween(220)),
        modifier = modifier,
    ) {
        if (shown == null) return@AnimatedVisibility
        val shade = Color.Black.copy(alpha = 0.34f)
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.42f)
                    .align(if (shown.isForward) Alignment.CenterEnd else Alignment.CenterStart)
                    .background(
                        Brush.horizontalGradient(
                            if (shown.isForward) listOf(Color.Transparent, shade) else listOf(shade, Color.Transparent),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!shown.isForward) DirectionIcon(R.drawable.ic_chevron_left)
                    Text(
                        text = if (shown.isForward) "+${shown.seconds}" else "−${shown.seconds}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = VyooColors.TextOnMedia,
                    )
                    if (shown.isForward) DirectionIcon(R.drawable.ic_chevron_right)
                }
            }
        }
    }
}

@Composable
private fun DirectionIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = VyooColors.TextOnMedia, modifier = Modifier.size(22.dp))
}
