package dev.valonso.vyoo.ui.settings

import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.BuildConfig
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Account
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.components.UserAvatar
import dev.valonso.vyoo.ui.components.rememberHapticAction
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.followedBy
import dev.valonso.vyoo.util.formatBytes

@get:DrawableRes
internal val SettingsCategory.icon: Int
    get() = when (this) {
        SettingsCategory.SERVERS -> R.drawable.ic_dns
        SettingsCategory.ACCOUNT -> R.drawable.ic_account_circle
        SettingsCategory.SESSIONS -> R.drawable.ic_lock
        SettingsCategory.PLAYBACK -> R.drawable.ic_play_arrow
        SettingsCategory.SUBTITLES -> R.drawable.ic_subtitles
        SettingsCategory.INTERFACE -> R.drawable.ic_tune
        SettingsCategory.STORAGE -> R.drawable.ic_download
    }

/** What a category is set to now, shown under its name in the list. */
@Composable
private fun SettingsCategory.summary(state: SettingsUiState, accountState: AccountUiState): String? {
    val settings = state.settings
    return when (this) {
        SettingsCategory.SERVERS -> accountState.server?.name?.let { name ->
            val others = state.servers.size - 1
            if (others > 0) stringResource(R.string.server_and_more, name, others) else name
        }
        SettingsCategory.ACCOUNT -> accountState.account?.email?.takeIf { it.isNotBlank() }
        SettingsCategory.SESSIONS -> when (val count = accountState.sessions.size) {
            0 -> null
            else -> pluralStringResource(R.plurals.device_count, count, count)
        }
        SettingsCategory.PLAYBACK ->
            stringResource(
                R.string.quality_and_audio,
                stringResource(settings.defaultQuality.label),
                audioLanguageLabel(settings.preferredAudioLanguage).asString(),
            )
        SettingsCategory.SUBTITLES ->
            subtitleLanguageLabel(settings.preferredSubtitleLanguage).followedBy(settings.subtitleStyle.displayFontName, ", ").asString()
        SettingsCategory.INTERFACE -> stringResource(R.string.theme_summary, stringResource(settings.themeMode.label))
        SettingsCategory.STORAGE -> state.storage.downloadsBytes.let { bytes ->
            if (bytes > 0L) stringResource(R.string.downloaded_size, formatBytes(bytes)) else stringResource(R.string.no_downloads)
        }
    }
}

/** The phone's first Settings page: you first, then where you watch from, then how. */
@Composable
internal fun SettingsDestinations(
    state: SettingsUiState,
    accountState: AccountUiState,
    categories: List<SettingsCategory>,
    onOpenCategory: (SettingsCategory) -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignInTv: () -> Unit,
) {
    val account = accountState.account
    val categoryRow: @Composable (SettingsCategory) -> Unit = { category ->
        if (category in categories) {
            DestinationRow(category.icon, stringResource(category.title), category.summary(state, accountState)) {
                onOpenCategory(category)
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (account != null && SettingsCategory.ACCOUNT in categories) {
            AccountRow(
                account = account,
                avatarUrl = accountState.avatarUrl,
                detail = accountState.server?.name ?: account.email,
                onClick = { onOpenCategory(SettingsCategory.ACCOUNT) },
            )
            SettingsGroupGap()
        }
        if (account != null) DestinationRow(R.drawable.ic_tv, stringResource(R.string.sign_in_a_tv), stringResource(R.string.enter_the_code_your_tv_shows), onSignInTv)
        categoryRow(SettingsCategory.SERVERS)
        categoryRow(SettingsCategory.SESSIONS)
        if (accountState.hasAdminAccess) DestinationRow(R.drawable.ic_build, stringResource(R.string.administration), null, onOpenAdmin)
        SettingsGroupGap()
        categoryRow(SettingsCategory.PLAYBACK)
        categoryRow(SettingsCategory.SUBTITLES)
        categoryRow(SettingsCategory.INTERFACE)
        categoryRow(SettingsCategory.STORAGE)
        SettingsGroupGap()
        DestinationRow(
            R.drawable.ic_info,
            stringResource(R.string.about),
            stringResource(R.string.version_number, BuildConfig.VERSION_NAME),
            onOpenAbout,
        )
    }
}

@Composable
private fun AccountRow(account: Account, avatarUrl: String?, detail: String, onClick: () -> Unit) {
    GroupRow(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UserAvatar(account.username, avatarUrl, size = 52.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    account.username,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SettingsGroupGap() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 8.dp),
        thickness = Dp.Hairline,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
    )
}

@Composable
private fun DestinationRow(@DrawableRes icon: Int, title: String, summary: String?, onClick: () -> Unit) {
    val haptic = rememberHapticAction()
    GroupRow(
        onClick = {
            haptic(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (summary != null) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
