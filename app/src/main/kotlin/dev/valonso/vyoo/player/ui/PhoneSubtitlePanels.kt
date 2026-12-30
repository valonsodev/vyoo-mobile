package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.player.PlayerUiState
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.ui.settings.SubtitleStyleControlsColumn
import dev.valonso.vyoo.ui.theme.VyooColors

/** What comes below the subtitle tracks: their timing, and the way to their style. */
internal fun LazyListScope.phoneSubtitleControls(
    state: PlayerUiState,
    player: VyooPlayerController,
    onOpenStyle: () -> Unit,
) {
    item(key = "sub_delay") {
        PhoneSheetDivider(Modifier.padding(vertical = 8.dp))
        SubtitleTimingSection(state, player, horizontalPadding = 18.dp)
    }
    item(key = "sub_style") {
        PhoneSheetDivider(Modifier.padding(top = 10.dp, bottom = 4.dp))
        SubtitleStyleRow(onClick = onOpenStyle)
    }
}

@Composable
private fun SubtitleStyleRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_tune),
                contentDescription = null,
                tint = VyooColors.TextOnMedia,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = stringResource(PlayerPanel.SUBTITLE_STYLE.title),
                style = MaterialTheme.typography.bodyLarge,
                color = VyooColors.TextOnMedia,
            )
            Text(
                text = stringResource(R.string.doesnt_apply_to_ass),
                style = MaterialTheme.typography.bodySmall,
                color = VyooColors.TextMuted,
            )
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = VyooColors.TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun PhoneSubtitleStylePanel(
    style: SubtitleStyleSettings,
    player: VyooPlayerController,
    onBack: () -> Unit,
    onReset: () -> Unit,
) {
    val customFonts by player.customFonts.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerIconButton(
                icon = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.back_to_subtitles),
                size = 36.dp,
                containerColor = Color.Transparent,
                onClick = onBack,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(PlayerPanel.SUBTITLE_STYLE.title),
                    style = MaterialTheme.typography.titleMedium,
                    color = VyooColors.TextOnMedia,
                )
                Text(
                    text = stringResource(R.string.doesnt_apply_to_ass),
                    style = MaterialTheme.typography.bodySmall,
                    color = VyooColors.TextMuted,
                )
            }
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.reset), color = VyooColors.AccentHover)
            }
        }
        PhoneSheetDivider(Modifier.padding(top = 6.dp))
        SubtitleStyleControlsColumn(
            style = style,
            onUpdate = player::updateSubtitleStyle,
            customFonts = customFonts,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
        )
    }
}
