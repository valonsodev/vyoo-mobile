package dev.valonso.vyoo.util

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.valonso.vyoo.R
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class UiTextTest {
    private val resources get() = ApplicationProvider.getApplicationContext<Application>().resources

    private fun UiText?.read() = this?.resolve(resources)

    @Test
    @Config(qualifiers = "es")
    fun readsInTheLanguageOfTheApp() {
        assertEquals("1 episodio", pluralOf(R.plurals.episode_count, 1).read())
        assertEquals("12 episodios", pluralOf(R.plurals.episode_count, 12).read())
        // One text within another, both translated.
        assertEquals("Quedan 1 h 45 min", formatTimeLeft(105.0).read())
        assertEquals("Marcado como: Pendiente", textOf(R.string.marked_as, textOf(R.string.plan_to_watch)).read())
        assertEquals("Ciencia ficción", genreLabel("science-fiction").read())
        assertEquals("1,5 GB", formatBytes(1536L * 1024 * 1024))
    }

    @Test
    fun genresAndRolesItDoesNotKnowReadAsTheServerCallsThem() {
        assertEquals("Slice of life", genreLabel("slice-of-life").read())
        assertEquals("Stunts", staffRoleLabel("stunts").read())
        assertEquals("Writer", staffRoleLabel("writter").read())
    }

    @Test
    fun aFailureSaysWhatItKnows() {
        assertEquals("Not found on server.", UserException(textOf(R.string.not_found_on_server)).userMessage(R.string.search_failed).read())
        assertEquals("timeout", IOException("timeout").userMessage(R.string.search_failed).read())
        assertEquals("Search failed", IOException().userMessage(R.string.search_failed).read())
    }
}
