package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.components.HeroArtwork
import dev.valonso.vyoo.ui.components.LightStatusBarIcons
import dev.valonso.vyoo.ui.components.PageBackButton
import dev.valonso.vyoo.ui.components.TitleLogo
import dev.valonso.vyoo.ui.components.TvHeroArtwork
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.genreLabel
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.textOf

/** The top of the page: the title over its artwork, with the ways out of the page and into its menu. */
@Composable
internal fun DetailHero(
    show: Show,
    actions: List<TitleAction>,
    page: DetailPageState,
    onBack: () -> Unit,
    backModifier: Modifier,
) {
    val isTv = LocalIsTv.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTv) 268.dp else 340.dp),
    ) {
        val backdropUrl = LocalArtwork.current.backdrop(show, ImageQuality.HIGH)
        if (isTv) {
            TvHeroArtwork(backdropUrl, Modifier.matchParentSize())
        } else {
            HeroArtwork(backdropUrl, imageFraction = 1f, Modifier.matchParentSize())
            LightStatusBarIcons()
        }
        PageBackButton(onBack, backModifier)
        if (actions.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                    .padding(horizontal = pagePadding, vertical = 12.dp),
            ) {
                ActionsMenu(
                    actions = actions,
                    expanded = page.panel == DetailPanel.ACTIONS,
                    onOpen = { page.open(DetailPanel.ACTIONS) },
                    onDismiss = page::closePanel,
                )
            }
        }
        HeroTitle(
            show,
            Modifier.align(Alignment.BottomStart).padding(horizontal = if (isTv) 40.dp else pagePadding, vertical = 6.dp),
        )
    }
}

@Composable
private fun ActionsMenu(actions: List<TitleAction>, expanded: Boolean, onOpen: () -> Unit, onDismiss: () -> Unit) {
    AdaptiveIconCircleButton(
        icon = R.drawable.ic_more_vert,
        contentDescription = stringResource(R.string.more_actions),
        onClick = onOpen,
    )
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        actions.forEachIndexed { index, action ->
            if (action.destructive && index > 0) {
                HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
            val color = MaterialTheme.colorScheme.run { if (action.destructive) error else onSurface }
            DropdownMenuItem(
                text = { Text(action.label.asString(), color = color) },
                leadingIcon = { Icon(painterResource(action.icon), contentDescription = null, tint = color) },
                onClick = action.onClick,
            )
        }
    }
}

@Composable
private fun HeroTitle(show: Show, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TitleLogo(show, MaterialTheme.typography.run { if (LocalIsTv.current) displaySmall else headlineLarge })
        val meta = remember(show) { show.metaLine() }
        if (meta != null) {
            Text(
                text = meta.asString(),
                style = MaterialTheme.typography.bodyMedium,
                color = VyooColors.TextOnMedia.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Episodes are only counted when some are missing. */
internal fun Show.metaLine(): UiText? = listOfNotNull(
    yearLabel()?.asText(),
    formatRuntimeMinutes(runtime).takeIf { isMovie },
    topRatingOutOfTen()?.let { "★ $it".asText() },
    if (isSerie && availableCount != null && entriesCount != null && availableCount < entriesCount) {
        textOf(R.string.available_episodes, availableCount, entriesCount)
    } else {
        null
    },
    genres.take(2).map(::genreLabel).joinText(", "),
).joinText("    ")
