package dev.valonso.vyoo.ui.people

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.components.CenteredMessage
import dev.valonso.vyoo.ui.components.CenteredSpinner
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** Room under the last row of a page that reaches the bottom of the screen. */
internal val detailPageBottomPadding: Dp
    @Composable get() = (if (LocalIsTv.current) 64.dp else 40.dp) +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * A person's or studio's page once its [content] is known, or what keeps it from being shown. On TV,
 * focus starts on the item registered as `back`.
 */
@Composable
internal fun <T : Any> DetailPage(
    content: T?,
    isLoading: Boolean,
    isOffline: Boolean,
    error: String?,
    errorTitle: String,
    focusRegistry: TvFocusRegistry,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    page: @Composable (T) -> Unit,
) {
    val isTv = LocalIsTv.current
    LaunchedEffect(isTv, isLoading, error) {
        if (isTv && !isLoading) {
            withFrameNanos { }
            focusRegistry.restoreFocus(if (content == null) "retry" else "back")
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when {
            isOffline -> CenteredMessage(
                title = stringResource(R.string.offline_mode_is_on),
                body = stringResource(R.string.go_online_to_load_this_page),
                actionLabel = stringResource(R.string.back),
                onAction = onBack,
                requestActionFocus = true,
            )
            content != null -> page(content)
            isLoading -> CenteredSpinner()
            else -> CenteredMessage(
                title = errorTitle,
                body = error.orEmpty(),
                actionLabel = stringResource(R.string.try_again),
                onAction = onRetry,
                actionModifier = Modifier.tvFocusItem(focusRegistry, "retry"),
            )
        }
    }
}
