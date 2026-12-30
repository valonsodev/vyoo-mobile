package dev.valonso.vyoo.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.KyooPermission
import dev.valonso.vyoo.data.model.shortDate
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveDialogButton
import dev.valonso.vyoo.ui.components.CheckRow
import dev.valonso.vyoo.ui.components.DialogMessage
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.components.ListDialog
import dev.valonso.vyoo.ui.components.ListDialogRow
import dev.valonso.vyoo.ui.components.UserAvatar
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString

@Composable
internal fun UsersTab(
    state: AdminUiState,
    viewModel: AdminViewModel,
    contentPadding: PaddingValues,
    onOpenDialog: (AdminDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    LazyColumn(modifier, contentPadding = contentPadding) {
        pagedContent(users, R.string.no_users, viewModel::reload, viewModel::loadMore) { list ->
            items(list, key = { it.id }) { user ->
                val isSelf = user.id == state.account?.id
                UserRow(user, isSelf, onClick = { if (!isSelf) onOpenDialog(AdminDialog.UserActions(user)) })
            }
        }
    }
}

@Composable
private fun UserRow(user: Account, isSelf: Boolean, onClick: () -> Unit) {
    GroupRow(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UserAvatar(user.username, LocalArtwork.current.avatar(user.id), size = 36.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (isSelf) stringResource(R.string.you, user.username) else user.username,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                shortDate(user.lastSeen)?.let { DetailText(stringResource(R.string.last_seen, it)) }
                if (user.oidc.isNotEmpty()) {
                    val providers = user.oidc.keys.joinToString(", ") { it.replaceFirstChar(Char::uppercase) }
                    DetailText(stringResource(R.string.signs_in_with, providers))
                }
            }
            when {
                user.isAdmin -> Tag(stringResource(R.string.admin), VyooColors.AccentHover)
                user.verified -> Tag(stringResource(R.string.user), MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Tag(stringResource(R.string.unverified), MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun UserActionsDialog(
    user: Account,
    state: AdminUiState,
    onVerify: () -> Unit,
    onOpen: (AdminDialog) -> Unit,
    onDismiss: () -> Unit,
) {
    val canWrite = state.can(KyooPermission.USERS_WRITE)
    val canDelete = state.can(KyooPermission.USERS_DELETE)
    ListDialog(user.username, onDismiss, busy = state.edit.busy, error = state.edit.error?.asString()) {
        if (!canWrite && !canDelete) item { DialogMessage(stringResource(R.string.you_may_only_view_users_on_this)) }
        if (canWrite) {
            if (!user.verified) item { ListDialogRow(stringResource(R.string.verify), onVerify, stringResource(R.string.let_this_account_use_the_server)) }
            if (!user.isAdmin) item { ListDialogRow(stringResource(R.string.make_admin), { onOpen(AdminDialog.MakeAdmin(user)) }) }
            item {
                ListDialogRow(
                    label = stringResource(R.string.edit_permissions),
                    detail = stringResource(R.string.permissions_granted, user.permissions.size, KyooPermission.ALL.size),
                    onClick = { onOpen(AdminDialog.Permissions(user)) },
                )
            }
        }
        if (canDelete) {
            item { ListDialogRow(stringResource(R.string.delete_user), { onOpen(AdminDialog.DeleteUser(user)) }, destructive = true) }
        }
    }
}

@Composable
internal fun PermissionsDialog(
    title: String,
    initial: Collection<String>,
    state: AdminUiState,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    header: (LazyListScope.() -> Unit)? = null,
    saveLabel: String = stringResource(R.string.save),
    canSave: Boolean = true,
) {
    // Permissions this client doesn't know about are listed too, so saving doesn't drop them.
    val all = remember(title) { (KyooPermission.ALL + initial).distinct() }
    var selected by remember(title) { mutableStateOf(initial.toSet()) }
    ListDialog(title, onDismiss, busy = state.edit.busy, error = state.edit.error?.asString()) {
        header?.invoke(this)
        items(all) { permission ->
            CheckRow(permission, permission in selected) {
                selected = if (permission in selected) selected - permission else selected + permission
            }
        }
        item {
            AdaptiveDialogButton(saveLabel, { onSave(all.filter { it in selected }) }, enabled = !state.edit.busy && canSave)
        }
    }
}
