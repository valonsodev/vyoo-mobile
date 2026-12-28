package dev.valonso.vyoo.player.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.player.SeekThumbnails
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.formatDurationSeconds
import kotlin.math.abs

/**
 * What the current scrub is aimed at: its chapter, its time, and if the server made previews, its
 * frame, following the target along the bar.
 */
@Composable
internal fun ScrubPreview(
    screen: PlayerScreenState,
    chapters: List<ChapterInfo>,
    durationMs: Long,
    frameWidth: Dp,
) {
    val thumbnails by screen.player.thumbnails.collectAsStateWithLifecycle()
    val startMs = screen.scrub.startMs
    val targetMs = screen.scrub.targetMs
    val loaded = thumbnails
    if (loaded == null || durationMs <= 0L) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ScrubLabel(chapters, startMs, targetMs)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = frameWidth.coerceAtMost(maxWidth)
        val left = (maxWidth * timelineFraction(targetMs, durationMs) - width / 2).coerceIn(0.dp, maxWidth - width)
        Column(
            modifier = Modifier
                .offset(x = left)
                .width(width),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThumbnailFrame(loaded, targetMs)
            ScrubLabel(chapters, startMs, targetMs)
        }
    }
}

@Composable
private fun ThumbnailFrame(thumbnails: SeekThumbnails, targetMs: Long) {
    val index = thumbnails.indexAt(targetMs)
    // Keeps the last frame until the next one is decoded, so fast scrubbing doesn't flicker.
    val frame by produceState<ImageBitmap?>(null, thumbnails, index) {
        thumbnails.frame(index)?.let { value = it }
    }
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(thumbnails.aspectRatio)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.6f))
            .border(BorderStroke(1.5.dp, VyooColors.TextOnMedia.copy(alpha = 0.85f)), shape),
    ) {
        frame?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ScrubLabel(chapters: List<ChapterInfo>, startMs: Long, targetMs: Long) {
    val chapterName = chapters.firstOrNull { targetMs in it }?.name
    if (!chapterName.isNullOrBlank()) {
        Text(
            text = chapterName,
            style = MaterialTheme.typography.labelMedium,
            color = VyooColors.TextOnMedia.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formatDurationSeconds(targetMs / 1000L),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = VyooColors.TextOnMedia,
            )
            val deltaSeconds = (targetMs - startMs) / 1000L
            Text(
                text = (if (deltaSeconds >= 0L) "+" else "−") + formatDurationSeconds(abs(deltaSeconds)),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = VyooColors.TextMuted,
            )
        }
    }
}
