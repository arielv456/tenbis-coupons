package tenbis.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tenbis.core.CheckoutSession
import tenbis.core.SyncError

/**
 * Small facts about *this device*: where onboarding stands, how the 10bis connection is doing,
 * the checkout in progress, and bookkeeping for the daily reminder. Not synced to the cloud.
 */
@Serializable
data class DeviceState(
    val onboardingDone: Boolean = false,
    val tenbisEmail: String? = null,
    val tenbisFirstName: String? = null,
    /** The session was rejected by 10bis; a new one-time code is needed. */
    val sessionExpired: Boolean = false,
    val sessionAlertShown: Boolean = false,
    val firstSyncDone: Boolean = false,
    val lastSyncOkAt: Long? = null,
    val lastSyncError: SyncError? = null,
    /** Nightly syncs that failed in a row (for the "sync is broken" alert after two). */
    val nightFailures: Int = 0,
    val checkout: CheckoutSession? = null,
    /** ISO days: when the daily reminder worker last ran, when it notified, when I pressed "buy". */
    val reminderRanDay: String? = null,
    val reminderShownDay: String? = null,
    val reminderTouchedDay: String? = null,
    /** Order ids already announced in an expiry / review notification, as "id:kind". */
    val announced: Set<String> = emptySet(),
    /** In-app buying stays off until the purchase call sequence has been verified (docs/10bis-api.md). */
    val purchaseApiEnabled: Boolean = false,
    val lastDailyBalance: Double? = null,
    val lastDailyLimit: Double? = null,
    val lastBalanceAt: Long? = null,
) {
    val connected: Boolean get() = tenbisEmail != null && !sessionExpired
    val syncBroken: Boolean get() = lastSyncError == SyncError.API_CHANGED
}

private val Context.deviceStateStore: DataStore<Preferences> by preferencesDataStore(name = "device_state")

class DeviceStateStore(private val context: Context) {
    private val key = stringPreferencesKey("state")
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    val state: Flow<DeviceState> = context.deviceStateStore.data.map(::read).distinctUntilChanged()

    suspend fun now(): DeviceState = state.first()

    suspend fun update(change: (DeviceState) -> DeviceState) {
        context.deviceStateStore.edit { it[key] = json.encodeToString(DeviceState.serializer(), change(read(it))) }
    }

    private fun read(preferences: Preferences): DeviceState =
        preferences[key]?.let { runCatching { json.decodeFromString(DeviceState.serializer(), it) }.getOrNull() } ?: DeviceState()
}
