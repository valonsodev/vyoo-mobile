package dev.valonso.vyoo.subtitles

import android.graphics.Color
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import dev.valonso.vyoo.data.prefs.SubtitleEdgeStyle
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import kotlin.math.roundToInt

/** Styles the text subtitles of this view as the user set them, over whatever the file asks for. */
@OptIn(UnstableApi::class)
fun SubtitleView.applyStyle(style: SubtitleStyleSettings) {
    setApplyEmbeddedStyles(false)
    setApplyEmbeddedFontSizes(false)
    setStyle(style.toCaptionStyle())
    setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * style.fontScale)
    setBottomPaddingFraction(style.bottomPaddingFraction)
}

@OptIn(UnstableApi::class)
private fun SubtitleStyleSettings.toCaptionStyle(): CaptionStyleCompat {
    val backgroundAlpha = (backgroundOpacity * 255f).roundToInt()
    return CaptionStyleCompat(
        textColor,
        (backgroundColor and 0xFFFFFF) or (backgroundAlpha shl 24),
        Color.TRANSPARENT,
        when (edgeStyle) {
            SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
            SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
            SubtitleEdgeStyle.RAISED -> CaptionStyleCompat.EDGE_TYPE_RAISED
            SubtitleEdgeStyle.DEPRESSED -> CaptionStyleCompat.EDGE_TYPE_DEPRESSED
        },
        edgeColor,
        SubtitleTypefaces.resolve(this),
    )
}
