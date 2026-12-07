package tenbis.app.ui.settings

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceState
import tenbis.app.data.DeviceStateStore
import tenbis.app.runSuspendCatching
import tenbis.app.sync.SyncOutcome
import tenbis.app.sync.TenbisAccount
import tenbis.app.sync.TenbisSession
import tenbis.core.Settings
import javax.inject.Inject

/**
 * What the settings screen reads and changes. Changes run in the app scope: a sync or a saved
 * setting finishes even if I switch tabs.
 */
internal class SettingsBackend
    @Inject
    constructor(
        private val account: TenbisAccount,
        private val session: TenbisSession,
        private val store: AppStore,
        private val device: DeviceStateStore,
        private val appScope: CoroutineScope,
    ) {
        val deviceState: Flow<DeviceState> get() = device.state
        val settings: Flow<Settings> get() = store.settings
        val syncing: StateFlow<Boolean> get() = session.syncing

        /** A sync that broke without saying why ends as a plain failure. */
        fun sync(onEnd: (SyncOutcome) -> Unit) {
            appScope.launch { onEnd(runSuspendCatching { session.sync() }.getOrDefault(SyncOutcome(ok = false))) }
        }

        /** Forgets the 10bis session on this phone. Vouchers and marks stay. */
        fun disconnect() {
            appScope.launch { runSuspendCatching { account.disconnect() } }
        }

        fun changeSettings(change: (Settings) -> Settings) {
            appScope.launch { runSuspendCatching { store.updateSettings(change) } }
        }

        fun setPurchaseApiEnabled(on: Boolean) {
            appScope.launch { runSuspendCatching { device.update { it.copy(purchaseApiEnabled = on) } } }
        }
    }
