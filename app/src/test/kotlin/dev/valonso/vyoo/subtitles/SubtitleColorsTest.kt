package dev.valonso.vyoo.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleColorsTest {
    @Test
    fun subtitleHexColorRoundTripAndValidation() {
        assertEquals("#4D9375", SubtitleColors.formatHex(0xFF4D9375.toInt()))
        assertEquals("#000000", SubtitleColors.formatHex(0xFF000000.toInt()))
        assertEquals(0xFF4D9375.toInt(), SubtitleColors.parseHex("#4D9375"))
        assertEquals(0xFF4D9375.toInt(), SubtitleColors.parseHex("4d9375"))
        assertNull(SubtitleColors.parseHex("4D93"))
        assertNull(SubtitleColors.parseHex("ZZZZZZ"))

        assertEquals("#4D9375", SubtitleColors.formatHex(0xFF4D9375.toInt()))
        assertEquals("#4D937580", SubtitleColors.formatHex(0x804D9375.toInt()))
        assertEquals(0x804D9375.toInt(), SubtitleColors.parseHex("#4D937580"))
        assertEquals(0xFF4D9375.toInt(), SubtitleColors.parseHex("4D9375"))
    }
}
