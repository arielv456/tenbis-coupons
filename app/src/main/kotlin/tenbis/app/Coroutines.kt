package tenbis.app

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching] for suspending work, but a coroutine's cancellation is passed on instead of
 * swallowed, so a closed screen or a stopped worker really stops. Catching every other failure
 * of the work is the point, hence the suppression.
 */
@Suppress("TooGenericExceptionCaught")
inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
