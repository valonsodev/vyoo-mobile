package dev.valonso.vyoo.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.ui.components.AdaptiveSelectionSheet
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.SelectionOption
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.textOf

/** A sheet or dialog over the settings. Those about the account are [AccountDialog]s. */
internal sealed interface SettingsDialog {
    data class Picker(val title: String, val options: List<SelectionOption>) : SettingsDialog
    data class Number(
        val title: String,
        val initialValue: Double,
        val spec: NumberSpec,
        val onApply: (Double) -> Unit,
    ) : SettingsDialog
    data class ServerMenu(val server: ServerEntity) : SettingsDialog
    data class RemoveServer(val server: ServerEntity) : SettingsDialog
    data object ClearCache : SettingsDialog
    data object DeleteDownloads : SettingsDialog
}

@Composable
internal fun SettingsDialogHost(
    dialog: SettingsDialog,
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    accountState: AccountUiState,
    accountViewModel: AccountViewModel,
    onOpen: (SettingsDialog) -> Unit,
    onClose: () -> Unit,
) {
    when (dialog) {
        is SettingsDialog.Picker -> AdaptiveSelectionSheet(
            title = dialog.title,
            options = dialog.options.map { option ->
                option.copy(
                    onSelect = {
                        option.onSelect()
                        onClose()
                    },
                )
            },
            onDismiss = onClose,
        )
        is SettingsDialog.Number -> NumericSettingEditor(
            title = dialog.title,
            initialValue = dialog.initialValue,
            spec = dialog.spec,
            onApply = dialog.onApply,
            onDismiss = onClose,
        )
        is SettingsDialog.ServerMenu -> ServerMenuSheet(
            server = dialog.server,
            onSwitch = {
                viewModel.switchServer(dialog.server.id)
                onClose()
            },
            onRemove = { onOpen(SettingsDialog.RemoveServer(dialog.server)) },
            onDismiss = onClose,
        )
        is SettingsDialog.RemoveServer -> RemoveServerDialog(
            server = dialog.server,
            isLast = state.servers.size <= 1,
            onConfirm = {
                onClose()
                viewModel.removeServer(dialog.server.id)
            },
            onDismiss = onClose,
        )
        SettingsDialog.ClearCache -> ConfirmDialog(
            title = stringResource(R.string.clear_the_cache),
            description = stringResource(R.string.clear_cache_description, formatBytes(state.storage.cacheBytes)),
            action = stringResource(R.string.clear_cache),
            onConfirm = {
                onClose()
                viewModel.clearCache()
            },
            onDismiss = onClose,
        )
        SettingsDialog.DeleteDownloads -> ConfirmDialog(
            title = stringResource(R.string.delete_all_downloads_question),
            description = stringResource(R.string.delete_all_downloads_description, formatBytes(state.storage.downloadsBytes)),
            action = stringResource(R.string.delete),
            onConfirm = {
                onClose()
                viewModel.deleteAllDownloads()
            },
            onDismiss = onClose,
        )
        is AccountDialog -> AccountDialogHost(
            dialog = dialog,
            state = accountState,
            viewModel = accountViewModel,
            onDismiss = { if (!accountState.edit.busy) onClose() },
        )
    }
}

@Composable
private fun ServerMenuSheet(server: ServerEntity, onSwitch: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    AdaptiveSelectionSheet(
        title = server.name,
        options = buildList {
            if (!server.isActive) add(SelectionOption(textOf(R.string.switch_to, server.name), selected = false, onSwitch))
            add(SelectionOption(textOf(R.string.remove_server), selected = false, onRemove))
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun RemoveServerDialog(server: ServerEntity, isLast: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val account = server.accountLabel ?: server.baseUrl
    ConfirmDialog(
        title = stringResource(R.string.remove_question, server.name),
        description = if (isLast) {
            stringResource(R.string.remove_only_server_description, account)
        } else {
            stringResource(R.string.remove_server_description, account, server.name)
        },
        action = stringResource(R.string.remove),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
