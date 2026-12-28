package dev.valonso.vyoo.ui.admin

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.ApiKey
import dev.valonso.vyoo.data.model.ApiKeyKind
import dev.valonso.vyoo.data.model.KyooPermission
import dev.valonso.vyoo.data.model.shortDate
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveDialogButton
import dev.valonso.vyoo.ui.components.DialogMessage
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.components.ListDialog
import dev.valonso.vyoo.ui.components.ListDialogRow
import kotlinx.coroutines.launch

private val ApiKey.permissionsLabel: String get() = permissions.joinToString(", ").ifEmpty { "No permissions" }

@Composable
internal fun ApiKeysTab(
    state: AdminUiState,
    viewModel: AdminViewModel,
    contentPadding: PaddingValues,
    onOpenDialog: (AdminDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val canWrite = state.can(KyooPermission.APIKEYS_WRITE)
    LazyColumn(modifier, contentPadding = contentPadding) {
        if (canWrite) {
            item(key = "create") {
                AdaptiveActionButton(
                    text = "Create key",
                    onClick = { onOpenDialog(AdminDialog.EditKey(null)) },
                    icon = R.drawable.ic_add,
                    primary = false,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        pagedContent(keys, "No API keys.", viewModel::reload, viewModel::loadMore) { list ->
            items(list, key = { "${it.id}:${it.name}" }) { key ->
                ApiKeyRow(key, onClick = { if (canWrite) onOpenDialog(AdminDialog.EditKey(key)) })
            }
        }
    }
}

@Composable
private fun ApiKeyRow(key: ApiKey, onClick: () -> Unit) {
    GroupRow(onClick = onClick) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    key.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (key.kind != ApiKeyKind.CUSTOM) Tag(key.kind.label, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DetailText(key.permissionsLabel)
            shortDate(key.lastUsed)?.let { DetailText("Last used $it") }
            key.origin?.let { DetailText(it) }
        }
    }
}

/** Edits [key], or creates one when it is null. One that can't be edited is only shown. */
@Composable
internal fun ApiKeyDialog(
    key: ApiKey?,
    state: AdminUiState,
    viewModel: AdminViewModel,
    onOpen: (AdminDialog) -> Unit,
    onDismiss: () -> Unit,
) {
    if (key != null && key.readOnly) {
        ReadOnlyKeyDialog(key, state, onRevoke = { onOpen(AdminDialog.DeleteKey(key)) }, onDismiss)
        return
    }
    var name by remember(key) { mutableStateOf(key?.name.orEmpty()) }
    PermissionsDialog(
        title = if (key == null) "Create API key" else "Edit ${key.name}",
        initial = key?.permissions ?: listOf(KyooPermission.CORE_READ),
        state = state,
        onSave = { permissions ->
            if (key == null) viewModel.createKey(name, permissions) else viewModel.editKey(key, name, permissions)
        },
        onDismiss = onDismiss,
        saveLabel = if (key == null) "Create" else "Save",
        canSave = name.isNotEmpty(),
        header = {
            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = ApiKey.sanitizeName(it) },
                    label = { Text("Name (letters only)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (key != null) {
                item { ListDialogRow("Delete key", { onOpen(AdminDialog.DeleteKey(key)) }, destructive = true) }
            }
            item { DialogMessage("Permissions") }
        },
    )
}

/** A key from the server's environment. Only one its service has claimed is stored, and can be revoked. */
@Composable
private fun ReadOnlyKeyDialog(key: ApiKey, state: AdminUiState, onRevoke: () -> Unit, onDismiss: () -> Unit) {
    ListDialog(key.name, onDismiss, busy = state.edit.busy, error = state.edit.error) {
        key.origin?.let { item { DialogMessage(it) } }
        item { DialogMessage(key.permissionsLabel) }
        if (key.kind == ApiKeyKind.LAZY && key.isStored) {
            item { ListDialogRow("Revoke", onRevoke, destructive = true) }
        }
    }
}

/** Shows the token of a key just created. Tapping outside doesn't close it, as the token can't be seen again. */
@Composable
internal fun CreatedKeyDialog(key: ApiKey, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Key ${key.name} created") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Copy the token now. The server won't show it again.")
                Text(
                    key.token.orEmpty(),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp),
                )
            }
        },
        confirmButton = { AdaptiveDialogButton("Done", onDismiss) },
        dismissButton = {
            AdaptiveDialogButton(
                if (copied) "Copied" else "Copy",
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Kyoo API key", key.token.orEmpty())))
                        copied = true
                    }
                },
                primary = false,
                initialFocus = true,
            )
        },
    )
}
