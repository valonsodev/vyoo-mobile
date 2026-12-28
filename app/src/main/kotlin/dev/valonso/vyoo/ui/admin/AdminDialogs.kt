package dev.valonso.vyoo.ui.admin

import androidx.compose.runtime.Composable
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.ApiKey
import dev.valonso.vyoo.data.model.ApiKeyKind
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.ui.components.ConfirmDialog

/** What a dialog on the admin screen is about. */
internal sealed interface AdminDialog {
    /** Match [video] to a title, or add a title when [video] is null. */
    data class Match(val video: UnmatchedVideo?) : AdminDialog
    data class UserActions(val user: Account) : AdminDialog
    data class Permissions(val user: Account) : AdminDialog
    data class DeleteUser(val user: Account) : AdminDialog
    data class MakeAdmin(val user: Account) : AdminDialog

    /** Edit [key], or create one when it is null. */
    data class EditKey(val key: ApiKey?) : AdminDialog
    data class DeleteKey(val key: ApiKey) : AdminDialog
}

@Composable
internal fun AdminDialogHost(
    dialog: AdminDialog,
    state: AdminUiState,
    viewModel: AdminViewModel,
    onOpen: (AdminDialog) -> Unit,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        is AdminDialog.Match -> MatchDialog(dialog.video, state, viewModel, onDismiss)
        is AdminDialog.UserActions -> UserActionsDialog(
            user = dialog.user,
            state = state,
            onVerify = { viewModel.verifyUser(dialog.user) },
            onOpen = onOpen,
            onDismiss = onDismiss,
        )
        is AdminDialog.Permissions -> PermissionsDialog(
            title = "Permissions for ${dialog.user.username}",
            initial = dialog.user.permissions,
            state = state,
            onSave = { viewModel.setPermissions(dialog.user, it) },
            onDismiss = onDismiss,
        )
        is AdminDialog.MakeAdmin -> ConfirmDialog(
            title = "Make ${dialog.user.username} an admin?",
            description = "They get every permission, including managing users, API keys and the library.",
            action = "Make admin",
            onConfirm = { viewModel.makeAdmin(dialog.user) },
            onDismiss = onDismiss,
            busy = state.edit.busy,
            error = state.edit.error,
        )
        is AdminDialog.DeleteUser -> ConfirmDialog(
            title = "Delete ${dialog.user.username}?",
            description = "This deletes the account, its sessions and its watch history. It can't be undone.",
            action = "Delete",
            onConfirm = { viewModel.deleteUser(dialog.user) },
            onDismiss = onDismiss,
            busy = state.edit.busy,
            error = state.edit.error,
        )
        is AdminDialog.EditKey -> ApiKeyDialog(dialog.key, state, viewModel, onOpen, onDismiss)
        is AdminDialog.DeleteKey -> {
            val isLazy = dialog.key.kind == ApiKeyKind.LAZY
            val action = if (isLazy) "Revoke" else "Delete"
            ConfirmDialog(
                title = "$action ${dialog.key.name}?",
                description = if (isLazy) {
                    "The service using this key loses access until it claims a new one on its next start."
                } else {
                    "Anything using this key loses access immediately."
                },
                action = action,
                onConfirm = { viewModel.deleteKey(dialog.key) },
                onDismiss = onDismiss,
                busy = state.edit.busy,
                error = state.edit.error,
            )
        }
    }
}
