package dev.valonso.vyoo.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Shows each of [messages] as a snackbar. A new one replaces the one on screen. */
@Composable
fun SnackbarMessages(messages: Flow<String>, hostState: SnackbarHostState) {
    LaunchedEffect(messages, hostState) {
        messages.collectLatest { hostState.showSnackbar(it) }
    }
}
