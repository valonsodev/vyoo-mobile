package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.VyooColors

/** The seek bar to focus with a remote and move with [scrubber]. Leaving it seeks to the target. */
@Composable
internal fun TvSeekBar(
    scrubber: RemoteScrubber,
    positionMs: () -> Long,
    bufferedMs: () -> Long,
    durationMs: Long,
    chapterStartsMs: List<Long>,
    isSeeking: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(scrubber) {
        onDispose { scrubber.cancel() }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) scrubber.commit()
            }
            .onPreviewKeyEvent { event ->
                val key = event.nativeKeyEvent
                event.type == KeyEventType.KeyDown && scrubber.onKeyDown(key.keyCode, key.repeatCount)
            }
            .seekBarSemantics(stringResource(R.string.seek_bar), positionMs, durationMs, onSeek)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
        ) {
            // Read here and not above: it moves all the time, and only has to be drawn again.
            val positionFraction = timelineFraction(positionMs(), durationMs)
            val height = 6.dp.toPx()
            val top = (size.height - height) / 2f
            val bar = Path().apply {
                addRoundRect(RoundRect(Rect(0f, top, size.width, top + height), CornerRadius(height / 2f, height / 2f)))
            }
            // Clipped to the rounded bar as a whole, so the ends of what's inside stay square.
            clipPath(bar) {
                fun drawTrack(color: Color, fraction: Float) =
                    drawRect(color, topLeft = Offset(0f, top), size = Size(size.width * fraction, height))

                drawTrack(Color.White.copy(alpha = if (focused) 0.34f else 0.24f), 1f)
                drawTrack(Color.White.copy(alpha = 0.44f), timelineFraction(bufferedMs(), durationMs))
                drawTrack(if (isSeeking) Color.White else VyooColors.AccentHover, positionFraction)
                drawChapterMarks(chapterStartsMs, durationMs, top, height)
            }
            if (focused) {
                val radius = 7.dp.toPx()
                val center = thumbCenter(positionFraction, radius)
                drawCircle(VyooColors.TextOnMedia.copy(alpha = 0.24f), 11.dp.toPx(), center)
                drawCircle(VyooColors.TextOnMedia, radius, center)
            }
        }
    }
}
