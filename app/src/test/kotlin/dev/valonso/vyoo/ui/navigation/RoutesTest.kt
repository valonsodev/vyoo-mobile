package dev.valonso.vyoo.ui.navigation

import androidx.navigation3.runtime.NavKey
import dev.valonso.vyoo.data.api.KyooJson
import dev.valonso.vyoo.data.model.ShowKind
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutesTest {
    /** The back stack is saved with the app's state, so every route must survive it. */
    @Test
    fun routesSurviveBeingSaved() {
        assertSaved(ShowDetailRoute(kind = ShowKind.SERIE, slug = "frieren"), serializer())
        assertSaved(SetupRoute(allowCancel = true), serializer())
        assertSaved(PersonRoute("miyazaki"), serializer())
        assertSaved(StudioRoute("ghibli"), serializer())
        assertSaved(MainRoute, serializer())
        assertSaved(HistoryRoute, serializer())
    }

    private fun <T : NavKey> assertSaved(route: T, serializer: KSerializer<T>) =
        assertEquals(route, KyooJson.decodeFromString(serializer, KyooJson.encodeToString(serializer, route)))
}
