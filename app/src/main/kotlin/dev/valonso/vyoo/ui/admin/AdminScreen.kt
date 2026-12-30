package dev.valonso.vyoo.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.components.SnackbarMessages
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.components.rememberTvFocusRegistry
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.settings.SettingsIconButton
import dev.valonso.vyoo.ui.settings.SettingsScaffold
import dev.valonso.vyoo.ui.settings.SettingsTopBar
import dev.valonso.vyoo.ui.settings.TvRailTab
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString

private const val BACK_KEY = "back"
private const val RETRY_KEY = "retry"
private val AdminTab.focusKey: String get() = "tab:$name"

@Composable
fun AdminScreen(onBack: () -> Unit, viewModel: AdminViewModel = graphViewModel { adminViewModel() }) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current
    val snackbar = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbar)

    val focusRegistry = rememberTvFocusRegistry()
    LaunchedEffect(isTv, state.accountLoaded, state.accountError) {
        if (isTv) {
            withFrameNanos { }
            focusRegistry.restoreFocus(
                when {
                    state.accountError != null -> RETRY_KEY
                    state.tabs.isNotEmpty() -> state.tab.focusKey
                    else -> BACK_KEY
                },
            )
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, state.tab, state.accountLoaded) {
        if (state.accountLoaded) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.pollWhileShown(state.tab) }
    }

    var dialog by remember { mutableStateOf<AdminDialog?>(null) }
    val openDialog = { next: AdminDialog ->
        viewModel.clearEditError()
        dialog = next
    }
    // An action that succeeded closes the dialog that started it.
    LaunchedEffect(state.edit.done) { if (state.edit.done > 0) dialog = null }

    SettingsScaffold(snackbar) {
        SettingsTopBar(
            title = stringResource(R.string.administration),
            onBack = onBack,
            backModifier = Modifier.tvFocusItem(focusRegistry, BACK_KEY),
        ) {
            if (state.tabs.isNotEmpty()) {
                SettingsIconButton(R.drawable.ic_refresh, stringResource(R.string.refresh), onClick = viewModel::reload)
            }
        }
        val error = state.accountError
        when {
            !state.accountLoaded -> CenteredSpinner()
            error != null -> StateMessagePanel(
                title = stringResource(R.string.couldnt_load_your_account),
                body = error.asString(),
                actionLabel = stringResource(R.string.retry),
                onAction = viewModel::loadAccount,
                actionModifier = Modifier.tvFocusItem(focusRegistry, RETRY_KEY),
            )
            state.tabs.isEmpty() -> StateMessagePanel(
                title = stringResource(R.string.no_admin_access),
                body = stringResource(R.string.your_account_has_no_administration_permissions_on),
            )
            isTv -> TvAdminPages(state, viewModel, focusRegistry, openDialog)
            else -> PhoneAdminPages(state, viewModel, openDialog)
        }
    }

    dialog?.let {
        AdminDialogHost(
            dialog = it,
            state = state,
            viewModel = viewModel,
            onOpen = openDialog,
            onDismiss = { if (!state.edit.busy) dialog = null },
        )
    }
    state.createdKey?.let { key -> CreatedKeyDialog(key, onDismiss = viewModel::dismissCreatedKey) }
}

@Composable
private fun TvAdminPages(
    state: AdminUiState,
    viewModel: AdminViewModel,
    focusRegistry: TvFocusRegistry,
    onOpenDialog: (AdminDialog) -> Unit,
) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = pagePadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        LazyColumn(Modifier.width(248.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.tabs, key = { it.name }) { tab ->
                TvRailTab(
                    label = stringResource(tab.label),
                    selected = tab == state.tab,
                    onSelect = { viewModel.selectTab(tab) },
                    modifier = Modifier.tvFocusItem(focusRegistry, tab.focusKey),
                )
            }
        }
        AdminPage(
            state = state,
            viewModel = viewModel,
            contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp),
            onOpenDialog = onOpenDialog,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun PhoneAdminPages(state: AdminUiState, viewModel: AdminViewModel, onOpenDialog: (AdminDialog) -> Unit) {
    PrimaryScrollableTabRow(
        selectedTabIndex = state.tabs.indexOf(state.tab).coerceAtLeast(0),
        edgePadding = pagePadding,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary,
        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) },
    ) {
        state.tabs.forEach { tab ->
            Tab(
                selected = tab == state.tab,
                onClick = { viewModel.selectTab(tab) },
                text = { Text(stringResource(tab.label), style = MaterialTheme.typography.titleSmall) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    AdminPage(
        state = state,
        viewModel = viewModel,
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp + navigationBar),
        onOpenDialog = onOpenDialog,
        modifier = Modifier.fillMaxSize(),
    )
}

/** The list of the tab selected. */
@Composable
private fun AdminPage(
    state: AdminUiState,
    viewModel: AdminViewModel,
    contentPadding: PaddingValues,
    onOpenDialog: (AdminDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state.tab) {
        AdminTab.UNMATCHED -> UnmatchedTab(state, viewModel, contentPadding, onOpenDialog, modifier)
        AdminTab.STREAMS -> StreamsTab(viewModel, contentPadding, modifier)
        AdminTab.USERS -> UsersTab(state, viewModel, contentPadding, onOpenDialog, modifier)
        AdminTab.API_KEYS -> ApiKeysTab(state, viewModel, contentPadding, onOpenDialog, modifier)
    }
}
