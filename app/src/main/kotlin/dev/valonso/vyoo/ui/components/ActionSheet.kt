package dev.valonso.vyoo.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString

/** Something to do with what an [ActionSheet] is about. */
internal data class SheetAction(
    val label: UiText,
    @DrawableRes val icon: Int,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/** What can be done with [entry]. */
@Composable
internal fun EntrySheet(
    entry: Entry,
    title: String,
    details: List<UiText>,
    actions: List<SheetAction>,
    onDismiss: () -> Unit,
    description: String? = null,
) = ActionSheet(title, details, actions, onDismiss, description) { modifier ->
    Box(modifier.aspectRatio(WIDE_RATIO).clipToBounds()) {
        ArtworkImage(LocalArtwork.current.thumbnail(entry, ImageQuality.LOW), contentDescription = null, fallbackTitle = title)
        if (entry.isOngoing) {
            HairlineProgressBar(entry.progress?.progressFraction ?: 0f, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * A list of things to do, under what they are about. Any of them closes the sheet before it runs. On
 * TV it may be opened with a long press.
 */
@Composable
internal fun ActionSheet(
    title: String,
    details: List<UiText>,
    actions: List<SheetAction>,
    onDismiss: () -> Unit,
    description: String? = null,
    artwork: @Composable (modifier: Modifier) -> Unit,
) = AdaptiveSheet(onDismiss) {
    val isTv = LocalIsTv.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) {
        if (isTv) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .ignoresHeldKey()
            .verticalScroll(rememberScrollState())
            .then(if (isTv) Modifier.padding(top = 20.dp) else Modifier.navigationBarsPadding())
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            artwork(Modifier.width(112.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                details.forEach { detail ->
                    Text(
                        text = detail.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (!description.isNullOrBlank()) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // On TV it couldn't be scrolled to, as there is nothing in it to focus.
                maxLines = if (isTv) 5 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            )
        }
        HorizontalDivider(Modifier.padding(bottom = if (isTv) 8.dp else 0.dp), color = MaterialTheme.colorScheme.outlineVariant)
        actions.forEachIndexed { index, action ->
            ActionRow(
                action = action,
                onClick = {
                    onDismiss()
                    action.onClick()
                },
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
    }
}

@Composable
private fun ActionRow(action: SheetAction, onClick: () -> Unit, modifier: Modifier) {
    if (LocalIsTv.current) {
        TvRowSurface(onClick, modifier.padding(horizontal = 10.dp)) { ActionContent(action, sidePadding = 10.dp) }
    } else {
        Box(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
            ActionContent(action, sidePadding = 20.dp)
        }
    }
}

@Composable
private fun ActionContent(action: SheetAction, sidePadding: Dp) {
    val color = if (action.destructive) MaterialTheme.colorScheme.error else LocalContentColor.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = sidePadding, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Icon(painterResource(action.icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(action.label.asString(), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
