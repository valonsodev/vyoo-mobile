package dev.valonso.vyoo.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class BringIntoViewTest {
    @Test
    fun tvComfortBringIntoViewSpecNeverYanksVisibleHeroControlsUpward() {
        val spec = TvComfortBringIntoViewSpec(topMarginPx = 96f, bottomMarginPx = 168f)
        // 1080px TV viewport; hero Play button sits at [560..648] -> well inside [96..912] -> 0 scroll.
        assertEquals(0f, spec.calculateScrollDistance(offset = 560f, size = 88f, containerSize = 1080f), 0.01f)
        // Poster near bottom edge -> scrolls down enough to leave 168px (~84dp) for title/rating + breathing room.
        assertEquals(188f, spec.calculateScrollDistance(offset = 1000f, size = 100f, containerSize = 1080f), 0.01f)
        // Control above top margin -> scrolls up only enough to leave 96px margin.
        assertEquals(-76f, spec.calculateScrollDistance(offset = 20f, size = 80f, containerSize = 1080f), 0.01f)
    }
}
