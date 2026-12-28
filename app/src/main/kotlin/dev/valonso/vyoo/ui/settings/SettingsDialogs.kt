package dev.valonso.vyoo.ui.settings

import androidx.compose.runtime.Composable
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.ui.components.AdaptiveSelectionSheet
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.SelectionOption
import dev.valonso.vyoo.util.formatBytes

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
            title = "Clear the cache?",
            description = "This deletes ${formatBytes(state.storage.cacheBytes)} of saved artwork and subtitle " +
                "fonts. They download again when needed.",
            action = "Clear cache",
            onConfirm = {
                onClose()
                viewModel.clearCache()
            },
            onDismiss = onClose,
        )
        SettingsDialog.DeleteDownloads -> ConfirmDialog(
            title = "Delete all downloads?",
            description = "This removes ${formatBytes(state.storage.downloadsBytes)} of offline videos " +
                "from this device.",
            action = "Delete",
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
            if (!server.isActive) add(SelectionOption("Switch to ${server.name}", selected = false, onSwitch))
            add(SelectionOption("Remove server", selected = false, onRemove))
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun RemoveServerDialog(server: ServerEntity, isLast: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val account = server.accountLabel ?: server.baseUrl
    ConfirmDialog(
        title = "Remove ${server.name}?",
        description = if (isLast) {
            "This signs out of $account and returns you to server setup."
        } else {
            "This signs out of $account and removes ${server.name} from this device."
        },
        action = "Remove",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
