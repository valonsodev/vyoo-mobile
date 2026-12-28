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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
        pagedContent(users, "No users.", viewModel::reload, viewModel::loadMore) { list ->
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
                    user.username + if (isSelf) " (you)" else "",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                shortDate(user.lastSeen)?.let { DetailText("Last seen $it") }
                if (user.oidc.isNotEmpty()) {
                    val providers = user.oidc.keys.joinToString(", ") { it.replaceFirstChar(Char::uppercase) }
                    DetailText("Signs in with $providers")
                }
            }
            when {
                user.isAdmin -> Tag("Admin", VyooColors.AccentHover)
                user.verified -> Tag("User", MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Tag("Unverified", MaterialTheme.colorScheme.error)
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
    ListDialog(user.username, onDismiss, busy = state.edit.busy, error = state.edit.error) {
        if (!canWrite && !canDelete) item { DialogMessage("You may only view users on this server.") }
        if (canWrite) {
            if (!user.verified) item { ListDialogRow("Verify", onVerify, "Let this account use the server") }
            if (!user.isAdmin) item { ListDialogRow("Make admin", { onOpen(AdminDialog.MakeAdmin(user)) }) }
            item {
                ListDialogRow(
                    label = "Edit permissions",
                    detail = "${user.permissions.size} of ${KyooPermission.ALL.size} granted",
                    onClick = { onOpen(AdminDialog.Permissions(user)) },
                )
            }
        }
        if (canDelete) {
            item { ListDialogRow("Delete user", { onOpen(AdminDialog.DeleteUser(user)) }, destructive = true) }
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
    saveLabel: String = "Save",
    canSave: Boolean = true,
) {
    // Permissions this client doesn't know about are listed too, so saving doesn't drop them.
    val all = remember(title) { (KyooPermission.ALL + initial).distinct() }
    var selected by remember(title) { mutableStateOf(initial.toSet()) }
    ListDialog(title, onDismiss, busy = state.edit.busy, error = state.edit.error) {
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
