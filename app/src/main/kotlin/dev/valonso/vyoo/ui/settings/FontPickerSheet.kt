package dev.valonso.vyoo.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.data.prefs.SubtitleTypefaceStyle
import dev.valonso.vyoo.subtitles.CustomFont
import dev.valonso.vyoo.ui.components.AdaptiveSheet
import dev.valonso.vyoo.ui.components.GroupRow
import dev.valonso.vyoo.ui.components.SheetOptionRow
import dev.valonso.vyoo.ui.theme.LocalIsTv

private val BuiltInTypefaces = SubtitleTypefaceStyle.entries - SubtitleTypefaceStyle.CUSTOM

/** Picks the subtitle font. Without [onDeleteCustom] or [onImportFont], imported fonts can only be used. */
@Composable
internal fun FontPickerSheet(
    style: SubtitleStyleSettings,
    customFonts: List<CustomFont>,
    onSelectBuiltIn: (SubtitleTypefaceStyle) -> Unit,
    onSelectCustom: (CustomFont) -> Unit,
    onDeleteCustom: ((CustomFont) -> Unit)?,
    onImportFont: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val isTv = LocalIsTv.current
    val selectedFocus = remember { FocusRequester() }
    fun focusIf(selected: Boolean) = if (selected) Modifier.focusRequester(selectedFocus) else Modifier
    AdaptiveSheet(onDismiss) {
        LaunchedEffect(isTv) {
            if (isTv) {
                withFrameNanos { }
                runCatching { selectedFocus.requestFocus() }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTv) Modifier else Modifier.navigationBarsPadding())
                .padding(bottom = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.font),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = if (isTv) 10.dp else 0.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 2.dp else 0.dp),
            ) {
                items(BuiltInTypefaces, key = { it.name }) { typeface ->
                    SheetOptionRow(
                        label = stringResource(typeface.label),
                        selected = style.typeface == typeface,
                        onClick = { onSelectBuiltIn(typeface) },
                        modifier = focusIf(style.typeface == typeface),
                    )
                }
                if (customFonts.isNotEmpty()) {
                    item(key = "imported_label") { ImportedFontsHeader() }
                    items(customFonts, key = { it.path }) { font ->
                        val inUse = style.typeface == SubtitleTypefaceStyle.CUSTOM && style.customFontPath == font.path
                        SheetOptionRow(
                            label = font.name,
                            selected = inUse,
                            onClick = { onSelectCustom(font) },
                            modifier = focusIf(inUse),
                            // A remote can't reach a button inside a row.
                            trailing = onDeleteCustom?.takeIf { !isTv }?.let { delete ->
                                { DeleteFontButton(onClick = { delete(font) }) }
                            },
                        )
                    }
                }
                if (onImportFont != null) item(key = "import_font") { ImportFontRow(onImportFont) }
            }
        }
    }
}

@Composable
private fun ImportedFontsHeader() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(vertical = 6.dp),
    )
    Text(
        text = stringResource(R.string.imported_fonts),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    )
}

@Composable
private fun DeleteFontButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(
            painterResource(R.drawable.ic_delete),
            contentDescription = stringResource(R.string.remove_font),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ImportFontRow(onClick: () -> Unit) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(top = 6.dp),
    )
    GroupRow(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(R.drawable.ic_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
            Text(
                text = stringResource(R.string.import_font_ttf_otf),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
