package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors

const val POSTER_RATIO = 2f / 3f
const val WIDE_RATIO = 16f / 9f

/**
 * Artwork to press, over its [title] and a line about it. [progress] is how much was watched, from 0
 * to 1. [modifier] is for the whole and [cardModifier] for the part that takes focus. [onMore] opens
 * a menu by pressing the artwork for long or, on phones, from a button next to the title.
 */
@Composable
fun ArtworkCard(
    title: String,
    subtitle: String?,
    imageUrl: String?,
    aspectRatio: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
    fallbackTitle: String = title,
    imageAlignment: Alignment = Alignment.Center,
    titleLines: Int = 1,
    progress: Float = 0f,
    onMore: (() -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AdaptiveFocusCard(
            onClick = onClick,
            shape = RectangleShape,
            focusedScale = 1.04f,
            onLongClick = onMore,
            modifier = cardModifier.fillMaxWidth().aspectRatio(aspectRatio),
        ) {
            Box(Modifier.fillMaxSize()) {
                ArtworkImage(imageUrl, contentDescription = title, fallbackTitle, imageAlignment)
                overlay()
                if (progress > 0.01f) HairlineProgressBar(progress, Modifier.align(Alignment.BottomCenter))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    minLines = titleLines,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onMore != null && !LocalIsTv.current) MoreButton(stringResource(R.string.options_for, title), onMore)
        }
    }
}

/** Opens the menu of what it is next to. */
@Composable
internal fun MoreButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier.size(40.dp)) {
        Icon(
            painterResource(R.drawable.ic_more_vert),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** An image filling its place or, without one, [fallbackTitle] on a plain background. */
@Composable
fun ArtworkImage(
    url: String?,
    contentDescription: String?,
    fallbackTitle: String,
    alignment: Alignment = Alignment.Center,
) {
    if (url == null) return PosterFallback(fallbackTitle)
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        alignment = alignment,
        modifier = Modifier.fillMaxSize(),
    )
}

/** Someone's face in a circle, or their initials. */
@Composable
fun PersonPortrait(name: String, imageUrl: String?, size: Dp = 68.dp) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(VyooColors.SurfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        if (imageUrl != null) {
            AsyncImage(imageUrl, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(name.take(2).uppercase(), style = MaterialTheme.typography.titleMedium, color = VyooColors.TextMuted)
        }
    }
}
