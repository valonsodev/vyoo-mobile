package dev.valonso.vyoo.ui.admin

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.data.model.ApiKey
import dev.valonso.vyoo.data.model.ApiKeyKind
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.util.asString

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
            title = stringResource(R.string.permissions_for, dialog.user.username),
            initial = dialog.user.permissions,
            state = state,
            onSave = { viewModel.setPermissions(dialog.user, it) },
            onDismiss = onDismiss,
        )
        is AdminDialog.MakeAdmin -> ConfirmDialog(
            title = stringResource(R.string.make_an_admin, dialog.user.username),
            description = stringResource(R.string.they_get_every_permission_including_managing_users),
            action = stringResource(R.string.make_admin),
            onConfirm = { viewModel.makeAdmin(dialog.user) },
            onDismiss = onDismiss,
            busy = state.edit.busy,
            error = state.edit.error?.asString(),
        )
        is AdminDialog.DeleteUser -> ConfirmDialog(
            title = stringResource(R.string.delete_question, dialog.user.username),
            description = stringResource(R.string.this_deletes_the_account_its_sessions_and),
            action = stringResource(R.string.delete),
            onConfirm = { viewModel.deleteUser(dialog.user) },
            onDismiss = onDismiss,
            busy = state.edit.busy,
            error = state.edit.error?.asString(),
        )
        is AdminDialog.EditKey -> ApiKeyDialog(dialog.key, state, viewModel, onOpen, onDismiss)
        is AdminDialog.DeleteKey -> {
            val isLazy = dialog.key.kind == ApiKeyKind.LAZY
            ConfirmDialog(
                title = stringResource(if (isLazy) R.string.revoke_question else R.string.delete_question, dialog.key.name),
                description = stringResource(if (isLazy) R.string.the_service_using_this_key_loses_access else R.string.anything_using_this_key_loses_access_immediately),
                action = stringResource(if (isLazy) R.string.revoke else R.string.delete),
                onConfirm = { viewModel.deleteKey(dialog.key) },
                onDismiss = onDismiss,
                busy = state.edit.busy,
                error = state.edit.error?.asString(),
            )
        }
    }
}
