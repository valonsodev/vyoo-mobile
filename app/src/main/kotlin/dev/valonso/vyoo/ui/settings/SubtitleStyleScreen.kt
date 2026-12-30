package dev.valonso.vyoo.ui.settings

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.subtitles.CustomFont
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.SnackbarMessages
import dev.valonso.vyoo.ui.components.SubtitleStylePreviewBox
import dev.valonso.vyoo.ui.components.pagePadding
import dev.valonso.vyoo.ui.theme.LocalIsTv

/** Files offered by the font picker. Some providers don't know fonts and call them plain binary files. */
private val FontMimeTypes = arrayOf(
    "font/ttf",
    "font/otf",
    "application/x-font-ttf",
    "application/x-font-otf",
    "application/octet-stream",
)

@Composable
fun SubtitleStyleScreen(
    onBack: () -> Unit,
    viewModel: SubtitleStyleViewModel = graphViewModel { subtitleStyleViewModel() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbar)

    val fontPicker = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(viewModel::importFont) }
    var confirmReset by remember { mutableStateOf(false) }
    var fontToDelete by remember { mutableStateOf<CustomFont?>(null) }

    val preview: @Composable (Modifier, ((Float) -> Unit)?) -> Unit = { modifier, onDragPosition ->
        SubtitleStylePreviewBox(style = state.style, modifier = modifier, onDragPosition = onDragPosition)
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        SubtitleStyleControlsColumn(
            style = state.style,
            onUpdate = viewModel::updateStyle,
            customFonts = state.customFonts,
            // Launching fails on devices without a file picker, as many TVs are.
            onImportFont = { runCatching { fontPicker.launch(FontMimeTypes) } },
            onDeleteCustomFont = { fontToDelete = it },
            modifier = modifier,
            requestInitialFocus = LocalIsTv.current,
        )
    }

    SettingsScaffold(snackbar) {
        SettingsTopBar(
            title = stringResource(R.string.subtitle_style),
            onBack = onBack,
            subtitle = stringResource(R.string.doesnt_apply_to_ass),
        ) {
            SettingsIconButton(
                R.drawable.ic_refresh,
                stringResource(R.string.reset_to_defaults),
                onClick = { confirmReset = true },
            )
        }
        if (LocalIsTv.current) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = pagePadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Column(modifier = Modifier.weight(0.45f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    preview(Modifier, null)
                    Text(
                        text = stringResource(R.string.also_adjustable_live_from_the_player_while),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                controls(Modifier.weight(0.55f))
            }
        } else {
            val previewPadding = Modifier.padding(horizontal = pagePadding, vertical = 6.dp)
            val movePosition = { position: Float ->
                viewModel.updateStyle { it.copy(bottomPaddingFraction = position) }
            }
            if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                Row(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(0.42f).then(previewPadding), movePosition)
                    controls(Modifier.weight(0.58f))
                }
            } else {
                preview(previewPadding, movePosition)
                controls(Modifier.weight(1f))
            }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(R.string.reset_subtitle_style),
            description = stringResource(R.string.font_size_colors_and_position_go_back),
            action = stringResource(R.string.reset),
            onConfirm = {
                confirmReset = false
                viewModel.resetStyle()
            },
            onDismiss = { confirmReset = false },
        )
    }
    fontToDelete?.let { font ->
        ConfirmDialog(
            title = stringResource(R.string.remove_question, font.name),
            description = stringResource(R.string.the_font_file_is_deleted_from_this),
            action = stringResource(R.string.remove),
            onConfirm = {
                fontToDelete = null
                viewModel.deleteFont(font)
            },
            onDismiss = { fontToDelete = null },
        )
    }
}
