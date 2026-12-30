package dev.valonso.vyoo.data.model

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.KyooJson
import dev.valonso.vyoo.english
import dev.valonso.vyoo.ui.navigation.playLabel
import java.time.ZoneId
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModelsTest {
    @Test
    fun aCollectionPlaysItsFirstTitle() {
        val collection = KyooJson.decodeFromString<Show>(
            """{"kind":"collection","id":"c","slug":"c","name":"Saga","firstShow":{"kind":"serie","id":"s","slug":"s","name":"Part One",
                "videos":[],"firstEntry":{"kind":"episode","id":"e","slug":"s-s1e1","videos":[{"id":"v","slug":"s-s1e1"}]}}}""",
        )
        assertEquals("s-s1e1", collection.playableVideoSlug())
        assertEquals("Play Part One", collection.playLabel().english)
        assertNull(collection.copy(firstShow = null).playableVideoSlug())
    }

    @Test
    fun deserializesKyooV5PayloadsWithUnknownFields() {
        val showJson = """
            {
              "kind": "serie",
              "id": "show-1",
              "slug": "made-in-abyss",
              "name": "Made in Abyss",
              "status": "airing",
              "startAir": "2017-07-07",
              "genres": ["adventure", "fantasy"],
              "rating": {"themoviedatabase": 84},
              "poster": {"id": "img-1", "blurhash": "LEHV6nWB2yk8"},
              "original": {"language": "jpn", "poster": {"id": "img-orig"}},
              "unknownFutureField": {"nested": [1, 2, 3]}
            }
        """.trimIndent()
        val show = KyooJson.decodeFromString<Show>(showJson)
        assertTrue(show.isSerie)
        assertEquals("series", show.kind.resource)
        assertEquals("2017 –", show.yearLabel())
        assertEquals("8.4", show.topRatingOutOfTen())
        assertEquals("img-orig", show.bestPoster(preferOriginal = true)?.id)
        assertEquals("img-1", show.bestPoster(preferOriginal = false)?.id)

        val videoInfoJson = """
            {
              "sha": "abc123",
              "extension": "mkv",
              "duration": 1445.5,
              "size": 1073741824,
              "videos": [{"index": 0, "codec": "hevc", "width": 1920, "height": 1080}],
              "audios": [{"index": 1, "language": "jpn", "codec": "flac", "channels": 2, "isDefault": true}],
              "subtitles": [
                {"index": 2, "title": "English Signs & Songs", "language": "eng", "codec": "ass", "extension": "ass", "isDefault": true, "isExternal": false, "link": "/video/abc/subtitle/2.ass"}
              ],
              "fonts": ["/video/abc/attachment/FontA.ttf"],
              "chapters": [
                {"startTime": 12.0, "endTime": 102.0, "name": "Opening", "type": "intro", "firstAppearance": false}
              ]
            }
        """.trimIndent()
        val info = KyooJson.decodeFromString<VideoInfo>(videoInfoJson)
        assertEquals("mkv", info.extension)
        assertEquals(1, info.subtitles.size)
        assertTrue(info.subtitles.first().isAssOrSsa)
        assertEquals(1, info.fonts.size)
        assertEquals(1, info.chapters.size)
        assertEquals(12_000L, info.chapters.first().startMs)
        assertEquals(false, info.chapters.first().firstAppearance)

        val fullVideoJson = """
            {
              "id": "vid-1",
              "slugs": ["ep-1"],
              "progress": {"percent": 42.0, "time": 615.0, "videoId": "vid-1"},
              "entries": [{"kind": "episode", "id": "ent-1", "slug": "ep-1", "seasonNumber": 1, "episodeNumber": 4, "name": "The Edge of the Abyss"}],
              "next": {"video": "ep-2", "entry": {"kind": "episode", "id": "ent-2", "slug": "ep-2", "seasonNumber": 1, "episodeNumber": 5}}
            }
        """.trimIndent()
        val fv = KyooJson.decodeFromString<FullVideo>(fullVideoJson)
        assertEquals(615L, fv.progress?.resumeSeconds)
        assertEquals("S1 E4", fv.entries.first().displayCode().english)
        assertEquals("ep-2", fv.next?.video)

        val authInfo = KyooJson.decodeFromString<ServerAuthInfo>("""{"publicUrl":"https://kyoo.local","allowGuests":true,"allowRegister":false,"oidc":{"authelia":{"name":"Authelia"}}}""",
        )
        assertTrue(authInfo.allowGuests)
        assertEquals("Authelia", authInfo.oidc["authelia"]?.name)

        val device = DeviceLoginResponse("secret", "BCDFGHJK", 600, 5)
        assertEquals("BCDF-GHJK", device.formattedUserCode())
    }

    @Test
    fun pageDeserializesNextAndItems() {
        val raw = """{"items":[{"kind":"special","id":"sp-1","slug":"ova-1","number":2,"name":"OVA"}],"next":"/api/news?after=abc"}"""
        val page = KyooJson.decodeFromString<Page<Entry>>(raw)
        assertEquals(1, page.items.size)
        assertEquals("SP2", page.items.first().displayCode().english)
        assertEquals("/api/news?after=abc", page.next)
    }

    @Test
    fun resumesOnlyWhatWasStartedAndNotFinished() {
        assertEquals(0L, Progress(percent = 96.0, time = 1200.0).resumeSeconds)
        assertEquals(0L, Progress(percent = 1.0, time = 3.0).resumeSeconds)
        assertEquals(120L, Progress(percent = 25.0, time = 120.0).resumeSeconds)
    }

    @Test
    fun takesValuesTheAppDoesNotKnowAsMissing() {
        val show = KyooJson.decodeFromString<Show>(
            """{"kind":"serie","id":"s","slug":"s","name":"S","status":"unknown","watchStatus":{"status":"paused"}}""",
        )
        assertNull(show.status)
        assertNull(show.watchStatus?.status)
        assertEquals(ChapterKind.CONTENT, KyooJson.decodeFromString<ChapterInfo>("""{"type":"commercial"}""").kind)
    }

    @Test
    fun seasonDisplayNameStripsRedundantShowPrefix() {
        val repeated = Season(id = "s2", slug = "s2", seasonNumber = 2, name = "Cyberpunk: Edgerunners 2")
        assertEquals("Season 2", repeated.displayName("Cyberpunk: Edgerunners").english)
        assertEquals("Cyberpunk: Edgerunners 2", repeated.displayName(null).english)

        val namedArc = Season(id = "s3", slug = "s3", seasonNumber = 3, name = "Entertainment District Arc")
        assertEquals("Entertainment District Arc", namedArc.displayName("Demon Slayer").english)

        val specials = Season(id = "s0", slug = "s0", seasonNumber = 0, name = "Frieren Specials")
        assertEquals("Specials", specials.displayName("Frieren").english)

        assertEquals(R.string.behind_the_scenes, Extra(id = "e1", slug = "x", kind = "behind-the-scene").kindLabel())
        assertEquals(R.string.bloopers, Extra(id = "e2", slug = "y", kind = "blooper").kindLabel())
    }

    @Test
    fun libraryFiltersBuildsODataClausesRespectingGuestMode() {
        val filters = LibraryFilters(
            kindFilter = LibraryKindFilter.MOVIES,
            watchStatus = WatchStatusValue.COMPLETED,
            airingStatus = AiringStatus.FINISHED,
            minRating = 80,
            genres = setOf("drama", "action"),
            availableOnly = true,
        )
        assertEquals(7, filters.activeCount)
        assertEquals(
            listOf(
                "kind eq movie",
                "watchStatus eq completed",
                "status eq finished",
                "rating:themoviedatabase ge 80",
                "genres has action",
                "genres has drama",
                "isAvailable eq true",
            ),
            filters.toODataClauses(includeWatchStatus = true),
        )
        assertEquals(
            listOf(
                "kind eq movie",
                "status eq finished",
                "rating:themoviedatabase ge 80",
                "genres has action",
                "genres has drama",
                "isAvailable eq true",
            ),
            filters.toODataClauses(includeWatchStatus = false),
        )
    }

    @Test
    fun keysKnowWhereTheyComeFrom() {
        val env = KyooJson.decodeFromString<ApiKey>(
            """{"id":"k","name":"scanner","createAt":"0001-01-01T00:00:00Z","kind":"env","claims":{}}""",
        )
        assertFalse(env.isStored)
        assertTrue(env.readOnly)
        assertEquals(R.string.defined_via_environment_variables, env.origin)
        assertEquals("myapp", ApiKey.sanitizeName("my-app 2"))
        assertNull(shortDate("0001-01-01T00:00:00Z"))
        // In the user's time zone and format.
        val date = shortDate("2025-03-29T18:20:05.267Z", ZoneId.of("Europe/Madrid"), Locale.UK)
        assertEquals("29 Mar 2025, 19:20", date)
        assertNull(shortDate("not a date"))
    }

    @Test
    fun accountsReadPermissionsVerificationAndSso() {
        val account = KyooJson.decodeFromString<Account>(
            """{"id":"u","username":"z","claims":{"permissions":["users.write"],"verified":false},
                "oidc":{"google":{"id":"1","username":"z","profileUrl":null}}}""",
        )
        assertTrue(account.isAdmin)
        assertFalse(account.verified)
        assertEquals("z", account.oidc["google"]?.username)
        val plain = KyooJson.decodeFromString<Account>("""{"id":"u","username":"z"}""")
        assertFalse(plain.isAdmin)
        assertTrue(plain.verified)
        assertEquals(JsonObject(emptyMap()).toString(), (plain.settings ?: JsonObject(emptyMap())).toString())
        assertEquals("users.write", account.claims!!["permissions"]!!.jsonArray[0].jsonPrimitive.content)
    }
}
