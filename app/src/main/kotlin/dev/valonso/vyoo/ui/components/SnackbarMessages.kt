package dev.valonso.vyoo.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import dev.valonso.vyoo.util.UiText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Shows each of [messages] as a snackbar. A new one replaces the one on screen. */
@Composable
fun SnackbarMessages(messages: Flow<UiText>, hostState: SnackbarHostState) {
    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(messages, hostState) {
        messages.collectLatest { hostState.showSnackbar(it.resolve(resources)) }
    }
}
