package dev.valonso.vyoo.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.data.prefs.SubtitleTypefaceStyle
import dev.valonso.vyoo.subtitles.CustomFont
import dev.valonso.vyoo.subtitles.CustomFontStore
import dev.valonso.vyoo.ui.UserMessages
import dev.valonso.vyoo.ui.launchReporting
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.textOf
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SubtitleStyleUiState(
    val style: SubtitleStyleSettings = SubtitleStyleSettings(),
    val customFonts: List<CustomFont> = emptyList(),
)

@Inject
class SubtitleStyleViewModel(
    private val settings: SettingsStore,
    private val fonts: CustomFontStore,
) : ViewModel() {
    private val customFonts = MutableStateFlow(emptyList<CustomFont>())

    val state: StateFlow<SubtitleStyleUiState> =
        combine(settings.settings, customFonts) { prefs, fonts -> SubtitleStyleUiState(prefs.subtitleStyle, fonts) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SubtitleStyleUiState())

    private val notices = UserMessages()
    val messages: Flow<UiText> = notices.flow

    init {
        launchReporting { customFonts.value = fonts.list() }
    }

    fun updateStyle(transform: (SubtitleStyleSettings) -> SubtitleStyleSettings) =
        launchReporting { settings.updateSubtitleStyle(transform) }

    fun resetStyle() = updateStyle { SubtitleStyleSettings() }

    /** Imports a font file and switches subtitles to it. */
    fun importFont(uri: Uri) = launchReporting {
        val font = fonts.import(uri)
        customFonts.value = fonts.list()
        settings.updateSubtitleStyle {
            it.copy(typeface = SubtitleTypefaceStyle.CUSTOM, customFontPath = font.path, customFontName = font.name)
        }
        notices.show(textOf(R.string.font_imported, font.name))
    }

    fun deleteFont(font: CustomFont) = launchReporting {
        settings.updateSubtitleStyle {
            if (it.customFontPath != font.path) return@updateSubtitleStyle it
            it.copy(typeface = SubtitleTypefaceStyle.SANS_SERIF, customFontPath = null, customFontName = null)
        }
        fonts.delete(font)
        customFonts.value = fonts.list()
    }

    private fun launchReporting(block: suspend () -> Unit) {
        viewModelScope.launchReporting(notices) { block() }
    }
}
