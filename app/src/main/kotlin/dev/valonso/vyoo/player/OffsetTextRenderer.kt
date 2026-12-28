package dev.valonso.vyoo.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextRenderer

/** Shows text subtitles [delayUs] later than their timing says, or earlier when it is negative. */
@OptIn(UnstableApi::class)
internal class OffsetTextRenderer(
    private val renderer: TextRenderer,
    private val delayUs: () -> Long,
) : ForwardingRenderer(renderer) {
    private var timeline = Timeline.EMPTY
    private val period = Timeline.Period()
    private var periodUid: Any? = null
    private var streamOffsetUs = 0L
    private var streamEndUs = C.TIME_UNSET

    override fun enable(
        configuration: RendererConfiguration,
        formats: Array<Format>,
        stream: SampleStream,
        positionUs: Long,
        joining: Boolean,
        mayRenderStartOfStream: Boolean,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaPeriodId,
    ) {
        setPeriod(mediaPeriodId, offsetUs)
        super.enable(configuration, formats, stream, positionUs, joining, mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun replaceStream(
        formats: Array<Format>,
        stream: SampleStream,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaPeriodId,
    ) {
        setPeriod(mediaPeriodId, offsetUs)
        super.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun setTimeline(timeline: Timeline) {
        this.timeline = timeline
        updateStreamEnd()
        super.setTimeline(timeline)
    }

    private fun setPeriod(id: MediaPeriodId, offsetUs: Long) {
        periodUid = id.periodUid
        streamOffsetUs = offsetUs
        updateStreamEnd()
    }

    private fun updateStreamEnd() {
        val index = periodUid?.let(timeline::getIndexOfPeriod) ?: C.INDEX_UNSET
        val duration = if (index == C.INDEX_UNSET) C.TIME_UNSET else timeline.getPeriod(index, period).durationUs
        streamEndUs = if (duration == C.TIME_UNSET) C.TIME_UNSET else streamOffsetUs + duration
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val cuePositionUs = positionUs - delayUs()
        // The player sends the final position directly to bare TextRenderers.
        // End at the original media boundary when applying an offset through this wrapper.
        if (renderer.isCurrentStreamFinal && streamEndUs != C.TIME_UNSET && positionUs >= streamEndUs) {
            renderer.setFinalStreamEndPositionUs(cuePositionUs)
        }
        renderer.render(cuePositionUs, elapsedRealtimeUs)
    }
}
