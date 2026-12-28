package dev.valonso.vyoo.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusMoveTest {
    private val before = listOf("a", "b", "c")

    @Test
    fun focusStaysWithAnItemThatStays() {
        assertNull(focusMove(1, before, listOf("b", "d")))
        // The focus is not on any of them.
        assertNull(focusMove(-1, before, emptyList()))
    }

    @Test
    fun itWaitsOnTheNextItemAndGoesToWhatTookThePlace() {
        assertEquals(FocusMove(refuge = "c", replacement = "c"), focusMove(1, before, listOf("a", "c")))
        // The next episode comes in for the one watched.
        assertEquals(FocusMove(refuge = "b", replacement = "a2"), focusMove(0, before, listOf("a2", "b", "c")))
    }

    @Test
    fun theLastItemLeavesItToTheOneBefore() {
        assertEquals(FocusMove(refuge = "b", replacement = "b"), focusMove(2, before, listOf("a", "b")))
        assertEquals(FocusMove(refuge = null, replacement = null), focusMove(0, listOf("a"), emptyList()))
    }
}
