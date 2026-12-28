package dev.valonso.vyoo.player.ui

import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.player.VyooPlayerController
import dev.valonso.vyoo.player.VideoAspectMode
import dev.valonso.vyoo.subtitles.applyStyle
import io.github.peerless2012.ass.media.kt.withAssSupport

/**
 * The video, with its text subtitles in the user's style and ASS ones drawn by libass. [onVideoView]
 * gets a view that is always where the video is.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoSurface(
    player: VyooPlayerController,
    aspectMode: VideoAspectMode,
    subtitleStyle: SubtitleStyleSettings,
    onVideoView: (View) -> Unit,
    modifier: Modifier = Modifier,
) {
    val presentation = rememberPresentationState(player.exoPlayer)
    // The subtitles are laid out just as the video: libass draws in its pixels.
    val videoFrame = Modifier.resizeWithContentScale(aspectMode.contentScale, presentation.videoSizeDp)
    Box(modifier) {
        PlayerSurface(player.exoPlayer, videoFrame)
        if (presentation.coverSurface) Box(Modifier.fillMaxSize().background(Color.Black))
        Subtitles(player, subtitleStyle, onVideoView, videoFrame)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Subtitles(
    player: VyooPlayerController,
    style: SubtitleStyleSettings,
    onViewCreated: (View) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnViewCreated by rememberUpdatedState(onViewCreated)
    var view by remember { mutableStateOf<SubtitleView?>(null) }
    AndroidView(
        factory = { context ->
            SubtitleView(context).apply {
                withAssSupport(player.assHandler)
                // Posted so that it wraps the callback withAssSupport installs.
                post { delayAssSubtitles(player) }
                view = this
                currentOnViewCreated(this)
            }
        },
        update = { it.applyStyle(style) },
        modifier = modifier,
    )
    DisposableEffect(player, view) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) {
                view?.setCues(cueGroup.cues)
            }
        }
        listener.onCues(player.exoPlayer.currentCues)
        player.exoPlayer.addListener(listener)
        onDispose { player.exoPlayer.removeListener(listener) }
    }
}

/** Shifts the time libass draws for by the user's subtitle delay. */
private fun delayAssSubtitles(player: VyooPlayerController) {
    val videoTime = player.assHandler.videoTimeCallback ?: return
    player.assHandler.videoTimeCallback = { ptsUs ->
        videoTime((ptsUs - player.state.value.subtitleDelayMs * 1000L).coerceAtLeast(0L))
    }
}
