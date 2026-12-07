package tenbis.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import tenbis.app.data.DeviceState
import tenbis.app.sync.SyncOutcome
import tenbis.core.Settings
import tenbis.core.SyncError
import tenbis.core.Vendor
import javax.inject.Inject
import tenbis.app.R
import tenbis.app.ui.components.vouchers
import tenbis.app.ui.text.Strings

/** The 10bis connection in the three states the spec asks for, plus "never connected / disconnected". */
internal enum class Connection { CONNECTED, EXPIRED, BROKEN, DISCONNECTED }

internal data class SettingsUiState(
    /** False until the stored values were read; the screen draws nothing before that. */
    val loaded: Boolean = false,
    val connection: Connection = Connection.DISCONNECTED,
    val tenbisEmail: String? = null,
    val lastSyncOkAt: Long? = null,
    val lastSyncError: SyncError? = null,
    val syncing: Boolean = false,
    /** Result of the sync I just asked for, in words. */
    val syncMessage: String? = null,
    val syncFailed: Boolean = false,
    val settings: Settings = Settings(),
    val purchaseApiEnabled: Boolean = false,
)

/** What this screen keeps for itself, next to what the stores say. */
private data class Local(
    val syncMessage: String? = null,
    val syncFailed: Boolean = false,
)

@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    private val backend: SettingsBackend,
    private val text: Strings,
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    val state: StateFlow<SettingsUiState> =
        combine(backend.deviceState, backend.settings, backend.syncing, local) { device, settings, syncing, mine ->
            SettingsUiState(
                loaded = true,
                connection = connectionOf(device),
                tenbisEmail = device.tenbisEmail,
                lastSyncOkAt = device.lastSyncOkAt,
                lastSyncError = device.lastSyncError,
                syncing = syncing,
                syncMessage = mine.syncMessage,
                syncFailed = mine.syncFailed,
                settings = settings,
                purchaseApiEnabled = device.purchaseApiEnabled,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private fun connectionOf(state: DeviceState): Connection = when {
        state.tenbisEmail == null -> Connection.DISCONNECTED
        state.sessionExpired -> Connection.EXPIRED
        state.syncBroken -> Connection.BROKEN
        else -> Connection.CONNECTED
    }

    // --- 10bis ------------------------------------------------------------------------------

    fun syncNow() {
        if (state.value.syncing) return
        local.update { it.copy(syncMessage = null, syncFailed = false) }
        backend.sync { outcome -> local.update { it.copy(syncMessage = describe(outcome), syncFailed = !outcome.ok) } }
    }

    private fun describe(outcome: SyncOutcome): String = when {
        outcome.ok && outcome.added > 0 -> text.get(R.string.settings_sync_ok_new, text.vouchers(outcome.added))
        outcome.ok -> text.get(R.string.settings_sync_ok_none)
        outcome.error == SyncError.OFFLINE -> text.get(R.string.settings_sync_failed_offline)
        outcome.error == SyncError.SESSION_EXPIRED -> text.get(R.string.settings_sync_failed_session)
        outcome.error == SyncError.API_CHANGED -> text.get(R.string.settings_sync_failed_api)
        else -> text.get(R.string.settings_sync_failed)
    }

    /** Forgets the 10bis session on this phone. Vouchers and marks stay. */
    fun disconnect() {
        local.update { it.copy(syncMessage = null, syncFailed = false) }
        backend.disconnect()
    }

    // --- Reminders and purchase -------------------------------------------------------------

    private fun change(change: (Settings) -> Settings) = backend.changeSettings(change)

    fun setReminderEnabled(on: Boolean) = change { it.copy(reminderEnabled = on) }
    fun setReminderTime(minutes: Int) = change { it.copy(reminderMinutes = minutes) }
    fun setLastCallEnabled(on: Boolean) = change { it.copy(lastCallEnabled = on) }
    fun setLastCallTime(minutes: Int) = change { it.copy(lastCallMinutes = minutes) }
    fun setExpiryReminders(on: Boolean) = change { it.copy(expiryReminders = on) }
    fun setQuietStart(minutes: Int) = change { it.copy(quietStartMinutes = minutes) }
    fun setQuietEnd(minutes: Int) = change { it.copy(quietEndMinutes = minutes) }
    fun setPreferredVendor(vendor: Vendor) = change { it.copy(preferredVendor = vendor) }

    /** @param isoDay Monday = 1 … Sunday = 7, as [Settings.budgetDays] stores them */
    fun setBudgetDay(isoDay: Int, on: Boolean) = change { it.copy(budgetDays = if (on) it.budgetDays + isoDay else it.budgetDays - isoDay) }

    fun setPurchaseApiEnabled(on: Boolean) = backend.setPurchaseApiEnabled(on)
}
