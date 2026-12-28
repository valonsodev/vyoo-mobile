package dev.valonso.vyoo.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import dev.valonso.vyoo.ui.theme.VyooColors

/** A button for the remote, which shows its focus by turning to the accent color. [border] is for when it isn't focused. */
@Composable
internal fun TvAccentButton(
    onClick: () -> Unit,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: Border = Border.None,
    content: @Composable () -> Unit,
) {
    TvSurface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            contentColor = contentColor,
            focusedContainerColor = VyooColors.Accent,
            focusedContentColor = VyooColors.AccentText,
            disabledContainerColor = containerColor.copy(alpha = containerColor.alpha * 0.4f),
            disabledContentColor = contentColor.copy(alpha = contentColor.alpha * 0.5f),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        border = ClickableSurfaceDefaults.border(border = border, focusedBorder = Border.None),
    ) {
        BridgeTvContentColor(content)
    }
}
