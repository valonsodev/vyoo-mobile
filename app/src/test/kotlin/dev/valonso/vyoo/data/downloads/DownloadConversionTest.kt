package dev.valonso.vyoo.data.downloads

import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.model.VideoTrackInfo
import dev.valonso.vyoo.data.prefs.DownloadQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadConversionTest {
    @Test
    fun buildsTheTranscodersDownloadRouteLikeTheWebApp() {
        // btoa("/video/a b.mkv") with + → -, / → _ and no padding.
        assertEquals(
            "/video/L3ZpZGVvL2EgYi5ta3Y/download/720p",
            transcodeDownloadPath("/video/a b.mkv", DownloadQuality.Q720),
        )
    }

    @Test
    fun downloadsTheOriginalWhenConvertingWouldNotShrinkIt() {
        val hd = VideoInfo(path = "/m/a.mkv", videos = listOf(VideoTrackInfo(height = 1080, isDefault = true)))
        assertEquals(DownloadQuality.Q720, effectiveQuality(DownloadQuality.Q720, hd))
        assertEquals(DownloadQuality.ORIGINAL, effectiveQuality(DownloadQuality.Q1080, hd))
        assertEquals(DownloadQuality.ORIGINAL, effectiveQuality(DownloadQuality.Q4K, hd))
        assertEquals(DownloadQuality.ORIGINAL, effectiveQuality(DownloadQuality.Q720, null))
        assertEquals(DownloadQuality.ORIGINAL, effectiveQuality(DownloadQuality.ASK, hd))
    }
}
