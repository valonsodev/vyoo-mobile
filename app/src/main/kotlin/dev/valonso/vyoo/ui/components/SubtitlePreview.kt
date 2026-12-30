package dev.valonso.vyoo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.prefs.SubtitleEdgeStyle
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.data.prefs.SubtitleTypefaceStyle
import dev.valonso.vyoo.subtitles.SubtitleTypefaces
import dev.valonso.vyoo.ui.theme.VyooColors

/** Text drawn the way [style] has the player draw subtitles. */
@Composable
fun SubtitleSampleCue(
    style: SubtitleStyleSettings,
    modifier: Modifier = Modifier,
    baseFontSp: Float = 16f,
) {
    val fontWeight = when {
        style.bold -> FontWeight.Bold
        style.typeface == SubtitleTypefaceStyle.CUSTOM -> FontWeight.Normal
        else -> FontWeight.Medium
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(style.backgroundColor).copy(alpha = style.backgroundOpacity.coerceIn(0f, 1f)))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = stringResource(R.string.even_in_the_darkest_theater_the_right),
            style = TextStyle(
                fontFamily = subtitleFontFamily(style),
                fontWeight = fontWeight,
                fontSize = (baseFontSp * style.fontScale).sp,
                lineHeight = (baseFontSp * 1.35f * style.fontScale).sp,
                color = Color(style.textColor),
                textAlign = TextAlign.Center,
                shadow = edgeShadow(style),
            ),
        )
    }
}

@Composable
private fun subtitleFontFamily(style: SubtitleStyleSettings): FontFamily = when (style.typeface) {
    SubtitleTypefaceStyle.SANS_SERIF -> FontFamily.SansSerif
    SubtitleTypefaceStyle.SERIF -> FontFamily.Serif
    SubtitleTypefaceStyle.MONOSPACE -> FontFamily.Monospace
    // Shows sans-serif for the frame or two it takes to read the font file.
    SubtitleTypefaceStyle.CUSTOM ->
        produceState<FontFamily>(FontFamily.SansSerif, style.customFontPath, style.bold) {
            value = FontFamily(SubtitleTypefaces.preload(style))
        }.value
}

/** The nearest a text shadow gets to the edge styles of the player's subtitles. */
private fun edgeShadow(style: SubtitleStyleSettings): Shadow? {
    val color = Color(style.edgeColor)
    return when (style.edgeStyle) {
        SubtitleEdgeStyle.NONE -> null
        SubtitleEdgeStyle.DROP_SHADOW -> Shadow(color, offset = Offset(2.5f, 3f), blurRadius = 4f)
        SubtitleEdgeStyle.OUTLINE, SubtitleEdgeStyle.RAISED, SubtitleEdgeStyle.DEPRESSED ->
            Shadow(color, offset = Offset.Zero, blurRadius = 6f)
    }
}

/**
 * [SubtitleSampleCue] as far from the bottom of this area as [style] puts it. [onMove] lets the user
 * drag it up and down, and gets where it is dropped.
 */
@Composable
fun PositionedSubtitleSample(
    style: SubtitleStyleSettings,
    modifier: Modifier = Modifier,
    baseFontSp: Float = 16f,
    onMove: ((bottomPaddingFraction: Float) -> Unit)? = null,
) {
    val savedPosition by rememberUpdatedState(style.bottomPaddingFraction)
    val currentOnMove by rememberUpdatedState(onMove)
    // Until the position it was dropped at comes back as the saved one.
    var draggedPosition by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(style.bottomPaddingFraction) { draggedPosition = null }

    val dragging = Modifier.pointerInput(Unit) {
        fun drop() = draggedPosition?.let { currentOnMove?.invoke(it) }
        detectVerticalDragGestures(
            onDragStart = { draggedPosition = savedPosition },
            onDragEnd = { drop() },
            onDragCancel = { drop() },
        ) { change, amount ->
            change.consume()
            draggedPosition = ((draggedPosition ?: savedPosition) - amount / size.height.coerceAtLeast(1)).coerceIn(
                SubtitleStyleSettings.MIN_BOTTOM_PADDING,
                SubtitleStyleSettings.MAX_BOTTOM_PADDING,
            )
        }
    }
    BoxWithConstraints(if (onMove != null) modifier.then(dragging) else modifier) {
        SubtitleSampleCue(
            style = style,
            baseFontSp = baseFontSp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp)
                .padding(
                    bottom = (maxHeight * (draggedPosition ?: style.bottomPaddingFraction))
                        .coerceIn(8.dp, (maxHeight - 56.dp).coerceAtLeast(8.dp)),
                ),
        )
    }
}

/** A stand-in for a video with a subtitle on it, which [onDragPosition] lets the user drag up and down. */
@Composable
fun SubtitleStylePreviewBox(
    style: SubtitleStyleSettings,
    modifier: Modifier = Modifier,
    onDragPosition: ((Float) -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 7f)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1A2220), Color(0xFF232524), Color(0xFF121212))))
            .border(1.dp, VyooColors.Border, RoundedCornerShape(6.dp)),
    ) {
        PositionedSubtitleSample(style, Modifier.fillMaxSize(), onMove = onDragPosition)
        if (onDragPosition != null) {
            Text(
                text = stringResource(R.string.drag_to_position),
                style = MaterialTheme.typography.labelSmall,
                color = VyooColors.TextMuted.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
