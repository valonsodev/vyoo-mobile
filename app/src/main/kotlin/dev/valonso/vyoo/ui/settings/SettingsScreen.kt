package dev.valonso.vyoo.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.SnackbarMessages
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import kotlinx.coroutines.flow.merge

/** A page of the settings. Those about the account are left out for guests and offline. */
internal enum class SettingsCategory(@param:StringRes val title: Int, val needsAccount: Boolean = false) {
    SERVERS(R.string.servers),
    ACCOUNT(R.string.account, needsAccount = true),
    SESSIONS(R.string.sessions, needsAccount = true),
    PLAYBACK(R.string.playback),
    SUBTITLES(R.string.subtitles),
    INTERFACE(R.string.interface_settings),
    STORAGE(R.string.storage),
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onAddServer: () -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenAdmin: () -> Unit,
    viewModel: SettingsViewModel = graphViewModel { settingsViewModel() },
    accountViewModel: AccountViewModel = graphViewModel { accountViewModel() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accountState by accountViewModel.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current

    val snackbar = remember { SnackbarHostState() }
    val messages = remember(viewModel, accountViewModel) { merge(viewModel.messages, accountViewModel.messages) }
    SnackbarMessages(messages, snackbar)
    SsoPages(accountViewModel.ssoPages, accountViewModel::finishOidcLink, accountViewModel::onNoBrowser)

    // TV: the category shown beside the rail. Phone: the category page open, or null for the list.
    var selectedCategory by rememberSaveable { mutableStateOf(SettingsCategory.SERVERS) }
    var openCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }

    val showsAccount = !state.settings.offlineMode && accountState.account != null
    val categories = remember(showsAccount) {
        SettingsCategory.entries.filter { showsAccount || !it.needsAccount }
    }
    // Not forgotten when they aren't there: they come back once the account loads.
    val selected = selectedCategory.takeIf { it in categories } ?: SettingsCategory.SERVERS
    val open = openCategory?.takeIf { it in categories }
    BackHandler(enabled = !isTv && open != null) { openCategory = null }

    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val openDialog = { next: SettingsDialog ->
        if (next is AccountDialog) accountViewModel.clearEditError()
        dialog = next
    }
    // An edit that succeeded closes the dialog that started it.
    LaunchedEffect(accountState.edit.done) { if (dialog is AccountDialog) dialog = null }

    val categoryPage: @Composable (SettingsCategory) -> Unit = { category ->
        SettingsCategoryPage(
            category = category,
            state = state,
            viewModel = viewModel,
            accountState = accountState,
            accountViewModel = accountViewModel,
            onAddServer = onAddServer,
            onOpenSubtitleStyle = onOpenSubtitleStyle,
            onOpenDialog = openDialog,
        )
    }

    SettingsScaffold(snackbar) {
        if (isTv) {
            SettingsTopBar(stringResource(R.string.settings), onBack)
            TvSettings(
                categories = categories,
                selected = selected,
                onSelect = { selectedCategory = it },
                onOpenAdmin = onOpenAdmin.takeIf { accountState.hasAdminAccess },
                onOpenAbout = onOpenAbout,
                categoryPage = categoryPage,
            )
        } else {
            SettingsTopBar(
                title = stringResource(open?.title ?: R.string.settings),
                onBack = { if (open != null) openCategory = null else onBack() },
            )
            val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            // A category opens at its top, and going back finds the list where it was.
            val listState = rememberScrollState()
            val pageState = key(open) { rememberScrollState() }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(if (open == null) listState else pageState)
                    .padding(top = 4.dp, bottom = 28.dp + navigationBar),
            ) {
                if (open != null) {
                    categoryPage(open)
                } else {
                    SettingsDestinations(
                        state = state,
                        accountState = accountState,
                        categories = categories,
                        onOpenCategory = { openCategory = it },
                        onOpenAdmin = onOpenAdmin,
                        onOpenAbout = onOpenAbout,
                        onSignInTv = { openDialog(AccountDialog.SignInTv) },
                    )
                }
            }
        }
    }

    dialog?.let {
        SettingsDialogHost(
            dialog = it,
            state = state,
            viewModel = viewModel,
            accountState = accountState,
            accountViewModel = accountViewModel,
            onOpen = openDialog,
            onClose = { dialog = null },
        )
    }
}

@Composable
private fun SettingsCategoryPage(
    category: SettingsCategory,
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    accountState: AccountUiState,
    accountViewModel: AccountViewModel,
    onAddServer: () -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    val settings = state.settings
    when (category) {
        SettingsCategory.SERVERS ->
            ServersSettings(state.servers, viewModel::switchServer, onAddServer, onOpenDialog)
        SettingsCategory.ACCOUNT ->
            AccountSettings(
                state = accountState,
                onPickAvatar = accountViewModel::uploadAvatar,
                onLinkSso = accountViewModel::linkOidc,
                onOpenDialog = onOpenDialog,
            )
        SettingsCategory.SESSIONS ->
            SessionsSettings(accountState, onRetry = accountViewModel::loadSessions, onOpenDialog = onOpenDialog)
        SettingsCategory.PLAYBACK -> PlaybackSettings(settings, viewModel::update, onOpenDialog)
        SettingsCategory.SUBTITLES ->
            SubtitleSettings(settings, viewModel::update, onOpenSubtitleStyle, onOpenDialog)
        SettingsCategory.INTERFACE -> InterfaceSettings(settings, viewModel::update)
        SettingsCategory.STORAGE -> StorageSettings(settings, state.storage, viewModel::update, onOpenDialog)
    }
}

/** The categories in a rail, beside the page of the one selected. */
@Composable
private fun TvSettings(
    categories: List<SettingsCategory>,
    selected: SettingsCategory,
    onSelect: (SettingsCategory) -> Unit,
    onOpenAdmin: (() -> Unit)?,
    onOpenAbout: () -> Unit,
    categoryPage: @Composable (SettingsCategory) -> Unit,
) {
    val initialFocus = remember { FocusRequester() }
    // Only on opening: categories coming and going must not pull focus out of the page.
    val initialCategory = remember { selected }
    val railState = rememberLazyListState(categories.indexOf(initialCategory).coerceAtLeast(0))
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { initialFocus.requestFocus() }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = pagePadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        LazyColumn(
            state = railState,
            modifier = Modifier
                .width(248.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(categories, key = { it.name }) { category ->
                TvRailTab(
                    label = stringResource(category.title),
                    selected = category == selected,
                    onSelect = { onSelect(category) },
                    modifier = if (category == initialCategory) Modifier.focusRequester(initialFocus) else Modifier,
                )
            }
            if (onOpenAdmin != null) item { TvRailLink(stringResource(R.string.administration), onOpenAdmin) }
            item { TvRailLink(stringResource(R.string.about), onOpenAbout) }
        }
        key(selected) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 48.dp),
            ) {
                categoryPage(selected)
            }
        }
    }
}

/** A page of its own, listed under the categories. Opening it leaves the settings, so focusing it isn't enough. */
@Composable
private fun TvRailLink(label: String, onClick: () -> Unit) {
    AdaptiveFocusCard(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        containerColor = VyooColors.Surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = VyooColors.TextMuted,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = VyooColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
