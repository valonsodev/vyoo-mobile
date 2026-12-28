package dev.valonso.vyoo.ui.home

import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Progress
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.show
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeHeroTest {
    private fun episode(number: Int, percent: Double? = null) = Entry(
        id = "e$number", slug = "e$number", name = "Name $number", seasonNumber = 1, episodeNumber = number, runtime = 40.0,
        progress = percent?.let { Progress(percent = it) }, show = show("lain", ShowKind.SERIE),
    )

    @Test
    fun theShelfLeavesOutWhatTheHeroPlays() {
        val entries = listOf(episode(1), episode(2))
        assertEquals(entries, HomeUiState(nextUp = entries).nextUpBelowHero)
        assertEquals(listOf(entries[1]), HomeUiState(nextUp = entries, featuredEntry = entries[0]).nextUpBelowHero)
    }

    @Test
    fun cardsTellWhatIsLeftOfAnEpisode() {
        assertEquals("S1 E1, 10m left", episode(1, percent = 75.0).shelfDetail())
        assertEquals("S1 E1, 40m", episode(1).shelfDetail())
        // Barely started, and all but over.
        assertEquals("S1 E1, 40m", episode(1, percent = 0.5).shelfDetail())
        assertNull(episode(1, percent = 96.0).timeLeftLabel())
        assertEquals("1. Name 1", episode(1).numberedTitle())
    }
}
