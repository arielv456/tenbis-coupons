package tenbis.app.di

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The dispatchers the app runs work on. Injected (AppModule) so that tests can swap them. */
class AppDispatchers(
    /** Blocking work: the 10bis calls, files. */
    val io: CoroutineDispatcher = Dispatchers.IO,
    /** CPU work: building screen state from the vouchers. */
    val default: CoroutineDispatcher = Dispatchers.Default,
)
