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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.shortDate
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.components.ListDialogRow
import dev.valonso.vyoo.ui.components.UserAvatar
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString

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
                label = stringResource(R.string.delete_account),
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
                subtitle = link?.let { it.username?.let { username -> stringResource(R.string.linked_as, username) } ?: stringResource(R.string.linked) } ?: stringResource(R.string.sign_in_with, name),
                value = stringResource(if (link != null) R.string.unlink else R.string.link),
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
            title = stringResource(R.string.username),
            value = account.username,
            onClick = { onOpenDialog(AccountDialog.Username) },
        )
        GroupDivider()
        SettingPickerRow(
            title = stringResource(R.string.email),
            value = account.email.ifBlank { stringResource(R.string.not_set) },
            onClick = { onOpenDialog(AccountDialog.Email) },
        )
        GroupDivider()
        SettingPickerRow(
            title = stringResource(R.string.password),
            subtitle = if (account.hasPassword) null else stringResource(R.string.this_account_signs_in_with_sso_only),
            value = stringResource(if (account.hasPassword) R.string.change else R.string.set),
            onClick = { onOpenDialog(AccountDialog.Password) },
        )
        // TVs have no photo picker.
        if (!LocalIsTv.current) {
            GroupDivider()
            SettingPickerRow(
                title = stringResource(R.string.profile_picture),
                value = stringResource(R.string.change),
                onClick = { pickAvatar.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            )
        }
        GroupDivider()
        ListDialogRow(
            label = stringResource(R.string.remove_profile_picture),
            onClick = { onOpenDialog(AccountDialog.RemoveAvatar) },
        )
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
                title = stringResource(R.string.sign_in_a_tv),
                subtitle = stringResource(R.string.enter_the_code_your_tv_shows),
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
                label = stringResource(R.string.couldnt_load_sessions),
                detail = stringResource(R.string.tap_to_retry, state.sessionsError.asString()),
                onClick = onRetry,
            )
            else -> state.sessions.forEachIndexed { index, session ->
                if (index > 0) GroupDivider()
                SettingPickerRow(
                    title = session.device?.takeIf { it.isNotBlank() } ?: stringResource(R.string.unknown_device),
                    subtitle = shortDate(session.lastUsed)?.let { stringResource(R.string.last_used, it) },
                    value = stringResource(if (session.current) R.string.this_device else R.string.sign_out),
                    onClick = { if (!session.current) onOpenDialog(AccountDialog.Revoke(session)) },
                )
            }
        }
    }
    if (state.sessions.any { !it.current }) {
        GroupDivider()
        GroupCard {
            ListDialogRow(
                label = stringResource(R.string.sign_out_all_other_devices),
                destructive = true,
                onClick = { onOpenDialog(AccountDialog.RevokeOthers) },
            )
        }
    }
}
