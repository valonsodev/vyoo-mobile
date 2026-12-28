package dev.valonso.vyoo.ui

import dev.valonso.vyoo.util.launchLogged
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Short notices from a view model for the snackbar of its page, each shown once. */
class UserMessages {
    private val channel = Channel<String>(Channel.BUFFERED)
    val flow: Flow<String> = channel.receiveAsFlow()

    fun show(message: String) {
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
    val error: String? = null,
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
    fun run(success: String?, noDialog: Boolean = false, block: suspend () -> Unit) {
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
internal const val PROGRESS_QUEUED_NOTICE = "Saved locally — will sync when server accepts progress."

private const val GENERIC_ERROR = "Something went wrong."
