package dev.valonso.vyoo.player.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.VyooColors

/** The seek bar to touch. Once [minimal], it only shows the progress. */
@Composable
internal fun PhoneSeekBar(
    screen: PlayerScreenState,
    positionMs: () -> Long,
    bufferedMs: () -> Long,
    durationMs: Long,
    chapterStartsMs: List<Long>,
    isSeeking: Boolean,
    minimal: Boolean,
) {
    val isScrubbing = screen.scrub.isActive
    val trackHeight by animateDpAsState(
        targetValue = when {
            isScrubbing -> 6.dp
            minimal -> 3.dp
            else -> 3.5.dp
        },
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "seekTrackHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = when {
            isScrubbing -> 9.dp
            minimal -> 0.dp
            else -> 6.dp
        },
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "seekThumbRadius",
    )
    val shimmer = if (isSeeking) animateShimmer() else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (minimal) 14.dp else 28.dp)
            .seekBarSemantics(stringResource(R.string.seek_bar), positionMs, durationMs, screen::seekTo)
            .then(if (minimal) Modifier else Modifier.pointerInput(screen) { detectBarScrub(screen) }),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
        ) {
            // Read here and not above: it moves all the time, and only has to be drawn again.
            val positionFraction = timelineFraction(positionMs(), durationMs)
            val height = trackHeight.toPx()
            val top = (size.height - height) / 2f
            val corners = CornerRadius(height / 2f, height / 2f)

            fun drawTrack(color: Color, fraction: Float) {
                if (fraction > 0f) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(0f, top),
                        size = Size(size.width * fraction, height),
                        cornerRadius = corners,
                    )
                }
            }

            val playedColor = if (isSeeking) Color.White else VyooColors.AccentHover
            drawTrack(Color.White.copy(alpha = 0.28f), 1f)
            drawTrack(Color.White.copy(alpha = 0.46f), timelineFraction(bufferedMs(), durationMs))
            drawTrack(playedColor, positionFraction)

            if (shimmer != null) {
                val bandWidth = size.width * 0.28f
                val startX = shimmer.value * size.width - bandWidth / 2f
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.85f), Color.Transparent),
                        startX = startX,
                        endX = startX + bandWidth,
                    ),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, height),
                    cornerRadius = corners,
                )
            }

            drawChapterMarks(chapterStartsMs, durationMs, top, height)

            val radius = thumbRadius.toPx()
            if (radius > 0.5f) {
                val center = thumbCenter(positionFraction, radius)
                if (isScrubbing) drawCircle(playedColor.copy(alpha = 0.28f), radius * 1.55f, center)
                drawCircle(playedColor, radius, center)
            }
        }
    }
}

/** A band of light sweeping along the bar while a seek loads. */
@Composable
private fun animateShimmer(): State<Float> =
    rememberInfiniteTransition(label = "seekShimmer").animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "seekShimmerProgress",
    )

/** Scrubs from the moment the bar is touched, to wherever the finger is, until it lifts. */
private suspend fun PointerInputScope.detectBarScrub(screen: PlayerScreenState) {
    val player = screen.player
    awaitEachGesture {
        val down = awaitFirstDown()
        if (player.state.value.durationMs <= 0L) return@awaitEachGesture
        down.consume()

        fun targetAt(x: Float): Long {
            val fraction = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
            return (fraction * player.state.value.durationMs).toLong()
        }

        var targetMs = targetAt(down.position.x)
        var committed = false
        screen.startScrub(player.progress.value.positionMs, ScrubSource.BAR)
        screen.scrub.moveTo(targetMs)
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null || change.isConsumed) break
                change.consume()
                if (!change.pressed) {
                    committed = true
                    screen.commitScrub(targetMs)
                    break
                }
                targetMs = targetAt(change.position.x)
                screen.scrub.moveTo(targetMs)
            }
        } finally {
            // Also when the bar leaves the screen under the finger, which would leave the scrub open.
            if (!committed) screen.scrub.end()
        }
    }
}
