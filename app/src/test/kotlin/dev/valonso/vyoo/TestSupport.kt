package dev.valonso.vyoo

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.test.core.app.ApplicationProvider
import dev.valonso.vyoo.data.api.KyooHttp
import dev.valonso.vyoo.data.api.ServerSession
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.util.UiText
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.rules.ExternalResource

val TestSession = ServerSession(serverId = 1L, baseUrl = "https://kyoo.test/sub", token = "tok")

/** A server on this machine for as long as a test runs, which answers with what [answer] returns. */
class TestServer : ExternalResource() {
    private val server = MockWebServer()

    /** Every request received, in order. */
    val requests = CopyOnWriteArrayList<RecordedRequest>()

    var answer: (RecordedRequest) -> MockResponse = { MockResponse(code = 200) }

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                return answer(request)
            }
        }
        server.start()
    }

    /** Under a path, as behind a reverse proxy. */
    val session: ServerSession = TestSession.copy(baseUrl = server.url("/sub").toString())

    override fun after() = server.close()

    /** A client of this server, which answers with a status code and a body. */
    fun http(session: ServerSession = this.session, answer: (RecordedRequest) -> Pair<Int, String>): KyooHttp {
        this.answer = { request -> answer(request).let { (code, body) -> MockResponse(code = code, body = body) } }
        return KyooHttp(OkHttpClient()) { session.copy(baseUrl = this.session.baseUrl) }
    }
}

val RecordedRequest.bodyText: String get() = body?.utf8().orEmpty()

/** How this text reads in English. Needs Robolectric. */
val UiText?.english: String?
    get() = this?.resolve(ApplicationProvider.getApplicationContext<Application>().resources)

fun show(slug: String, kind: ShowKind = ShowKind.MOVIE) = Show(kind = kind, id = slug, slug = slug, name = slug)

class InMemorySettings(initial: AppSettings = AppSettings()) : DataStore<AppSettings> {
    override val data = MutableStateFlow(initial)

    override suspend fun updateData(transform: suspend (t: AppSettings) -> AppSettings): AppSettings {
        val updated = transform(data.value)
        return data.updateAndGet { updated }
    }
}
