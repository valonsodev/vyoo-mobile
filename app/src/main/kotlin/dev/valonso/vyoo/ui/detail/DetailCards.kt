package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.Extra
import dev.valonso.vyoo.data.model.StaffRole
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.ArtworkBadge
import dev.valonso.vyoo.ui.components.ArtworkCard
import dev.valonso.vyoo.ui.components.PersonPortrait
import dev.valonso.vyoo.ui.components.WIDE_RATIO
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.staffRoleLabel

@Composable
internal fun ExtraDetailCard(
    extra: Extra,
    width: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = stringResource(extra.kindLabel())
    ArtworkCard(
        title = extra.name.ifBlank { kind },
        subtitle = listOfNotNull(kind, formatRuntimeMinutes(extra.runtime)?.asString()).joinToString(", "),
        imageUrl = LocalArtwork.current.image(
            extra.thumbnail,
            if (LocalIsTv.current) ImageQuality.MEDIUM else ImageQuality.LOW,
        ),
        aspectRatio = WIDE_RATIO,
        onClick = onClick,
        progress = extra.progress?.progressFraction ?: 0f,
        modifier = modifier.width(width),
    ) {
        ArtworkBadge(kind, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}

@Composable
internal fun StaffCard(
    role: StaffRole,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrl = LocalArtwork.current.image(role.staff.image, ImageQuality.LOW)
    AdaptiveFocusCard(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        containerColor = Color.Transparent,
        focusedScale = 1.04f,
        modifier = modifier.width(100.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PersonPortrait(role.staff.name, imageUrl)
            Text(
                text = role.staff.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = role.character?.name?.takeIf { it.isNotBlank() } ?: staffRoleLabel(role.kind)?.asString().orEmpty()
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A boxed word that only informs, such as a tag or a codec. */
@Composable
internal fun StaticLabel(text: String, cornerRadius: Dp, horizontalPadding: Dp, verticalPadding: Dp) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
        )
    }
}
