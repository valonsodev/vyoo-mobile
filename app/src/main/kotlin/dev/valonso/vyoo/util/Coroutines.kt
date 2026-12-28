package dev.valonso.vyoo.util

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber

/**
 * [runCatching] for suspending code: failures become a [Result], but cancellation is rethrown so a
 * cancelled coroutine actually stops instead of carrying on as if the call had merely failed.
 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

/**
 * Fire-and-forget [launch] whose uncaught failure is logged (and handed to [onError]) instead of
 * crashing the app. Only effective on scopes backed by a SupervisorJob (viewModelScope,
 * lifecycleScope, the app scope), where a child's handler is the one that runs.
 */
fun CoroutineScope.launchLogged(
    onError: (Throwable) -> Unit = {},
    block: suspend CoroutineScope.() -> Unit,
): Job = launch(
    CoroutineExceptionHandler { _, e ->
        Timber.e(e, "Background task failed")
        onError(e)
    },
    block = block,
)

/** [map] with [transform] running on up to [parallelism] items at once. The order is kept. */
suspend fun <T, R> Iterable<T>.mapConcurrently(parallelism: Int, transform: suspend (T) -> R): List<R> =
    coroutineScope {
        val gate = Semaphore(parallelism)
        map { async { gate.withPermit { transform(it) } } }.awaitAll()
    }

/** What to tell the user about a failure: its own message or, without one, [fallback]. */
fun Throwable.userMessage(fallback: String): String = message?.takeIf { it.isNotBlank() } ?: fallback

/**
 * Process-lifetime scope for work that must outlive the screen that started it, such as saving
 * playback progress while the player is being torn down. Failures are logged, never fatal.
 */
@SingleIn(AppScope::class)
@Inject
class ApplicationScope : CoroutineScope {
    override val coroutineContext: CoroutineContext =
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e ->
            Timber.e(e, "Application-scope task failed")
        }
}
