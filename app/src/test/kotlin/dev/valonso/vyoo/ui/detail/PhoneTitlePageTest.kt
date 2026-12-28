package dev.valonso.vyoo.ui.detail

import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Progress
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.WatchStatus
import dev.valonso.vyoo.show
import dev.valonso.vyoo.ui.navigation.playLabel
import dev.valonso.vyoo.ui.navigation.resumeFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneTitlePageTest {
    private fun episode(number: Int, percent: Double? = null) = Entry(
        id = "e$number", slug = "e$number", name = "Name $number", seasonNumber = 1, episodeNumber = number, runtime = 40.0,
        progress = percent?.let { Progress(percent = it) }, show = show("lain", ShowKind.SERIE),
    )

    @Test
    fun theTitlePageTellsWhatItsButtonGoesOnWith() {
        val serie = show("lain", ShowKind.SERIE)
        val halfway = serie.copy(nextEntry = episode(3, percent = 75.0))
        assertEquals("Resume S1 E3", halfway.playLabel())
        assertEquals("Name 3, 10m left", halfway.playCaption())
        assertEquals(0.75f, halfway.resumeFraction())

        val next = serie.copy(nextEntry = episode(4))
        assertEquals("Play S1 E4", next.playLabel())
        assertEquals("Name 4, 40m", next.playCaption())
        assertNull(next.resumeFraction())

        val movie = show("akira").copy(runtime = 120.0, watchStatus = WatchStatus(percent = 50.0))
        assertEquals("Resume", movie.playLabel())
        assertEquals("1h left", movie.playCaption())
        assertNull(show("akira").playCaption())
    }

    @Test
    fun episodesAreOnlyCountedWhenSomeAreMissing() {
        val serie = show("lain", ShowKind.SERIE).copy(startAir = "1998-07-06", entriesCount = 13)
        assertEquals("1998", serie.copy(availableCount = 13).metaLine())
        assertEquals("1998    5/13 episodes", serie.copy(availableCount = 5).metaLine())
    }
}
