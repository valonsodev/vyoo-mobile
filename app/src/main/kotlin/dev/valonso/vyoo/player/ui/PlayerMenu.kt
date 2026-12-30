package dev.valonso.vyoo.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.PositionedSubtitleSample

/** The open panel: a sheet from the bottom on phones, a drawer from the right on TV. */
@Composable
internal fun PlayerMenu(
    state: PlayerUiState,
    screen: PlayerScreenState,
    visible: Boolean,
    isLandscape: Boolean,
) {
    var confirmStyleReset by remember { mutableStateOf(false) }
    if (confirmStyleReset) {
        ConfirmDialog(
            title = stringResource(R.string.reset_subtitle_style),
            description = stringResource(R.string.font_size_colors_and_position_go_back),
            action = stringResource(R.string.reset),
            onConfirm = {
                confirmStyleReset = false
                screen.player.updateSubtitleStyle { SubtitleStyleSettings() }
            },
            onDismiss = { confirmStyleReset = false },
        )
    }

    val lastPanel = rememberLastNonNull(screen.panel)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(150)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val panel = lastPanel ?: return@AnimatedVisibility
        val editsStyle = panel == PlayerPanel.SUBTITLE_STYLE
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = if (screen.isTv) 0.52f else 0.46f))
                    .pointerInput(screen) { detectTapGestures { screen.closePanel() } },
            )
            if (editsStyle) {
                PositionedSubtitleSample(
                    style = state.settings.subtitleStyle,
                    baseFontSp = if (screen.isTv) 22f else 18f,
                    onMove = if (screen.isTv) {
                        null
                    } else {
                        { position -> screen.player.updateSubtitleStyle { it.copy(bottomPaddingFraction = position) } }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(besideMenu(screen.isTv, isLandscape)),
                )
            }
            if (screen.isTv) {
                TvPlayerPanel(
                    panel = panel,
                    state = state,
                    screen = screen,
                    onResetSubtitleStyle = { confirmStyleReset = true },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .animateEnterExit(
                            enter = slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { it },
                            exit = slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { it },
                        )
                        // Keeps clicks on the panel from reaching the scrim, which would close it.
                        .pointerInput(Unit) { detectTapGestures { } },
                )
            } else {
                PhonePlayerSheet(
                    panel = panel,
                    state = state,
                    screen = screen,
                    isLandscape = isLandscape,
                    onResetSubtitleStyle = { confirmStyleReset = true },
                    modifier = Modifier
                        // Moved aside in landscape, to leave room for the preview.
                        .align(if (editsStyle && isLandscape) Alignment.BottomEnd else Alignment.BottomCenter)
                        .animateEnterExit(
                            enter = slideInVertically(tween(210, easing = FastOutSlowInEasing)) { it / 2 },
                            exit = slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { it / 2 },
                        ),
                )
            }
        }
    }
}

/** What the menu covers of the screen, for the subtitle preview to stay clear of. */
@Composable
private fun besideMenu(isTv: Boolean, isLandscape: Boolean): PaddingValues {
    val window = LocalWindowInfo.current.containerDpSize
    return when {
        isTv -> PaddingValues(end = TV_PANEL_WIDTH)
        isLandscape -> PaddingValues(end = phoneLandscapeSheetWidth(window.width))
        else -> PaddingValues(bottom = phoneSheetMaxHeight(window.height, isLandscape = false))
    }
}
