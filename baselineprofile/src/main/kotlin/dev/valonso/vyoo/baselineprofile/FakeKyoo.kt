package dev.valonso.vyoo.baselineprofile

import android.content.res.AssetManager
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Headers.Companion.headersOf
import okio.Buffer

/** A Kyoo server with just enough of a library to browse and play as a guest. */
class FakeKyoo(assets: AssetManager) : AutoCloseable {
    private val image = assets.open("image.jpg").use { it.readBytes() }
    private val video = assets.open("video.mp4").use { it.readBytes() }
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answer(request.url.encodedPath, request.url.queryParameter("query"))
        }
        // Always the same, as the app remembers the server from one test to the next.
        start(PORT)
    }

    /** As typed in the app. The app is on the same device. */
    val address: String = "localhost:$PORT"

    override fun close() = server.close()

    private fun answer(path: String, query: String?): MockResponse = when {
        path == "/auth/info" -> json("""{"publicUrl":"http://$address","allowGuests":true,"allowRegister":false,"oidc":{}}""")
        path.startsWith("/api/images/") -> file(image, "image/jpeg")
        path.endsWith("/direct") -> file(video, "video/mp4")
        path.endsWith("/info") -> json(VIDEO_INFO)
        path.startsWith("/api/videos/") && path.count { it == '/' } == 3 -> json(fullVideo())
        path == "/api/news" -> page((1..12).map { entry(it, showIndex = it) })
        path == "/api/shows" -> page((1..60).filter { query == null || it % 3 == 0 }.map(::show))
        path.endsWith("/seasons") -> page(listOf(season(1), season(2)))
        path.endsWith("/entries") -> page((1..24).map { entry(it, showIndex = 1) })
        path.endsWith("/staff") -> page((1..12).map(::staff))
        path.startsWith("/api/series/") && path.count { it == '/' } == 3 -> json(show(1))
        else -> MockResponse(code = 404)
    }

    private fun json(body: String) = MockResponse(body = body, headers = headersOf("Content-Type", "application/json"))

    private fun page(items: List<String>) = json("""{"items":[${items.joinToString(",")}],"next":null}""")

    private fun file(bytes: ByteArray, type: String) =
        MockResponse.Builder().body(Buffer().write(bytes)).setHeader("Content-Type", type).build()

    private fun image(name: String) = """{"id":"$name","source":"","blurhash":""}"""

    private fun show(index: Int): String = """
        {"kind":"serie","id":"show-$index","slug":"show-$index","name":"Example show $index","tagline":"A tagline",
         "description":"What this show is about, at enough length to fill a couple of lines on the page of the title.",
         "genres":["drama","comedy"],"tags":["one","two","three"],"status":"finished","rating":{"themoviedatabase":${60 + index % 40}},
         "startAir":"2020-01-01","endAir":"2022-01-01","poster":${image("poster-$index")},"backdrop":${image("backdrop-$index")},
         "studios":[{"id":"s","slug":"studio","name":"A studio"}],"entriesCount":24,"availableCount":24,
         "firstEntry":${entry(1, showIndex = null)}}
    """

    private fun season(number: Int): String =
        """{"id":"season-$number","slug":"season-$number","seasonNumber":$number,"name":"Season $number","entriesCount":24,"availableCount":24}"""

    private fun entry(number: Int, showIndex: Int?): String = """
        {"kind":"episode","id":"entry-$number","slug":"entry-$number","order":$number,"name":"Episode name $number",
         "description":"What happens in this episode.","airDate":"2020-01-01","runtime":24,"thumbnail":${image("thumb-$number")},
         "seasonNumber":1,"episodeNumber":$number,"videos":[{"id":"video-$number","slug":"video-$number"}]
         ${showIndex?.let { ""","show":${show(it)}""" }.orEmpty()}}
    """

    private fun staff(index: Int): String = """
        {"kind":"actor","order":$index,"character":{"name":"Character $index"},
         "staff":{"id":"p$index","slug":"person-$index","name":"Person $index","image":${image("person-$index")}}}
    """

    private fun fullVideo(): String = """
        {"id":"video-1","slugs":["video-1"],"entries":[${entry(1, showIndex = null)}],"show":${show(1)},
         "next":{"video":"video-2","entry":${entry(2, showIndex = null)}}}
    """

    private companion object {
        const val PORT = 38080

        const val VIDEO_INFO = """
            {"path":"/video.mp4","extension":"mp4","duration":60.0,"videos":[{"codec":"h264","width":320,"height":180,"isDefault":true}],
             "audios":[{"codec":"aac","channels":1,"language":"en"}],"subtitles":[],"fonts":[],
             "chapters":[{"startTime":0,"endTime":20,"name":"Intro","type":"intro"},{"startTime":20,"endTime":60,"name":"Part 1","type":"content"}]}
        """
    }
}
