package dev.valonso.vyoo.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.player.SkipPrompt
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString

/** The last [value] there was, for what shows it to keep showing it as it fades out. */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    return value ?: last
}

/** A short message at the top, moved below the title while the HUD shows. */
@Composable
internal fun PlayerNotice(message: () -> UiText?, visible: Boolean, belowTitle: Boolean, modifier: Modifier = Modifier) {
    val top = animateDpAsState(
        targetValue = if (!belowTitle) 22.dp else if (LocalIsTv.current) 86.dp else 72.dp,
        animationSpec = tween(160),
        label = "noticeTopPadding",
    )
    val current = message()
    val shown = rememberLastNonNull(current)
    AnimatedVisibility(
        visible = visible && current != null,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(180)),
        modifier = modifier
            .statusBarsPadding()
            .offset { IntOffset(0, top.value.roundToPx()) },
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, VyooColors.Border.copy(alpha = 0.7f)),
        ) {
            Text(
                text = shown?.asString().orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = VyooColors.TextOnMedia,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun PlaybackError(message: String, onRetry: () -> Unit, retryFocus: FocusRequester) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        StateMessagePanel(
            title = stringResource(R.string.playback_error),
            body = message,
            actionLabel = stringResource(R.string.retry),
            onAction = onRetry,
            actionModifier = Modifier.focusRequester(retryFocus),
        )
    }
}

/** Skips the intro, credits or whatever chapter is playing. */
@Composable
internal fun SkipButton(
    prompt: SkipPrompt?,
    visible: Boolean,
    onSkip: () -> Unit,
    focus: PlayerFocus,
    besideCenterControls: Boolean,
    aboveBottomBar: Boolean,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val shown = rememberLastNonNull(prompt)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .displayCutoutPadding()
            .navigationBarsPadding()
            .padding(end = if (isTv) 36.dp else 20.dp, bottom = if (aboveBottomBar) 144.dp else 36.dp),
    ) {
        if (shown == null) return@AnimatedVisibility
        AdaptiveActionButton(
            text = stringResource(shown.label),
            icon = R.drawable.ic_skip_next,
            primary = true,
            onClick = onSkip,
            modifier = Modifier
                .focusRequester(focus.skipButton)
                .then(
                    if (isTv && besideCenterControls) {
                        Modifier.focusProperties { left = focus.lastCenterControl }
                    } else {
                        Modifier
                    },
                )
                .onFocusChanged { focus.skipButtonFocused = it.isFocused },
        )
    }
}

@Composable
internal fun UnlockButton(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(20.dp),
    ) {
        AdaptiveActionButton(
            text = stringResource(R.string.unlock_controls),
            icon = R.drawable.ic_lock_open,
            primary = false,
            onClick = onUnlock,
        )
    }
}
