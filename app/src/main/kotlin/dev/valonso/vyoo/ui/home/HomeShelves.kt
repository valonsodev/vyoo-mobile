package dev.valonso.vyoo.ui.home

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.ArtworkBadge
import dev.valonso.vyoo.ui.components.ArtworkCard
import dev.valonso.vyoo.ui.components.DownloadedBadge
import dev.valonso.vyoo.ui.components.WIDE_RATIO
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.joinText

/** Phones show these cards small enough for the lowest quality. */
private val shelfThumbnailQuality: ImageQuality
    @Composable get() = if (LocalIsTv.current) ImageQuality.MEDIUM else ImageQuality.LOW

private val shelfCardWidth: Dp
    @Composable get() = if (LocalIsTv.current) 276.dp else 236.dp

/** An entry to play. [onMore] opens its menu. */
@Composable
internal fun ShelfEntryCard(
    entry: Entry,
    isDownloaded: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) = ArtworkCard(
    title = entry.show?.name ?: entry.displayTitle().asString(),
    subtitle = entry.shelfDetail()?.asString(),
    imageUrl = LocalArtwork.current.thumbnail(entry, shelfThumbnailQuality),
    aspectRatio = WIDE_RATIO,
    onClick = onClick,
    progress = entry.progress?.progressFraction ?: 0f,
    onMore = onMore,
    modifier = modifier.width(shelfCardWidth),
) {
    if (isDownloaded) DownloadedBadge(Modifier.align(Alignment.TopEnd).padding(7.dp))
}

/** Which episode it is, and how much is left of it or how long it is. */
internal fun Entry.shelfDetail(): UiText? =
    listOfNotNull(displayCode(), timeLeftLabel() ?: formatRuntimeMinutes(runtime)).joinText(", ")

/** Several new episodes of [show], as one card. */
@Composable
internal fun NewEpisodesCard(show: Show, episodeCount: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = pluralStringResource(R.plurals.new_episode_count, episodeCount, episodeCount)
    ArtworkCard(
        title = show.name,
        subtitle = label,
        imageUrl = LocalArtwork.current.backdrop(show, shelfThumbnailQuality),
        aspectRatio = WIDE_RATIO,
        onClick = onClick,
        imageAlignment = BiasAlignment(0f, -0.35f),
        modifier = modifier.width(shelfCardWidth),
    ) {
        ArtworkBadge(label, Modifier.align(Alignment.TopStart).padding(7.dp))
    }
}
