package tenbis.app.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceState
import tenbis.app.data.DeviceStateStore
import tenbis.app.di.AppDispatchers
import tenbis.client.TenbisRemote
import tenbis.core.SyncError
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Syncing with 10bis as the rest of the app sees it: one sync at a time, with its progress.
 * Keeps [DeviceStateStore] truthful about the session and the last sync.
 */
@Singleton
class TenbisSession
    @Inject
    constructor(
        remote: TenbisRemote,
        store: AppStore,
        private val device: DeviceStateStore,
        private val dispatchers: AppDispatchers,
    ) {
        private val engine = SyncEngine(remote, store)
        private val syncLock = Mutex()

        private val _syncing = MutableStateFlow(false)
        val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

        private val _progress = MutableStateFlow<SyncProgress?>(null)
        val progress: StateFlow<SyncProgress?> = _progress.asStateFlow()

        /**
         * Runs a sync and records how it went. Safe to call from anywhere; a second call while one is
         * running waits for it and then runs again.
         *
         * @param nightly true for the background run: failures then count toward the "sync is broken" alert
         */
        suspend fun sync(monthsBack: Int = 2, nightly: Boolean = false): SyncOutcome =
            syncLock.withLock {
                _syncing.value = true
                try {
                    val outcome = withContext(dispatchers.io) { engine.sync(monthsBack) { _progress.value = it } }
                    device.update { state -> if (outcome.ok) succeeded(state, outcome) else failed(state, outcome, nightly) }
                    outcome
                } finally {
                    _syncing.value = false
                    _progress.value = null
                }
            }

        private fun succeeded(state: DeviceState, outcome: SyncOutcome): DeviceState {
            val now = System.currentTimeMillis()
            return state.copy(
                firstSyncDone = true,
                lastSyncOkAt = now,
                lastSyncError = null,
                nightFailures = 0,
                sessionExpired = false,
                sessionAlertShown = false,
                lastDailyBalance = outcome.dailyBalance ?: state.lastDailyBalance,
                lastDailyLimit = outcome.dailyLimit ?: state.lastDailyLimit,
                lastBalanceAt = if (outcome.dailyBalance != null) now else state.lastBalanceAt,
            )
        }

        private fun failed(state: DeviceState, outcome: SyncOutcome, nightly: Boolean): DeviceState =
            state.copy(
                lastSyncError = outcome.error,
                sessionExpired = state.sessionExpired || outcome.error == SyncError.SESSION_EXPIRED,
                // Being offline at night is not "broken".
                nightFailures = if (nightly && outcome.error != SyncError.OFFLINE) state.nightFailures + 1 else state.nightFailures,
            )
    }
