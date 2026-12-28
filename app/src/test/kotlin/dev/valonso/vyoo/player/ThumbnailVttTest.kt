package dev.valonso.vyoo.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ThumbnailVttTest {
    @Test
    fun parsesKyoosSpriteCuesAndSkipsBrokenOnes() {
        val vtt = """
            WEBVTT

            00:00:00.000 --> 00:00:10.000
            /video/L20vYS5ta3Y/thumbnails.jpg#xywh=0,0,256,144

            00:00:10.000 --> 00:00:20.000
            /video/L20vYS5ta3Y/thumbnails.jpg#xywh=256,0,256,144

            00:00:20.000 --> 00:00:30.000
            /video/L20vYS5ta3Y/thumbnails.jpg#xywh=bad

            01:02:03.500 --> 01:02:13.500
            /video/L20vYS5ta3Y/thumbnails.jpg#xywh=0,144,256,144
        """.trimIndent()
        val url = "/video/L20vYS5ta3Y/thumbnails.jpg"
        assertEquals(
            listOf(
                ThumbnailCue(0, 10_000, url, 0, 0, 256, 144),
                ThumbnailCue(10_000, 20_000, url, 256, 0, 256, 144),
                ThumbnailCue(3_723_500, 3_733_500, url, 0, 144, 256, 144),
            ),
            ThumbnailVtt.parse(vtt),
        )
        assertEquals(emptyList<ThumbnailCue>(), ThumbnailVtt.parse("WEBVTT\n"))
    }
}
