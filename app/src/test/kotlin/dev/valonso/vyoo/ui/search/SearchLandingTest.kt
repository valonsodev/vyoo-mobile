package dev.valonso.vyoo.ui.search

import dev.valonso.vyoo.data.model.KImage
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.show
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchLandingTest {
    private fun title(slug: String, vararg genres: String, hasArt: Boolean = true) =
        show(slug).copy(genres = genres.toList(), backdrop = KImage(slug).takeIf { hasArt })

    @Test
    fun genresComeMostCommonFirstWithArtworkOfTheirOwn() {
        val tiles = genreTiles(
            listOf(
                title("a", "drama", "Comedy"),
                title("b", "drama", hasArt = false),
                title("c", "drama", "comedy"),
                title("d", "horror", "made-up"),
            ),
        )
        assertEquals(listOf("drama", "comedy", "horror"), tiles.map { it.genre })
        assertEquals(listOf("a", "c", "d"), tiles.map { it.show.id })
    }

    @Test
    fun aGenreSharesArtworkWhenThereIsNoOther() {
        val tiles = genreTiles(listOf(title("a", "drama", "comedy")))
        assertEquals(listOf("a", "a"), tiles.map { it.show.id })
    }

    @Test
    fun aGenreIsSearchedWithoutAQueryButNotOffline() {
        val genre = LibraryFilters(genres = setOf("drama"))
        assertFalse(SearchUiState().isSearching)
        assertTrue(SearchUiState(query = "lain").isSearching)
        assertTrue(SearchUiState(filters = genre).isSearching)
        assertFalse(SearchUiState(filters = genre, isOffline = true).isSearching)
    }

    @Test
    fun recentSearchesKeepTheLastOnesOnce() {
        val settings = listOf("one", "two", "ONE ", "  ", "3", "4", "5", "6", "7")
            .fold(AppSettings()) { settings, query -> settings.withRecentSearch(query) }
        assertEquals(listOf("7", "6", "5", "4", "3", "ONE"), settings.recentSearches)
    }
}
