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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.AssRenderMode
import dev.valonso.vyoo.data.prefs.DownloadQuality
import dev.valonso.vyoo.data.prefs.ThemeMode
import dev.valonso.vyoo.ui.components.GroupCard
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.textOf

@Composable
internal fun SubtitleSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onOpenSubtitleStyle: () -> Unit,
    onOpenDialog: (SettingsDialog) -> Unit,
) {
    GroupCard {
        SettingNavigationRow(
            title = stringResource(R.string.subtitle_style),
            subtitle = stringResource(R.string.not_used_for_styled_ass_subtitles),
            onClick = onOpenSubtitleStyle,
        )
        GroupDivider()
        SettingChoiceRow(
            title = stringResource(R.string.ass_rendering),
            subtitle = stringResource(R.string.switch_to_compatibility_mode_if_styled_subtitles),
            choices = AssRenderMode.entries,
            current = settings.assRenderMode,
            label = { textOf(it.label) },
            choiceLabel = { mode ->
                when (mode) {
                    AssRenderMode.OVERLAY_OPEN_GL -> textOf(R.string.hardware_overlay_opengl_hdr_safe)
                    AssRenderMode.OVERLAY_CANVAS -> textOf(R.string.compatibility_mode_canvas)
                }
            },
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(assRenderMode = picked) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = stringResource(R.string.simplify_ass_animations),
            subtitle = stringResource(R.string.reduces_heavy_motion_and_karaoke_tags_on),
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
                    title = stringResource(R.string.dynamic_colors),
                    subtitle = stringResource(R.string.take_colors_from_your_wallpaper),
                    checked = settings.dynamicColor,
                    onToggle = { enabled -> onUpdate { it.copy(dynamicColor = enabled) } },
                )
                GroupDivider()
            }
        }
        SettingToggleRow(
            title = stringResource(R.string.show_items_inside_collections),
            subtitle = stringResource(R.string.list_a_collections_titles_in_the_library),
            checked = settings.showCollectionItems,
            onToggle = { enabled -> onUpdate { it.copy(showCollectionItems = enabled) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = stringResource(R.string.original_artwork),
            subtitle = stringResource(R.string.prefer_original_language_posters_and_backdrops),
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
            text = stringResource(R.string.theme),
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
                    Text(stringResource(mode.label), maxLines = 1)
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
            title = stringResource(R.string.offline_mode),
            subtitle = stringResource(R.string.show_only_downloads_and_dont_contact_the),
            checked = settings.offlineMode,
            onToggle = { enabled -> onUpdate { it.copy(offlineMode = enabled) } },
        )
        GroupDivider()
        SettingToggleRow(
            title = stringResource(R.string.wi_fi_only_downloads),
            subtitle = stringResource(R.string.wait_for_wi_fi_before_downloading),
            checked = settings.wifiOnlyDownloads,
            onToggle = { enabled -> onUpdate { it.copy(wifiOnlyDownloads = enabled) } },
        )
        GroupDivider()
        SettingChoiceRow(
            title = stringResource(R.string.download_quality),
            choices = DownloadQuality.entries,
            current = settings.downloadQuality,
            label = { textOf(it.label) },
            onOpenDialog = onOpenDialog,
            onPick = { picked -> onUpdate { it.copy(downloadQuality = picked) } },
        )
        GroupDivider()
        SettingActionRow(
            title = stringResource(R.string.clear_cache),
            subtitle = stringResource(R.string.cached_artwork_and_subtitle_fonts),
            trailingText = formatBytes(storage.cacheBytes),
            onClick = { onOpenDialog(SettingsDialog.ClearCache) },
            modifier = Modifier.focusRequester(clearCacheFocus),
        )
        if (hasDownloads) {
            GroupDivider()
            SettingActionRow(
                title = stringResource(R.string.delete_all_downloads),
                trailingText = formatBytes(storage.downloadsBytes),
                destructive = true,
                onClick = { onOpenDialog(SettingsDialog.DeleteDownloads) },
            )
        }
    }
}
