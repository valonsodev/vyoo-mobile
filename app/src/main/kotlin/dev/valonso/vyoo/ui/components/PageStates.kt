package dev.valonso.vyoo.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.ui.theme.LocalIsTv

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = titleColor,
        )
        if (actionLabel != null && onAction != null) {
            AdaptiveChip(label = actionLabel, selected = false, onClick = onAction)
        }
    }
}

@Composable
fun StateMessagePanel(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionModifier: Modifier = Modifier,
    requestActionFocus: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            val focus = remember { FocusRequester() }
            if (requestActionFocus && LocalIsTv.current) {
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    runCatching { focus.requestFocus() }
                }
            }
            Spacer(Modifier.height(4.dp))
            AdaptiveActionButton(
                text = actionLabel,
                onClick = onAction,
                modifier = if (requestActionFocus) actionModifier.focusRequester(focus) else actionModifier,
            )
        }
    }
}

/** Draws the moving light of whatever stands in for something being loaded. */
@Composable
internal fun rememberShimmer(): DrawScope.() -> Unit {
    val transition = rememberInfiniteTransition(label = "posterSkeletonShimmer")
    val phase = transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1250, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerOffset",
    )
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surfaceContainerHigh
    // The phase is only read while drawing, so the shimmer runs without recomposing the grid.
    return {
        drawRect(
            Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(phase.value - 260f, phase.value - 260f),
                end = Offset(phase.value + 260f, phase.value + 260f),
            ),
        )
    }
}

/** Shimmering stand-ins for the posters of a [CardGrid] being loaded, below its [heading] if it has one. */
@Composable
fun PosterGridSkeleton(topPadding: Dp = 8.dp, bottomPadding: Dp = 16.dp, heading: String? = null) {
    val shimmer = rememberShimmer()
    val count = if (LocalIsTv.current) 18 else 12
    CardGrid(topPadding = topPadding, bottomPadding = bottomPadding, userScrollEnabled = false) {
        if (heading != null) fullWidthItem("heading") { SectionHeader(heading) }
        items(count) { index ->
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(POSTER_RATIO).drawBehind(shimmer))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SkeletonLine(TITLE_WIDTHS[index % TITLE_WIDTHS.size], height = 13.dp, shimmer)
                    SkeletonLine(META_WIDTHS[index % META_WIDTHS.size], height = 10.dp, shimmer)
                }
            }
        }
    }
}

@Composable
private fun SkeletonLine(widthFraction: Float, height: Dp, shimmer: DrawScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(widthFraction).height(height).clip(RoundedCornerShape(3.dp)).drawBehind(shimmer))
}

// Uneven, as real titles are.
private val TITLE_WIDTHS = listOf(0.72f, 0.86f, 0.62f)
private val META_WIDTHS = listOf(0.42f, 0.50f)

/** A message in the middle of the page. */
@Composable
fun CenteredMessage(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionModifier: Modifier = Modifier,
    requestActionFocus: Boolean = false,
) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        StateMessagePanel(
            title = title,
            body = body,
            actionLabel = actionLabel,
            onAction = onAction,
            actionModifier = actionModifier,
            requestActionFocus = requestActionFocus,
        )
    }
}

/**
 * A message with nothing to press. On TV it takes focus itself, under [focusKey], so there is
 * somewhere to go when leaving the sidebar.
 */
@Composable
fun FocusableMessage(title: String, body: String, focusRegistry: TvFocusRegistry?, focusKey: String) {
    Box(
        Modifier
            .fillMaxSize()
            .tvFocusItem(focusRegistry, focusKey)
            .then(if (LocalIsTv.current) Modifier.focusable() else Modifier),
        Alignment.Center,
    ) {
        StateMessagePanel(title = title, body = body)
    }
}

@Composable
fun CenteredSpinner() {
    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
}
