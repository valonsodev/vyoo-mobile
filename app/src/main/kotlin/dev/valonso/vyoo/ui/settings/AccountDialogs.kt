package dev.valonso.vyoo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import dev.valonso.vyoo.data.model.AccountSession
import dev.valonso.vyoo.ui.components.AdaptiveDialogButton
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.PasswordField

/** A dialog opened from the Account or Sessions settings. */
internal sealed interface AccountDialog : SettingsDialog {
    data object Username : AccountDialog
    data object Email : AccountDialog
    data object Password : AccountDialog
    data object RemoveAvatar : AccountDialog
    data class Unlink(val provider: String, val label: String) : AccountDialog
    data object DeleteAccount : AccountDialog
    data class Revoke(val session: AccountSession) : AccountDialog
    data object RevokeOthers : AccountDialog
    data object SignInTv : AccountDialog
}

@Composable
internal fun AccountDialogHost(
    dialog: AccountDialog,
    state: AccountUiState,
    viewModel: AccountViewModel,
    onDismiss: () -> Unit,
) {
    val account = state.account ?: return
    val busy = state.edit.busy
    val error = state.edit.error
    when (dialog) {
        AccountDialog.Username -> TextFieldDialog(
            title = "Change username",
            label = "Username",
            initial = account.username,
            busy = busy,
            error = error,
            // Kyoo rejects usernames with @, which it keeps for emails.
            isValid = { it.isNotBlank() && '@' !in it },
            onConfirm = viewModel::changeUsername,
            onDismiss = onDismiss,
        )
        AccountDialog.Email -> TextFieldDialog(
            title = "Change email",
            label = "Email",
            initial = account.email,
            keyboardType = KeyboardType.Email,
            busy = busy,
            error = error,
            isValid = { '@' in it },
            onConfirm = viewModel::changeEmail,
            onDismiss = onDismiss,
        )
        AccountDialog.Password -> PasswordDialog(account.hasPassword, busy, error, viewModel::changePassword, onDismiss)
        AccountDialog.RemoveAvatar -> ConfirmDialog(
            title = "Remove profile picture?",
            description = "Your account goes back to showing your initial.",
            action = "Remove",
            onConfirm = viewModel::removeAvatar,
            onDismiss = onDismiss,
            busy = busy,
            error = error,
        )
        is AccountDialog.Unlink -> if (account.hasPassword) {
            ConfirmDialog(
                title = "Unlink ${dialog.label}?",
                description = "You won't be able to sign in with ${dialog.label} until you link it again.",
                action = "Unlink",
                onConfirm = { viewModel.unlinkOidc(dialog.provider) },
                onDismiss = onDismiss,
                busy = busy,
                error = error,
            )
        } else {
            // The server only unlinks from accounts with a password.
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Set a password first") },
                text = { Text("Kyoo can only unlink ${dialog.label} from an account with a password.") },
                confirmButton = { AdaptiveDialogButton("OK", onDismiss, initialFocus = true) },
            )
        }
        AccountDialog.DeleteAccount -> DeleteAccountDialog(
            username = account.username,
            serverName = state.server?.name ?: "this server",
            busy = busy,
            error = error,
            onConfirm = viewModel::deleteAccount,
            onDismiss = onDismiss,
        )
        AccountDialog.SignInTv -> SignInTvDialog(
            code = state.tvCode,
            busy = busy,
            error = error,
            onCodeChange = viewModel::setTvCode,
            onApprove = viewModel::approveTvCode,
            onDismiss = onDismiss,
        )
        AccountDialog.RevokeOthers -> ConfirmDialog(
            title = "Sign out all other devices?",
            description = "They will have to sign in again. This device stays signed in.",
            action = "Sign out",
            onConfirm = viewModel::revokeOtherSessions,
            onDismiss = onDismiss,
            busy = busy,
            error = error,
        )
        is AccountDialog.Revoke -> ConfirmDialog(
            title = "Sign out ${dialog.session.device ?: "this device"}?",
            description = "That device will have to sign in again.",
            action = "Sign out",
            onConfirm = { viewModel.revokeSession(dialog.session) },
            onDismiss = onDismiss,
            busy = busy,
            error = error,
        )
    }
}

/** Deleting an account can't be undone, so it asks for the username typed out. */
@Composable
private fun DeleteAccountDialog(
    username: String,
    serverName: String,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    EditDialog(
        title = "Delete your account?",
        busy = busy,
        error = error,
        action = "Delete account",
        canConfirm = !busy && typed.trim() == username,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        spacing = 10.dp,
        destructive = true,
    ) {
        Text(
            "Your watch history and sessions on $serverName are deleted, and the server is removed from this device. " +
                "This can't be undone.",
        )
        Text("Type $username to confirm.")
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            singleLine = true,
            enabled = !busy,
            label = { Text("Username") },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        )
    }
}

@Composable
private fun SignInTvDialog(
    code: String,
    busy: Boolean,
    error: String?,
    onCodeChange: (String) -> Unit,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canApprove = code.length == DEVICE_CODE_LENGTH && !busy
    EditDialog(
        title = "Sign in a TV",
        busy = busy,
        error = error,
        action = if (busy) "Approving…" else "Approve",
        canConfirm = canApprove,
        onConfirm = onApprove,
        onDismiss = onDismiss,
        spacing = 10.dp,
    ) {
        Text("Enter the 8-character code shown on your TV.")
        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            placeholder = { Text("ABCD-EFGH", fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp) },
            textStyle = MaterialTheme.typography.titleMedium.copy(
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            visualTransformation = DeviceCodeVisualTransformation,
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { if (canApprove) onApprove() }),
        )
    }
}

@Composable
private fun TextFieldDialog(
    title: String,
    label: String,
    initial: String,
    busy: Boolean,
    error: String?,
    isValid: (String) -> Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    var value by remember { mutableStateOf(initial) }
    val trimmed = value.trim()
    EditDialog(
        title = title,
        busy = busy,
        error = error,
        action = "Save",
        canConfirm = !busy && isValid(trimmed) && trimmed != initial,
        onConfirm = { onConfirm(trimmed) },
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(label) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
        )
    }
}

@Composable
private fun PasswordDialog(
    hasPassword: Boolean,
    busy: Boolean,
    error: String?,
    onConfirm: (String?, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val mismatch = confirm.isNotEmpty() && confirm != new
    val canSave = !busy && new.isNotEmpty() && new == confirm && (!hasPassword || old.isNotEmpty())
    EditDialog(
        title = if (hasPassword) "Change password" else "Set a password",
        busy = busy,
        error = error,
        action = "Save",
        canConfirm = canSave,
        onConfirm = { onConfirm(old.takeIf { hasPassword }, new) },
        onDismiss = onDismiss,
    ) {
        if (hasPassword) PasswordField(old, { old = it }, "Current password", enabled = !busy)
        PasswordField(new, { new = it }, "New password", enabled = !busy)
        PasswordField(confirm, { confirm = it }, "Confirm new password", enabled = !busy)
        if (mismatch) Text("The passwords don't match.", color = MaterialTheme.colorScheme.error)
    }
}

/** A dialog with fields to fill in. It can't be left while [busy], and shows the [error] the edit ended with. */
@Composable
private fun EditDialog(
    title: String,
    busy: Boolean,
    error: String?,
    action: String,
    canConfirm: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    spacing: Dp = 8.dp,
    destructive: Boolean = false,
    fields: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !busy, dismissOnClickOutside = !busy),
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                fields()
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            AdaptiveDialogButton(action, onConfirm, enabled = canConfirm, destructive = destructive)
        },
        dismissButton = {
            AdaptiveDialogButton("Cancel", onDismiss, enabled = !busy, primary = false, initialFocus = true)
        },
    )
}
