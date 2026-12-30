package dev.valonso.vyoo.ui.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.StreamViewer
import dev.valonso.vyoo.data.model.TranscodeStream
import dev.valonso.vyoo.data.model.TranscodeTrack
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.GroupDivider
import dev.valonso.vyoo.ui.components.UserAvatar
import dev.valonso.vyoo.ui.components.tvReadableRow
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.formatDurationSeconds

@Composable
internal fun StreamsTab(viewModel: AdminViewModel, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val streams by viewModel.streams.collectAsStateWithLifecycle()
    LazyColumn(modifier, contentPadding = contentPadding) {
        pagedContent(streams, R.string.no_active_streams, viewModel::reload, viewModel::loadMore) { list ->
            items(list, key = { it.id }) { stream -> StreamRow(stream) }
        }
    }
}

@Composable
private fun StreamRow(stream: TranscodeStream) {
    Column(
        Modifier.fillMaxWidth().tvReadableRow().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stream.title().asString(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stream.path,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (stream.viewers.isEmpty()) DetailText(stringResource(R.string.no_active_viewer))
        stream.viewers.forEach { viewer -> ViewerLine(viewer, stream.duration) }
        val viewerPositions = stream.viewers.mapNotNull { it.progress }
        stream.videos.forEach { TrackProgress(stringResource(R.string.video), it, stream.duration, viewerPositions) }
        stream.audios.forEach { TrackProgress(stringResource(R.string.audio), it, stream.duration, viewerPositions) }
    }
    GroupDivider()
}

@Composable
private fun ViewerLine(viewer: StreamViewer, duration: Double) {
    val name = viewer.user?.username ?: stringResource(R.string.guest)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        UserAvatar(name, LocalArtwork.current.avatar(viewer.user?.id), size = 24.dp)
        Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        viewer.video?.quality?.takeIf { it.isNotBlank() }?.let { Tag(it, MaterialTheme.colorScheme.onSurfaceVariant) }
        viewer.progress?.let {
            DetailText(stringResource(R.string.position_of_duration, formatDurationSeconds(it.toLong()), formatDurationSeconds(duration.toLong())))
        }
    }
}

/** How much of a track is transcoded. Shows nothing for one no transcoder has worked on. */
@Composable
private fun TrackProgress(label: String, track: TranscodeTrack, duration: Double, viewerPositions: List<Double>) {
    if (track.heads.isEmpty()) return
    val isRunning = track.heads.any { it.isRunning }
    Text(
        stringResource(if (isRunning) R.string.track_transcoding else R.string.track_ready, label, track.quality),
        style = MaterialTheme.typography.labelMedium,
        color = if (isRunning) VyooColors.AccentHover else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TranscodeBar(track, duration, viewerPositions)
}

/** The parts of [track] that are transcoded (running ones in the accent color) and where viewers are. */
@Composable
private fun TranscodeBar(track: TranscodeTrack, duration: Double, viewers: List<Double>) {
    val trackColor = VyooColors.ProgressTrack
    val done = MaterialTheme.colorScheme.onSurfaceVariant
    val running = VyooColors.Accent
    val marker = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(trackColor, cornerRadius = radius)
        if (duration <= 0) return@Canvas
        fun xOf(seconds: Double) = (seconds / duration).coerceIn(0.0, 1.0).toFloat() * size.width
        track.heads.forEach { head ->
            val start = xOf(head.start)
            drawRoundRect(
                if (head.isRunning) running else done,
                topLeft = Offset(start, 0f),
                size = Size((xOf(head.end) - start).coerceAtLeast(2f), size.height),
                cornerRadius = radius,
            )
        }
        viewers.forEach { position ->
            drawRect(marker, topLeft = Offset(xOf(position) - 1.5f, -2f), size = Size(3f, size.height + 4f))
        }
    }
}
