package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.settings.icon
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors

/** Undoes a grid's [horizontalPadding] for one item, so its backdrop reaches the sides of the screen. */
private fun Modifier.fullBleedHorizontal(horizontalPadding: Dp): Modifier = layout { measurable, constraints ->
    val extraPx = horizontalPadding.roundToPx() * 2
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = (constraints.minWidth + extraPx).coerceAtLeast(0),
            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + extraPx else constraints.maxWidth,
        ),
    )
    layout(placeable.width, placeable.height) {
        placeable.place(0, 0)
    }
}

/** Artwork at the top of a page, fading into the background below it. */
@Composable
internal fun PageBackdrop(url: String?) {
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, -0.45f),
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(Modifier.fillMaxSize().background(VyooColors.Surface))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to VyooColors.Background.copy(alpha = 0.45f),
                    0.55f to VyooColors.Background.copy(alpha = 0.75f),
                    1.0f to MaterialTheme.colorScheme.background,
                ),
            ),
    )
}

/** The way out of a page, in the corner of its backdrop. [focusModifier] is for what TV focus needs. */
@Composable
internal fun BoxScope.PageBackButton(onBack: () -> Unit, focusModifier: Modifier) {
    AdaptiveIconCircleButton(
        icon = R.drawable.ic_arrow_back,
        contentDescription = stringResource(R.string.back),
        onClick = onBack,
        modifier = focusModifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
            .padding(horizontal = pagePadding, vertical = 12.dp)
            .align(Alignment.TopStart),
    )
}

/** The top of a page in a [CardGrid]: a title over a backdrop as wide as the screen. */
@Composable
internal fun ArtworkPageHeader(
    backdropUrl: String?,
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    backModifier: Modifier = Modifier,
    leadingAvatar: (@Composable () -> Unit)? = null,
) {
    val isTv = LocalIsTv.current
    Box(
        modifier = Modifier
            .fullBleedHorizontal(pagePadding)
            .fillMaxWidth()
            .height(if (!isTv) 210.dp else if (onBack != null) 248.dp else 196.dp),
    ) {
        PageBackdrop(backdropUrl)
        if (onBack != null) PageBackButton(onBack, backModifier)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = pagePadding, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            leadingAvatar?.invoke()
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = if (isTv) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
