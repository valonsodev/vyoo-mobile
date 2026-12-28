package dev.valonso.vyoo.player

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.TrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.AssRenderMode
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.AssHandlerConfig
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
internal fun createAssHandler(settings: AppSettings) = AssHandler(
    renderType = when (settings.assRenderMode) {
        AssRenderMode.OVERLAY_OPEN_GL -> AssRenderType.OVERLAY_OPEN_GL
        AssRenderMode.OVERLAY_CANVAS -> AssRenderType.OVERLAY_CANVAS
    },
    config = AssHandlerConfig(dropAllAnimations = settings.assDropAnimations),
)

/**
 * An ExoPlayer that streams through [okHttpClient], renders ASS subtitles with libass, decodes audio
 * the device can't with FFmpeg, and shifts text subtitles by [subtitleDelayUs].
 */
@OptIn(UnstableApi::class)
internal fun createExoPlayer(
    context: Context,
    okHttpClient: OkHttpClient,
    assHandler: AssHandler,
    trackSelector: TrackSelector,
    settings: AppSettings,
    subtitleDelayUs: () -> Long,
): ExoPlayer {
    // Own dispatcher: OkHttp caps async calls at 5 per host, so on the shared one a burst of API or
    // image requests could queue ahead of media segments. Connection pool and auth stay shared.
    val playerClient = okHttpClient.newBuilder().dispatcher(Dispatcher()).build()
    val dataSourceFactory = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(playerClient))
    val subtitleParserFactory = AssSubtitleParserFactory(assHandler)
    val extractorsFactory = DefaultExtractorsFactory().withAssMkvSupport(subtitleParserFactory, assHandler)
    val renderersFactory = OffsetTextRenderersFactory(context, subtitleDelayUs)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        .withAssSupport(assHandler)
    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    return ExoPlayer.Builder(context)
        .setRenderersFactory(renderersFactory)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory).setSubtitleParserFactory(subtitleParserFactory),
        )
        .setTrackSelector(trackSelector)
        .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
        .setSeekBackIncrementMs(settings.seekBackSeconds * 1000L)
        .setSeekForwardIncrementMs(settings.seekForwardSeconds * 1000L)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .also(assHandler::init)
}

@OptIn(UnstableApi::class)
private class OffsetTextRenderersFactory(
    context: Context,
    private val delayUs: () -> Long,
) : DefaultRenderersFactory(context) {
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val first = out.size
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
        for (index in first until out.size) {
            (out[index] as? TextRenderer)?.let { out[index] = OffsetTextRenderer(it, delayUs) }
        }
    }
}
