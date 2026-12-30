package dev.valonso.vyoo.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.HairlineProgressBar
import dev.valonso.vyoo.ui.components.HeroArtwork
import dev.valonso.vyoo.ui.components.TitleLogo
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.TvHeroArtwork
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.navigation.playLabel
import dev.valonso.vyoo.ui.settings.icon
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.genreLabel
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.textOf
import kotlinx.coroutines.delay

/** What a hero is about: a title and, when it is there to be gone on with, which [entry] of it. */
internal data class HeroContent(val show: Show, val entry: Entry? = null)

private fun HeroContent.playLabel(): UiText = when {
    entry == null -> show.playLabel()
    entry.isOngoing -> textOf(R.string.resume)
    else -> textOf(R.string.play)
}

/**
 * The hero on TV: what [preview] gives or, without one, [featured]. It follows with a delay, so
 * moving quickly along a shelf doesn't load a full-size backdrop for every card on the way.
 */
@Composable
internal fun TvHero(
    featured: HeroContent,
    preview: () -> HeroContent?,
    focusRegistry: TvFocusRegistry?,
    onPlay: (HeroContent) -> Unit,
    onDetails: (Show) -> Unit,
    modifier: Modifier = Modifier,
) {
    val target = preview() ?: featured
    var shown by remember { mutableStateOf(featured) }
    LaunchedEffect(target) {
        if (target.show.id != shown.show.id) delay(220L)
        shown = target
    }
    TvHeroBanner(
        content = shown,
        focusRegistry = focusRegistry,
        onPlay = { onPlay(shown) },
        onDetails = { onDetails(shown.show) },
        modifier = modifier,
    )
}

@Composable
private fun TvHeroBanner(
    content: HeroContent,
    focusRegistry: TvFocusRegistry?,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (show, entry) = content
    // Low enough for its text to stay in sight while the focus is on the shelf below.
    Box(modifier.fillMaxWidth().height(312.dp)) {
        TvHeroArtwork(LocalArtwork.current.backdrop(show, ImageQuality.HIGH), Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 36.dp, vertical = 14.dp)
                .widthIn(max = 540.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TitleLogo(show, MaterialTheme.typography.displaySmall, height = 64.dp)
            if (entry != null) HeroEntryProgress(entry) else HeroMeta(show)
            val description = entry?.description?.takeIf { it.isNotBlank() } ?: show.description
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = VyooColors.TextOnMedia.copy(alpha = 0.82f),
                    maxLines = if (entry != null) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AdaptiveActionButton(
                    text = content.playLabel().asString(),
                    icon = R.drawable.ic_play_arrow,
                    primary = true,
                    onClick = onPlay,
                    modifier = Modifier.tvFocusItem(focusRegistry, "hero_play"),
                )
                AdaptiveActionButton(
                    text = stringResource(R.string.details),
                    icon = R.drawable.ic_info,
                    primary = false,
                    onClick = onDetails,
                    modifier = Modifier.tvFocusItem(focusRegistry, "hero_details"),
                )
            }
        }
    }
}

/** The hero on phones, which goes behind the top bar. */
@Composable
internal fun PhoneHero(
    content: HeroContent,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (show, entry) = content
    val window = LocalWindowInfo.current.containerDpSize
    val isTall = window.height > window.width
    Box(modifier.fillMaxWidth().height(phoneHeroHeight(window.height))) {
        HeroArtwork(
            url = LocalArtwork.current.backdrop(show, ImageQuality.HIGH),
            imageFraction = if (isTall) 0.76f else 1f,
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = pagePadding, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TitleLogo(show, MaterialTheme.typography.displaySmall)
            if (entry != null) HeroEntryProgress(entry) else HeroMeta(show)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdaptiveActionButton(
                    text = content.playLabel().asString(),
                    icon = R.drawable.ic_play_arrow,
                    primary = true,
                    onClick = onPlay,
                    modifier = Modifier.weight(1f),
                )
                AdaptiveActionButton(
                    text = stringResource(R.string.details),
                    icon = R.drawable.ic_info,
                    primary = false,
                    onClick = onDetails,
                )
            }
        }
    }
}

/** Tall, but never so much that nothing below it shows. */
internal fun phoneHeroHeight(windowHeight: Dp): Dp =
    (windowHeight * 0.56f).coerceIn(340.dp, 540.dp).coerceAtMost(windowHeight * 0.85f)

/** Which episode comes next and, if it was left halfway, how much of it is left. */
@Composable
private fun HeroEntryProgress(entry: Entry) {
    val label = listOfNotNull(entry.displayCode(), entry.name?.takeIf { it.isNotBlank() && it != entry.show?.name }?.asText())
        .joinText(", ")
    val timeLeft = entry.timeLeftLabel()
    if (label == null && !entry.isOngoing) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            Text(
                text = label.asString(),
                style = MaterialTheme.typography.titleSmall,
                color = VyooColors.TextOnMedia,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.isOngoing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HairlineProgressBar(entry.progress?.progressFraction ?: 0f, Modifier.weight(1f))
                if (timeLeft != null) {
                    Text(
                        text = timeLeft.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = VyooColors.TextOnMedia.copy(alpha = 0.78f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMeta(show: Show) {
    val meta = listOfNotNull(
        show.yearLabel()?.asText(),
        formatRuntimeMinutes(show.runtime),
        show.topRatingOutOfTen()?.let { "★ $it".asText() },
        show.genres.take(2).map(::genreLabel).joinText(", "),
    ).joinText("   ") ?: return
    Text(
        text = meta.asString(),
        style = MaterialTheme.typography.bodyMedium,
        color = VyooColors.TextOnMedia.copy(alpha = 0.78f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
