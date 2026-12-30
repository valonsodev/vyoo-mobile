package dev.valonso.vyoo.player

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.ChapterInfo
import dev.valonso.vyoo.data.model.ChapterKind
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior.AUTO_SKIP
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior.AUTO_SKIP_EXCEPT_FIRST
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior.DISABLED
import dev.valonso.vyoo.data.prefs.ChapterSkipBehavior.SHOW_BUTTON
import dev.valonso.vyoo.player.ChapterSkipper.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterSkipperTest {
    private val intro = ChapterInfo(startTime = 60.0, endTime = 150.0, kind = ChapterKind.INTRO, firstAppearance = false)
    private val credits = ChapterInfo(startTime = 1300.0, endTime = 1440.0, kind = ChapterKind.CREDITS)
    private val durationMs = 1_440_000L

    private fun ChapterSkipper.at(seconds: Int, behavior: ChapterSkipBehavior, hasNext: Boolean = true) =
        decide(seconds * 1000L, durationMs, hasNext) { behavior }

    @Test
    fun offersToSkipUntilDismissed() {
        val skipper = ChapterSkipper(listOf(intro, credits))
        assertEquals(Decision.None, skipper.at(30, SHOW_BUTTON))
        assertEquals(Decision.None, skipper.at(70, DISABLED))
        val prompt = (skipper.at(70, SHOW_BUTTON) as Decision.Offer).prompt
        assertEquals(R.string.skip_intro, prompt.label)
        assertEquals(150_000L, prompt.targetPositionMs)
        skipper.dismiss(prompt)
        assertEquals(Decision.None, skipper.at(71, SHOW_BUTTON))
        assertTrue(skipper.at(1301, SHOW_BUTTON) is Decision.Offer)
    }

    @Test
    fun skipsByItselfOnlyOnce() {
        val skipper = ChapterSkipper(listOf(intro))
        assertTrue(skipper.at(60, AUTO_SKIP) is Decision.Skip)
        // Going back into it means the user wants to see it.
        assertEquals(Decision.None, skipper.at(61, AUTO_SKIP))
    }

    @Test
    fun leavesTheFirstAppearanceOfAnIntroToTheUser() {
        assertTrue(ChapterSkipper(listOf(intro)).at(60, AUTO_SKIP_EXCEPT_FIRST) is Decision.Skip)
        listOf(true, null).forEach { first ->
            val skipper = ChapterSkipper(listOf(intro.copy(firstAppearance = first)))
            assertTrue(skipper.at(60, AUTO_SKIP_EXCEPT_FIRST) is Decision.Offer)
        }
    }

    @Test
    fun creditsLeadToTheNextEpisodeAfterAMoment() {
        val skipper = ChapterSkipper(listOf(credits))
        assertEquals(R.string.next_episode, (skipper.at(1302, AUTO_SKIP) as Decision.Offer).prompt.label)
        assertTrue((skipper.at(1304, AUTO_SKIP) as Decision.Skip).prompt.advancesToNextEpisode)

        val last = ChapterSkipper(listOf(credits)).at(1302, SHOW_BUTTON, hasNext = false) as Decision.Offer
        assertEquals(R.string.skip_credits, last.prompt.label)
        // With a scene after them, they only lead to it.
        val midCredits = ChapterSkipper(listOf(credits.copy(endTime = 1400.0))).at(1302, SHOW_BUTTON) as Decision.Offer
        assertEquals(false, midCredits.prompt.advancesToNextEpisode)
    }
}
