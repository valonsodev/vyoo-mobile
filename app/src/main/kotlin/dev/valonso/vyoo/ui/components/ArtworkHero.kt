package dev.valonso.vyoo.ui.components

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv

/**
 * What artwork with text on it fades into: the page, or in the light theme a dark colour of its own,
 * as logos are made for dark backgrounds.
 */
private val artworkFade: Color
    @Composable get() = MaterialTheme.colorScheme.background.takeIf { it.luminance() < 0.5f } ?: VyooColors.Background

/**
 * Artwork behind the top of a phone page. It stays clear in the middle, and is darkened only where the
 * page's buttons and text go. The image takes the top [imageFraction] of the height, which crops less
 * of its sides on a tall hero.
 */
@Composable
internal fun HeroArtwork(url: String?, imageFraction: Float, modifier: Modifier = Modifier) {
    val fade = artworkFade
    Box(modifier.background(fade)) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // Weighted to the top, where faces are.
                alignment = BiasAlignment(0f, -0.4f),
                modifier = Modifier.fillMaxWidth().fillMaxHeight(imageFraction),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to fade.copy(alpha = 0.66f),
                        0.24f to fade.copy(alpha = 0f),
                        0.42f to fade.copy(alpha = 0f),
                        // Just before the image ends, so its edge doesn't show.
                        imageFraction - 0.01f to fade,
                    ),
                ),
        )
    }
}

/** Artwork behind the top of a TV page, clear on the right and darkened on the left, where the text goes. */
@Composable
internal fun TvHeroArtwork(url: String?, modifier: Modifier = Modifier) {
    val fade = VyooColors.Background
    Box(modifier.background(VyooColors.Surface)) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                // Weighted to the top, or a banner this wide cuts heads off.
                alignment = BiasAlignment(0f, -0.45f),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to fade.copy(alpha = 0.94f),
                        0.34f to fade.copy(alpha = 0.78f),
                        // Eases out, or bright artwork shows where it ends.
                        0.54f to fade.copy(alpha = 0.38f),
                        0.72f to fade.copy(alpha = 0.12f),
                        0.92f to fade.copy(alpha = 0f),
                    ),
                )
                .background(
                    Brush.verticalGradient(
                        0f to fade.copy(alpha = 0.35f),
                        0.18f to fade.copy(alpha = 0f),
                        0.6f to fade.copy(alpha = 0f),
                        1f to fade,
                    ),
                ),
        )
    }
}

/** The logo of [show], as tall as [height], or its name in [textStyle] when there is none to show. */
@Composable
internal fun TitleLogo(show: Show, textStyle: TextStyle, modifier: Modifier = Modifier, height: Dp = 96.dp) {
    val url = LocalArtwork.current.logo(show)
    var hasFailed by remember(url) { mutableStateOf(false) }
    if (url == null || hasFailed) {
        Text(
            text = show.name,
            style = textStyle,
            color = VyooColors.TextOnMedia,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    } else {
        AsyncImage(
            model = url,
            contentDescription = show.name,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomStart,
            onError = { hasFailed = true },
            modifier = modifier.height(height).widthIn(max = if (LocalIsTv.current) 340.dp else 260.dp).fillMaxWidth(),
        )
    }
}

/** Keeps the status bar's icons light while there is dark artwork behind them, also in the light theme. */
@Composable
internal fun LightStatusBarIcons(enabled: Boolean = true) {
    val view = LocalView.current
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() >= 0.5f
    if (!enabled || !isLightTheme) return
    DisposableEffect(view) {
        val insets = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        insets?.isAppearanceLightStatusBars = false
        onDispose { insets?.isAppearanceLightStatusBars = true }
    }
}
