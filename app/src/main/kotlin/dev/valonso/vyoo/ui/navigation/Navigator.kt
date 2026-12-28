package dev.valonso.vyoo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import dev.valonso.vyoo.data.model.ShowKind

/** Moves between the app's pages. */
@Stable
class Navigator(val backStack: NavBackStack<NavKey>) {
    val current: NavKey? get() = backStack.lastOrNull()

    fun open(route: NavKey) {
        // A second tap before the page changes must not open it twice.
        if (current != route) backStack.add(route)
    }

    fun openShow(kind: ShowKind, slug: String) = open(ShowDetailRoute(kind, slug))

    /** Closes the page on top, unless it is the last one. */
    fun back() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    /** Closes [route] if it is the page on top. */
    fun close(route: NavKey) {
        if (current == route) back()
    }

    /** Leaves only [route]. */
    fun reset(route: NavKey) {
        backStack.add(route)
        while (backStack.size > 1) backStack.removeAt(0)
    }
}

@Composable
fun rememberNavigator(start: NavKey): Navigator {
    val backStack = rememberNavBackStack(start)
    return remember(backStack) { Navigator(backStack) }
}
