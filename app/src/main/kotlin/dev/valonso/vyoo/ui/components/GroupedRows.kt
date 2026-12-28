package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** Rows that belong together. They lie flat on the page, with no surface or border of their own. */
@Composable
internal fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), content = content)
}

@Composable
internal fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = Dp.Hairline,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
    )
}

/** A clickable full-width row, outlined while focused on TV. [checked] is for one that turns something on and off. */
@Composable
internal fun GroupRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    content: @Composable () -> Unit,
) {
    if (LocalIsTv.current) {
        val state = if (checked != null) Modifier.semantics { toggleableState = ToggleableState(checked) } else Modifier
        TvRowSurface(onClick, modifier.then(state), focusedContentColor = VyooColors.TextPrimary, content = content)
    } else {
        val click = when (checked) {
            null -> Modifier.clickable(onClick = onClick)
            else -> Modifier.toggleable(checked, role = Role.Checkbox) { onClick() }
        }
        Box(modifier.fillMaxWidth().then(click)) { content() }
    }
}

/** The TV surface of list rows: transparent, then raised and outlined while focused. */
@Composable
internal fun TvRowSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusedContentColor: Color = VyooColors.TextOnMedia,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    TvSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = VyooColors.TextPrimary,
            focusedContainerColor = VyooColors.SurfaceRaised,
            focusedContentColor = focusedContentColor,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, VyooColors.Accent), shape = shape),
        ),
    ) {
        BridgeTvContentColor(content)
    }
}

/** One of several things that can be picked together. */
@Composable
internal fun CheckRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    GroupRow(onClick = onToggle, checked = checked) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
