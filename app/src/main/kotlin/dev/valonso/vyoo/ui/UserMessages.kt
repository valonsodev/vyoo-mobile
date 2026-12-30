package dev.valonso.vyoo.ui

import androidx.annotation.StringRes
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.launchLogged
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Short notices from a view model for the snackbar of its page, each shown once. */
class UserMessages {
    private val channel = Channel<UiText>(Channel.BUFFERED)
    val flow: Flow<UiText> = channel.receiveAsFlow()

    fun show(message: UiText) {
        channel.trySend(message)
    }

    fun show(error: Throwable) = show(error.userMessage(GENERIC_ERROR))
}

/** Launches [block], telling the user through [messages] if it fails. */
fun CoroutineScope.launchReporting(
    messages: UserMessages,
    onError: () -> Unit = {},
    block: suspend CoroutineScope.() -> Unit,
) = launchLogged(
    onError = { error ->
        onError()
        messages.show(error)
    },
    block = block,
)

/** How the last edit made from a dialog is going. */
data class EditState(
    val busy: Boolean = false,
    val error: UiText? = null,
    /** Bumped when an edit succeeds, so that the dialog that started it can close. */
    val done: Int = 0,
)

/** Runs the edits of a page one at a time, keeping how they go in the page's state through [update]. */
class EditRunner(
    private val scope: CoroutineScope,
    private val messages: UserMessages,
    private val update: (transform: (EditState) -> EditState) -> Unit,
) {
    private var isRunning = false

    /**
     * Runs [block], then says [success]. An error is left for the dialog that asked for the edit to
     * show or, when there is [noDialog], told like any other message.
     */
    fun run(success: UiText?, noDialog: Boolean = false, block: suspend () -> Unit) {
        if (isRunning) return
        isRunning = true
        update { it.copy(busy = true, error = null) }
        scope.launch {
            val result = runSuspendCatching { block() }
            isRunning = false
            result
                .onSuccess {
                    update { it.copy(busy = false, done = it.done + 1) }
                    if (success != null) messages.show(success)
                }
                .onFailure { error ->
                    update { it.copy(busy = false, error = error.userMessage(GENERIC_ERROR).takeUnless { noDialog }) }
                    if (noDialog) messages.show(error)
                }
        }
    }

    fun clearError() = update { it.copy(error = null) }
}

/** For progress kept on the device until the server takes it. */
internal val PROGRESS_QUEUED_NOTICE = textOf(R.string.saved_locally_will_sync_when_server_accepts)

@StringRes
private val GENERIC_ERROR = R.string.something_went_wrong
