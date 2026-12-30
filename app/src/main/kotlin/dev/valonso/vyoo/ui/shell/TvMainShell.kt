package dev.valonso.vyoo.ui.shell

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import dev.valonso.vyoo.R
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.TvAccentButton
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.settings.icon
import dev.valonso.vyoo.ui.theme.VyooColors
import kotlinx.coroutines.flow.first

private val RAIL_WIDTH = 76.dp
private val EXPANDED_RAIL_WIDTH = 224.dp

private val TV_TABS =
    listOf(MainTab.SEARCH, MainTab.HOME, MainTab.LIBRARY, MainTab.WATCHLIST, MainTab.HISTORY, MainTab.DOWNLOADS)

/**
 * The main pages on TV, with a sidebar that grows over them while it has focus. The page keeps its
 * place, so opening the sidebar never lays it out again.
 *
 * Back, step by step: along a shelf, to its first card (the shelf does that itself); from a page, to
 * the sidebar; from the sidebar, to a dialog that asks before leaving the app.
 */
@Composable
internal fun TvMainShell(
    serverName: String?,
    activeTab: MainTab,
    focusRegistry: TvFocusRegistry,
    onSelectTab: (MainTab) -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable (allowFocusRestore: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val tabFocus = remember { TV_TABS.associateWith { FocusRequester() } }
    val settingsFocus = remember { FocusRequester() }
    // Settings opens over the sidebar, so coming back from it goes back there and not to the page.
    var isReturningFromSettings by rememberSaveable { mutableStateOf(false) }
    var isRailFocused by remember { mutableStateOf(isReturningFromSettings) }
    var isExitDialogOpen by remember { mutableStateOf(false) }
    // A page just opened has nothing to focus until it loads: keep trying as its items show up.
    var isPageFocusPending by remember { mutableStateOf(false) }

    val focusActiveTab = { runCatching { tabFocus.getValue(activeTab).requestFocus() } }
    val focusPage = { focusRegistry.restoreFocus().also { isPageFocusPending = !it } }

    LaunchedEffect(Unit) {
        if (isReturningFromSettings) {
            withFrameNanos { }
            runCatching { settingsFocus.requestFocus() }
            isReturningFromSettings = false
        }
    }
    LaunchedEffect(isPageFocusPending, focusRegistry, isExitDialogOpen) {
        if (isPageFocusPending && !isExitDialogOpen) {
            snapshotFlow { focusRegistry.registrationVersion }.first {
                withFrameNanos { }
                focusPage()
            }
        }
    }

    // The dialog takes focus from the sidebar: give it back once it is gone.
    var wasExitDialogOpen by remember { mutableStateOf(false) }
    LaunchedEffect(isExitDialogOpen) {
        if (wasExitDialogOpen && !isExitDialogOpen) {
            withFrameNanos { }
            focusActiveTab()
        }
        wasExitDialogOpen = isExitDialogOpen
    }

    BackHandler(enabled = !isRailFocused && !isExitDialogOpen) { focusActiveTab() }
    BackHandler(enabled = isRailFocused && !isExitDialogOpen) {
        isPageFocusPending = false
        isExitDialogOpen = true
    }

    Box(Modifier.fillMaxSize().background(VyooColors.Background)) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = RAIL_WIDTH)
                .focusProperties {
                    onExit = {
                        when (requestedFocusDirection) {
                            FocusDirection.Left -> focusActiveTab()
                            // At the other edges, focus would jump diagonally into the sidebar.
                            FocusDirection.Up, FocusDirection.Down, FocusDirection.Right -> cancelFocusChange()
                            else -> Unit
                        }
                    }
                }
                .focusGroup(),
        ) {
            content(!isRailFocused && !isReturningFromSettings && !isExitDialogOpen)
        }

        Rail(
            isExpanded = isRailFocused,
            serverName = serverName,
            activeTab = activeTab,
            onTabClick = { tab ->
                if (tab == activeTab) {
                    focusPage()
                } else {
                    onSelectTab(tab)
                    isPageFocusPending = true
                }
            },
            onSettingsClick = {
                isReturningFromSettings = true
                onOpenSettings()
            },
            tabFocus = tabFocus,
            settingsFocus = settingsFocus,
            modifier = Modifier
                .onFocusChanged { isRailFocused = it.hasFocus }
                .focusProperties {
                    onExit = {
                        when (requestedFocusDirection) {
                            FocusDirection.Right -> if (!focusPage()) cancelFocusChange()
                            FocusDirection.Up, FocusDirection.Down, FocusDirection.Left -> cancelFocusChange()
                            else -> Unit
                        }
                    }
                }
                .focusGroup(),
        )
    }

    if (isExitDialogOpen) {
        ExitDialog(
            onExit = { (context as? Activity)?.finish() },
            onDismiss = { isExitDialogOpen = false },
        )
    }
}

@Composable
private fun Rail(
    isExpanded: Boolean,
    serverName: String?,
    activeTab: MainTab,
    onTabClick: (MainTab) -> Unit,
    onSettingsClick: () -> Unit,
    tabFocus: Map<MainTab, FocusRequester>,
    settingsFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    // Read while laying out and drawing only: growing the sidebar recomposes nothing.
    val expansion = animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "railExpansion",
    )
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.42f * expansion.value) })
    Column(
        modifier = modifier
            .layout { measurable, constraints ->
                val width = lerp(RAIL_WIDTH, EXPANDED_RAIL_WIDTH, expansion.value).roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .fillMaxHeight()
            .clipToBounds()
            .background(VyooColors.Surface)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RailHeader(serverName, isExpanded, labelAlpha = { expansion.value })
        Spacer(Modifier.height(8.dp))
        TV_TABS.forEach { tab ->
            RailItem(
                icon = tab.icon,
                label = stringResource(tab.label),
                labelAlpha = { expansion.value },
                selected = activeTab == tab,
                onClick = { onTabClick(tab) },
                modifier = Modifier.focusRequester(tabFocus.getValue(tab)),
            )
        }
        Spacer(Modifier.weight(1f))
        RailItem(
            icon = R.drawable.ic_settings,
            label = stringResource(R.string.settings),
            labelAlpha = { expansion.value },
            selected = false,
            onClick = onSettingsClick,
            modifier = Modifier.focusRequester(settingsFocus),
        )
    }
}

/** The app's name, or its initial, always as tall so the tabs below don't move. */
@Composable
private fun RailHeader(serverName: String?, isExpanded: Boolean, labelAlpha: () -> Float) {
    Row(
        modifier = Modifier.fillMaxWidth().height(38.dp).padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (isExpanded) "Vyoo" else "V",
            style = MaterialTheme.typography.headlineMedium,
            color = VyooColors.Accent,
            maxLines = 1,
            softWrap = false,
        )
        if (serverName != null) {
            Text(
                text = serverName,
                style = MaterialTheme.typography.bodySmall,
                color = VyooColors.TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = labelAlpha() },
            )
        }
    }
}

@Composable
private fun RailItem(
    @DrawableRes icon: Int,
    label: String,
    labelAlpha: () -> Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvAccentButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        containerColor = if (selected) VyooColors.AccentContainer else VyooColors.Surface,
        contentColor = if (selected) VyooColors.Accent else VyooColors.TextMuted,
        modifier = modifier.fillMaxWidth().height(46.dp).semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier.fillMaxSize().clipToBounds().padding(start = 15.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.graphicsLayer { alpha = labelAlpha() },
            )
        }
    }
}

@Composable
private fun ExitDialog(onExit: () -> Unit, onDismiss: () -> Unit) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { cancelFocus.requestFocus() }
    }
    Dialog(onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = VyooColors.Surface,
            border = BorderStroke(1.dp, VyooColors.Border),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text(
                    stringResource(R.string.exit_vyoo),
                    style = MaterialTheme.typography.titleLarge,
                    color = VyooColors.TextOnMedia,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AdaptiveActionButton(
                        stringResource(R.string.cancel),
                        onDismiss,
                        Modifier.focusRequester(cancelFocus),
                        primary = false,
                    )
                    AdaptiveActionButton(stringResource(R.string.exit), onExit, primary = true)
                }
            }
        }
    }
}
