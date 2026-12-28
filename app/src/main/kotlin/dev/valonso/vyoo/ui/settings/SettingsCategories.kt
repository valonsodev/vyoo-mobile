package dev.valonso.vyoo.ui.settings

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.AssRenderMode
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.data.prefs.ThemeMode
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.formatBytes

@Composable
internal fun SubtitleSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    GroupCard {
        SettingNavigationRow(
            title = "Subtitle style",
            subtitle = "Not used for styled ASS subtitles",
            onClick = onOpenSubtitleStyle,
        )
        GroupDivider()
        SettingChoiceRow(
            title = "ASS rendering",
            subtitle = "Switch to compatibility mode if styled subtitles flicker",
            choices = AssRenderMode.entries,
            current = settings.assRenderMode,
            label = AssRenderMode::label,
            choiceLabel = { mode ->
                when (mode) {
                    AssRenderMode.OVERLAY_OPEN_GL -> "Hardware overlay (OpenGL, HDR-safe)"
                    AssRenderMode.OVERLAY_CANVAS -> "Compatibility mode (Canvas)"
                }
            },
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(assRenderMode = picked) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = "Simplify ASS animations",
            subtitle = "Reduces heavy motion and karaoke tags on slower devices",
            checked = settings.assDropAnimations,
            onToggle = { enabled -> onUpdate { it.copy(assDropAnimations = enabled) } },
        )
    }
}

@Composable
internal fun InterfaceSettings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    GroupCard {
        // The TV interface only comes in dark.
        if (!LocalIsTv.current) {
            ThemePicker(settings.themeMode, onPick = { mode -> onUpdate { it.copy(themeMode = mode) } })
            GroupDivider()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingToggleRow(
                    title = "Dynamic colors",
                    subtitle = "Take colors from your wallpaper",
                    checked = settings.dynamicColor,
                    onToggle = { enabled -> onUpdate { it.copy(dynamicColor = enabled) } },
                )
                GroupDivider()
            }
        }
        SettingToggleRow(
            title = "Show items inside collections",
            subtitle = "List a collection's titles in the library, not just the collection",
            checked = settings.showCollectionItems,
            onToggle = { enabled -> onUpdate { it.copy(showCollectionItems = enabled) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = "Original artwork",
            subtitle = "Prefer original-language posters and backdrops",
            checked = settings.preferOriginalArtwork,
            onToggle = { enabled -> onUpdate { it.copy(preferOriginalArtwork = enabled) } },
        )
    }
}

@Composable
private fun ThemePicker(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val haptic = rememberHapticAction()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Theme",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = mode == current,
                    onClick = {
                        haptic(HapticFeedbackConstants.CLOCK_TICK)
                        onPick(mode)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = VyooColors.AccentContainer,
                        activeContentColor = VyooColors.AccentHover,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        activeBorderColor = MaterialTheme.colorScheme.primary,
                        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Text(mode.label, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun StorageSettings(
    settings: AppSettings,
    storage: StorageUse,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    val isTv = LocalIsTv.current
    val hasDownloads = storage.downloadsBytes > 0L
    val clearCacheFocus = remember { FocusRequester() }
    var hadDownloads by remember { mutableStateOf(hasDownloads) }
    // Deleting the downloads removes the focused row, so the focus moves to the one above.
    LaunchedEffect(hasDownloads) {
        if (isTv && hadDownloads && !hasDownloads) {
            withFrameNanos { }
            runCatching { clearCacheFocus.requestFocus() }
        }
        hadDownloads = hasDownloads
    }
    GroupCard {
        SettingToggleRow(
            title = "Offline mode",
            subtitle = "Show only downloads and don't contact the server",
            checked = settings.offlineMode,
            onToggle = { enabled -> onUpdate { it.copy(offlineMode = enabled) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = "Wi-Fi only downloads",
            subtitle = "Wait for Wi-Fi before downloading",
            checked = settings.wifiOnlyDownloads,
            onToggle = { enabled -> onUpdate { it.copy(wifiOnlyDownloads = enabled) } },
        )
        GroupDivider()
        SettingChoiceRow(
            title = "Download quality",
            choices = DownloadQuality.entries,
            current = settings.downloadQuality,
            label = DownloadQuality::label,
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(downloadQuality = picked) } },
        )
        GroupDivider()
        SettingActionRow(
            title = "Clear cache",
            subtitle = "Cached artwork and subtitle fonts",
            trailingText = formatBytes(storage.cacheBytes),
            onClick = { onOpenDialog(SettingsDialog.ClearCache) },
            modifier = Modifier.focusRequester(clearCacheFocus),
        )
        if (hasDownloads) {
            GroupDivider()
            SettingActionRow(
                title = "Delete all downloads",
                trailingText = formatBytes(storage.downloadsBytes),
                destructive = true,
                onClick = { onOpenDialog(SettingsDialog.DeleteDownloads) },
            )
        }
    }
}
