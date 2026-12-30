package dev.valonso.vyoo.ui.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.Paged
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.util.asString

/**
 * The items of a paged list as [content] shows them, then a button for its next page. While there are none to show, a
 * spinner, the error or [emptyMessage] instead.
 */
internal fun <T> LazyListScope.pagedContent(
    paged: Paged<T>,
    @StringRes emptyMessage: Int,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    content: LazyListScope.(List<T>) -> Unit,
) {
    when {
        paged.items.isNotEmpty() -> {
            content(paged.items)
            if (paged.error != null) item(key = "error") { DetailText(paged.error.asString(), Modifier.padding(16.dp)) }
            if (paged.next != null) {
                item(key = "load_more") { LoadMoreRow(loading = paged.isLoading || paged.isLoadingMore, onLoadMore) }
            }
        }
        paged.isLoading -> item { CenteredSpinner() }
        paged.error != null -> item {
            StateMessagePanel(
                title = stringResource(R.string.couldnt_load),
                body = paged.error.asString(),
                actionLabel = stringResource(R.string.retry),
                onAction = onRetry,
            )
        }
        else -> item {
            Text(
                stringResource(emptyMessage),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
internal fun CenteredSpinner() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun LoadMoreRow(loading: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(24.dp))
        } else {
            AdaptiveActionButton(stringResource(R.string.load_more), onClick, primary = false)
        }
    }
}

@Composable
internal fun Tag(label: String, color: Color) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** A quieter line under a row's title. */
@Composable
internal fun DetailText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
