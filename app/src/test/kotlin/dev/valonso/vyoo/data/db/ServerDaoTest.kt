package dev.valonso.vyoo.data.db

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ServerDaoTest {
    private val database = testDatabase()
    private val dao = database.servers()

    @After
    fun tearDown() = database.close()

    private fun server(token: String?, userId: String?) = ServerEntity(
        name = "Home",
        baseUrl = "https://kyoo.test",
        token = token,
        userId = userId,
        isGuest = token == null,
    )

    @Test
    fun signingInAgainKeepsTheServer() = runTest {
        val first = dao.saveAndActivate(server("old", userId = "ana"))
        val again = dao.saveAndActivate(server("new", userId = "ana"))

        assertEquals(first.id, again.id)
        assertEquals("new", dao.observeAll().first().single().token)
        assertTrue(again.isActive)
    }

    @Test
    fun anotherAccountOrAnUnknownOneIsAddedBesides() = runTest {
        dao.saveAndActivate(server("a", userId = "ana"))
        dao.saveAndActivate(server("b", userId = "bea"))
        dao.saveAndActivate(server(null, userId = null))
        // Signed in, but the server didn't say as whom: neither the guest nor any account.
        val unknown = dao.saveAndActivate(server("c", userId = null))

        assertEquals(4, dao.observeAll().first().size)
        assertEquals(unknown.id, dao.getActive()?.id)
    }
}
