package dev.valonso.vyoo.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.shortDate
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.components.ListDialogRow
import dev.valonso.vyoo.ui.components.UserAvatar
import dev.valonso.vyoo.ui.theme.LocalIsTv

@Composable
internal fun AccountSettings(
    state: AccountUiState,
    onPickAvatar: (Uri) -> Unit,
    onLinkSso: (provider: String) -> Unit,
    onOpenDialog: (AccountDialog) -> Unit,
) {
    val account = state.account ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AccountHeader(account, state.avatarUrl, busy = state.edit.busy)
        AccountFields(account, onPickAvatar, onOpenDialog)
        SsoProviders(account, state, onLinkSso, onOpenDialog)
        GroupCard {
            ListDialogRow(
                label = "Delete account",
                destructive = true,
                onClick = { onOpenDialog(AccountDialog.DeleteAccount) },
            )
        }
    }
}

/** The SSO providers linked to the account, then those that can be. */
@Composable
private fun SsoProviders(
    account: Account,
    state: AccountUiState,
    onLink: (provider: String) -> Unit,
    onOpenDialog: (AccountDialog) -> Unit,
) {
    // Linking takes a browser, which TVs don't have.
    val available = if (LocalIsTv.current) emptyList() else state.oidcProviders.keys - account.oidc.keys
    val providers = account.oidc.keys + available
    if (providers.isEmpty()) return
    GroupCard {
        providers.forEachIndexed { index, provider ->
            if (index > 0) GroupDivider()
            val name = state.providerName(provider)
            val link = account.oidc[provider]
            SettingPickerRow(
                title = name,
                subtitle = link?.let { it.username?.let { username -> "Linked as $username" } ?: "Linked" } ?: "Sign in with $name",
                value = if (link != null) "Unlink" else "Link",
                onClick = { if (link != null) onOpenDialog(AccountDialog.Unlink(provider, name)) else onLink(provider) },
            )
        }
    }
}

@Composable
private fun AccountHeader(account: Account, avatarUrl: String?, busy: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        UserAvatar(account.username, avatarUrl, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                account.username,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (account.email.isNotBlank()) {
                Text(
                    account.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (busy) CircularProgressIndicator(Modifier.padding(4.dp))
    }
}

@Composable
private fun AccountFields(account: Account, onPickAvatar: (Uri) -> Unit, onOpenDialog: (AccountDialog) -> Unit) {
    val pickAvatar = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(onPickAvatar) }
    GroupCard {
        SettingPickerRow(
            title = "Username",
            value = account.username,
            onClick = { onOpenDialog(AccountDialog.Username) },
        )
        GroupDivider()
        SettingPickerRow(
            title = "Email",
            value = account.email.ifBlank { "Not set" },
            onClick = { onOpenDialog(AccountDialog.Email) },
        )
        GroupDivider()
        SettingPickerRow(
            title = "Password",
            subtitle = if (account.hasPassword) null else "This account signs in with SSO only",
            value = if (account.hasPassword) "Change" else "Set",
            onClick = { onOpenDialog(AccountDialog.Password) },
        )
        // TVs have no photo picker.
        if (!LocalIsTv.current) {
            GroupDivider()
            SettingPickerRow(
                title = "Profile picture",
                value = "Change",
                onClick = { pickAvatar.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            )
        }
        GroupDivider()
        ListDialogRow(label = "Remove profile picture", onClick = { onOpenDialog(AccountDialog.RemoveAvatar) })
    }
}

@Composable
internal fun SessionsSettings(
    state: AccountUiState,
    onRetry: () -> Unit,
    onOpenDialog: (AccountDialog) -> Unit,
) {
    // Approving a code adds a device to this list, so it starts here too. A TV is the one asking, not approving.
    if (!LocalIsTv.current) {
        GroupCard {
            SettingPickerRow(
                title = "Sign in a TV",
                subtitle = "Enter the code your TV shows",
                value = "",
                onClick = { onOpenDialog(AccountDialog.SignInTv) },
            )
        }
        GroupDivider()
    }
    GroupCard {
        when {
            state.sessions.isEmpty() && state.sessionsLoading -> Box(
                Modifier.fillMaxWidth().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            state.sessions.isEmpty() && state.sessionsError != null -> ListDialogRow(
                label = "Couldn't load sessions",
                detail = "${state.sessionsError} Tap to retry.",
                onClick = onRetry,
            )
            else -> state.sessions.forEachIndexed { index, session ->
                if (index > 0) GroupDivider()
                SettingPickerRow(
                    title = session.device?.takeIf { it.isNotBlank() } ?: "Unknown device",
                    subtitle = shortDate(session.lastUsed)?.let { "Last used $it" },
                    value = if (session.current) "This device" else "Sign out",
                    onClick = { if (!session.current) onOpenDialog(AccountDialog.Revoke(session)) },
                )
            }
        }
    }
    if (state.sessions.any { !it.current }) {
        GroupDivider()
        GroupCard {
            ListDialogRow(
                label = "Sign out all other devices",
                destructive = true,
                onClick = { onOpenDialog(AccountDialog.RevokeOthers) },
            )
        }
    }
}
