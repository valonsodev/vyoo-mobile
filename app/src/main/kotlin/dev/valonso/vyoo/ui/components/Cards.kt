package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString

/**
 * Flush rectangular hairline progress bar along the bottom edge of square-cut artwork
 * (no rounded end-cap clipping or Material Expressive stop dot).
 */
@Composable
fun HairlineProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = VyooColors.Accent,
) {
    val clamped = fraction.coerceIn(0.02f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(VyooColors.ProgressTrack),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .fillMaxHeight()
                .background(color),
        )
    }
}

/**
 * Core focus-aware card used across Phone and Android TV.
 * Uses crisp subtle 3dp corners matching vyoo-desktop.
 * [focusedScale] defaults to `1.0f` so full-width rows and tabs never clip their containers;
 * standalone artwork cards pass `1.04f` inside padded shelves/grids.
 * [onLongClick] is a long press, of OK on a remote.
 */
@Composable
fun AdaptiveFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(3.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    focusedScale: Float = 1.0f,
    onFocused: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val isTv = LocalIsTv.current
    if (isTv) {
        TvSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier.onFocusChanged { if (it.isFocused) onFocused?.invoke() },
            shape = ClickableSurfaceDefaults.shape(shape = shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = containerColor,
                contentColor = VyooColors.TextPrimary,
                focusedContainerColor = containerColor,
                focusedContentColor = VyooColors.TextPrimary,
                pressedContainerColor = containerColor,
                pressedContentColor = VyooColors.TextPrimary,
            ),
            scale = ClickableSurfaceDefaults.scale(
                focusedScale = focusedScale,
                pressedScale = if (focusedScale > 1.0f) 0.99f else 1.0f,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, VyooColors.Border.copy(alpha = 0.5f)), shape = shape),
                focusedBorder = Border(BorderStroke(2.5.dp, VyooColors.Accent), shape = shape),
                pressedBorder = Border(BorderStroke(2.5.dp, VyooColors.Accent), shape = shape),
            ),
        ) {
            BridgeTvContentColor(content)
        }
    } else if (onLongClick != null) {
        Surface(
            modifier = modifier
                .clip(shape)
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.more_options),
                    onLongClick = onLongClick,
                    onClick = onClick,
                ),
            shape = shape,
            color = containerColor,
            content = content,
        )
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
        ) {
            content()
        }
    }
}

@Composable
fun ShowPosterCard(
    show: Show,
    posterUrl: String?,
    onClick: () -> Unit,
    width: Dp,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    titleMaxLines: Int = 1,
) {
    val isWatched = show.watchStatus?.status == WatchStatusValue.COMPLETED
    ArtworkCard(
        title = show.name,
        subtitle = listOfNotNull(
            show.yearLabel(),
            show.topRatingOutOfTen()?.let { "★ $it" },
            if (isWatched) stringResource(R.string.watched) else null,
        ).joinToString("   "),
        imageUrl = posterUrl,
        aspectRatio = POSTER_RATIO,
        onClick = onClick,
        titleLines = titleMaxLines,
        progress = if (isWatched) 0f else ((show.watchStatus?.percent ?: 0.0) / 100).toFloat(),
        modifier = modifier.width(width),
        cardModifier = cardModifier,
    ) {
        if (show.isCollection) ArtworkBadge(stringResource(R.string.collection), Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}

/**
 * Wide backdrop card for Collections so collections
 * stand apart visually from individual movie/series posters.
 */
@Composable
fun CollectionBackdropCard(
    show: Show,
    backdropUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 240.dp,
) {
    val cleanTitle = show.name
        .removeSuffix(" Collection")
        .removeSuffix(" Franchise")
        .ifBlank { show.name }

    AdaptiveFocusCard(
        onClick = onClick,
        shape = RectangleShape,
        focusedScale = 1.04f,
        modifier = modifier
            .width(width)
            .aspectRatio(WIDE_RATIO),
    ) {
        Box(Modifier.fillMaxSize()) {
            ArtworkImage(backdropUrl, contentDescription = show.name, fallbackTitle = cleanTitle)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.25f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.82f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.collection),
                    style = MaterialTheme.typography.labelSmall,
                    color = VyooColors.TextOnMedia.copy(alpha = 0.78f),
                )
                Text(
                    text = cleanTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = VyooColors.TextOnMedia,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun EntryLandscapeCard(
    entry: Entry,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    width: Dp,
    modifier: Modifier = Modifier,
    isDownloaded: Boolean = false,
) {
    val name = entry.displayTitle().asString()
    val title = entry.show?.name ?: name
    ArtworkCard(
        title = title,
        subtitle = name.takeIf { it != title } ?: entry.displayCode()?.asString() ?: entry.show?.yearLabel(),
        imageUrl = thumbnailUrl,
        aspectRatio = WIDE_RATIO,
        onClick = onClick,
        progress = entry.progress?.progressFraction ?: 0f,
        modifier = modifier.width(width),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1.0f to Color.Black.copy(alpha = 0.72f))),
        )
        entry.displayCode()?.let { ArtworkBadge(it.asString(), Modifier.align(Alignment.TopStart).padding(7.dp)) }
        if (isDownloaded) DownloadedBadge(Modifier.align(Alignment.TopEnd).padding(7.dp))
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(VyooColors.ThumbnailPlayBg)
                .border(1.dp, VyooColors.TextOnMedia.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_play_arrow),
                contentDescription = null,
                tint = VyooColors.TextOnMedia,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** A few words over a corner of the artwork. */
@Composable
fun ArtworkBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = VyooColors.TextOnMedia,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(VyooColors.BadgeBackground)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Marks artwork of something that is on this device. */
@Composable
internal fun DownloadedBadge(modifier: Modifier = Modifier) {
    Icon(
        painterResource(R.drawable.ic_download_done),
        contentDescription = stringResource(R.string.downloaded),
        tint = VyooColors.AccentHover,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(VyooColors.BadgeBackground)
            .padding(4.dp)
            .size(13.dp),
    )
}

/** Stands in for artwork a title doesn't have. */
@Composable
fun PosterFallback(title: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(VyooColors.Surface, VyooColors.SurfaceRaised),
                ),
            )
            .padding(14.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = VyooColors.TextMuted,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
