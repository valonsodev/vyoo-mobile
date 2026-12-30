package dev.valonso.vyoo.ui.shell

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.db.ServerEntity
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveSheet
import dev.valonso.vyoo.ui.components.LightStatusBarIcons
import dev.valonso.vyoo.ui.components.SheetOptionRow
import dev.valonso.vyoo.ui.settings.accountLabel
import dev.valonso.vyoo.ui.theme.VyooColors

private val PHONE_TABS = listOf(MainTab.HOME, MainTab.LIBRARY, MainTab.WATCHLIST, MainTab.DOWNLOADS)

/** From this width, tabs go in a rail at the side instead of a bar at the bottom. */
private val RAIL_MIN_WIDTH = 640.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneMainShell(
    serverName: String?,
    servers: List<ServerEntity>,
    isOffline: Boolean,
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onSwitchServer: (Long) -> Unit,
    onSetOfflineMode: (Boolean) -> Unit,
    onAddServer: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable () -> Unit,
) {
    val usesRail = LocalWindowInfo.current.containerDpSize.width >= RAIL_MIN_WIDTH
    var isServerSheetOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = activeTab != MainTab.HOME) { onSelectTab(MainTab.HOME) }

    // Sideways there is little height to spare, so the top bar scrolls away with the page.
    val topBarScroll = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        key(activeTab) { TopAppBarDefaults.enterAlwaysScrollBehavior() }
    } else {
        null
    }
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            PHONE_TABS.forEach { tab ->
                item(
                    selected = activeTab == tab,
                    onClick = { onSelectTab(tab) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = { Text(stringResource(tab.label), maxLines = 1) },
                )
            }
        },
        // A phone on its side gets the rail too, for the height a bar would take.
        layoutType = if (usesRail) NavigationSuiteType.NavigationRail else NavigationSuiteType.NavigationBar,
        navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            navigationRailContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        val topBarOverlay = remember { TopBarOverlay() }
        LightStatusBarIcons(topBarOverlay.isOverArtwork)
        Scaffold(
            modifier = topBarScroll?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier,
            topBar = {
                MainTopBar(
                    serverLabel = serverName?.let { if (isOffline) stringResource(R.string.offline) else it },
                    isOffline = isOffline,
                    isOverArtwork = topBarOverlay.isOverArtwork,
                    scrollBehavior = topBarScroll,
                    onOpenServers = { isServerSheetOpen = true },
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                )
            },
        ) { padding ->
            // Home goes behind the bar, with its artwork.
            val goesBehindBar = activeTab == MainTab.HOME
            val topInset = padding.calculateTopPadding()
            val direction = LocalLayoutDirection.current
            CompositionLocalProvider(
                LocalTopBarOverlay provides topBarOverlay,
                LocalTopBarInset provides if (goesBehindBar) topInset else 0.dp,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(
                            start = padding.calculateStartPadding(direction),
                            top = if (goesBehindBar) 0.dp else topInset,
                            end = padding.calculateEndPadding(direction),
                            bottom = padding.calculateBottomPadding(),
                        )
                        .consumeWindowInsets(padding),
                ) { content() }
            }
        }
    }

    if (isServerSheetOpen) {
        ServerSheet(
            servers = servers,
            isOffline = isOffline,
            onSwitchServer = onSwitchServer,
            onAddServer = onAddServer,
            onSetOfflineMode = onSetOfflineMode,
            onDismiss = { isServerSheetOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBar(
    serverLabel: String?,
    isOffline: Boolean,
    isOverArtwork: Boolean,
    scrollBehavior: TopAppBarScrollBehavior?,
    onOpenServers: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        // Only its alpha changes, or it would go through grey.
        if (isOverArtwork) colors.background.copy(alpha = 0f) else colors.background,
        label = "topBarContainer",
    )
    TopAppBar(
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = container,
            scrolledContainerColor = container,
            actionIconContentColor = if (isOverArtwork) VyooColors.TextOnMedia else colors.onSurfaceVariant,
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Vyoo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (isOverArtwork) VyooColors.TextOnMedia else colors.primary,
                )
                if (serverLabel != null) {
                    Surface(
                        onClick = onOpenServers,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isOverArtwork) VyooColors.Background.copy(alpha = 0.65f) else colors.surfaceVariant,
                    ) {
                        Text(
                            text = serverLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                isOffline -> VyooColors.AccentHover
                                isOverArtwork -> VyooColors.TextOnMedia
                                else -> colors.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        },
        actions = {
            IconButton(onOpenSearch) { Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.search)) }
            IconButton(onOpenSettings) { Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings)) }
        },
    )
}

/** Switches servers, or leaves them for offline mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerSheet(
    servers: List<ServerEntity>,
    isOffline: Boolean,
    onSwitchServer: (Long) -> Unit,
    onAddServer: () -> Unit,
    onSetOfflineMode: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Text(
                text = stringResource(R.string.servers),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                servers.forEach { server ->
                    SheetOptionRow(
                        label = listOfNotNull(server.name, server.accountLabel).joinToString("   "),
                        selected = server.isActive,
                        onClick = {
                            onSwitchServer(server.id)
                            onDismiss()
                        },
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 10.dp),
            )
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdaptiveActionButton(
                    text = stringResource(R.string.add_server),
                    primary = true,
                    onClick = {
                        onDismiss()
                        onAddServer()
                    },
                )
                AdaptiveActionButton(
                    text = stringResource(if (isOffline) R.string.go_online else R.string.offline_mode),
                    primary = false,
                    onClick = {
                        onSetOfflineMode(!isOffline)
                        onDismiss()
                    },
                )
            }
        }
    }
}
