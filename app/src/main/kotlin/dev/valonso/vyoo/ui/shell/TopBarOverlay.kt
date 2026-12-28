package dev.valonso.vyoo.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The top bar of the main pages on phones, for a page that goes behind it. */
@Stable
internal class TopBarOverlay {
    /** There is artwork behind the bar, which then has no background of its own. */
    var isOverArtwork by mutableStateOf(false)
}

internal val LocalTopBarOverlay = compositionLocalOf<TopBarOverlay?> { null }

/** How much of the top of the page the bar covers; 0 on pages that start below it. */
internal val LocalTopBarInset = compositionLocalOf<Dp> { 0.dp }

/** Tells the top bar whether the page has artwork behind it now. */
@Composable
internal fun TopBarOverArtworkEffect(isOverArtwork: Boolean) {
    val overlay = LocalTopBarOverlay.current ?: return
    DisposableEffect(overlay, isOverArtwork) {
        overlay.isOverArtwork = isOverArtwork
        onDispose { overlay.isOverArtwork = false }
    }
}
