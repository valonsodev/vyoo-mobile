package dev.valonso.vyoo.ui

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Page
import dev.valonso.vyoo.util.textOf
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PagerTest {
    @Test
    fun loadsPageByPageWithoutRepeatingItems() = runTest(UnconfinedTestDispatcher()) {
        val pager = Pager<Int>(backgroundScope, { it }, R.string.something_went_wrong) { next ->
            if (next == null) Page(listOf(1, 2), next = "p2") else Page(listOf(2, 3))
        }
        assertTrue(pager.state.value.isInitialLoading)
        pager.reload()
        assertEquals(listOf(1, 2), pager.state.value.items)
        pager.loadMore()
        assertEquals(listOf(1, 2, 3), pager.state.value.items)
        assertFalse(pager.state.value.canLoadMore)
    }

    @Test
    fun aReloadSupersedesTheOneBefore() = runTest(UnconfinedTestDispatcher()) {
        val answers = listOf(CompletableDeferred<Page<Int>>(), CompletableDeferred())
        var requests = 0
        val pager = Pager<Int>(backgroundScope, { it }, R.string.something_went_wrong) { answers[requests++].await() }
        pager.reload()
        pager.reload()
        answers[1].complete(Page(listOf(2)))
        answers[0].complete(Page(listOf(1)))
        assertEquals(listOf(2), pager.state.value.items)
    }

    @Test
    fun aFailureKeepsWhatWasLoadedAndCanBeRetried() = runTest(UnconfinedTestDispatcher()) {
        var fails = false
        val pager = Pager<Int>(backgroundScope, { it }, R.string.something_went_wrong) { next ->
            if (fails) throw IOException()
            Page(listOf(if (next == null) 1 else 2), next = "more")
        }
        pager.reload()
        fails = true
        pager.loadMore()
        assertEquals(listOf(1), pager.state.value.items)
        assertEquals(textOf(R.string.something_went_wrong), pager.state.value.error)
        fails = false
        pager.loadMore()
        assertEquals(listOf(1, 2), pager.state.value.items)
        assertEquals(null, pager.state.value.error)
    }

    @Test
    fun aReloadBringsBackAsManyPagesAndCanBeRetried() = runTest(UnconfinedTestDispatcher()) {
        var fails = false
        val pager = Pager<Int>(backgroundScope, { it }, R.string.something_went_wrong) { next ->
            if (fails) throw IOException()
            if (next == null) Page(listOf(1, 2), next = "p2") else Page(listOf(3, 4))
        }
        pager.reload()
        pager.loadMore()
        pager.reload()
        assertEquals(listOf(1, 2, 3, 4), pager.state.value.items)

        fails = true
        pager.reload()
        assertEquals(textOf(R.string.something_went_wrong), pager.state.value.error)
        fails = false
        pager.retry()
        assertEquals(listOf(1, 2, 3, 4), pager.state.value.items)
        assertEquals(null, pager.state.value.error)
    }

    @Test
    fun anotherListCanDropTheCurrentItemsRightAway() = runTest(UnconfinedTestDispatcher()) {
        val pager = Pager<Int>(backgroundScope, { it }, R.string.something_went_wrong) { Page(listOf(1)) }
        pager.reload()
        pager.restart(debounceMs = 240L)
        assertEquals(listOf(1), pager.state.value.items)
        assertFalse(pager.state.value.isInitialLoading)
        pager.restart(debounceMs = 240L, clear = true)
        assertTrue(pager.state.value.isInitialLoading)
    }
}
