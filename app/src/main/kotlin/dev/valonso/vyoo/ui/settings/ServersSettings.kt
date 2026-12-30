package dev.valonso.vyoo.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** Who this server is signed in as, or null when it doesn't say. */
internal val ServerEntity.accountLabel: String?
    @Composable get() = if (isGuest) stringResource(R.string.guest) else username?.takeIf { it.isNotBlank() }

@Composable
internal fun ServersSettings(
    servers: List<ServerEntity>,
    onSwitchServer: (Long) -> Unit,
    onAddServer: () -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    val isTv = LocalIsTv.current
    val haptic = rememberHapticAction()
    GroupCard {
        servers.forEach { server ->
            ServerRow(
                server = server,
                onSelect = {
                    haptic(HapticFeedbackConstants.CLOCK_TICK)
                    // A TV row has no menu button: selecting it opens the menu.
                    if (isTv) {
                        onOpenDialog(SettingsDialog.ServerMenu(server))
                    } else if (!server.isActive) {
                        onSwitchServer(server.id)
                    }
                },
                onOpenMenu = {
                    haptic(HapticFeedbackConstants.CONTEXT_CLICK)
                    onOpenDialog(SettingsDialog.ServerMenu(server))
                },
            )
            GroupDivider()
        }
        AddServerRow(
            onClick = {
                haptic(HapticFeedbackConstants.CONTEXT_CLICK)
                onAddServer()
            },
        )
    }
}

@Composable
private fun ServerRow(server: ServerEntity, onSelect: () -> Unit, onOpenMenu: () -> Unit) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    GroupRow(onClick = onSelect) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = if (isTv) 16.dp else 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (server.isActive) colors.primary else colors.outline),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(server.baseUrl, server.accountLabel).joinToString("   "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (server.isActive) {
                Text(text = stringResource(R.string.active), style = MaterialTheme.typography.labelMedium, color = colors.primary)
            }
            if (!isTv) {
                IconButton(onClick = onOpenMenu, modifier = Modifier.size(38.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.server_options),
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AddServerRow(onClick: () -> Unit) {
    GroupRow(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.add_server),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
