package dev.valonso.vyoo.player

import dev.valonso.vyoo.TestServer
import dev.valonso.vyoo.data.api.Artwork
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.FullVideo
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.show
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EpisodeListTest {
    @get:Rule
    val server = TestServer()

    private var isDown = false
    private val http = server.http { request ->
        val path = request.url.encodedPath
        fun episode(season: Int, number: Int, videos: String = """[{"id":"v","slug":"s${season}e$number"}]""") =
            """{"id":"s${season}e$number","slug":"s${season}e$number","name":"Name","seasonNumber":$season,"episodeNumber":$number,
                "runtime":24,"videos":$videos}"""
        when {
            isDown -> 500 to ""
            path.endsWith("/seasons") -> 200 to
                listOf(0, 1, 2).joinToString(",", """{"items":[""", "]}") { """{"id":"$it","slug":"$it","seasonNumber":$it}""" }
            request.url.queryParameter("filter") == "seasonNumber eq 1" ->
                200 to """{"items":[${episode(1, 1)},${episode(1, 2)},${episode(1, 3, videos = "[]")}]}"""
            else -> 200 to """{"items":[${episode(2, 1)}]}"""
        }
    }
    private val list = EpisodeList(CoroutineScope(Dispatchers.Default), CatalogApi(http), { emptyList() }) { Artwork("", false) }

    private val playing = PlaybackItem.Online(
        // Another file of the episode than the one its season lists.
        videoSlug = "s1e2-v2",
        video = FullVideo(
            id = "v",
            entries = listOf(Entry(id = "s1e2", slug = "s1e2", seasonNumber = 1, episodeNumber = 2)),
            show = show("lain", ShowKind.SERIE),
        ),
        info = null,
    )

    private fun loaded() = runBlocking { withTimeout(5_000) { list.state.first { !it.isLoading } } }

    @Test
    fun showsTheSeasonOfWhatIsPlaying() {
        list.load(playing)
        val state = loaded()
        assertEquals(listOf(1, 2, 0), state.seasons.map { it.seasonNumber })
        assertEquals(1, state.seasonNumber)
        // Without the one there is no video of.
        assertEquals(listOf("s1e1", "s1e2-v2"), state.episodes.map { it.videoSlug })
        assertEquals("s1e2-v2", state.episodes.single { it.isCurrent }.videoSlug)
    }

    @Test
    fun goesToOtherSeasons() {
        list.load(playing)
        loaded()
        list.selectSeason(playing, 2)
        val state = loaded()
        assertEquals(2, state.seasonNumber)
        assertEquals(listOf("s2e1"), state.episodes.map { it.videoSlug })
        assertTrue(state.episodes.none { it.isCurrent })
    }

    @Test
    fun aRefreshThatFailsKeepsTheEpisodes() {
        list.load(playing)
        loaded()
        isDown = true
        list.load(playing)
        val state = loaded()
        assertNull(state.error)
        assertEquals(2, state.episodes.size)
        list.selectSeason(playing, 2)
        assertTrue(loaded().error != null)
    }
}
