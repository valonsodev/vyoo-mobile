package dev.valonso.vyoo.ui.home

import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.EntryKind
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LatestEntriesTest {
    @Test
    fun groupLatestEntries_collapsesSameShowAndSkipsContinueWatching() {
        val showA = Show(kind = ShowKind.SERIE, id = "a", slug = "lain", name = "Lain")
        val showB = Show(kind = ShowKind.MOVIE, id = "b", slug = "akira", name = "Akira")
        val showC = Show(kind = ShowKind.MOVIE, id = "c", slug = "paprika", name = "Paprika")

        val nextUp = listOf(Entry(kind = EntryKind.MOVIE, id = "n1", slug = "akira", show = showB))
        val news = listOf(
            Entry(kind = EntryKind.EPISODE, id = "e1", slug = "lain-1", show = showA),
            Entry(kind = EntryKind.EPISODE, id = "e2", slug = "lain-2", show = showA),
            Entry(kind = EntryKind.MOVIE, id = "m1", slug = "akira", show = showB),
            Entry(kind = EntryKind.MOVIE, id = "m2", slug = "paprika", show = showC),
        )

        val grouped = groupLatestEntries(news, nextUp)
        assertEquals(2, grouped.size)
        assertEquals("a", grouped[0].show?.id)
        assertEquals(2, grouped[0].episodeCount)
        assertTrue(grouped[0].isGrouped)
        assertEquals("c", grouped[1].show?.id)
        assertEquals(1, grouped[1].episodeCount)
    }
}
