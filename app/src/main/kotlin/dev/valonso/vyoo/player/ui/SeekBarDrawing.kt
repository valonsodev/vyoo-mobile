package dev.valonso.vyoo.player.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.util.formatDurationSeconds

/** Notches where chapters start, in a bar [height] tall from [top]. */
internal fun DrawScope.drawChapterMarks(chapterStartsMs: List<Long>, durationMs: Long, top: Float, height: Float) {
    val width = 1.5.dp.toPx()
    chapterStartsMs.forEach { startMs ->
        val fraction = timelineFraction(startMs, durationMs)
        // Not at the very ends, where a notch would cut the rounded caps.
        if (fraction > 0.006f && fraction < 0.994f) {
            drawRect(
                color = Color.Black.copy(alpha = 0.72f),
                topLeft = Offset(fraction * size.width - width / 2f, top),
                size = Size(width, height),
            )
        }
    }
}

/** The center of a thumb of [radius] at [fraction] of the bar, kept from sticking out at the ends. */
internal fun DrawScope.thumbCenter(fraction: Float, radius: Float) = Offset(
    x = (size.width * fraction).coerceIn(radius, (size.width - radius).coerceAtLeast(radius)),
    y = size.height / 2f,
)

/** Makes a drawn seek bar one that accessibility services can read and move. */
internal fun Modifier.seekBarSemantics(label: String, positionMs: () -> Long, durationMs: Long, onSeek: (Long) -> Unit): Modifier =
    semantics {
        val position = positionMs()
        contentDescription = label
        stateDescription = formatDurationSeconds(position / 1000L)
        progressBarRangeInfo = ProgressBarRangeInfo(timelineFraction(position, durationMs), 0f..1f)
        setProgress { fraction ->
            onSeek((fraction * durationMs).toLong())
            true
        }
    }
