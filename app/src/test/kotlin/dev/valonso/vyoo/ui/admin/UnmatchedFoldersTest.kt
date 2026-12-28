package dev.valonso.vyoo.ui.admin

import dev.valonso.vyoo.data.model.UnmatchedVideo
import org.junit.Assert.assertEquals
import org.junit.Test

class UnmatchedFoldersTest {
    @Test
    fun unmatchedFolderGroupingAndLabels_stripProviderIdsAndRepeatedShowPrefix() {
        val videos = listOf(
            UnmatchedVideo(id = "2", path = "/video/TV Shows/KonoSuba (2016) [tvdbid-303867]/Season 03/KonoSuba (2016) - S03E10 - Blessings.mkv"),
            UnmatchedVideo(id = "1", path = "/video/TV Shows/KonoSuba (2016) [tvdbid-303867]/Season 03/KonoSuba (2016) - S03E09 - Title.mkv"),
            UnmatchedVideo(id = "3", path = "/video/Movies/Spirited Away (2001) [tmdbid-129]/Spirited Away (2001).mkv"),
        )

        val folders = groupUnmatchedByFolder(videos)
        assertEquals(2, folders.size)
        assertEquals("Movies / Spirited Away (2001)" to "/video", formatUnmatchedFolderLabel(folders[0].path))
        assertEquals("KonoSuba (2016) / Season 03" to "/video/TV Shows", formatUnmatchedFolderLabel(folders[1].path))
        assertEquals("S03E09 - Title", formatUnmatchedFileLabel(folders[1].videos[0].path))
        assertEquals("S03E10 - Blessings", formatUnmatchedFileLabel(folders[1].videos[1].path))
        assertEquals("Spirited Away (2001)", formatUnmatchedFileLabel(folders[0].videos[0].path))
    }
}
