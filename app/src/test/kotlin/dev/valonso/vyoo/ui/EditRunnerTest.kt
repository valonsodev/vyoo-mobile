package dev.valonso.vyoo.ui

import dev.valonso.vyoo.util.asText
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditRunnerTest {
    private var state = EditState()
    private val messages = UserMessages()

    @Test
    fun runsOneEditAtATime() = runTest(UnconfinedTestDispatcher()) {
        val edits = EditRunner(backgroundScope, messages) { state = it(state) }
        val answer = CompletableDeferred<Unit>()
        var runs = 0
        edits.run("Saved".asText()) {
            runs++
            answer.await()
        }
        edits.run("Saved".asText()) { runs++ }
        assertTrue(state.busy)

        answer.complete(Unit)
        assertEquals(EditState(done = 1), state)
        assertEquals(1, runs)
        assertEquals("Saved".asText(), messages.flow.first())
    }

    @Test
    fun anErrorStaysInTheDialogOrIsToldWithoutOne() = runTest(UnconfinedTestDispatcher()) {
        val edits = EditRunner(backgroundScope, messages) { state = it(state) }
        edits.run("Saved".asText()) { throw IOException("No connection") }
        assertEquals(EditState(error = "No connection".asText()), state)

        edits.run("Saved".asText(), noDialog = true) { throw IOException("Too big") }
        assertNull(state.error)
        assertEquals("Too big".asText(), messages.flow.first())
        assertEquals(0, state.done)
    }
}
