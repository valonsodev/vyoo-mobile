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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.AccountSession
import dev.valonso.vyoo.ui.components.AdaptiveDialogButton
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.PasswordField
import dev.valonso.vyoo.util.asString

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
            title = stringResource(R.string.change_username),
            label = stringResource(R.string.username),
            initial = account.username,
            busy = busy,
            error = error?.asString(),
            // Kyoo rejects usernames with @, which it keeps for emails.
            isValid = { it.isNotBlank() && '@' !in it },
            onConfirm = viewModel::changeUsername,
            onDismiss = onDismiss,
        )
        AccountDialog.Email -> TextFieldDialog(
            title = stringResource(R.string.change_email),
            label = stringResource(R.string.email),
            initial = account.email,
            keyboardType = KeyboardType.Email,
            busy = busy,
            error = error?.asString(),
            isValid = { '@' in it },
            onConfirm = viewModel::changeEmail,
            onDismiss = onDismiss,
        )
        AccountDialog.Password -> PasswordDialog(account.hasPassword, busy, error?.asString(), viewModel::changePassword, onDismiss)
        AccountDialog.RemoveAvatar -> ConfirmDialog(
            title = stringResource(R.string.remove_profile_picture_question),
            description = stringResource(R.string.your_account_goes_back_to_showing_your),
            action = stringResource(R.string.remove),
            onConfirm = viewModel::removeAvatar,
            onDismiss = onDismiss,
            busy = busy,
            error = error?.asString(),
        )
        is AccountDialog.Unlink -> if (account.hasPassword) {
            ConfirmDialog(
                title = stringResource(R.string.unlink_question, dialog.label),
                description = stringResource(R.string.you_wont_be_able_to_sign_in, dialog.label),
                action = stringResource(R.string.unlink),
                onConfirm = { viewModel.unlinkOidc(dialog.provider) },
                onDismiss = onDismiss,
                busy = busy,
                error = error?.asString(),
            )
        } else {
            // The server only unlinks from accounts with a password.
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(R.string.set_a_password_first)) },
                text = { Text(stringResource(R.string.kyoo_can_only_unlink_from_an_account, dialog.label)) },
                confirmButton = { AdaptiveDialogButton(stringResource(R.string.ok), onDismiss, initialFocus = true) },
            )
        }
        AccountDialog.DeleteAccount -> DeleteAccountDialog(
            username = account.username,
            serverName = state.server?.name ?: stringResource(R.string.this_server_inline),
            busy = busy,
            error = error?.asString(),
            onConfirm = viewModel::deleteAccount,
            onDismiss = onDismiss,
        )
        AccountDialog.SignInTv -> SignInTvDialog(
            code = state.tvCode,
            busy = busy,
            error = error?.asString(),
            onCodeChange = viewModel::setTvCode,
            onApprove = viewModel::approveTvCode,
            onDismiss = onDismiss,
        )
        AccountDialog.RevokeOthers -> ConfirmDialog(
            title = stringResource(R.string.sign_out_all_other_devices_question),
            description = stringResource(R.string.they_will_have_to_sign_in_again),
            action = stringResource(R.string.sign_out),
            onConfirm = viewModel::revokeOtherSessions,
            onDismiss = onDismiss,
            busy = busy,
            error = error?.asString(),
        )
        is AccountDialog.Revoke -> ConfirmDialog(
            title = dialog.session.device?.let { stringResource(R.string.sign_out_question, it) }
                ?: stringResource(R.string.sign_out_this_question),
            description = stringResource(R.string.that_device_will_have_to_sign_in),
            action = stringResource(R.string.sign_out),
            onConfirm = { viewModel.revokeSession(dialog.session) },
            onDismiss = onDismiss,
            busy = busy,
            error = error?.asString(),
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
        title = stringResource(R.string.delete_your_account),
        busy = busy,
        error = error,
        action = stringResource(R.string.delete_account),
        canConfirm = !busy && typed.trim() == username,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        spacing = 10.dp,
        destructive = true,
    ) {
        Text(
            stringResource(R.string.delete_account_description, serverName),
        )
        Text(stringResource(R.string.type_to_confirm, username))
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            singleLine = true,
            enabled = !busy,
            label = { Text(stringResource(R.string.username)) },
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
        title = stringResource(R.string.sign_in_a_tv),
        busy = busy,
        error = error,
        action = stringResource(if (busy) R.string.approving else R.string.approve),
        canConfirm = canApprove,
        onConfirm = onApprove,
        onDismiss = onDismiss,
        spacing = 10.dp,
    ) {
        Text(stringResource(R.string.enter_the_8_character_code_shown_on))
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
        action = stringResource(R.string.save),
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
        title = stringResource(if (hasPassword) R.string.change_password else R.string.set_a_password),
        busy = busy,
        error = error,
        action = stringResource(R.string.save),
        canConfirm = canSave,
        onConfirm = { onConfirm(old.takeIf { hasPassword }, new) },
        onDismiss = onDismiss,
    ) {
        if (hasPassword) PasswordField(old, { old = it }, stringResource(R.string.current_password), enabled = !busy)
        PasswordField(new, { new = it }, stringResource(R.string.new_password), enabled = !busy)
        PasswordField(confirm, { confirm = it }, stringResource(R.string.confirm_new_password), enabled = !busy)
        if (mismatch) Text(stringResource(R.string.the_passwords_dont_match), color = MaterialTheme.colorScheme.error)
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
            AdaptiveDialogButton(
                stringResource(R.string.cancel),
                onDismiss,
                enabled = !busy,
                primary = false,
                initialFocus = true,
            )
        },
    )
}
